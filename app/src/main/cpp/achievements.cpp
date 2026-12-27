// RetroAchievements in the built-in player (see achievements.h).
//
// rc_client does the work: it hashes the game, signs in, loads the
// achievements and checks them against the game's memory every frame.
// Its server requests go to Kotlin (app.deckard.player.RaBridge), which
// answers them online or, for casual play, from its offline cache; the
// answers come back on any thread and wait in a queue until the GL thread
// delivers them in pump(). Events (unlocks, leaderboards, indicators) go to
// RaBridge.event for the on-screen popups.

#include "achievements.h"
#include "discs.h"

#include <jni.h>
#include <android/log.h>

#include <cstdio>
#include <cstring>
#include <map>
#include <mutex>
#include <vector>

extern "C" {
#include "rc_client.h"
#include "rc_libretro.h"
}

#define TAG "DeckardRA"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

JavaVM *vm = nullptr;
void getCoreMemoryInfo(uint32_t id, rc_libretro_core_memory_info_t *info);
jclass bridge = nullptr;
jmethodID midRequest = nullptr, midEvent = nullptr;

rc_client_t *client = nullptr;
rc_libretro_memory_regions_t regions{};
bool regionsReady = false;
ach::CoreMemory coreMem{};

// The core's memory map, copied (the descriptors point into the core's own memory).
std::vector<retro_memory_descriptor> mapDescriptors;
retro_memory_map mapCopy{};
bool haveMap = false;
bool mapChanged = false;   // the core sent a (new) map: rebuild the regions before the next read
uint32_t memConsole = 0;

// Where the core's memory was when the regions were built, for cores without a map.
void *memAt = nullptr;
size_t memSize = 0;

/** (Re)builds the memory regions rcheevos reads from. Some cores (mGBA) send their map on the first frame. */
void buildRegions() {
    if (regionsReady) rc_libretro_memory_destroy(&regions);
    regionsReady = rc_libretro_memory_init(&regions, haveMap ? &mapCopy : nullptr, getCoreMemoryInfo, memConsole) != 0;
    mapChanged = false;
    if (!regionsReady) LOGE("no memory to watch for console %u", memConsole);
}

/**
 * Whether the game's memory can be read now. PPSSPP has none until its first
 * frames have started the game, and it can be elsewhere after a reset: asked
 * for once at the start, as it was before, the PSP never had any.
 */
bool memoryReady() {
    if (!memConsole) return false;
    if (haveMap) {
        if (mapChanged || !regionsReady) buildRegions();
        return regionsReady;
    }
    void *at = coreMem.data ? coreMem.data(RETRO_MEMORY_SYSTEM_RAM) : nullptr;
    size_t size = at && coreMem.size ? coreMem.size(RETRO_MEMORY_SYSTEM_RAM) : 0;
    if (!size) at = nullptr;
    if (at == memAt && size == memSize) return regionsReady;
    memAt = at;
    memSize = size;
    if (at) buildRegions();
    else {
        if (regionsReady) rc_libretro_memory_destroy(&regions);
        regionsReady = false;
    }
    return regionsReady;
}

// Server requests waiting for an answer, by id.
struct Pending {
    rc_client_server_callback_t callback;
    void *data;
};
std::mutex pendingLock;
std::map<int, Pending> pending;
int nextId = 1;
struct Answer {
    int id;
    std::string body;
    int status;
};
std::vector<Answer> answers;
uint32_t generation = 0;   // bumps on stop(), so late answers for an old session are dropped

// Events types of our own, past rc_client's.
constexpr int EV_LOADED = 100;          // title, description = "unlocked/total", extra = points
constexpr int EV_LOAD_FAILED = 101;     // description = why
constexpr int EV_LOGIN_FAILED = 102;    // description = why

JNIEnv *env() {
    JNIEnv *e = nullptr;
    if (vm->GetEnv(reinterpret_cast<void **>(&e), JNI_VERSION_1_6) == JNI_EDETACHED) vm->AttachCurrentThread(&e, nullptr);
    return e;
}

jstring jstr(JNIEnv *e, const char *s) { return s ? e->NewStringUTF(s) : nullptr; }

