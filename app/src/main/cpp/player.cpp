// Deckard's built-in player: a small libretro frontend.
//
// One core runs at a time, in the player's own process. The GL thread drives
// it: each displayed frame runs the core (retro_run) as often as its frame
// rate asks (several times over while fast-forwarding), uploads the picture
// to a texture and draws it with one of four filters, scaled one of three
// ways. Rewind keeps the last ~20 seconds as save states. Sound goes through
// AAudio from a ring buffer, resampled with a little dynamic rate control so
// the game's clock and the screen's never drift into crackles.
//
// Every call into the core holds coreLock, so saving from the UI thread
// never overlaps a running frame.
//
// A core may draw with OpenGL ES itself (melonDS at a higher internal
// resolution): it renders into a framebuffer of ours on the GL thread, and
// each shown frame is copied from there into the same texture a software
// frame would be uploaded to, so the filters, bezels and DS layouts work the
// same. Calls that may touch the core's GL objects (reset, loading a state)
// then run on the GL thread too.

#include <jni.h>
#include <dlfcn.h>
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <aaudio/AAudio.h>
#include <android/log.h>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <functional>
#include <thread>
#include <zlib.h>
#include <cmath>
#include <cstdarg>
#include <cstdio>
#include <cstring>
#include <map>
#include <mutex>
#include <optional>
#include <string>
#include <vector>

#include "libretro.h"
#include "achievements.h"
#include "discs.h"

/** Core options Deckard sets (key → value); any other option keeps the core's default. */
static std::map<std::string, std::string> coreOptions;

/** What the core says its options are (any of libretro's ways of saying it), for Deckard's own pages. */
struct OptionDef {
    std::string key, label, info, category;
    std::vector<std::pair<std::string, std::string>> values;   // value, label
    std::string def;
    bool visible = true;
};
static std::vector<OptionDef> optionDefs;
static std::map<std::string, std::string> optionCategories;   // key → label
static retro_core_options_update_display_callback_t optionsDisplayUpdate = nullptr;

static std::string str(const char *s) { return s ? s : ""; }

static void defineOption(const char *key, const char *label, const char *info, const char *category,
                         const retro_core_option_value *values, const char *def) {
    if (!key) return;
    OptionDef d;
    d.key = key; d.label = str(label); d.info = str(info); d.category = str(category); d.def = str(def);
    for (int i = 0; i < RETRO_NUM_CORE_OPTION_VALUES_MAX && values[i].value; i++)
        d.values.emplace_back(values[i].value, values[i].label ? values[i].label : values[i].value);
    if (d.def.empty() && !d.values.empty()) d.def = d.values[0].first;
    for (auto &o : optionDefs) if (o.key == d.key) { o = d; return; }
    optionDefs.push_back(d);
}

/** The language emulators and games are told the device is in (a RETRO_LANGUAGE_ value). */
static unsigned language = RETRO_LANGUAGE_ENGLISH;
/** Deckard's own, for the texts of an emulator's options: it asks for those first, and gives them with SET_CORE_OPTIONS. */
static unsigned textLanguage = RETRO_LANGUAGE_ENGLISH;
static bool optionsGiven = false;

static void defineOptionsV1(const retro_core_option_definition *defs) {
    optionDefs.clear();
    for (; defs && defs->key; defs++) defineOption(defs->key, defs->desc, defs->info, nullptr, defs->values, defs->default_value);
}

static void defineOptionsV2(const retro_core_options_v2 *o) {
    optionDefs.clear();
    optionCategories.clear();
    if (!o) return;
    for (auto *c = o->categories; c && c->key; c++) optionCategories[c->key] = str(c->desc);
    for (auto *d = o->definitions; d && d->key; d++)
        defineOption(d->key, d->desc_categorized ? d->desc_categorized : d->desc, d->info_categorized ? d->info_categorized : d->info,
                     d->category_key, d->values, d->default_value);
}

/** The core's own translation of its options, where it has one: just the words, over the English ones. */
static void translateOption(const char *key, const char *label, const char *info, const retro_core_option_value *values) {
    for (auto &o : optionDefs) {
        if (o.key != key) continue;
        if (label && *label) o.label = label;
        if (info && *info) o.info = info;
        for (auto *v = values; v && v->value; v++)
            if (v->label) for (auto &mine : o.values) if (mine.first == v->value) mine.second = v->label;
    }
}

static void translateOptions(const retro_core_option_definition *local) {
    for (; local && local->key; local++) translateOption(local->key, local->desc, local->info, local->values);
}

static void translateOptions(const retro_core_options_v2 *local) {
    if (!local) return;
    for (auto *c = local->categories; c && c->key; c++) if (c->desc && *c->desc) optionCategories[c->key] = c->desc;
    for (auto *d = local->definitions; d && d->key; d++)
        translateOption(d->key, d->desc_categorized ? d->desc_categorized : d->desc, d->info_categorized ? d->info_categorized : d->info, d->values);
}

/** The oldest way: "Label; first|second|third", the first being the default. */
static void defineVariables(const retro_variable *v) {
    optionDefs.clear();
    for (; v && v->key; v++) {
        std::string all = str(v->value);
        auto semi = all.find("; ");
        if (semi == std::string::npos) continue;
        std::vector<retro_core_option_value> values;
        std::vector<std::string> parts;
        std::string rest = all.substr(semi + 2);
        size_t at = 0;
        while (true) {
            size_t bar = rest.find('|', at);
            parts.push_back(rest.substr(at, bar == std::string::npos ? std::string::npos : bar - at));
            if (bar == std::string::npos) break;
            at = bar + 1;
        }
        for (auto &p : parts) values.push_back({p.c_str(), nullptr});
        values.push_back({nullptr, nullptr});
        std::string label = all.substr(0, semi);
        defineOption(v->key, label.c_str(), nullptr, nullptr, values.data(), parts.empty() ? nullptr : parts[0].c_str());
    }
}

static void jsonStr(std::string &out, const std::string &s) {
    out += '"';
    for (char c : s) {
        switch (c) {
            case '"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\t': out += "\\t"; break;
            case '\r': break;
            default:
                if (static_cast<unsigned char>(c) < 0x20) break;
                out += c;
        }
    }
    out += '"';
}
/** An option changed while the game runs: the core is told on its next look (GET_VARIABLE_UPDATE). */
static std::atomic<bool> optionsChanged{false};

#define TAG "DeckardPlayer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

// ---- the core ----

struct Core {
    void *handle = nullptr;
    void (*init)();
    void (*deinit)();
    void (*get_system_info)(retro_system_info *);
    void (*get_system_av_info)(retro_system_av_info *);
    void (*set_environment)(retro_environment_t);
    void (*set_video_refresh)(retro_video_refresh_t);
    void (*set_audio_sample)(retro_audio_sample_t);
    void (*set_audio_sample_batch)(retro_audio_sample_batch_t);
    void (*set_input_poll)(retro_input_poll_t);
    void (*set_input_state)(retro_input_state_t);
    void (*set_controller_port_device)(unsigned, unsigned);
    void (*reset)();
    void (*run)();
    size_t (*serialize_size)();
    bool (*serialize)(void *, size_t);
    bool (*unserialize)(const void *, size_t);
    bool (*load_game)(const retro_game_info *);
    void (*unload_game)();
    void *(*get_memory_data)(unsigned);
    size_t (*get_memory_size)(unsigned);
    void (*cheat_reset)();
    void (*cheat_set)(unsigned, bool, const char *);
};

Core core;
std::recursive_mutex coreLock;
bool loaded = false;

std::string systemDir, saveDir, sramPath;
std::vector<uint8_t> romData;
std::vector<uint8_t> sramSaved;   // what's on disk, to skip writes that change nothing
retro_system_av_info av{};
retro_pixel_format pixfmt = RETRO_PIXEL_FORMAT_0RGB1555;
float aspect = 4.0f / 3.0f;
/** One player's controller, as the core reads it: port 1 is pads[0], port 2 pads[1]. */
struct Pad {
    std::atomic<uint32_t> buttons{0};   // held now
    std::atomic<uint32_t> pressed{0};   // pressed since the last poll, so a tap shorter than a frame still counts
    uint32_t polled = 0;                // what the core sees this frame
    std::atomic<int> stickLX{0}, stickLY{0};   // only for analog systems (N64, PSP); else the stick is the D-pad
    std::atomic<int> stickRX{0}, stickRY{0};
    std::atomic<int> triggerL{0}, triggerR{0};   // how far L2 and R2 are in (GameCube); 0 where only the buttons count
    /** What the core wants the motors to do, 0..65535 (strong << 16 | weak). */
    std::atomic<uint32_t> rumble{0};

    void release() { buttons = 0; pressed = 0; triggerL = 0; triggerR = 0; }
    void center() { stickLX = 0; stickLY = 0; stickRX = 0; stickRY = 0; triggerL = 0; triggerR = 0; }
};
constexpr unsigned PLAYERS = 2;
Pad pads[PLAYERS];

// Touch (libretro's pointer: -0x7FFF..0x7FFF across the picture).
std::atomic<int> pointerX{0}, pointerY{0};
std::atomic<bool> pointerDown{false};
std::atomic<bool> pointerTapped{false};   // went down since the last poll, so a quick tap still counts
bool pointerPolled = false;
/** Where the picture was drawn last, in view pixels: touches are placed relative to it. */
std::atomic<float> quadL{0}, quadT{0}, quadW{1}, quadH{1};
// The DS's Custom layout: the core gives both screens stacked (256x384, no
// gap) and they're drawn apart, each at its own place. Fractions of the view:
// left, top, width (0 hides it); the height follows from the DS's 4:3.
std::atomic<bool> dsCustom{false};
std::atomic<float> dsTop[3] = {0, 0, 0}, dsBottom[3] = {0, 0, 0};

// ---- speed ----

std::atomic<int> fastForward{1};      // core frames per normal frame
std::atomic<bool> rewinding{false};   // the rewind button is held
std::atomic<bool> rewindOn{false};    // keep rewind states at all
bool muted = false;                   // this frame's sound is dropped (fast-forward extras, rewind)

/**
 * The last ~20 seconds as save states in one ring. Small consoles get one
 * per frame; bigger states (the GBA's) are kept less often to stay within
 * the memory budget, and rewind plays them back at about twice the speed.
 */
struct RewindRing {
    static constexpr size_t BUDGET = 48u << 20;
    static constexpr double SECONDS = 20;
    std::vector<uint8_t> buf;
    size_t slot = 0;
    int capacity = 0, head = 0, count = 0, interval = 1, counter = 0, hold = 0;
    bool tooBig = false;   // this game's states don't fit: not measured again (Dolphin stops the console to measure one)

    void clear() { buf.clear(); buf.shrink_to_fit(); slot = 0; capacity = head = count = counter = hold = 0; interval = 1; tooBig = false; }
    void forget() { head = count = counter = hold = 0; }

    bool ready(double fps) {
        if (slot) return true;
        if (tooBig) return false;
        size_t n = core.serialize_size();
        if (n == 0) return false;
        int fit = int(BUDGET / n);
        if (fit < 8) { tooBig = true; return false; }
        interval = std::max(1, int(std::ceil(SECONDS * fps / fit)));
        capacity = std::min(fit, int(std::ceil(SECONDS * fps / interval)) + 1);
        slot = n;
        buf.resize(slot * size_t(capacity));
        return true;
    }

    /** After each frame played forward. */
    void capture(double fps) {
        // Some cores (mGBA) give a bigger size before the first frame, then settle: start over at the real one.
        if (slot && core.serialize_size() != slot) clear();
        if (!ready(fps) || ++counter < interval) return;
        counter = 0;
        if (!core.serialize(buf.data() + slot * size_t(head), slot)) return;
        head = (head + 1) % capacity;
        count = std::min(count + 1, capacity);
    }

    /** One step back: true when an older state was loaded (false while holding one, or at the oldest). */
    bool back() {
        if (count == 0) return false;
        if (hold > 0) { hold--; return false; }
        hold = std::max(0, interval / 2 - 1);
        head = (head - 1 + capacity) % capacity;
        count--;
        return core.unserialize(buf.data() + slot * size_t(head), slot);
    }
};
RewindRing rewindRing;

// ---- video ----

std::vector<uint32_t> frame;    // RGBA8888
unsigned frameW = 0, frameH = 0;
unsigned hwW = 0, hwH = 0;   // a GL core's whole output; frameW x frameH is the part of it that's shown
// Beetle NeoPop's: the cartridge's flash, whose size changes as games save, in place of the save memory other cores have
const void *(*flashGet)(size_t *) = nullptr;
bool (*flashSet)(const void *, size_t) = nullptr;
int (*pictureTrim)(int *) = nullptr;   // Joey64's: the black border around the game's picture (see hwCopyFrame)

// ---- a core that draws with OpenGL ES ----
retro_hw_render_callback hw{};
bool hwRequested = false;   // the core asked to draw with OpenGL ES
bool hwReady = false;       // our framebuffer exists and the core has had context_reset
bool hwStarted = false;     // ...and it has run a frame since (melonDS starts the console only then)
bool drawnStates = false;   // its states need the GL thread, without a context of its own (see statesOnGl)
bool hwFrame = false;       // the last frame is in hwFbo, not in [frame]
bool hwFrameNew = false;    // ...and not yet copied to the texture
GLuint hwFbo = 0, hwColor = 0, hwDepth = 0;
GLuint copyFbo = 0, readFbo = 0;   // ours
unsigned hwFboW = 0, hwFboH = 0;
std::thread::id glThread;