void sendEvent(int type, uint32_t id, const char *title, const char *description, const char *badge, const char *extra) {
    if (!bridge) return;
    JNIEnv *e = env();
    jstring a = jstr(e, title), b = jstr(e, description), c = jstr(e, badge), d = jstr(e, extra);
    e->CallStaticVoidMethod(bridge, midEvent, jint(type), jint(id), a, b, c, d);
    if (e->ExceptionCheck()) e->ExceptionClear();
    if (a) e->DeleteLocalRef(a);
    if (b) e->DeleteLocalRef(b);
    if (c) e->DeleteLocalRef(c);
    if (d) e->DeleteLocalRef(d);
}

// ---- rc_client callbacks ----

void getCoreMemoryInfo(uint32_t id, rc_libretro_core_memory_info_t *info) {
    info->data = coreMem.data ? static_cast<uint8_t *>(coreMem.data(id)) : nullptr;
    info->size = coreMem.size ? coreMem.size(id) : 0;
}

uint32_t readMemory(uint32_t address, uint8_t *buffer, uint32_t n, rc_client_t *) {
    if (!memoryReady()) return 0;
    return rc_libretro_memory_read(&regions, address, buffer, n);
}

void serverCall(const rc_api_request_t *request, rc_client_server_callback_t callback, void *data, rc_client_t *) {
    int id;
    {
        std::lock_guard<std::mutex> l(pendingLock);
        id = nextId++;
        pending[id] = {callback, data};
    }
    JNIEnv *e = env();
    jstring url = jstr(e, request->url), post = jstr(e, request->post_data);
    e->CallStaticVoidMethod(bridge, midRequest, jint(id), url, post);
    if (e->ExceptionCheck()) e->ExceptionClear();
    if (url) e->DeleteLocalRef(url);
    if (post) e->DeleteLocalRef(post);
}

void logMessage(const char *message, const rc_client_t *) { LOGE("%s", message); }

void badgeUrl(const rc_client_achievement_t *a, char *buf, size_t n) {
    buf[0] = 0;
    if (a->badge_url) snprintf(buf, n, "%s", a->badge_url);
    else rc_client_achievement_get_image_url(a, RC_CLIENT_ACHIEVEMENT_STATE_UNLOCKED, buf, n);
}

void onEvent(const rc_client_event_t *ev, rc_client_t *) {
    char badge[256];
    char extra[64];
    switch (ev->type) {
        case RC_CLIENT_EVENT_ACHIEVEMENT_TRIGGERED:
        case RC_CLIENT_EVENT_ACHIEVEMENT_CHALLENGE_INDICATOR_SHOW:
        case RC_CLIENT_EVENT_ACHIEVEMENT_CHALLENGE_INDICATOR_HIDE:
        case RC_CLIENT_EVENT_ACHIEVEMENT_PROGRESS_INDICATOR_SHOW:
        case RC_CLIENT_EVENT_ACHIEVEMENT_PROGRESS_INDICATOR_UPDATE: {
            const rc_client_achievement_t *a = ev->achievement;
            badgeUrl(a, badge, sizeof badge);
            if (ev->type == RC_CLIENT_EVENT_ACHIEVEMENT_TRIGGERED) snprintf(extra, sizeof extra, "%u", a->points);
            else snprintf(extra, sizeof extra, "%s", a->measured_progress);
            sendEvent(int(ev->type), a->id, a->title, a->description, badge, extra);
            break;
        }
        case RC_CLIENT_EVENT_ACHIEVEMENT_PROGRESS_INDICATOR_HIDE:
            sendEvent(int(ev->type), 0, nullptr, nullptr, nullptr, nullptr);
            break;
        case RC_CLIENT_EVENT_LEADERBOARD_STARTED:
        case RC_CLIENT_EVENT_LEADERBOARD_FAILED:
        case RC_CLIENT_EVENT_LEADERBOARD_SUBMITTED:
            sendEvent(int(ev->type), ev->leaderboard->id, ev->leaderboard->title, ev->leaderboard->description, nullptr,
                      ev->leaderboard->tracker_value);
            break;
        case RC_CLIENT_EVENT_LEADERBOARD_TRACKER_SHOW:
        case RC_CLIENT_EVENT_LEADERBOARD_TRACKER_UPDATE:
        case RC_CLIENT_EVENT_LEADERBOARD_TRACKER_HIDE:
            sendEvent(int(ev->type), ev->leaderboard_tracker->id, nullptr, nullptr, nullptr, ev->leaderboard_tracker->display);
            break;
        case RC_CLIENT_EVENT_RESET:
            // Only asked for when hardcore is switched on mid-game, which Deckard doesn't do.
            break;
        case RC_CLIENT_EVENT_GAME_COMPLETED: {
            const rc_client_game_t *g = rc_client_get_game_info(client);
            sendEvent(int(ev->type), g ? g->id : 0, g ? g->title : nullptr, nullptr, g ? g->badge_url : nullptr,
                      rc_client_get_hardcore_enabled(client) ? "hardcore" : "casual");
            break;
        }
        case RC_CLIENT_EVENT_SERVER_ERROR:
            sendEvent(int(ev->type), ev->server_error->related_id, ev->server_error->api, ev->server_error->error_message,
                      nullptr, nullptr);
            break;
        case RC_CLIENT_EVENT_DISCONNECTED:
        case RC_CLIENT_EVENT_RECONNECTED:
            sendEvent(int(ev->type), 0, nullptr, nullptr, nullptr, nullptr);
            break;
        default:
            break;
    }
}

void onGameLoaded(int result, const char *error, rc_client_t *c, void *) {
    if (result != RC_OK) {
        // No achievements for this file is ordinary; everything else is worth a line on screen.
        sendEvent(EV_LOAD_FAILED, uint32_t(-result), nullptr, error ? error : rc_error_str(result), nullptr, nullptr);
        return;
    }
    const rc_client_game_t *g = rc_client_get_game_info(c);
    rc_client_user_game_summary_t s{};
    rc_client_get_user_game_summary(c, &s);
    char counts[32], points[32];
    snprintf(counts, sizeof counts, "%u/%u", s.num_unlocked_achievements, s.num_core_achievements);
    snprintf(points, sizeof points, "%u/%u", s.points_unlocked, s.points_core);
    sendEvent(EV_LOADED, g ? g->id : 0, g ? g->title : nullptr, counts, g ? g->badge_url : nullptr, points);
}

struct LoadArgs {
    uint32_t consoleId;
    std::string path;
    std::vector<uint8_t> data;
};
LoadArgs loadArgs;

// Signed in, and waiting for the game's memory: loaded without it, every achievement would count as broken.
int framesWaited = -1;
constexpr int MAX_WAIT = 60 * 60;

void loadGame(rc_client_t *c) {
    framesWaited = -1;
    rc_client_begin_identify_and_load_game(c, loadArgs.consoleId, loadArgs.path.c_str(),
                                           loadArgs.data.empty() ? nullptr : loadArgs.data.data(), loadArgs.data.size(),
                                           onGameLoaded, nullptr);
}

void onLogin(int result, const char *error, rc_client_t *c, void *) {
    if (result != RC_OK) {
        sendEvent(EV_LOGIN_FAILED, 0, nullptr, error ? error : rc_error_str(result), nullptr, nullptr);
        return;
    }
    if (memoryReady()) loadGame(c);
    else framesWaited = 0;
}

}  // namespace