// A core that asked for a GL context of its own (Dolphin): it remembers what it
// left bound and doesn't bind it again, so our drawing can't share its context.
// It shares our objects, which is how its picture gets here.
bool hwShared = false;
EGLDisplay coreDisplay = EGL_NO_DISPLAY;
EGLContext coreContext = EGL_NO_CONTEXT;
EGLSurface coreSurface = EGL_NO_SURFACE;

/** While it exists, the core's own context is the current one (GL thread; nothing for a core that shares ours). */
struct CoreGl {
    EGLContext ours = EGL_NO_CONTEXT;
    EGLSurface draw = EGL_NO_SURFACE, read = EGL_NO_SURFACE;
    CoreGl() {
        if (coreContext == EGL_NO_CONTEXT || std::this_thread::get_id() != glThread) return;
        EGLContext now = eglGetCurrentContext();
        if (now == EGL_NO_CONTEXT || now == coreContext) return;   // inside another one of these
        draw = eglGetCurrentSurface(EGL_DRAW);
        read = eglGetCurrentSurface(EGL_READ);
        if (eglMakeCurrent(coreDisplay, coreSurface, coreSurface, coreContext)) ours = now;
        else LOGE("couldn't switch to the core's GL context: 0x%x", eglGetError());
    }
    ~CoreGl() {
        if (ours == EGL_NO_CONTEXT) return;
        GLsync drawn = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        glFlush();
        if (!eglMakeCurrent(coreDisplay, draw, read, ours)) LOGE("couldn't switch back to our GL context: 0x%x", eglGetError());
        if (drawn) {   // what we draw next waits for its picture
            glWaitSync(drawn, 0, GL_TIMEOUT_IGNORED);
            glDeleteSync(drawn);
        }
    }
    CoreGl(const CoreGl &) = delete;
    CoreGl &operator=(const CoreGl &) = delete;
};