namespace ach {

void setMemoryMaps(const retro_memory_map *maps) {
    if (!maps || !maps->descriptors) return;
    mapDescriptors.assign(maps->descriptors, maps->descriptors + maps->num_descriptors);
    mapCopy.descriptors = mapDescriptors.data();
    mapCopy.num_descriptors = unsigned(mapDescriptors.size());
    haveMap = true;
    mapChanged = true;
}

void clearMemoryMaps() {
    mapDescriptors.clear();
    haveMap = false;
    mapChanged = false;
}

void start(const CoreMemory &mem, const std::string &user, const std::string &token, bool hc, uint32_t consoleId,
           const std::string &rom, const uint8_t *data, size_t size) {
    stop();
    if (!bridge || user.empty() || token.empty() || consoleId == 0) return;
    coreMem = mem;
    memConsole = consoleId;
    memAt = nullptr;
    memSize = 0;
    framesWaited = -1;

    client = rc_client_create(readMemory, serverCall);
    rc_hash_callbacks_t readers{};
    discs::readers(readers);
    rc_client_set_hash_callbacks(client, &readers);
    rc_client_enable_logging(client, RC_CLIENT_LOG_LEVEL_WARN, logMessage);
    rc_client_set_event_handler(client, onEvent);
    rc_client_set_hardcore_enabled(client, hc ? 1 : 0);
    rc_client_set_unofficial_enabled(client, 0);

    loadArgs.consoleId = consoleId;
    loadArgs.path = rom;
    loadArgs.data.assign(data, data + (data ? size : 0));
    rc_client_begin_login_with_token(client, user.c_str(), token.c_str(), onLogin, nullptr);
}

void pump() {
    std::vector<Answer> ready;
    {
        std::lock_guard<std::mutex> l(pendingLock);
        ready.swap(answers);
    }
    for (auto &a : ready) {
        Pending p{};
        {
            std::lock_guard<std::mutex> l(pendingLock);
            auto it = pending.find(a.id);
            if (it == pending.end()) continue;
            p = it->second;
            pending.erase(it);
        }
        rc_api_server_response_t r{};
        r.body = a.body.c_str();
        r.body_length = a.body.size();
        r.http_status_code = a.status;
        p.callback(&r, p.data);
    }
}

void frame() {
    if (!client) return;
    bool ready = memoryReady();
    if (framesWaited >= 0) {
        if (ready) loadGame(client);
        else if (++framesWaited == MAX_WAIT) {
            framesWaited = -1;
            sendEvent(EV_LOAD_FAILED, 0, nullptr, "The emulator doesn't share the game's memory", nullptr, nullptr);
        }
    }
    // Without memory every check would see zeros, and some would pass.
    if (ready) rc_client_do_frame(client);
}

void idle() {
    if (client) rc_client_idle(client);
}

void reset() {
    if (client) rc_client_reset(client);
}

void stop() {
    if (client) {
        rc_client_unload_game(client);
        rc_client_destroy(client);
        client = nullptr;
    }
    if (regionsReady) rc_libretro_memory_destroy(&regions);
    regionsReady = false;
    memConsole = 0;
    memAt = nullptr;
    memSize = 0;
    framesWaited = -1;
    std::lock_guard<std::mutex> l(pendingLock);
    pending.clear();
    answers.clear();
    generation++;
}

bool active() { return client && rc_client_get_game_info(client) != nullptr; }

static void jsonEsc(std::string &out, const char *s) {
    out += '"';
    for (; s && *s; s++) {
        char c = *s;
        if (c == '"') out += "\\\"";
        else if (c == '\\') out += "\\\\";
        else if (c == '\n') out += "\\n";
        else if (static_cast<unsigned char>(c) >= 0x20) out += c;
    }
    out += '"';
}

std::string listJson() {
    if (!active()) return "[]";
    rc_client_achievement_list_t *list = rc_client_create_achievement_list(
        client, RC_CLIENT_ACHIEVEMENT_CATEGORY_CORE, RC_CLIENT_ACHIEVEMENT_LIST_GROUPING_LOCK_STATE);
    if (!list) return "[]";
    std::string out = "[";
    bool first = true;
    for (uint32_t b = 0; b < list->num_buckets; b++) {
        const rc_client_achievement_bucket_t &bucket = list->buckets[b];
        for (uint32_t i = 0; i < bucket.num_achievements; i++) {
            const rc_client_achievement_t *a = bucket.achievements[i];
            if (!first) out += ',';
            first = false;
            char badge[256] = {0}, locked[256] = {0};
            badgeUrl(a, badge, sizeof badge);
            if (a->badge_locked_url) snprintf(locked, sizeof locked, "%s", a->badge_locked_url);
            else rc_client_achievement_get_image_url(a, RC_CLIENT_ACHIEVEMENT_STATE_ACTIVE, locked, sizeof locked);
            char nums[96];
            snprintf(nums, sizeof nums, ",\"id\":%u,\"points\":%u,\"unlocked\":%s,\"percent\":%.1f",
                     a->id, a->points, a->state == RC_CLIENT_ACHIEVEMENT_STATE_UNLOCKED ? "true" : "false", double(a->measured_percent));
            out += "{\"title\":"; jsonEsc(out, a->title);
            out += ",\"description\":"; jsonEsc(out, a->description);
            out += ",\"badge\":"; jsonEsc(out, badge);
            out += ",\"locked\":"; jsonEsc(out, locked);
            out += ",\"progress\":"; jsonEsc(out, a->measured_progress);
            out += nums;
            out += '}';
        }
    }
    out += ']';
    rc_client_destroy_achievement_list(list);
    return out;
}

bool hardcore() { return client && rc_client_get_hardcore_enabled(client); }

void leaveHardcore() {
    if (client) rc_client_set_hardcore_enabled(client, 0);
}

bool saveProgress(const std::string &path) {
    if (!active()) return false;
    size_t n = rc_client_progress_size(client);
    if (n == 0) return false;
    std::vector<uint8_t> buf(n);
    if (rc_client_serialize_progress_sized(client, buf.data(), n) != RC_OK) return false;
    FILE *f = fopen(path.c_str(), "wb");
    if (!f) return false;
    bool ok = fwrite(buf.data(), 1, n, f) == n;
    fclose(f);
    return ok;
}

void loadProgress(const std::string &path) {
    if (!active()) return;
    std::vector<uint8_t> buf;
    if (FILE *f = fopen(path.c_str(), "rb")) {
        fseek(f, 0, SEEK_END);
        long n = ftell(f);
        fseek(f, 0, SEEK_SET);
        if (n > 0) {
            buf.resize(size_t(n));
            if (fread(buf.data(), 1, buf.size(), f) != buf.size()) buf.clear();
        }
        fclose(f);
    }
    // No saved progress: start the achievements' checks over, as after a reset.
    rc_client_deserialize_progress_sized(client, buf.empty() ? nullptr : buf.data(), buf.size());
}

void response(int id, const char *body, size_t len, int status) {
    std::lock_guard<std::mutex> l(pendingLock);
    if (pending.find(id) == pending.end()) return;
    answers.push_back({id, std::string(body ? body : "", body ? len : 0), status});
}

std::string userAgentClause() {
    char buf[64] = {0};
    rc_client_t *c = client ? client : rc_client_create(nullptr, nullptr);
    rc_client_get_user_agent_clause(c, buf, sizeof buf);
    if (c != client) rc_client_destroy(c);
    return buf;
}

}  // namespace ach

// ---- JNI ----

extern "C" {

JNIEXPORT jint JNI_OnLoad(JavaVM *v, void *) {
    vm = v;
    JNIEnv *e = nullptr;
    if (v->GetEnv(reinterpret_cast<void **>(&e), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    jclass c = e->FindClass("app/deckard/player/RaBridge");
    if (c) {
        bridge = static_cast<jclass>(e->NewGlobalRef(c));
        midRequest = e->GetStaticMethodID(bridge, "request", "(ILjava/lang/String;Ljava/lang/String;)V");
        midEvent = e->GetStaticMethodID(bridge, "event",
                                        "(IILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
        if (!midRequest || !midEvent) { bridge = nullptr; LOGE("RaBridge is missing its methods"); }
    }
    if (e->ExceptionCheck()) e->ExceptionClear();
    return JNI_VERSION_1_6;
}

/** RaBridge's answer to request [id]: the body (null without one) and the HTTP status (< 0: no answer). */
JNIEXPORT void JNICALL Java_app_deckard_player_Native_raResponse(JNIEnv *e, jclass, jint id, jbyteArray body, jint status) {
    if (!body) { ach::response(id, nullptr, 0, status); return; }
    jsize n = e->GetArrayLength(body);
    std::string s(size_t(n), '\0');
    e->GetByteArrayRegion(body, 0, n, reinterpret_cast<jbyte *>(s.data()));
    ach::response(id, s.data(), s.size(), status);
}

JNIEXPORT jstring JNICALL Java_app_deckard_player_Native_raUserAgentClause(JNIEnv *e, jclass) {
    return e->NewStringUTF(ach::userAgentClause().c_str());
}

}  // extern "C"