/** The core's own context, made from the current one (GL thread). */
void makeCoreContext() {
    coreDisplay = eglGetCurrentDisplay();
    EGLContext ours = eglGetCurrentContext();
    EGLint id = 0, n = 0;
    EGLConfig config = nullptr;
    eglQueryContext(coreDisplay, ours, EGL_CONFIG_ID, &id);
    const EGLint byId[] = {EGL_CONFIG_ID, id, EGL_NONE};
    if (!eglChooseConfig(coreDisplay, byId, &config, 1, &n) || n < 1) { LOGE("no EGL config for the core's context"); return; }
    const EGLint version[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
    coreContext = eglCreateContext(coreDisplay, config, ours, version);
    if (coreContext == EGL_NO_CONTEXT) { LOGE("couldn't make the core's GL context: 0x%x", eglGetError()); return; }
    // It draws into our framebuffer, never on a surface: none, or a tiny one where EGL insists.
    const char *ext = eglQueryString(coreDisplay, EGL_EXTENSIONS);
    if (!ext || !strstr(ext, "EGL_KHR_surfaceless_context")) {
        const EGLint tiny[] = {EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE};
        coreSurface = eglCreatePbufferSurface(coreDisplay, config, tiny);
    }
    LOGI("the core has a GL context of its own");
}

void dropCoreContext() {
    if (coreContext != EGL_NO_CONTEXT) eglDestroyContext(coreDisplay, coreContext);
    if (coreSurface != EGL_NO_SURFACE) eglDestroySurface(coreDisplay, coreSurface);
    coreContext = EGL_NO_CONTEXT;
    coreSurface = EGL_NO_SURFACE;
}

// ---- discs and rumble ----
retro_disk_control_ext_callback diskControl{};
bool setRumble(unsigned port, enum retro_rumble_effect effect, uint16_t strength) {
    if (port >= PLAYERS) return false;
    std::atomic<uint32_t> &rumble = pads[port].rumble;
    uint32_t now = rumble.load();
    uint32_t next;
    do next = effect == RETRO_RUMBLE_STRONG ? (uint32_t(strength) << 16 | (now & 0xFFFF)) : ((now & 0xFFFF0000u) | strength);
    while (!rumble.compare_exchange_weak(now, next));
    return true;
}

/** Work for the GL thread (with a core that draws with OpenGL ES), run at its next frame. */
std::mutex glTaskLock;
std::condition_variable glTaskDone;
std::vector<std::function<void()>> glTasks;
uint64_t glTasksQueued = 0, glTasksRun = 0;
void runGlTasks();
bool frameDirty = false;

struct Program { GLuint id = 0; GLint aPos = -1, aUv = -1, uTex = -1, uTexSize = -1, uOutSize = -1, uLineSize = -1; };
constexpr int FILTERS = 16;
Program programs[FILTERS];
GLuint texture = 0;
std::atomic<int> filter{0};    // ScreenFilter's ordinal
std::atomic<int> scaling{0};   // Scaling's ordinal: fit, integer, stretch
unsigned texW = 0, texH = 0;
int viewW = 1, viewH = 1;

// The bezel: artwork drawn over the picture, the game showing through its
// see-through window (holeX..holeW, in its own pixels). Sent from Kotlin,
// uploaded on the GL thread.
std::mutex bezelLock;
std::vector<uint8_t> bezelPixels;   // RGBA, premultiplied; empty: no bezel
int bezelW = 0, bezelH = 0;
float hole[4] = {0, 0, 0, 0};
bool bezelDirty = false;
GLuint bezelTex = 0;
Program bezelProgram;

// ---- audio ----

AAudioStream *stream = nullptr;
int outRate = 48000;
constexpr int RING = 8192;                 // stereo frames
int16_t ring[RING * 2];
std::atomic<int> ringRead{0}, ringWrite{0};
double resamplePos = 0;                    // fractional position between the last two input frames
int16_t lastL = 0, lastR = 0;

int ringFill() {
    int w = ringWrite.load(std::memory_order_acquire), r = ringRead.load(std::memory_order_acquire);
    return (w - r + RING) % RING;
}

void ringPush(int16_t l, int16_t r) {
    int w = ringWrite.load(std::memory_order_relaxed);
    int next = (w + 1) % RING;
    if (next == ringRead.load(std::memory_order_acquire)) return;   // full: drop
    ring[w * 2] = l;
    ring[w * 2 + 1] = r;
    ringWrite.store(next, std::memory_order_release);
}

/**
 * Resamples the core's audio to the device rate. The rate is nudged by up to
 * ±0.5% to keep the buffer half full (dynamic rate control).
 */
void pushAudio(const int16_t *data, size_t frames) {
    if (!stream || muted || av.timing.sample_rate <= 0) return;
    double fill = ringFill() / double(RING);
    // Target: a quarter of the ring (~40 ms at 48 kHz).
    double adjust = 1.0 + 0.005 * std::clamp(1.0 - 4.0 * fill, -1.0, 1.0);
    double step = av.timing.sample_rate / double(outRate) / adjust;
    for (size_t i = 0; i < frames; i++) {
        int16_t l = data[i * 2], r = data[i * 2 + 1];
        while (resamplePos < 1.0) {
            float t = float(resamplePos);
            ringPush(int16_t(lastL + (l - lastL) * t), int16_t(lastR + (r - lastR) * t));
            resamplePos += step;
        }
        resamplePos -= 1.0;
        lastL = l;
        lastR = r;
    }
}

aaudio_data_callback_result_t audioCallback(AAudioStream *, void *, void *audioData, int32_t numFrames) {
    auto *out = static_cast<int16_t *>(audioData);
    int r = ringRead.load(std::memory_order_relaxed);
    int w = ringWrite.load(std::memory_order_acquire);
    int i = 0;
    for (; i < numFrames && r != w; i++) {
        out[i * 2] = ring[r * 2];
        out[i * 2 + 1] = ring[r * 2 + 1];
        r = (r + 1) % RING;
    }
    ringRead.store(r, std::memory_order_release);
    if (i < numFrames) memset(out + i * 2, 0, size_t(numFrames - i) * 4);   // underrun: silence
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

void audioStop() {
    if (!stream) return;
    AAudioStream_requestStop(stream);
    AAudioStream_close(stream);
    stream = nullptr;
}

void audioStart() {
    if (stream) return;
    AAudioStreamBuilder *b = nullptr;
    if (AAudio_createStreamBuilder(&b) != AAUDIO_OK) return;
    AAudioStreamBuilder_setFormat(b, AAUDIO_FORMAT_PCM_I16);
    AAudioStreamBuilder_setChannelCount(b, 2);
    AAudioStreamBuilder_setPerformanceMode(b, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    AAudioStreamBuilder_setUsage(b, AAUDIO_USAGE_GAME);
    AAudioStreamBuilder_setContentType(b, AAUDIO_CONTENT_TYPE_MUSIC);
    AAudioStreamBuilder_setDataCallback(b, audioCallback, nullptr);
    if (AAudioStreamBuilder_openStream(b, &stream) != AAUDIO_OK) stream = nullptr;
    AAudioStreamBuilder_delete(b);
    if (!stream) { LOGE("audio: couldn't open a stream"); return; }
    outRate = AAudioStream_getSampleRate(stream);
    ringRead = 0;
    ringWrite = 0;
    AAudioStream_requestStart(stream);
}

// ---- callbacks the core calls ----

// Playing together: the core asked to stop (a join that failed), and the last netplay line worth showing.
static std::atomic<bool> shutdownAsked{false};
/** What's in port 1 (set before the game loads): a joypad, or the PS1's DualShock. */
static unsigned portDevice = RETRO_DEVICE_JOYPAD;
/** The player's name for RETRO_ENVIRONMENT_GET_USERNAME (set before the game loads). */
static std::string username;
static std::mutex netNoteLock;
/** Mesen-S's word, in its log while a game loads, on a chip's file it didn't find. */
static std::string missingFile;
static std::string netNote;

void coreLog(enum retro_log_level level, const char *fmt, ...) {
    char buf[1024];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(buf, sizeof buf, fmt, ap);
    va_end(ap);
    static const char chip[] = "Could not find firmware file for DSP: ";
    if (const char *at = strstr(buf, chip)) {
        missingFile = at + sizeof chip - 1;
        while (!missingFile.empty() && isspace((unsigned char) missingFile.back())) missingFile.pop_back();
    }
    int prio = level >= RETRO_LOG_ERROR ? ANDROID_LOG_ERROR : level == RETRO_LOG_WARN ? ANDROID_LOG_WARN : ANDROID_LOG_DEBUG;
    __android_log_write(prio, "DeckardCore", buf);
    if (!strncmp(buf, "Netplay: ", 9) && (strstr(buf, "can't join") || strstr(buf, "has disconnected") ||
        strstr(buf, "de-synced") || strstr(buf, "lost connection") || strstr(buf, "connection lost") ||
        strstr(buf, "waiting for player") || strstr(buf, "is back"))) {
        std::lock_guard<std::mutex> l(netNoteLock);
        netNote = buf + 9;
        while (!netNote.empty() && (netNote.back() == '\n' || netNote.back() == '\r')) netNote.pop_back();
    }
}

uintptr_t hwCurrentFramebuffer() { return hwFbo; }

retro_proc_address_t hwProcAddress(const char *sym) {
    static void *gles = dlopen("libGLESv3.so", RTLD_NOW | RTLD_LOCAL);
    void *p = gles ? dlsym(gles, sym) : nullptr;
    if (!p) p = reinterpret_cast<void *>(eglGetProcAddress(sym));
    return reinterpret_cast<retro_proc_address_t>(p);
}

/** The DS's two screens stacked: 256 × 384, or a multiple drawn at a higher internal resolution. */
bool dsStacked() { return frameW >= 256 && frameW % 256 == 0 && frameW * 3 == frameH * 2; }

bool environment(unsigned cmd, void *data) {
    switch (cmd & ~RETRO_ENVIRONMENT_EXPERIMENTAL) {
        case RETRO_ENVIRONMENT_GET_CAN_DUPE & 0xFFFF:
            *static_cast<bool *>(data) = true;
            return true;
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT: {
            auto f = *static_cast<const retro_pixel_format *>(data);
            if (f > RETRO_PIXEL_FORMAT_RGB565) return false;
            pixfmt = f;
            return true;
        }
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
            *static_cast<const char **>(data) = systemDir.c_str();
            return true;
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
            *static_cast<const char **>(data) = saveDir.c_str();
            return true;
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
            static_cast<retro_log_callback *>(data)->log = coreLog;
            return true;
        case RETRO_ENVIRONMENT_GET_CORE_OPTIONS_VERSION:
            *static_cast<unsigned *>(data) = 2;
            return true;
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS:
            defineOptionsV1(static_cast<const retro_core_option_definition *>(data));
            optionsGiven = true;
            return true;
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_INTL:
            defineOptionsV1(static_cast<const retro_core_options_intl *>(data)->us);
            translateOptions(static_cast<const retro_core_options_intl *>(data)->local);
            optionsGiven = true;
            return true;
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2:
            defineOptionsV2(static_cast<const retro_core_options_v2 *>(data));
            optionsGiven = true;
            return true;
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_V2_INTL:
            defineOptionsV2(static_cast<const retro_core_options_v2_intl *>(data)->us);
            translateOptions(static_cast<const retro_core_options_v2_intl *>(data)->local);
            optionsGiven = true;
            return true;
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_DISPLAY: {
            auto *d = static_cast<const retro_core_option_display *>(data);
            if (d && d->key) for (auto &o : optionDefs) if (o.key == d->key) o.visible = d->visible;
            return true;
        }
        case RETRO_ENVIRONMENT_SET_CORE_OPTIONS_UPDATE_DISPLAY_CALLBACK: {
            auto *c = static_cast<const retro_core_options_update_display_callback *>(data);
            optionsDisplayUpdate = c ? c->callback : nullptr;
            return true;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE: {
            auto *v = static_cast<retro_variable *>(data);
            auto it = v->key ? coreOptions.find(v->key) : coreOptions.end();
            v->value = it == coreOptions.end() ? nullptr : it->second.c_str();
            // Not set: the option's own default, as RetroArch answers (PPSSPP has no fallback of its own).
            if (!v->value && v->key) for (auto &o : optionDefs) if (o.key == v->key && !o.def.empty()) { v->value = o.def.c_str(); break; }
            return v->value != nullptr;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
            *static_cast<bool *>(data) = optionsChanged.exchange(false);
            return true;
        case RETRO_ENVIRONMENT_GET_INPUT_DEVICE_CAPABILITIES:
            *static_cast<uint64_t *>(data) = (1 << RETRO_DEVICE_JOYPAD) | (1 << RETRO_DEVICE_ANALOG) | (1 << RETRO_DEVICE_POINTER);
            return true;
        case RETRO_ENVIRONMENT_SET_VARIABLES:
            defineVariables(static_cast<const retro_variable *>(data));
            return true;
        case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
        case RETRO_ENVIRONMENT_SET_SUPPORT_NO_GAME:
        case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO:
        case RETRO_ENVIRONMENT_SET_SUBSYSTEM_INFO:
        case RETRO_ENVIRONMENT_SET_PERFORMANCE_LEVEL:
        case RETRO_ENVIRONMENT_SET_SUPPORT_ACHIEVEMENTS & 0xFFFF:
            return true;
        case RETRO_ENVIRONMENT_SET_MEMORY_MAPS & 0xFFFF:   // where achievements look
            ach::setMemoryMaps(static_cast<const retro_memory_map *>(data));
            return true;
        case RETRO_ENVIRONMENT_GET_INPUT_BITMASKS & 0xFFFF:
            return true;
        case RETRO_ENVIRONMENT_GET_LANGUAGE:
            *static_cast<unsigned *>(data) = optionsGiven ? language : textLanguage;
            return true;
        case RETRO_ENVIRONMENT_GET_INPUT_MAX_USERS:
            *static_cast<unsigned *>(data) = PLAYERS;
            return true;
        case RETRO_ENVIRONMENT_GET_AUDIO_VIDEO_ENABLE & 0xFFFF:
            *static_cast<int *>(data) = 3;
            return true;
        case RETRO_ENVIRONMENT_SHUTDOWN:
            shutdownAsked = true;
            return true;
        case RETRO_ENVIRONMENT_GET_USERNAME:
            // The player's name, for the games that show it (PPSSPP's nickname)
            if (username.empty()) return false;
            *static_cast<const char **>(data) = username.c_str();
            return true;
        case RETRO_ENVIRONMENT_GET_FASTFORWARDING & 0xFFFF:
            *static_cast<bool *>(data) = fastForward.load() > 1;
            return true;
        case RETRO_ENVIRONMENT_GET_TARGET_REFRESH_RATE & 0xFFFF:
            *static_cast<float *>(data) = 60.0f;
            return true;
        case RETRO_ENVIRONMENT_GET_PREFERRED_HW_RENDER:
            *static_cast<unsigned *>(data) = RETRO_HW_CONTEXT_OPENGLES3;
            return true;
        case RETRO_ENVIRONMENT_SET_HW_SHARED_CONTEXT & 0xFFFF:
            hwShared = true;   // made with its framebuffer (hwPrepare)
            return true;
        case RETRO_ENVIRONMENT_GET_RUMBLE_INTERFACE:
            static_cast<retro_rumble_interface *>(data)->set_rumble_state = setRumble;
            return true;
        case RETRO_ENVIRONMENT_GET_DISK_CONTROL_INTERFACE_VERSION:
            *static_cast<unsigned *>(data) = 1;
            return true;
        case RETRO_ENVIRONMENT_SET_DISK_CONTROL_INTERFACE:
            diskControl = {};
            if (data) memcpy(&diskControl, data, sizeof(retro_disk_control_callback));   // the longer one starts the same
            return true;
        case RETRO_ENVIRONMENT_SET_DISK_CONTROL_EXT_INTERFACE:
            diskControl = data ? *static_cast<const retro_disk_control_ext_callback *>(data) : retro_disk_control_ext_callback{};
            return true;
        case RETRO_ENVIRONMENT_SET_HW_RENDER: {
            auto *cb = static_cast<retro_hw_render_callback *>(data);
            switch (cb->context_type) {
                case RETRO_HW_CONTEXT_OPENGLES2:
                case RETRO_HW_CONTEXT_OPENGLES3:
                    break;
                case RETRO_HW_CONTEXT_OPENGLES_VERSION:
                    if (cb->version_major > 3 || (cb->version_major == 3 && cb->version_minor > 2)) return false;
                    break;
                default:
                    return false;   // desktop OpenGL, Vulkan…: not on Android
            }
            cb->get_current_framebuffer = hwCurrentFramebuffer;
            cb->get_proc_address = hwProcAddress;
            hw = *cb;
            hwRequested = true;
            hwReady = hwStarted = false;
            LOGI("the core draws with OpenGL ES (%u.%u)", cb->version_major, cb->version_minor);
            return true;
        }
        case RETRO_ENVIRONMENT_SET_GEOMETRY: {
            auto *g = static_cast<const retro_game_geometry *>(data);
            av.geometry = *g;
            aspect = g->aspect_ratio > 0 ? g->aspect_ratio : float(g->base_width) / float(g->base_height);
            return true;
        }
        case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO: {
            av = *static_cast<const retro_system_av_info *>(data);
            aspect = av.geometry.aspect_ratio > 0 ? av.geometry.aspect_ratio : float(av.geometry.base_width) / float(av.geometry.base_height);
            return true;
        }
        default:
            return false;
    }
}

// The performance overlay's counts, kept on the GL thread under coreLock and
// only ever growing: what reads them takes the difference.
struct Perf {
    static const int GAPS = 600;
    bool picture = false;       // the core drew something new since the last display frame
    double pictures = 0, frames = 0;
    int64_t lastPicture = 0;    // 0: paused since, so the next gap doesn't count
    float gaps[GAPS] = {};      // ms between pictures, a ring
    int next = 0, count = 0;

    void shown(int64_t now) {
        if (!picture) return;
        picture = false;
        pictures++;
        if (lastPicture) {
            gaps[next] = float((now - lastPicture) / 1e6);
            next = (next + 1) % GAPS;
            count = std::min(count + 1, GAPS);
        }
        lastPicture = now;
    }
} perf;

/** Converts the core's frame (any of its three formats) to RGBA. NULL data repeats the last one. */
void videoRefresh(const void *data, unsigned w, unsigned h, size_t pitch) {
    if (data && w > 0 && h > 0) perf.picture = true;
    if (data == RETRO_HW_FRAME_BUFFER_VALID) {   // drawn into hwFbo
        if (w == 0 || h == 0) return;
        hwW = w;
        hwH = h;
        hwFrame = true;
        hwFrameNew = true;
        return;
    }
    if (!data || w == 0 || h == 0) return;
    hwFrame = false;
    if (frame.size() < size_t(w) * h) frame.resize(size_t(w) * h);
    frameW = w;
    frameH = h;
    const auto *src = static_cast<const uint8_t *>(data);
    for (unsigned y = 0; y < h; y++) {
        uint32_t *dst = frame.data() + size_t(y) * w;
        const uint8_t *row = src + y * pitch;
        switch (pixfmt) {
            case RETRO_PIXEL_FORMAT_XRGB8888: {
                auto *p = reinterpret_cast<const uint32_t *>(row);
                for (unsigned x = 0; x < w; x++) {
                    uint32_t c = p[x];
                    dst[x] = 0xFF000000u | ((c & 0xFF) << 16) | (c & 0xFF00) | ((c >> 16) & 0xFF);
                }
                break;
            }
            case RETRO_PIXEL_FORMAT_RGB565: {
                auto *p = reinterpret_cast<const uint16_t *>(row);
                for (unsigned x = 0; x < w; x++) {
                    uint32_t c = p[x];
                    uint32_t r = (c >> 11) & 31, g = (c >> 5) & 63, b = c & 31;
                    dst[x] = 0xFF000000u | (((b << 3) | (b >> 2)) << 16) | (((g << 2) | (g >> 4)) << 8) | ((r << 3) | (r >> 2));
                }
                break;
            }
            default: {   // 0RGB1555
                auto *p = reinterpret_cast<const uint16_t *>(row);
                for (unsigned x = 0; x < w; x++) {
                    uint32_t c = p[x];
                    uint32_t r = (c >> 10) & 31, g = (c >> 5) & 31, b = c & 31;
                    dst[x] = 0xFF000000u | (((b << 3) | (b >> 2)) << 16) | (((g << 3) | (g >> 2)) << 8) | ((r << 3) | (r >> 2));
                }
                break;
            }
        }
    }
    frameDirty = true;
}

void audioSample(int16_t l, int16_t r) {
    int16_t f[2] = {l, r};
    pushAudio(f, 1);
}

size_t audioBatch(const int16_t *data, size_t frames) {
    pushAudio(data, frames);
    return frames;
}

void inputPoll() {
    for (Pad &p : pads) p.polled = p.buttons.load(std::memory_order_relaxed) | p.pressed.exchange(0, std::memory_order_relaxed);
    pointerPolled = pointerDown.load(std::memory_order_relaxed) | pointerTapped.exchange(false, std::memory_order_relaxed);
}

int16_t inputState(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port >= PLAYERS) return 0;
    const Pad &pad = pads[port];
    switch (device & RETRO_DEVICE_MASK) {
        case RETRO_DEVICE_POINTER:
            if (port != 0 || index != 0) return 0;
            switch (id) {
                case RETRO_DEVICE_ID_POINTER_X: return int16_t(pointerX.load(std::memory_order_relaxed));
                case RETRO_DEVICE_ID_POINTER_Y: return int16_t(pointerY.load(std::memory_order_relaxed));
                case RETRO_DEVICE_ID_POINTER_PRESSED: return pointerPolled;
                case RETRO_DEVICE_ID_POINTER_COUNT: return pointerPolled ? 1 : 0;
                default: return 0;
            }
        case RETRO_DEVICE_ANALOG:
            if (index == RETRO_DEVICE_INDEX_ANALOG_LEFT)
                return int16_t(id == RETRO_DEVICE_ID_ANALOG_X ? pad.stickLX.load(std::memory_order_relaxed) : pad.stickLY.load(std::memory_order_relaxed));
            if (index == RETRO_DEVICE_INDEX_ANALOG_BUTTON) {
                if (id == RETRO_DEVICE_ID_JOYPAD_L2) return int16_t(pad.triggerL.load(std::memory_order_relaxed));
                if (id == RETRO_DEVICE_ID_JOYPAD_R2) return int16_t(pad.triggerR.load(std::memory_order_relaxed));
                return 0;
            }
            if (index != RETRO_DEVICE_INDEX_ANALOG_RIGHT) return 0;
            return int16_t(id == RETRO_DEVICE_ID_ANALOG_X ? pad.stickRX.load(std::memory_order_relaxed) : pad.stickRY.load(std::memory_order_relaxed));
        case RETRO_DEVICE_JOYPAD:
            break;
        default:
            return 0;
    }
    uint32_t b = pad.polled;
    if (id == RETRO_DEVICE_ID_JOYPAD_MASK) return int16_t(b & 0xFFFF);
    return (b >> id) & 1;
}

// ---- files ----

bool readFile(const std::string &path, std::vector<uint8_t> &out) {
    FILE *f = fopen(path.c_str(), "rb");
    if (!f) return false;
    fseek(f, 0, SEEK_END);
    long n = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (n < 0) { fclose(f); return false; }
    out.resize(size_t(n));
    bool ok = n == 0 || fread(out.data(), 1, size_t(n), f) == size_t(n);
    fclose(f);
    return ok;
}

/** Writes through a temporary file, so a crash never leaves half a save. */
bool writeFile(const std::string &path, const void *data, size_t n) {
    std::string tmp = path + ".tmp";
    FILE *f = fopen(tmp.c_str(), "wb");
    if (!f) return false;
    bool ok = fwrite(data, 1, n, f) == n;
    ok = fflush(f) == 0 && ok;
    fclose(f);
    return ok && rename(tmp.c_str(), path.c_str()) == 0;
}

template <typename T>
bool sym(T &fn, const char *name) {
    fn = reinterpret_cast<T>(dlsym(core.handle, name));
    if (!fn) LOGE("core is missing %s", name);
    return fn != nullptr;
}

bool loadSymbols() {
    pictureTrim = reinterpret_cast<int (*)(int *)>(dlsym(core.handle, "joey64_gl_trim"));   // that core only
    flashGet = reinterpret_cast<const void *(*)(size_t *)>(dlsym(core.handle, "retro_deckard_flash_get"));   // and that one
    flashSet = reinterpret_cast<bool (*)(const void *, size_t)>(dlsym(core.handle, "retro_deckard_flash_set"));
    return sym(core.init, "retro_init") && sym(core.deinit, "retro_deinit") &&
           sym(core.get_system_info, "retro_get_system_info") &&
           sym(core.get_system_av_info, "retro_get_system_av_info") &&
           sym(core.set_environment, "retro_set_environment") &&
           sym(core.set_video_refresh, "retro_set_video_refresh") &&
           sym(core.set_audio_sample, "retro_set_audio_sample") &&
           sym(core.set_audio_sample_batch, "retro_set_audio_sample_batch") &&
           sym(core.set_input_poll, "retro_set_input_poll") &&
           sym(core.set_input_state, "retro_set_input_state") &&
           sym(core.set_controller_port_device, "retro_set_controller_port_device") &&
           sym(core.reset, "retro_reset") && sym(core.run, "retro_run") &&
           sym(core.serialize_size, "retro_serialize_size") && sym(core.serialize, "retro_serialize") &&
           sym(core.unserialize, "retro_unserialize") && sym(core.load_game, "retro_load_game") &&
           sym(core.unload_game, "retro_unload_game") &&
           sym(core.get_memory_data, "retro_get_memory_data") &&
           sym(core.get_memory_size, "retro_get_memory_size") &&
           sym(core.cheat_reset, "retro_cheat_reset") && sym(core.cheat_set, "retro_cheat_set");
}

bool saveSram() {
    if (!loaded || sramPath.empty()) return false;
    size_t n = 0;
    const void *p = flashGet ? flashGet(&n) : core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    if (!flashGet) n = core.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    if (!p || n == 0) return false;
    if (sramSaved.size() == n && memcmp(sramSaved.data(), p, n) == 0) return true;   // unchanged
    // Some cores have a save memory for every game (BlastEm's Master System): no file for one that never used it
    auto *b = static_cast<const uint8_t *>(p);
    if (sramSaved.empty() && (b[0] == 0 || b[0] == 0xFF) && std::all_of(b, b + n, [&](uint8_t v) { return v == b[0]; })) return true;
    if (!writeFile(sramPath, p, n)) { LOGE("couldn't write %s", sramPath.c_str()); return false; }
    sramSaved.assign(b, b + n);
    return true;
}

void unload() {
    ach::stop();
    if (!core.handle) return;
    std::optional<CoreGl> gl;
    gl.emplace();
    if (loaded) {
        saveSram();
        core.unload_game();
        loaded = false;
    }
    rewindRing.clear();
    // On the GL thread the core can let go of its GL objects; elsewhere
    // there's no context, and they go with the GL view.
    if (hwReady && std::this_thread::get_id() == glThread && hw.context_destroy) hw.context_destroy();
    hwRequested = hwReady = hwStarted = hwFrame = hwFrameNew = hwShared = drawnStates = false;
    diskControl = {};
    for (Pad &p : pads) p.rumble = 0;
    {   // anything still queued was for this game
        std::lock_guard<std::mutex> lock(glTaskLock);
        glTasks.clear();
        glTasksRun = glTasksQueued;
    }
    glTaskDone.notify_all();
    hw = retro_hw_render_callback{};
    core.deinit();
    gl.reset();
    dropCoreContext();
    pictureTrim = nullptr;
    flashGet = nullptr;
    flashSet = nullptr;
    dlclose(core.handle);
    core = Core();
}

// ---- drawing ----

const char *kVertex = R"(
attribute vec2 aPos;
attribute vec2 aUv;
varying vec2 vUv;
void main() { vUv = aUv; gl_Position = vec4(aPos, 0.0, 1.0); }
)";

// Every filter starts from the same sharp sample: nearest-neighbor at the
// largest whole scale, then a thin band of blending at each pixel edge, so
// pixels stay crisp and even at any size.
const char *kSharpSample = R"(
precision highp float;
varying vec2 vUv;
uniform sampler2D uTex;
uniform vec2 uTexSize;
uniform vec2 uOutSize;
uniform vec2 uLineSize;   // the console's own pixels, also when a core draws more of them
vec3 sharp(vec2 texel) {
    vec2 scale = max(floor(uOutSize / uTexSize), vec2(1.0));
    vec2 fl = floor(texel);
    vec2 d = fract(texel) - 0.5;
    vec2 range = 0.5 - 0.5 / scale;
    vec2 f = (d - clamp(d, -range, range)) * scale + 0.5;
    return texture2D(uTex, (fl + f) / uTexSize).rgb;
}
float lumOf(vec3 c) { return dot(c, vec3(0.3, 0.59, 0.11)); }
// 0 in the middle of one of the console's lines, 1 between two.
float between(float line) { return abs(fract(line) - 0.5) * 2.0; }
// The thin dark lines around a handheld's pixels.
float grid(vec2 cell, float dark, float wide) {
    vec2 px = uOutSize / uLineSize;
    vec2 g = fract(cell);
    vec2 edge = min(g, 1.0 - g) * px;
    return mix(dark, 1.0, smoothstep(0.0, max(px.x * wide, 0.8), min(edge.x, edge.y)));
}
)";

// Indexed like ScreenFilter in Kotlin: Sharp, Smooth, CRT, LCD, Curved CRT, Dot matrix, Pocket, Vivid,
// Scanlines, Trinitron, Arcade, Composite, Rounded, Sharpen, GBA, GBC.
const char *kFilters[] = {
    // Sharp
    R"(void main() { gl_FragColor = vec4(sharp(vUv * uTexSize), 1.0); })",
    // Smooth: plain bilinear
    R"(void main() { gl_FragColor = vec4(texture2D(uTex, vUv).rgb, 1.0); })",
    // CRT: dark gaps between the game's lines, a faint RGB mask, brightness made up for
    R"(void main() {
        vec2 texel = vUv * uTexSize;
        vec3 c = sharp(texel);
        float d = between(vUv.y * uLineSize.y);
        float lum = dot(c, vec3(0.3, 0.6, 0.1));
        c *= 1.0 - mix(0.55, 0.25, lum) * d * d;
        float m = mod(gl_FragCoord.x, 3.0);
        c *= m < 1.0 ? vec3(1.0, 0.9, 0.9) : m < 2.0 ? vec3(0.9, 1.0, 0.9) : vec3(0.9, 0.9, 1.0);
        gl_FragColor = vec4(min(c * 1.18, 1.0), 1.0);
    })",
    // LCD: thin dark lines around every pixel
    R"(void main() {
        vec2 texel = vUv * uTexSize;
        vec3 c = sharp(texel);
        c *= grid(vUv * uLineSize, 0.72, 0.12);
        gl_FragColor = vec4(c, 1.0);
    })",
    // Curved CRT: the CRT's lines on a bulging tube, darker towards the corners
    R"(void main() {
        vec2 p = vUv * 2.0 - 1.0;
        p *= 1.0 + 0.045 * (p.yx * p.yx);
        vec2 uv = p * 0.5 + 0.5;
        if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) { gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0); return; }
        vec2 texel = uv * uTexSize;
        vec3 c = sharp(texel);
        float d = between(uv.y * uLineSize.y);
        float lum = dot(c, vec3(0.3, 0.6, 0.1));
        c *= 1.0 - mix(0.5, 0.2, lum) * d * d;
        float m = mod(gl_FragCoord.x, 3.0);
        c *= m < 1.0 ? vec3(1.0, 0.92, 0.92) : m < 2.0 ? vec3(0.92, 1.0, 0.92) : vec3(0.92, 0.92, 1.0);
        vec2 e = uv * (1.0 - uv.yx);
        float vig = clamp(pow(e.x * e.y * 18.0, 0.22), 0.0, 1.0);
        float edge = smoothstep(0.0, 0.006, min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y)));
        gl_FragColor = vec4(min(c * 1.2 * vig * edge, 1.0), 1.0);
    })",
    // Dot matrix: the original Game Boy's four greens, with gaps between the dots
    R"(void main() {
        vec2 texel = vUv * uTexSize;
        vec3 c = sharp(texel);
        float l = dot(c, vec3(0.3, 0.59, 0.11));
        vec3 g0 = vec3(0.06, 0.22, 0.06), g1 = vec3(0.19, 0.38, 0.19), g2 = vec3(0.55, 0.67, 0.06), g3 = vec3(0.61, 0.74, 0.06);
        vec3 col = l < 0.25 ? mix(g0, g1, l / 0.25) : l < 0.6 ? mix(g1, g2, (l - 0.25) / 0.35) : mix(g2, g3, (l - 0.6) / 0.4);
        vec2 px = uOutSize / uTexSize;
        vec2 g = fract(texel);
        vec2 edge = min(g, 1.0 - g) * px;
        float line = min(edge.x, edge.y);
        col = mix(g3 * 0.92, col, smoothstep(0.0, max(px.x * 0.14, 0.8), line));
        gl_FragColor = vec4(col, 1.0);
    })",
    // Pocket: the Game Boy Pocket's grays, with gaps between the dots
    R"(void main() {
        vec2 texel = vUv * uTexSize;
        vec3 c = sharp(texel);
        float l = dot(c, vec3(0.3, 0.59, 0.11));
        vec3 col = mix(vec3(0.12, 0.13, 0.11), vec3(0.78, 0.8, 0.72), l);
        vec2 px = uOutSize / uTexSize;
        vec2 g = fract(texel);
        vec2 edge = min(g, 1.0 - g) * px;
        float line = min(edge.x, edge.y);
        col = mix(vec3(0.74, 0.76, 0.69), col, smoothstep(0.0, max(px.x * 0.14, 0.8), line));
        gl_FragColor = vec4(col, 1.0);
    })",
    // Vivid: crisp pixels with richer color and a touch more contrast
    R"(void main() {
        vec3 c = sharp(vUv * uTexSize);
        float l = dot(c, vec3(0.3, 0.59, 0.11));
        c = mix(vec3(l), c, 1.3);
        c = (c - 0.5) * 1.08 + 0.5;
        gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
    })",
    // Scanlines: just the dark gaps, no color mask
    R"(void main() {
        vec3 c = sharp(vUv * uTexSize);
        c *= mix(1.0, 0.42, smoothstep(0.3, 0.8, between(vUv.y * uLineSize.y)));
        gl_FragColor = vec4(min(c * 1.15, 1.0), 1.0);
    })",
    // Trinitron: unbroken vertical stripes of color, thin gaps between the lines, softer sideways
    R"(void main() {
        vec3 c = mix(sharp(vUv * uTexSize), texture2D(uTex, vUv).rgb, 0.5);
        float d = between(vUv.y * uLineSize.y);
        c *= 1.0 - mix(0.6, 0.15, lumOf(c)) * d * d * d;
        float m = mod(gl_FragCoord.x, 3.0);
        c *= m < 1.0 ? vec3(1.0, 0.72, 0.72) : m < 2.0 ? vec3(0.72, 1.0, 0.72) : vec3(0.72, 0.72, 1.0);
        gl_FragColor = vec4(min(c * 1.32, 1.0), 1.0);
    })",
    // Arcade: a slot mask (short stripes, every other column half a slot down), strong lines and a glow
    R"(void main() {
        vec3 c = sharp(vUv * uTexSize);
        vec2 o = 1.2 / uLineSize;
        vec3 glow = (texture2D(uTex, vUv + vec2(o.x, 0.0)).rgb + texture2D(uTex, vUv - vec2(o.x, 0.0)).rgb
            + texture2D(uTex, vUv + vec2(0.0, o.y)).rgb + texture2D(uTex, vUv - vec2(0.0, o.y)).rgb) * 0.25;
        float d = between(vUv.y * uLineSize.y);
        c *= 1.0 - mix(0.7, 0.35, lumOf(c)) * d * d;
        float m = mod(gl_FragCoord.x, 3.0);
        c *= m < 1.0 ? vec3(1.0, 0.8, 0.8) : m < 2.0 ? vec3(0.8, 1.0, 0.8) : vec3(0.8, 0.8, 1.0);
        float slot = mod(gl_FragCoord.y + 3.0 * mod(floor(gl_FragCoord.x / 3.0), 2.0), 6.0);
        c *= slot < 1.0 ? 0.7 : 1.0;
        gl_FragColor = vec4(min(c * 1.35 + glow * glow * 0.22, 1.0), 1.0);
    })",
    // Composite: the yellow cable, color smeared sideways and dithering blended, on a TV's lines
    R"(void main() {
        float y = 0.0, ys = 0.0, cs = 0.0;
        vec2 iq = vec2(0.0);
        for (int i = -4; i <= 4; i++) {
            float x = float(i) * 0.6;
            vec3 s = sharp((vUv + vec2(x / uLineSize.x, 0.0)) * uTexSize);
            float wy = exp(-x * x * 0.9), wc = exp(-x * x * 0.22);
            y += lumOf(s) * wy;
            iq += vec2(dot(s, vec3(0.596, -0.274, -0.322)), dot(s, vec3(0.211, -0.523, 0.312))) * wc;
            ys += wy;
            cs += wc;
        }
        y /= ys;
        iq /= cs;
        vec3 c = clamp(vec3(y + 0.956 * iq.x + 0.621 * iq.y, y - 0.272 * iq.x - 0.647 * iq.y, y - 1.106 * iq.x + 1.703 * iq.y), 0.0, 1.0);
        float d = between(vUv.y * uLineSize.y);
        c *= 1.0 - mix(0.4, 0.15, y) * d * d;
        gl_FragColor = vec4(min(c * 1.1, 1.0), 1.0);
    })",
    // Rounded: where two neighbors of a pixel match, the corner between them is cut (Scale2x's rule, drawn as a clean diagonal)
    R"(vec3 at(vec2 t) { return texture2D(uTex, (floor(t) + 0.5) / uTexSize).rgb; }
    bool same(vec3 a, vec3 b) { return dot(abs(a - b), vec3(1.0)) < 0.09; }
    void main() {
        vec2 t = vUv * uTexSize;
        vec3 c = sharp(t);
        vec2 f = fract(t) - 0.5;
        vec2 s = vec2(f.x < 0.0 ? -1.0 : 1.0, f.y < 0.0 ? -1.0 : 1.0);
        vec3 h = at(t + vec2(s.x, 0.0)), v = at(t + vec2(0.0, s.y));
        if (same(h, v) && !same(at(t), h) && !same(at(t), at(t + s))
            && !same(v, at(t - vec2(s.x, 0.0))) && !same(h, at(t - vec2(0.0, s.y)))) {
            float soft = min(0.7 * uTexSize.y / uOutSize.y, 0.4);
            c = mix(c, (h + v) * 0.5, smoothstep(0.5 - soft, 0.5 + soft, abs(f.x) + abs(f.y)));
        }
        gl_FragColor = vec4(c, 1.0);
    })",
    // Sharpen: finer detail in 3D games, held back where there's contrast already (after AMD's CAS)
    R"(void main() {
        vec2 o = 1.0 / uTexSize;
        vec3 c = texture2D(uTex, vUv).rgb;
        vec3 a = texture2D(uTex, vUv + vec2(o.x, 0.0)).rgb, b = texture2D(uTex, vUv - vec2(o.x, 0.0)).rgb;
        vec3 d = texture2D(uTex, vUv + vec2(0.0, o.y)).rgb, e = texture2D(uTex, vUv - vec2(0.0, o.y)).rgb;
        vec3 lo = min(c, min(min(a, b), min(d, e))), hi = max(c, max(max(a, b), max(d, e)));
        vec3 w = -0.17 * sqrt(clamp(min(lo, 1.0 - hi) / max(hi, 0.001), 0.0, 1.0));
        gl_FragColor = vec4(clamp((c + (a + b + d + e) * w) / (1.0 + 4.0 * w), 0.0, 1.0), 1.0);
    })",
    // GBA: the first Game Boy Advance's muted colors, with its pixel grid
    R"(void main() {
        vec3 c = pow(sharp(vUv * uTexSize), vec3(2.5)) * 0.94;
        c = vec3(dot(c, vec3(0.82, 0.24, -0.06)), dot(c, vec3(0.125, 0.665, 0.21)), dot(c, vec3(0.195, 0.075, 0.73)));
        c = pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2));
        gl_FragColor = vec4(c * grid(vUv * uLineSize, 0.78, 0.12), 1.0);
    })",
    // GBC: the Game Boy Color's softer colors, with its pixel grid
    R"(void main() {
        vec3 c = sharp(vUv * uTexSize);
        c = vec3(dot(c, vec3(0.8125, 0.125, 0.0625)), dot(c, vec3(0.0, 0.75, 0.25)), dot(c, vec3(0.1875, 0.125, 0.6875)));
        gl_FragColor = vec4(c * grid(vUv * uLineSize, 0.78, 0.12), 1.0);
    })",
};
static_assert(sizeof(kFilters) / sizeof(kFilters[0]) == FILTERS);

GLuint compile(GLenum type, const char *src) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, nullptr);
    glCompileShader(s);
    GLint ok = 0;
    glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        char log[512];
        glGetShaderInfoLog(s, sizeof log, nullptr, log);
        LOGE("shader: %s", log);
    }
    return s;
}

/** Our framebuffer for a core that draws with OpenGL ES, as big as its largest frame. */
void hwMakeFbo() {
    unsigned w = std::max(av.geometry.max_width, 1u), h = std::max(av.geometry.max_height, 1u);
    GLint wasTexture = 0, wasDraw = 0, wasRead = 0;   // a core with its own context counts on finding them again
    if (hwShared) {
        glGetIntegerv(GL_TEXTURE_BINDING_2D, &wasTexture);
        glGetIntegerv(GL_DRAW_FRAMEBUFFER_BINDING, &wasDraw);
        glGetIntegerv(GL_READ_FRAMEBUFFER_BINDING, &wasRead);
    }
    if (!hwFbo) glGenFramebuffers(1, &hwFbo);
    if (!hwColor) glGenTextures(1, &hwColor);
    glBindTexture(GL_TEXTURE_2D, hwColor);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, GLsizei(w), GLsizei(h), 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glBindFramebuffer(GL_FRAMEBUFFER, hwFbo);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, hwColor, 0);
    if (hw.depth || hw.stencil) {
        if (!hwDepth) glGenRenderbuffers(1, &hwDepth);
        glBindRenderbuffer(GL_RENDERBUFFER, hwDepth);
        glRenderbufferStorage(GL_RENDERBUFFER, hw.stencil ? GL_DEPTH24_STENCIL8 : GL_DEPTH_COMPONENT24, GLsizei(w), GLsizei(h));
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, hw.stencil ? GL_DEPTH_STENCIL_ATTACHMENT : GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, hwDepth);
        glBindRenderbuffer(GL_RENDERBUFFER, 0);
    }
    GLenum status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
    if (status != GL_FRAMEBUFFER_COMPLETE) LOGE("hw framebuffer %ux%u incomplete: 0x%x", w, h, status);
    if (hwShared) {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, GLuint(wasDraw));
        glBindFramebuffer(GL_READ_FRAMEBUFFER, GLuint(wasRead));
        glBindTexture(GL_TEXTURE_2D, GLuint(wasTexture));
    } else {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glBindTexture(GL_TEXTURE_2D, texture);
    }
    hwFboW = w;
    hwFboH = h;
}

/** Before a frame of the core's (GL thread, coreLock held): its framebuffer ready, and the core told. */
void hwPrepare() {
    if (!hwRequested) return;
    if (hwShared && !hwReady && coreContext == EGL_NO_CONTEXT) makeCoreContext();
    CoreGl gl;
    if (!hwReady) {
        hwMakeFbo();
        if (hw.context_reset) hw.context_reset();
        hwReady = true;
    } else if (av.geometry.max_width != hwFboW || av.geometry.max_height != hwFboH) {
        hwMakeFbo();   // a new internal resolution
    }
}

/** Puts back what our drawing expects, whatever the core left bound or on. */
void hwRestoreState() {
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    glBindVertexArray(0);
    glBindBuffer(GL_ARRAY_BUFFER, 0);
    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, 0);
    glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
    glActiveTexture(GL_TEXTURE0);
    glBindSampler(0, 0);
    glDisable(GL_DEPTH_TEST);
    glDisable(GL_STENCIL_TEST);
    glDisable(GL_SCISSOR_TEST);
    glDisable(GL_CULL_FACE);
    glDisable(GL_BLEND);
    glColorMask(GL_TRUE, GL_TRUE, GL_TRUE, GL_TRUE);
    glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
}

/**
 * The core's last frame, from its framebuffer into [texture], the right way up. N64 games leave a black
 * border around their picture (PAL ones a tall one: they draw fewer lines than a PAL TV shows); the core
 * says how much, and only the picture is taken, so it fills the screen's height.
 */
void hwCopyFrame() {
    if (hwW == 0 || hwH == 0) return;
    unsigned left = 0, top = 0, right = 0, bottom = 0;
    int t[4];
    if (pictureTrim && pictureTrim(t)) {
        auto part = [](int v, unsigned of) { return unsigned(std::lround(std::clamp(v, 0, 2500) / 10000.0 * of)); };
        left = part(t[0], hwW);
        top = part(t[1], hwH);
        right = part(t[2], hwW);
        bottom = part(t[3], hwH);
    }
    frameW = hwW - left - right;
    frameH = hwH - top - bottom;
    if (!copyFbo) glGenFramebuffers(1, &copyFbo);
    glBindTexture(GL_TEXTURE_2D, texture);
    if (texW != frameW || texH != frameH) {
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, GLsizei(frameW), GLsizei(frameH), 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
        texW = frameW;
        texH = frameH;
    }
    if (coreContext != EGL_NO_CONTEXT) {   // framebuffers aren't shared between contexts; the texture in it is
        if (!readFbo) glGenFramebuffers(1, &readFbo);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, readFbo);
        glFramebufferTexture2D(GL_READ_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, hwColor, 0);
    } else glBindFramebuffer(GL_READ_FRAMEBUFFER, hwFbo);
    glBindFramebuffer(GL_DRAW_FRAMEBUFFER, copyFbo);
    glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
    GLint w = GLint(frameW), h = GLint(frameH), x = GLint(left);
    // Row 0 of our texture is the picture's top; a GL core's top is usually its last row.
    if (hw.bottom_left_origin) glBlitFramebuffer(x, GLint(bottom), x + w, GLint(bottom) + h, 0, h, w, 0, GL_COLOR_BUFFER_BIT, GL_NEAREST);
    else glBlitFramebuffer(x, GLint(top), x + w, GLint(top) + h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
}

void glSetup() {
    glThread = std::this_thread::get_id();
    // A new context: the core's GL objects went with the old one. It forgets
    // them now, before anything of ours is made, so no name of theirs can be ours.
    {
        std::lock_guard<std::recursive_mutex> lock(coreLock);
        if (hwReady && hw.context_destroy) { CoreGl gl; hw.context_destroy(); }
        dropCoreContext();
        hwReady = false;
        hwFbo = hwColor = hwDepth = copyFbo = readFbo = 0;
        hwFboW = hwFboH = 0;
        hwFrameNew = hwFrame;   // copy it again once there's a frame
    }
    GLuint vs = compile(GL_VERTEX_SHADER, kVertex);
    for (int i = 0; i < FILTERS; i++) {
        Program &p = programs[i];
        p.id = glCreateProgram();
        glAttachShader(p.id, vs);
        glAttachShader(p.id, compile(GL_FRAGMENT_SHADER, (std::string(kSharpSample) + kFilters[i]).c_str()));
        glLinkProgram(p.id);
        GLint ok = 0;
        glGetProgramiv(p.id, GL_LINK_STATUS, &ok);
        if (!ok) LOGE("filter %d didn't link", i);
        p.aPos = glGetAttribLocation(p.id, "aPos");
        p.aUv = glGetAttribLocation(p.id, "aUv");
        p.uTex = glGetUniformLocation(p.id, "uTex");
        p.uTexSize = glGetUniformLocation(p.id, "uTexSize");
        p.uOutSize = glGetUniformLocation(p.id, "uOutSize");
        p.uLineSize = glGetUniformLocation(p.id, "uLineSize");
    }
    bezelProgram.id = glCreateProgram();
    glAttachShader(bezelProgram.id, vs);
    glAttachShader(bezelProgram.id, compile(GL_FRAGMENT_SHADER,
        "precision mediump float; varying vec2 vUv; uniform sampler2D uTex;"
        " void main() { gl_FragColor = texture2D(uTex, vUv); }"));
    glLinkProgram(bezelProgram.id);
    bezelProgram.aPos = glGetAttribLocation(bezelProgram.id, "aPos");
    bezelProgram.aUv = glGetAttribLocation(bezelProgram.id, "aUv");
    bezelProgram.uTex = glGetUniformLocation(bezelProgram.id, "uTex");
    glGenTextures(1, &bezelTex);
    glBindTexture(GL_TEXTURE_2D, bezelTex);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    {
        std::lock_guard<std::mutex> lock(bezelLock);
        bezelDirty = !bezelPixels.empty();   // a new context needs it again
    }
    glGenTextures(1, &texture);
    glBindTexture(GL_TEXTURE_2D, texture);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    texW = texH = 0;
    frameDirty = frameW > 0;   // a new context needs the picture again
}

/** How many of the picture's lines make one of the console's: more than 1 when a core draws at a higher resolution (or interlaced). */
unsigned lineScale() {
    if (dsStacked()) return std::max(1u, frameW / 256);
    unsigned n = 1;
    while (frameH / n > 300) n++;
    return n;
}

/** One textured quad: view pixels (l, t, w, h), texture rows v0..v1. [outH] is the whole picture's height for the filters. */
void drawQuad(float l, float t, float w, float h, float v0, float v1, float outH) {
    float x0 = l / float(viewW) * 2 - 1, x1 = (l + w) / float(viewW) * 2 - 1;
    float y0 = 1 - t / float(viewH) * 2, y1 = 1 - (t + h) / float(viewH) * 2;
    const GLfloat verts[] = {
        x0, y1, 0, v1,
        x1, y1, 1, v1,
        x0, y0, 0, v0,
        x1, y0, 1, v0,
    };
    const Program &p = programs[std::clamp(filter.load(), 0, FILTERS - 1)];
    glUseProgram(p.id);
    glUniform1i(p.uTex, 0);
    glUniform2f(p.uTexSize, float(frameW), float(frameH));
    glUniform2f(p.uOutSize, w, outH);
    float n = float(lineScale());
    glUniform2f(p.uLineSize, float(frameW) / n, float(frameH) / n);
    glVertexAttribPointer(GLuint(p.aPos), 2, GL_FLOAT, GL_FALSE, 16, verts);
    glVertexAttribPointer(GLuint(p.aUv), 2, GL_FLOAT, GL_FALSE, 16, verts + 2);
    glEnableVertexAttribArray(GLuint(p.aPos));
    glEnableVertexAttribArray(GLuint(p.aUv));
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
}

/** The Custom DS layout: the top half of the frame at dsTop, the bottom half at dsBottom. */
void drawDsScreens() {
    for (int i = 0; i < 2; i++) {
        const std::atomic<float> *r = i == 0 ? dsTop : dsBottom;
        float w = r[2].load() * float(viewW);
        if (w < 1) continue;
        float h = w * 0.75f;
        drawQuad(r[0].load() * float(viewW), r[1].load() * float(viewH), w, h, i == 0 ? 0.0f : 0.5f, i == 0 ? 0.5f : 1.0f, h * 2);
    }
}

/** Draws the picture, or for black frame insertion nothing at all ([black]). */
void glDraw(bool black) {
    if (hwRequested) hwRestoreState();
    if (hwFrame && hwFrameNew && hwReady) {
        hwCopyFrame();
        hwFrameNew = false;
    }
    glViewport(0, 0, viewW, viewH);
    glClearColor(0, 0, 0, 1);
    glClear(GL_COLOR_BUFFER_BIT);
    if (frameW == 0 || black) return;
    glBindTexture(GL_TEXTURE_2D, texture);
    if (frameDirty && !hwFrame) {
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        if (texW != frameW || texH != frameH) {
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, GLsizei(frameW), GLsizei(frameH), 0, GL_RGBA, GL_UNSIGNED_BYTE, frame.data());
            texW = frameW;
            texH = frameH;
        } else {
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, GLsizei(frameW), GLsizei(frameH), GL_RGBA, GL_UNSIGNED_BYTE, frame.data());
        }
        frameDirty = false;
    }
    if (dsCustom.load() && dsStacked()) {
        drawDsScreens();
        return;
    }
    // The bezel, when there is one: where it goes, and the game in its window.
    bool bezel = false;
    float areaL = 0, areaT = 0, areaW = float(viewW), areaH = float(viewH);
    float bL = 0, bT = 0, bW = 0, bH = 0;
    {
        std::lock_guard<std::mutex> lock(bezelLock);
        if (bezelDirty) {
            glBindTexture(GL_TEXTURE_2D, bezelTex);
            glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, bezelW, bezelH, 0, GL_RGBA, GL_UNSIGNED_BYTE, bezelPixels.data());
            glBindTexture(GL_TEXTURE_2D, texture);
            bezelDirty = false;
        }
        if (!bezelPixels.empty() && hole[2] > 0 && hole[3] > 0) {
            bezel = true;
            float vw = float(viewW), vh = float(viewH);
            // The window as big as the screen allows: the game keeps its size,
            // and the artwork shows wherever there's room around it.
            float s = std::min(vw / hole[2], vh / hole[3]);
            float sideArt = std::min((vw - hole[2] * s) / 2, std::min(hole[0], float(bezelW) - hole[0] - hole[2]) * s);
            float topArt = std::min((vh - hole[3] * s) / 2, std::min(hole[1], float(bezelH) - hole[1] - hole[3]) * s);
            // Hardly any room (a 16:9 bezel on a squarer screen): the game a
            // little smaller, so the artwork shows (all of it, if that costs no more).
            if (std::max(sideArt, topArt) < 0.06f * std::min(vw, vh))
                s = std::max(std::min(vw / float(bezelW), vh / float(bezelH)), s * 0.85f);
            areaW = hole[2] * s;
            areaH = hole[3] * s;
            areaL = (vw - areaW) / 2;
            areaT = (vh - areaH) / 2;
            bL = areaL - hole[0] * s;
            bT = areaT - hole[1] * s;
            bW = float(bezelW) * s;
            bH = float(bezelH) * s;
        }
    }
    float a = aspect > 0 ? aspect : float(frameW) / float(frameH);
    float w = areaW, h = areaH;
    switch (scaling.load()) {
        case 2:   // stretch: the whole screen (or window)
            break;
        case 1: {   // integer: the largest whole multiple of the game's height that fits, in its shape
            // Drawn at a higher internal resolution: multiples of the console's own height.
            float baseH = float(frameH) / float(hwFrame && dsStacked() ? frameW / 256 : 1);
            int k = int(std::min(areaH / baseH, areaW / (baseH * a)));
            if (k >= 1) {
                h = float(k) * baseH;
                w = h * a;
                break;
            }
            [[fallthrough]];
        }
        default:   // fit: the game's shape, as big as the screen allows
            h = w / a;
            if (h > areaH) { h = areaH; w = h * a; }
    }
    quadL = areaL + (areaW - w) / 2;
    quadT = areaT + (areaH - h) / 2;
    quadW = w;
    quadH = h;
    drawQuad(quadL.load(), quadT.load(), w, h, 0.0f, 1.0f, h);
    if (bezel) {
        float x0 = bL / float(viewW) * 2 - 1, x1 = (bL + bW) / float(viewW) * 2 - 1;
        float y0 = 1 - bT / float(viewH) * 2, y1 = 1 - (bT + bH) / float(viewH) * 2;
        const GLfloat verts[] = {
            x0, y1, 0, 1,
            x1, y1, 1, 1,
            x0, y0, 0, 0,
            x1, y0, 1, 0,
        };
        const Program &p = bezelProgram;
        glUseProgram(p.id);
        glBindTexture(GL_TEXTURE_2D, bezelTex);
        glUniform1i(p.uTex, 0);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        glVertexAttribPointer(GLuint(p.aPos), 2, GL_FLOAT, GL_FALSE, 16, verts);
        glVertexAttribPointer(GLuint(p.aUv), 2, GL_FLOAT, GL_FALSE, 16, verts + 2);
        glEnableVertexAttribArray(GLuint(p.aPos));
        glEnableVertexAttribArray(GLuint(p.aUv));
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        glDisable(GL_BLEND);
        glBindTexture(GL_TEXTURE_2D, texture);
    }
}

// Frame pacing: one core frame per screen refresh when the rates match
// (audio rate control absorbs the tiny difference), otherwise by time.
double timeAcc = 0;
int64_t lastNanos = 0;

// Black frame insertion: on a screen at twice the game's rate or more, each
// picture is followed by black, so moving things smear less.
std::atomic<bool> blackFrames{false};
std::atomic<bool> blackRunning{false};   // on, and this game and screen suit it
std::atomic<int64_t> steadyUntil{0};     // pictures only until then (one is being copied)
int blackPhase = 0;
bool blackNow = false;

/** One frame forward: fast-forward runs several, with only the last one's sound. */
/**
 * The codes to play with, given to the core between two frames once it has
 * run (melonDS starts its console on the first one). All of them each time:
 * the cores can't turn a single one off.
 */
std::vector<std::string> cheats;
bool cheatsChanged = false;

void giveCheats() {
    cheatsChanged = false;
    core.cheat_reset();
    if (ach::hardcore()) return;
    for (size_t i = 0; i < cheats.size(); i++) core.cheat_set(unsigned(i), true, cheats[i].c_str());
}

void runFrames(int n, double fps, bool fast) {
    bool keep = rewindOn.load() && !ach::hardcore();
    for (int i = 0; i < n; i++) {
        muted = fast && i < n - 1;
        core.run();
        perf.frames++;
        if (hwReady && !hwStarted) {
            hwStarted = true;
            runGlTasks();   // what waited for the core to start (a resume point)
        }
        if (cheatsChanged) giveCheats();
        ach::frame();
        if (keep) rewindRing.capture(fps);
    }
    muted = false;
}

/** One step back, shown by running a single silent frame from the older state. */
void rewindFrame() {
    if (!rewindRing.back()) return;
    muted = true;
    core.run();
    muted = false;
}

void step(int64_t now, float refresh) {
    double fps = av.timing.fps > 0 ? av.timing.fps : 60.0;
    if (rewinding.load() && rewindOn.load() && !ach::hardcore()) {
        rewindFrame();
        lastNanos = now;
        timeAcc = 0;
        return;
    }
    int ff = std::clamp(fastForward.load(), 1, 8);
    int every = refresh > 0 ? int(std::lround(refresh / fps)) : 1;
    if (blackFrames.load() && every >= 2 && std::fabs(refresh / every - fps) / fps < 0.02) {
        // In step with the screen, for an even flicker; by the clock only once it has fallen behind.
        blackRunning = true;
        if (lastNanos == 0) lastNanos = now;
        timeAcc += std::min((now - lastNanos) / 1e9, 0.1);
        lastNanos = now;
        if (blackPhase >= every) blackPhase = 0;
        if (blackPhase == 0) {
            double ft = 1.0 / fps;
            int n = timeAcc > 3 * ft ? 2 : 1;
            timeAcc = std::clamp(timeAcc - n * ft, -ft, 6 * ft);
            runFrames(n * ff, fps, n * ff > 1);
        }
        blackNow = blackPhase >= (every + 1) / 2;
        blackPhase = (blackPhase + 1) % every;
        return;
    }
    if (refresh > 0 && std::fabs(refresh - fps) / fps < 0.02) {
        runFrames(ff, fps, ff > 1);
        lastNanos = now;
        return;
    }
    if (lastNanos == 0) lastNanos = now;
    double dt = std::min((now - lastNanos) / 1e9, 0.1);
    lastNanos = now;
    timeAcc += dt * ff;
    double ft = 1.0 / fps;
    int n = 0;
    while (timeAcc >= ft && n < 4 * ff) {
        timeAcc -= ft;
        n++;
    }
    if (n > 0) runFrames(n, fps, ff > 1);
}

/**
 * Runs [f] under coreLock: here, or with a core that draws with OpenGL ES on
 * the GL thread at its next frame (waiting up to two seconds for one).
 */
void onGlThread(const std::function<void()> &f) {
    if (!hwRequested || std::this_thread::get_id() == glThread) {
        std::lock_guard<std::recursive_mutex> lock(coreLock);
        CoreGl gl;
        f();
        return;
    }
    // The core hasn't run yet (the game is opening and the GL view may not
    // exist yet: it needs this thread to make it): after its first frame,
    // which is when melonDS starts the console (a state loaded sooner would be reset).
    if (!hwStarted) {
        std::lock_guard<std::mutex> lock(glTaskLock);
        glTasks.push_back(f);
        ++glTasksQueued;
        return;
    }
    bool done;
    {
        std::unique_lock<std::mutex> lock(glTaskLock);
        glTasks.push_back(f);
        uint64_t mine = ++glTasksQueued;
        done = glTaskDone.wait_for(lock, std::chrono::seconds(2), [&] { return glTasksRun >= mine; });
        if (!done) {   // no frames coming (the view stopped): drop it from the queue
            glTasks.pop_back();
            glTasksQueued--;
        }
    }
    if (!done) {   // ...and run it here, rather than not at all
        std::lock_guard<std::recursive_mutex> lock(coreLock);
        f();
    }
}

/** The GL thread's queued work (coreLock held). */
void runGlTasks() {
    std::vector<std::function<void()>> tasks;
    {
        std::lock_guard<std::mutex> lock(glTaskLock);
        if (glTasks.empty()) return;
        tasks.swap(glTasks);
    }
    for (auto &t : tasks) t();
    {
        std::lock_guard<std::mutex> lock(glTaskLock);
        glTasksRun += tasks.size();
    }
    glTaskDone.notify_all();
}

std::string str(JNIEnv *env, jstring s) {
    if (!s) return {};
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

}  // namespace

// ---- JNI: app.deckard.player.Native ----

extern "C" {

/** Loads [coreLib] (e.g. "libcore_mgba.so") and the game. Returns null, or what went wrong. */
JNIEXPORT jstring JNICALL
Java_app_deckard_player_Native_load(JNIEnv *env, jclass, jstring coreLib, jstring rom, jstring sysDir, jstring saveDirectory, jstring sram) {
    std::lock_guard<std::recursive_mutex> lock(coreLock);
    unload();
    missingFile.clear();
    systemDir = str(env, sysDir);
    saveDir = str(env, saveDirectory);
    sramPath = str(env, sram);
    std::string lib = str(env, coreLib), path = str(env, rom);

    ach::clearMemoryMaps();
    romData.clear();
    core.handle = dlopen(lib.c_str(), RTLD_NOW | RTLD_LOCAL);
    if (!core.handle) return env->NewStringUTF((std::string("Couldn't load the core: ") + dlerror()).c_str());
    if (!loadSymbols()) { dlclose(core.handle); core = Core(); return env->NewStringUTF("The core is incomplete."); }

    core.set_environment(environment);
    core.init();
    core.set_video_refresh(videoRefresh);
    core.set_audio_sample(audioSample);
    core.set_audio_sample_batch(audioBatch);
    core.set_input_poll(inputPoll);
    core.set_input_state(inputState);

    retro_system_info info{};
    core.get_system_info(&info);
    drawnStates = info.library_name && !strcmp(info.library_name, "WideDS");
    retro_game_info game{};
    game.path = path.c_str();
    if (!info.need_fullpath) {
        if (!readFile(path, romData)) { unload(); return env->NewStringUTF("Couldn't read the game file."); }
        game.data = romData.data();
        game.size = romData.size();
    }
    if (!core.load_game(&game)) { unload(); return env->NewStringUTF("The core couldn't start this game."); }
    loaded = true;
    core.set_controller_port_device(0, portDevice);

    core.get_system_av_info(&av);
    aspect = av.geometry.aspect_ratio > 0 ? av.geometry.aspect_ratio : float(av.geometry.base_width) / float(av.geometry.base_height);
    LOGI("%s %s: %ux%u %.2f fps %.0f Hz", info.library_name, info.library_version,
         av.geometry.base_width, av.geometry.base_height, av.timing.fps, av.timing.sample_rate);

    // The cartridge's save, if there is one.
    void *p = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
    size_t n = core.get_memory_size(RETRO_MEMORY_SAVE_RAM);
    sramSaved.clear();
    if (flashSet) {
        if (!readFile(sramPath, sramSaved) || !flashSet(sramSaved.data(), sramSaved.size())) sramSaved.clear();
    } else if (p && n > 0 && readFile(sramPath, sramSaved)) {
        memcpy(p, sramSaved.data(), std::min(n, sramSaved.size()));
        if (sramSaved.size() != n) sramSaved.clear();
    }
    frameW = frameH = hwW = hwH = 0;
    timeAcc = 0;
    lastNanos = 0;
    fastForward = 1;
    rewinding = false;
    pointerDown = false;
    pointerTapped = false;
    for (Pad &p : pads) p.center();
    optionsChanged = false;
    cheats.clear();
    cheatsChanged = false;
    return nullptr;
}

/** The core asked to stop; asking clears it. */
JNIEXPORT jboolean JNICALL Java_app_deckard_player_Native_shutdownAsked(JNIEnv *, jclass) {
    return shutdownAsked.exchange(false);
}

/** The newest netplay line worth showing (a player left, the games went apart), or null; asking clears it. */
JNIEXPORT jstring JNICALL Java_app_deckard_player_Native_netplayNote(JNIEnv *env, jclass) {
    std::lock_guard<std::mutex> l(netNoteLock);
    if (netNote.empty()) return nullptr;
    jstring s = env->NewStringUTF(netNote.c_str());
    netNote.clear();
    return s;
}

/** Leaving a room: ends a wait on it at once (Joey64's core), without the core's lock, which that wait holds. */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_netplayAbort(JNIEnv *, jclass) {
    void *h = core.handle;
    if (!h) return;
    auto fn = reinterpret_cast<void (*)()>(dlsym(h, "joey64_netplay_abort"));
    if (fn) fn();
}

JNIEXPORT jstring JNICALL Java_app_deckard_player_Native_missingChip(JNIEnv *env, jclass) {
    std::lock_guard<std::recursive_mutex> lock(coreLock);
    return missingFile.empty() ? nullptr : env->NewStringUTF(missingFile.c_str());
}

JNIEXPORT void JNICALL Java_app_deckard_player_Native_unload(JNIEnv *, jclass) {
    std::lock_guard<std::recursive_mutex> lock(coreLock);
    unload();
}

JNIEXPORT void JNICALL Java_app_deckard_player_Native_surfaceCreated(JNIEnv *, jclass) { glSetup(); }

JNIEXPORT void JNICALL Java_app_deckard_player_Native_surfaceChanged(JNIEnv *, jclass, jint w, jint h) {
    viewW = w;
    viewH = h;
}

/** Runs the core for this screen refresh (unless [paused]) and draws. */
JNIEXPORT void JNICALL
Java_app_deckard_player_Native_drawFrame(JNIEnv *, jclass, jlong nowNanos, jfloat refresh, jboolean paused) {
    glThread = std::this_thread::get_id();
    {
        std::lock_guard<std::recursive_mutex> lock(coreLock);
        if (loaded) hwPrepare();
        CoreGl gl;
        if (!hwRequested || hwStarted) runGlTasks();
        ach::pump();
        blackNow = false;
        blackRunning = false;
        if (loaded && !paused) {
            step(nowNanos, refresh);
            perf.shown(nowNanos);
        }
        if (paused) {
            perf.lastPicture = 0;
            lastNanos = 0;
            blackPhase = 0;
            ach::idle();
        }
    }
    glDraw(blackNow && nowNanos >= steadyUntil.load());
}

/** Pictures shown, frames run, the picture's size, the console's frames per second, then the ms between the last pictures. */
JNIEXPORT jdoubleArray JNICALL Java_app_deckard_player_Native_perf(JNIEnv *env, jclass) {
    std::vector<double> out;
    {
        std::lock_guard<std::recursive_mutex> lock(coreLock);
        out = {perf.pictures, perf.frames, double(frameW), double(frameH), loaded ? av.timing.fps : 0.0};
        for (int i = 0; i < perf.count; i++)
            out.push_back(perf.gaps[(perf.next - perf.count + i + Perf::GAPS) % Perf::GAPS]);
    }
    jdoubleArray a = env->NewDoubleArray(jsize(out.size()));
    if (a) env->SetDoubleArrayRegion(a, 0, jsize(out.size()), out.data());
    return a;
}

JNIEXPORT void JNICALL Java_app_deckard_player_Native_setButtons(JNIEnv *, jclass, jint player, jint mask) {
    Pad &p = pads[player];
    p.buttons.store(uint32_t(mask), std::memory_order_relaxed);
    p.pressed.fetch_or(uint32_t(mask), std::memory_order_relaxed);
}

/** Lets go of everything, taps not yet seen included (the menu opening or closing). */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_clearButtons(JNIEnv *, jclass) {
    for (Pad &p : pads) p.release();
}

JNIEXPORT jboolean JNICALL Java_app_deckard_player_Native_saveSram(JNIEnv *, jclass) {
    std::lock_guard<std::recursive_mutex> lock(coreLock);
    return saveSram();
}

JNIEXPORT jboolean JNICALL Java_app_deckard_player_Native_loadSram(JNIEnv *env, jclass, jstring path) {
    std::vector<uint8_t> buf;
    if (!readFile(str(env, path), buf) || buf.empty()) return false;
    bool ok = false;
    onGlThread([&] {
        if (!loaded) return;
        if (flashSet) {
            if (!flashSet(buf.data(), buf.size())) return;
        } else {
            void *p = core.get_memory_data(RETRO_MEMORY_SAVE_RAM);
            size_t n = core.get_memory_size(RETRO_MEMORY_SAVE_RAM);
            if (!p || n == 0) return;
            memcpy(p, buf.data(), std::min(n, buf.size()));
        }
        sramSaved.clear();   // written at the next save
        core.reset();
        ach::reset();
        rewindRing.forget();
        ok = true;
    });
    return ok;
}

// Dolphin's states are over 200 MB, most of it empty: kept packed, after these eight letters and the size.
const char kPacked[] = "DECKARDZ";

bool writePacked(const std::string &path, const std::vector<uint8_t> &state) {
    uint64_t size = state.size();
    std::vector<uint8_t> out(16 + compressBound(uLong(size)));
    memcpy(out.data(), kPacked, 8);
    memcpy(out.data() + 8, &size, 8);
    uLongf n = uLongf(out.size() - 16);
    if (compress2(out.data() + 16, &n, state.data(), uLong(size), 1) != Z_OK) return false;
    return writeFile(path, out.data(), 16 + size_t(n));
}

/** A state's bytes, unpacked if they were packed. */
bool readState(const std::string &path, std::vector<uint8_t> &out) {
    if (!readFile(path, out)) return false;
    if (out.size() < 16 || memcmp(out.data(), kPacked, 8) != 0) return true;
    uint64_t size = 0;
    memcpy(&size, out.data() + 8, 8);
    if (size == 0 || size > (1u << 30)) return false;
    std::vector<uint8_t> state(size);
    uLongf n = uLongf(size);
    if (uncompress(state.data(), &n, out.data() + 16, uLong(out.size() - 16)) != Z_OK || n != size) return false;
    out.swap(state);
    return true;
}

/** How many discs the game has (an .m3u's), and which one is in. */
int discCount() { return loaded && diskControl.get_num_images ? int(diskControl.get_num_images()) : 0; }
int discNow() { return diskControl.get_image_index ? int(diskControl.get_image_index()) : 0; }

bool putDisc(int i) {
    if (i < 0 || i >= discCount() || !diskControl.set_eject_state || !diskControl.set_image_index) return false;
    if (!diskControl.set_eject_state(true)) return false;
    bool ok = diskControl.set_image_index(unsigned(i));
    return diskControl.set_eject_state(false) && ok;
}

/** Whether states are taken on the GL thread and kept packed: for a core with its own context, and for WideDS, which reads the game's pictures back. */
bool statesOnGl() { return hwShared || drawnStates; }

/** A state kept in memory until it's written: taken while the GL thread still runs (see captureState). */
std::vector<uint8_t> heldState;
int heldDisc = -1;

/** The game's state into [out] (GL thread for a core that has its own context, which reads its textures back). */
bool takeState(std::vector<uint8_t> &out, int &disc) {
    if (!loaded) return false;
    size_t n = core.serialize_size();
    if (n == 0) return false;
    out.resize(n);
    disc = discCount() > 1 ? discNow() : -1;
    return core.serialize(out.data(), n);
}

/** Loads [state], made with [disc] in: that disc first, given the time the console takes to see it. */
bool putState(const std::string &path, const std::vector<uint8_t> &state) {
    std::vector<uint8_t> d;
    if (discCount() > 1 && readFile(path + ".disc", d) && !d.empty()) {
        int disc = atoi(std::string(d.begin(), d.end()).c_str());
        if (disc != discNow() && putDisc(disc)) {
            muted = true;
            for (int i = 0; i < 90; i++) core.run();
            muted = false;
        }
    }
    if (!core.unserialize(state.data(), state.size())) return false;
    ach::loadProgress(path + ".ach");
    rewindRing.forget();
    return true;
}

/** For a core whose states need the GL thread (see statesOnGl), before the GL thread stops: the state saveState writes next. Nothing for the others. */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_captureState(JNIEnv *, jclass) {
    if (!statesOnGl() || !hwStarted) return;
    onGlThread([] { if (!takeState(heldState, heldDisc)) heldState.clear(); });
}

JNIEXPORT jboolean JNICALL Java_app_deckard_player_Native_saveState(JNIEnv *env, jclass, jstring path) {
    std::string p = str(env, path);
    std::vector<uint8_t> state;
    int disc = -1;
    bool ok = false;
    auto take = [&] {
        if (!heldState.empty()) {
            state.swap(heldState);
            heldState.clear();
            disc = heldDisc;
            ok = true;
        } else ok = takeState(state, disc);
        if (ok && !ach::saveProgress(p + ".ach")) remove((p + ".ach").c_str());
    };
    if (statesOnGl()) {
        if (!hwStarted) return false;   // nothing to keep yet
        bool held;
        { std::lock_guard<std::recursive_mutex> lock(coreLock); held = !heldState.empty(); if (held) take(); }
        if (!held) onGlThread(take);
        if (!ok || !writePacked(p, state)) return false;
    } else {
        std::lock_guard<std::recursive_mutex> lock(coreLock);
        take();
        if (!ok || !writeFile(p, state.data(), state.size())) return false;
    }
    std::string d = std::to_string(disc);
    if (disc >= 0) writeFile(p + ".disc", d.data(), d.size());
    else remove((p + ".disc").c_str());
    return true;
}

JNIEXPORT jboolean JNICALL Java_app_deckard_player_Native_loadState(JNIEnv *env, jclass, jstring path) {
    std::string p = str(env, path);
    std::vector<uint8_t> buf;
    if (!readState(p, buf)) return false;
    if (hwRequested && !hwStarted) {
        // Loaded just after the first frame (see onGlThread): taken as done.
        if (!loaded || ach::hardcore()) return false;
        onGlThread([p, buf] {
            if (!loaded || ach::hardcore()) return;
            if (!putState(p, buf)) LOGE("couldn't load %s", p.c_str());
        });
        return true;
    }
    bool ok = false;
    onGlThread([&] {
        if (!loaded || ach::hardcore()) return;   // hardcore: no going back
        ok = putState(p, buf);
    });
    return ok;
}

/** The cheat codes that are on, each as the core reads it: they count from the next frame. None in hardcore. */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setCheats(JNIEnv *env, jclass, jobjectArray codes) {
    std::vector<std::string> list;
    for (jsize i = 0; i < env->GetArrayLength(codes); i++) {
        auto s = static_cast<jstring>(env->GetObjectArrayElement(codes, i));
        list.push_back(str(env, s));
        env->DeleteLocalRef(s);
    }
    std::lock_guard<std::recursive_mutex> lock(coreLock);
    if (!loaded || (list.empty() && cheats.empty())) return;   // nothing to undo: the core is left alone
    cheats.swap(list);
    cheatsChanged = true;
}

/** The discs of this game: how many, and which is in (from 0). */
JNIEXPORT jintArray JNICALL Java_app_deckard_player_Native_discs(JNIEnv *env, jclass) {
    jint v[2];
    { std::lock_guard<std::recursive_mutex> lock(coreLock); v[0] = discCount(); v[1] = discNow(); }
    jintArray a = env->NewIntArray(2);
    if (a) env->SetIntArrayRegion(a, 0, 2, v);
    return a;
}

/** Opens the lid, changes the disc and closes it. */
JNIEXPORT jboolean JNICALL Java_app_deckard_player_Native_setDisc(JNIEnv *, jclass, jint i) {
    bool ok = false;
    onGlThread([&] { ok = putDisc(i); });
    return ok;
}

/** How strongly the game wants the controller to shake: the strong motor << 16 | the weak one, each 0..65535. */
JNIEXPORT jint JNICALL Java_app_deckard_player_Native_rumble(JNIEnv *, jclass, jint player) { return jint(pads[player].rumble.load()); }

JNIEXPORT void JNICALL Java_app_deckard_player_Native_reset(JNIEnv *, jclass) {
    onGlThread([] {
        if (!loaded) return;
        core.reset();
        ach::reset();
        rewindRing.forget();
    });
}

/**
 * Starts RetroAchievements for the loaded game: signs in with [token] and
 * loads the achievements for [consoleId]. Answers arrive through RaBridge.
 */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_raStart(JNIEnv *env, jclass, jstring user, jstring token,
                                                             jboolean hardcore, jint consoleId, jstring rom) {
    std::lock_guard<std::recursive_mutex> lock(coreLock);
    if (!loaded) return;
    ach::CoreMemory mem{core.get_memory_data, core.get_memory_size};
    ach::start(mem, str(env, user), str(env, token), hardcore, uint32_t(consoleId), str(env, rom),
               romData.empty() ? nullptr : romData.data(), romData.size());
}

/** A file's RetroAchievements hash, for the library: "" when it can't be worked out. No game needs to be running. */
JNIEXPORT jstring JNICALL Java_app_deckard_data_DiscHash_hash(JNIEnv *env, jclass, jint consoleId, jstring path) {
    return env->NewStringUTF(discs::hash(uint32_t(consoleId), str(env, path)).c_str());
}

/** Hardcore off for the rest of the session (allowed any time; turning it on would need a reset). */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_raLeaveHardcore(JNIEnv *, jclass) {
    std::lock_guard<std::recursive_mutex> lock(coreLock);
    ach::leaveHardcore();
}

JNIEXPORT jboolean JNICALL Java_app_deckard_player_Native_raHardcore(JNIEnv *, jclass) {
    std::lock_guard<std::recursive_mutex> lock(coreLock);
    return ach::hardcore();
}

/** Core frames per normal frame: 1, or the fast-forward speed. */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setFastForward(JNIEnv *, jclass, jint speed) { fastForward = std::max(1, int(speed)); }

/** Rewinds while [on]. Does nothing in hardcore. */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setRewinding(JNIEnv *, jclass, jboolean on) { rewinding = on; }

/** Keeps rewind states (memory: up to 48 MB). */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setRewindEnabled(JNIEnv *, jclass, jboolean on) {
    rewindOn = on;
    if (!on) {
        std::lock_guard<std::recursive_mutex> lock(coreLock);
        rewindRing.clear();
    }
}

/** A core option: read when the core loads, or (set while it runs) on its next check for changes. */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setPortDevice(JNIEnv *, jclass, jint device) { portDevice = unsigned(device); }

/** What's in port 2 (a libretro device; 0: nothing), while the game runs: a second player came or went. */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setSecondPort(JNIEnv *, jclass, jint device) {
    onGlThread([device] { if (loaded) core.set_controller_port_device(1, unsigned(device)); });
}

JNIEXPORT void JNICALL Java_app_deckard_player_Native_setLanguage(JNIEnv *, jclass, jint retro, jint texts) {
    language = unsigned(retro);
    textLanguage = unsigned(texts);
}

JNIEXPORT void JNICALL Java_app_deckard_player_Native_setUsername(JNIEnv *env, jclass, jstring name) {
    const char *n = env->GetStringUTFChars(name, nullptr);
    username = n;
    env->ReleaseStringUTFChars(name, n);
}

JNIEXPORT void JNICALL Java_app_deckard_player_Native_setOption(JNIEnv *env, jclass, jstring key, jstring value) {
    const char *k = env->GetStringUTFChars(key, nullptr);
    const char *v = env->GetStringUTFChars(value, nullptr);
    {
        std::lock_guard<std::recursive_mutex> lock(coreLock);
        coreOptions[k] = v;
        if (loaded) optionsChanged = true;
    }
    env->ReleaseStringUTFChars(key, k);
    env->ReleaseStringUTFChars(value, v);
}

/**
 * The core's options as JSON: [{key, label, info, category, def, value, visible, values: [[value, label]…]}],
 * and the categories' names. Empty until a game is loaded.
 */
JNIEXPORT jstring JNICALL Java_app_deckard_player_Native_coreOptions(JNIEnv *env, jclass) {
    std::string out = "{\"options\":[";
    {
        std::lock_guard<std::recursive_mutex> lock(coreLock);
        if (optionsDisplayUpdate) optionsDisplayUpdate();
        bool firstOpt = true;
        for (auto &o : optionDefs) {
            if (!firstOpt) out += ',';
            firstOpt = false;
            out += "{\"key\":"; jsonStr(out, o.key);
            out += ",\"label\":"; jsonStr(out, o.label);
            out += ",\"info\":"; jsonStr(out, o.info);
            out += ",\"category\":"; jsonStr(out, o.category);
            out += ",\"def\":"; jsonStr(out, o.def);
            auto it = coreOptions.find(o.key);
            out += ",\"value\":"; jsonStr(out, it == coreOptions.end() ? o.def : it->second);
            out += o.visible ? ",\"visible\":true" : ",\"visible\":false";
            out += ",\"values\":[";
            for (size_t i = 0; i < o.values.size(); i++) {
                if (i) out += ',';
                out += '['; jsonStr(out, o.values[i].first); out += ','; jsonStr(out, o.values[i].second); out += ']';
            }
            out += "]}";
        }
        out += "],\"categories\":{";
        bool firstCat = true;
        for (auto &c : optionCategories) {
            if (!firstCat) out += ',';
            firstCat = false;
            jsonStr(out, c.first); out += ':'; jsonStr(out, c.second);
        }
        out += "}}";
    }
    return env->NewStringUTF(out.c_str());
}

/** The game's achievements (see ach::listJson). */
JNIEXPORT jstring JNICALL Java_app_deckard_player_Native_raAchievements(JNIEnv *env, jclass) {
    std::string out;
    {
        std::lock_guard<std::recursive_mutex> lock(coreLock);
        out = ach::listJson();
    }
    return env->NewStringUTF(out.c_str());
}

/** [filterIndex]: ScreenFilter's ordinal. [scalingIndex]: Scaling's. */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setScreen(JNIEnv *, jclass, jint filterIndex, jint scalingIndex) {
    filter = filterIndex;
    scaling = scalingIndex;
}

JNIEXPORT void JNICALL Java_app_deckard_player_Native_setBlackFrames(JNIEnv *, jclass, jboolean on) {
    blackFrames = on;
}

/** Only pictures, no black, for the next 300 ms: one is about to be copied. True: black frames were running, so give it a few refreshes. */
JNIEXPORT jboolean JNICALL Java_app_deckard_player_Native_steady(JNIEnv *, jclass) {
    if (!blackRunning.load()) return false;
    timespec t{};
    clock_gettime(CLOCK_MONOTONIC, &t);
    steadyUntil = int64_t(t.tv_sec) * 1000000000 + t.tv_nsec + 300000000;
    return true;
}

/**
 * A touch on the screen at ([x], [y]) view pixels, or let go ([down] false).
 * Placed relative to the picture as last drawn; outside it counts as no touch.
 */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setPointer(JNIEnv *, jclass, jfloat x, jfloat y, jboolean down) {
    if (dsCustom.load() && dsStacked()) {
        // Only the touch screen takes touches: its half of the stacked frame.
        float bw = dsBottom[2].load() * float(viewW), bh = bw * 0.75f;
        float u = (x - dsBottom[0].load() * float(viewW)) / std::max(1.0f, bw);
        float v = (y - dsBottom[1].load() * float(viewH)) / std::max(1.0f, bh);
        bool inside = bw >= 1 && u >= 0 && u <= 1 && v >= 0 && v <= 1;
        pointerX = int(std::lround((std::clamp(u, 0.0f, 1.0f) * 2 - 1) * 0x7FFF));
        pointerY = int(std::lround(std::clamp(v, 0.0f, 1.0f) * 0x7FFF));
        bool d = down && inside;
        pointerDown = d;
        if (d) pointerTapped = true;
        return;
    }
    float u = (x - quadL.load()) / std::max(1.0f, quadW.load());
    float v = (y - quadT.load()) / std::max(1.0f, quadH.load());
    bool inside = u >= 0 && u <= 1 && v >= 0 && v <= 1;
    pointerX = int(std::lround((std::clamp(u, 0.0f, 1.0f) * 2 - 1) * 0x7FFF));
    pointerY = int(std::lround((std::clamp(v, 0.0f, 1.0f) * 2 - 1) * 0x7FFF));
    bool d = down && inside;
    pointerDown = d;
    if (d) pointerTapped = true;
}

/** The DS's Custom layout on or off, and where its screens go (see dsTop). */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setDsScreens(JNIEnv *, jclass, jboolean on,
        jfloat tx, jfloat ty, jfloat tw, jfloat bx, jfloat by, jfloat bw) {
    dsTop[0] = tx; dsTop[1] = ty; dsTop[2] = tw;
    dsBottom[0] = bx; dsBottom[1] = by; dsBottom[2] = bw;
    dsCustom = on;
}

/** A bezel: RGBA pixels (premultiplied) [w] × [h] and its see-through window; null pixels for none. */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setBezel(JNIEnv *env, jclass, jbyteArray pixels, jint w, jint h,
        jint hx, jint hy, jint hw, jint hh) {
    std::lock_guard<std::mutex> lock(bezelLock);
    if (pixels == nullptr || w <= 0 || h <= 0 || env->GetArrayLength(pixels) < w * h * 4) {
        bezelPixels.clear();
        bezelPixels.shrink_to_fit();
        bezelDirty = false;
        return;
    }
    bezelPixels.resize(size_t(w) * size_t(h) * 4);
    env->GetByteArrayRegion(pixels, 0, w * h * 4, reinterpret_cast<jbyte *>(bezelPixels.data()));
    bezelW = w;
    bezelH = h;
    hole[0] = float(hx); hole[1] = float(hy); hole[2] = float(hw); hole[3] = float(hh);
    bezelDirty = true;
}

/** The right stick, -1..1 each way (it moves the DS's touch cursor). */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_setLeftStick(JNIEnv *, jclass, jint player, jfloat x, jfloat y) {
    pads[player].stickLX = int(std::lround(std::clamp(x, -1.0f, 1.0f) * 0x7FFF));
    pads[player].stickLY = int(std::lround(std::clamp(y, -1.0f, 1.0f) * 0x7FFF));
}

JNIEXPORT void JNICALL Java_app_deckard_player_Native_setRightStick(JNIEnv *, jclass, jint player, jfloat x, jfloat y) {
    pads[player].stickRX = int(std::lround(std::clamp(x, -1.0f, 1.0f) * 0x7FFF));
    pads[player].stickRY = int(std::lround(std::clamp(y, -1.0f, 1.0f) * 0x7FFF));
}

JNIEXPORT void JNICALL Java_app_deckard_player_Native_setTriggers(JNIEnv *, jclass, jint player, jfloat l, jfloat r) {
    pads[player].triggerL = int(std::lround(std::clamp(l, 0.0f, 1.0f) * 0x7FFF));
    pads[player].triggerR = int(std::lround(std::clamp(r, 0.0f, 1.0f) * 0x7FFF));
}

JNIEXPORT void JNICALL Java_app_deckard_player_Native_audioStart(JNIEnv *, jclass) { audioStart(); }
JNIEXPORT void JNICALL Java_app_deckard_player_Native_audioStop(JNIEnv *, jclass) { audioStop(); }

}  // extern "C"
