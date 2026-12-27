#include "sevenzip.h"

#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <sys/types.h>
#include <zlib.h>

#include "LzmaDec.h"

// For LZMA2; the SDK's header leaves it out, and its own Lzma2Dec.c declares it the same way.
extern "C" void LzmaDec_InitDicAndState(CLzmaDec *p, BoolInt initDic, BoolInt initState);

namespace sevenzip {
namespace {

using Sink = std::function<void(const uint8_t *, size_t)>;

/** The most a block's window may take (7-Zip's Ultra uses 64 MB; more only when asked). */
constexpr uint64_t kMaxWindow = 384u << 20;
/** The list of files, unpacked. */
constexpr uint64_t kMaxHeader = 32u << 20;

[[noreturn]] void damaged() { throw Problem("damaged"); }
[[noreturn]] void unsupported() { throw Problem("unsupported"); }

enum : uint64_t {
    kEnd = 0, kHeader = 1, kArchiveProperties = 2, kAdditionalStreams = 3, kMainStreams = 4, kFilesInfo = 5, kPackInfo = 6,
    kUnpackInfo = 7, kSubStreams = 8, kSize = 9, kCrc = 10, kFolder = 11, kCodersUnpackSize = 12, kNumUnpackStream = 13,
    kEmptyStream = 14, kNames = 17, kEncodedHeader = 23,
};

/** The header's bytes, read in order, never past their end. */
struct Bytes {
    const uint8_t *p, *end;

    size_t left() const { return size_t(end - p); }
    const uint8_t *take(uint64_t n) {
        if (n > left()) damaged();
        const uint8_t *at = p;
        p += n;
        return at;
    }
    uint8_t byte() { return *take(1); }
    uint32_t u32() {
        const uint8_t *b = take(4);
        return b[0] | b[1] << 8 | b[2] << 16 | uint32_t(b[3]) << 24;
    }
    /** 7z's number: the first byte's high bits say how many follow. */
    uint64_t number() {
        uint8_t first = byte();
        uint64_t v = 0;
        for (int i = 0; i < 8; i++) {
            uint8_t mask = uint8_t(0x80 >> i);
            if (!(first & mask)) return v | uint64_t(first & (mask - 1)) << (8 * i);
            v |= uint64_t(byte()) << (8 * i);
        }
        return v;
    }
    /** How many of something, each at least a bit long in what's left: a damaged count can't ask for all the memory. */
    size_t count() {
        uint64_t n = number();
        if (n > uint64_t(left()) * 8) damaged();
        return size_t(n);
    }
    std::vector<bool> bits(size_t n) {
        std::vector<bool> v(n);
        uint8_t b = 0;
        for (size_t i = 0; i < n; i++) {
            if (i % 8 == 0) b = byte();
            v[i] = b & (0x80 >> (i % 8));
        }
        return v;
    }
};

struct Crc { bool known = false; uint32_t value = 0; };

std::vector<Crc> digests(Bytes &h, size_t n) {
    std::vector<bool> known = h.byte() ? std::vector<bool>(n, true) : h.bits(n);
    std::vector<Crc> v(n);
    for (size_t i = 0; i < n; i++) if (known[i]) v[i] = {true, h.u32()};
    return v;
}

uint64_t add(uint64_t a, uint64_t b) {
    uint64_t sum;
    if (__builtin_add_overflow(a, b, &sum) || sum > uint64_t(INT64_MAX)) damaged();
    return sum;
}

enum class Method { Copy, Lzma, Lzma2, Password, Other };

/** A packed block, with one or more files in it. */
struct Folder {
    Method method = Method::Other;
    std::vector<uint8_t> props;
    size_t firstPack = 0;
    size_t packs = 1, outs = 1, mainOut = 0;
    uint64_t packPos = 0, packSize = 0, size = 0;
    Crc crc;
};

struct Streams {
    std::vector<Folder> folders;
    std::vector<Entry> files;   // no names yet
};

Folder readFolder(Bytes &h) {
    Folder f;
    size_t coders = h.count();
    if (coders == 0 || coders > 32) damaged();
    size_t ins = 0;
    f.outs = 0;
    bool password = false;
    for (size_t i = 0; i < coders; i++) {
        uint8_t flags = h.byte();
        if (flags & 0xC0) unsupported();
        size_t idSize = flags & 15;
        if (idSize > 8) damaged();
        uint64_t id = 0;
        const uint8_t *b = h.take(idSize);
        for (size_t k = 0; k < idSize; k++) id = id << 8 | b[k];
        uint64_t in = 1, out = 1;
        if (flags & 0x10) { in = h.number(); out = h.number(); }
        if (in > 32 || out != 1) unsupported();
        ins += in;
        f.outs += 1;
        if (flags & 0x20) {
            uint64_t n = h.number();
            const uint8_t *p = h.take(n);
            f.props.assign(p, p + n);
        }
        if (id == 0x06F10701) password = true;
        f.method = id == 0 ? Method::Copy : id == 0x030101 ? Method::Lzma : id == 0x21 ? Method::Lzma2 : Method::Other;
    }
    size_t binds = f.outs - 1;
    if (ins < binds) damaged();
    std::vector<bool> bound(f.outs);
    for (size_t i = 0; i < binds; i++) {
        h.number();
        uint64_t out = h.number();
        if (out >= f.outs) damaged();
        bound[size_t(out)] = true;
    }
    f.packs = ins - binds;
    if (f.packs == 0) damaged();
    if (f.packs > 1) for (size_t i = 0; i < f.packs; i++) h.number();
    f.mainOut = size_t(std::find(bound.begin(), bound.end(), false) - bound.begin());
    if (f.mainOut >= f.outs) damaged();
    // Several steps are filters for programs, or a password: no ROM needs the first.
    if (coders > 1 || ins != 1) f.method = Method::Other;
    if (password) f.method = Method::Password;
    return f;
}

Streams readStreams(Bytes &h) {
    Streams s;
    uint64_t packPos = 0;
    std::vector<uint64_t> packSizes;
    std::vector<size_t> inFolder;
    uint64_t type = h.number();

    if (type == kPackInfo) {
        packPos = h.number();
        size_t n = h.count();
        while ((type = h.number()) != kEnd) {
            if (type == kSize) {
                packSizes.clear();
                for (size_t i = 0; i < n; i++) packSizes.push_back(h.number());
            } else if (type == kCrc) digests(h, n);
            else damaged();
        }
        type = h.number();
    }
    if (type == kUnpackInfo) {
        if (h.number() != kFolder) damaged();
        size_t n = h.count();
        if (h.byte() != 0) unsupported();
        size_t pack = 0;
        for (size_t i = 0; i < n; i++) {
            s.folders.push_back(readFolder(h));
            s.folders.back().firstPack = pack;
            pack += s.folders.back().packs;
        }
        if (h.number() != kCodersUnpackSize) damaged();
        for (Folder &f : s.folders) for (size_t i = 0; i < f.outs; i++) {
            uint64_t size = h.number();
            if (i == f.mainOut) f.size = add(size, 0);
        }
        while ((type = h.number()) != kEnd) {
            if (type != kCrc) damaged();
            std::vector<Crc> crcs = digests(h, n);
            for (size_t i = 0; i < n; i++) s.folders[i].crc = crcs[i];
        }
        type = h.number();
    }
    std::vector<uint64_t> starts;
    for (uint64_t size : packSizes) { starts.push_back(packPos); packPos = add(packPos, size); }
    for (Folder &f : s.folders) {
        if (f.firstPack + f.packs > packSizes.size()) damaged();
        f.packPos = starts[f.firstPack];
        f.packSize = packSizes[f.firstPack];
    }

    // The files in each block: one, unless it says otherwise.
    inFolder.assign(s.folders.size(), 1);
    bool sizes = false;
    auto split = [&] {
        for (size_t i = 0; i < s.folders.size(); i++) {
            uint64_t at = 0;
            for (size_t k = 0; k < inFolder[i]; k++) {
                Entry e;
                e.folder = i;
                e.offset = at;
                if (k + 1 < inFolder[i]) e.size = sizes ? h.number() : 0;
                else e.size = s.folders[i].size - at;
                at = add(at, e.size);
                if (at > s.folders[i].size) damaged();
                if (inFolder[i] == 1) { e.hasCrc = s.folders[i].crc.known; e.crc = s.folders[i].crc.value; }
                s.files.push_back(std::move(e));
            }
        }
    };
    if (type == kSubStreams) {
        type = h.number();
        if (type == kNumUnpackStream) {
            uint64_t total = 0;
            for (size_t &n : inFolder) {
                n = h.count();
                total += n;
                if (total > uint64_t(h.left()) * 8 + s.folders.size()) damaged();
            }
            type = h.number();
        }
        if (type == kSize) { sizes = true; split(); type = h.number(); }
        else {
            for (size_t n : inFolder) if (n > 1) damaged();
            split();
        }
        while (type != kEnd) {
            if (type != kCrc) damaged();
            size_t unknown = 0;
            for (const Entry &e : s.files) if (!e.hasCrc) unknown++;
            std::vector<Crc> crcs = digests(h, unknown);
            size_t i = 0;
            for (Entry &e : s.files) if (!e.hasCrc) { e.hasCrc = crcs[i].known; e.crc = crcs[i].value; i++; }
            type = h.number();
        }
        type = h.number();
    } else split();
    if (type != kEnd) damaged();
    return s;
}

/** Packed bytes from the file, a buffer at a time. */
struct Input {
    FILE *f;
    uint64_t left;
    std::vector<uint8_t> buf = std::vector<uint8_t>(1 << 17);
    size_t at = 0, have = 0;

    Input(FILE *file, uint64_t pos, uint64_t size) : f(file), left(size) {
        if (fseeko(f, off_t(pos), SEEK_SET) != 0) damaged();
    }
    /** At least [n] bytes ready (n ≤ the buffer), or damaged. */
    void need(size_t n) {
        if (have - at >= n) return;
        memmove(buf.data(), buf.data() + at, have - at);
        have -= at;
        at = 0;
        size_t want = size_t(std::min<uint64_t>(buf.size() - have, left));
        size_t got = fread(buf.data() + have, 1, want, f);
        have += got;
        left -= got;
        if (have < n) damaged();
    }
    uint8_t byte() { need(1); return buf[at++]; }
};

struct Lzma {
    CLzmaDec d;
    std::vector<uint8_t> window;

    static void *alloc(ISzAllocPtr, size_t n) { return malloc(n); }
    static void release(ISzAllocPtr, void *p) { free(p); }
    static constexpr ISzAlloc mem = {alloc, release};

    /** A window no bigger than what comes out of it. */
    Lzma(const uint8_t *props, uint64_t size) {
        LzmaDec_Construct(&d);
        SRes r = LzmaDec_AllocateProbs(&d, props, LZMA_PROPS_SIZE, &mem);
        if (r == SZ_ERROR_MEM) throw Problem("memory");
        if (r != SZ_OK) unsupported();
        uint64_t n = std::max<uint64_t>(std::min<uint64_t>(d.prop.dicSize, size), 4096);
        try {
            if (n > kMaxWindow) throw Problem("memory");
            window.resize(size_t(n));
        } catch (...) {
            LzmaDec_FreeProbs(&d, &mem);
            throw;
        }
        d.dic = window.data();
        d.dicBufSize = window.size();
        LzmaDec_Init(&d);
    }
    ~Lzma() { LzmaDec_FreeProbs(&d, &mem); }
    Lzma(const Lzma &) = delete;

    /** Up to [n] bytes from [in] ([inSize], how many were taken comes back in it); returns how many came out. */
    size_t decode(const uint8_t *in, size_t &inSize, uint64_t n, const Sink &sink) {
        if (d.dicPos == d.dicBufSize) d.dicPos = 0;
        size_t from = d.dicPos;
        size_t limit = from + size_t(std::min<uint64_t>(n, d.dicBufSize - from));
        SizeT took = inSize;
        ELzmaStatus status;
        if (LzmaDec_DecodeToDic(&d, limit, in, &took, LZMA_FINISH_ANY, &status) != SZ_OK) damaged();
        inSize = took;
        sink(d.dic + from, d.dicPos - from);
        return d.dicPos - from;
    }

    /** Bytes LZMA2 keeps as they are: into the window too, for what comes after to refer to. */
    void stored(const uint8_t *in, size_t n, const Sink &sink) {
        while (n > 0) {
            if (d.dicPos == d.dicBufSize) d.dicPos = 0;
            size_t k = std::min(n, d.dicBufSize - d.dicPos);
            memcpy(d.dic + d.dicPos, in, k);
            sink(in, k);
            d.dicPos += k;
            if (d.checkDicSize == 0 && d.prop.dicSize - d.processedPos <= k) d.checkDicSize = d.prop.dicSize;
            d.processedPos += UInt32(k);
            in += k;
            n -= k;
        }
    }
};

void lzma(Input &in, const Folder &f, uint64_t left, const Sink &sink) {
    if (f.props.size() != LZMA_PROPS_SIZE) unsupported();
    Lzma z(f.props.data(), f.size);
    while (left > 0) {
        if (in.at == in.have && in.left > 0) in.need(1);
        size_t took = in.have - in.at;
        size_t out = z.decode(in.buf.data() + in.at, took, left, sink);
        if (took == 0 && out == 0) damaged();   // cut short
        in.at += took;
        left -= out;
    }
}

void lzma2(Input &in, const Folder &f, uint64_t left, const Sink &sink) {
    if (f.props.size() != 1 || f.props[0] > 40) unsupported();
    uint8_t p = f.props[0];
    uint32_t dict = p == 40 ? 0xFFFFFFFFu : (2u | (p & 1)) << (p / 2 + 11);
    // Room for any lc and lp LZMA2 allows (their sum ≤ 4); each chunk says its own.
    const uint8_t props[LZMA_PROPS_SIZE] = {4, uint8_t(dict), uint8_t(dict >> 8), uint8_t(dict >> 16), uint8_t(dict >> 24)};
    Lzma z(props, f.size);
    bool started = false, haveProps = false, needState = true;
    while (left > 0) {
        uint8_t control = in.byte();
        if (control == 0) damaged();   // the end, too soon
        if (control < 0x80) {
            if (control > 2 || (control == 2 && !started)) damaged();
            size_t n = in.byte() << 8;
            n += in.byte() + 1u;
            if (n > left) n = size_t(left);
            LzmaDec_InitDicAndState(&z.d, control == 1, False);
            started = true;
            in.need(n);
            z.stored(in.buf.data() + in.at, n, sink);
            in.at += n;
            left -= n;
            continue;
        }
        int mode = control >> 5 & 3;   // 0 goes on, 1 resets the state, 2 with new properties, 3 and the window too
        size_t out = size_t(control & 31) << 16;
        out += size_t(in.byte()) << 8;
        out += in.byte() + 1u;
        size_t pack = size_t(in.byte()) << 8;
        pack += in.byte() + 1u;
        if (mode >= 2) {
            uint8_t b = in.byte();
            if (b >= 9 * 5 * 5) damaged();
            uint8_t lc = b % 9, lp = b / 9 % 5;
            if (lc + lp > 4) damaged();
            z.d.prop.lc = lc;
            z.d.prop.lp = lp;
            z.d.prop.pb = b / 45;
            haveProps = true;
        }
        if ((mode != 3 && !started) || !haveProps || (mode == 0 && needState)) damaged();
        started = true;
        needState = false;
        LzmaDec_InitDicAndState(&z.d, mode == 3, mode > 0);
        in.need(pack);
        const uint8_t *from = in.buf.data() + in.at;
        in.at += pack;
        uint64_t want = std::min<uint64_t>(out, left);
        while (want > 0) {
            size_t took = pack;
            size_t got = z.decode(from, took, want, sink);
            if (took == 0 && got == 0) damaged();
            from += took;
            pack -= took;
            want -= got;
            left -= got;
        }
    }
}

}  // namespace

struct Archive::Impl {
    FILE *f = nullptr;
    uint64_t fileSize = 0;
    std::vector<Folder> folders;
    std::vector<Entry> entries;

    ~Impl() { if (f) fclose(f); }

    /** The first [n] bytes of a block. */
    void unpack(const Folder &o, uint64_t n, const Sink &sink) {
        if (o.method == Method::Password) throw Problem("password");
        if (o.method == Method::Other) unsupported();
        if (n > o.size) damaged();
        uint64_t start = add(32, o.packPos);
        if (add(start, o.packSize) > fileSize) damaged();
        Input in(f, start, o.packSize);
        if (o.method == Method::Lzma) lzma(in, o, n, sink);
        else if (o.method == Method::Lzma2) lzma2(in, o, n, sink);
        else while (n > 0) {
            in.need(1);
            size_t k = size_t(std::min<uint64_t>(in.have - in.at, n));
            sink(in.buf.data() + in.at, k);
            in.at += k;
            n -= k;
        }
    }

    std::vector<uint8_t> readHeader() {
        uint8_t start[32];
        if (fread(start, 1, 32, f) != 32 || memcmp(start, "7z\xBC\xAF\x27\x1C", 6) != 0) damaged();
        Bytes b{start + 8, start + 32};
        uint32_t crc = b.u32();
        if (crc32(0, start + 12, 20) != crc) damaged();
        uint64_t offset = b.u32(); offset |= uint64_t(b.u32()) << 32;
        uint64_t size = b.u32(); size |= uint64_t(b.u32()) << 32;
        crc = b.u32();
        if (size == 0) return {};
        if (size > kMaxHeader || add(add(32, offset), size) > fileSize) damaged();
        std::vector<uint8_t> h(size);
        if (fseeko(f, off_t(32 + offset), SEEK_SET) != 0 || fread(h.data(), 1, h.size(), f) != h.size()) damaged();
        if (crc32(0, h.data(), uInt(h.size())) != crc) damaged();
        return h;
    }

    void open(const char *path) {
        f = fopen(path, "rb");
        if (!f || fseeko(f, 0, SEEK_END) != 0) damaged();
        fileSize = uint64_t(ftello(f));
        rewind(f);
        std::vector<uint8_t> h = readHeader();
        // The list of files is packed too, as a rule (more than once is allowed).
        for (int i = 0; !h.empty(); i++) {
            Bytes b{h.data(), h.data() + h.size()};
            uint64_t type = b.number();
            if (type == kHeader) { readFiles(b); return; }
            if (type != kEncodedHeader || i > 3) damaged();
            Streams s = readStreams(b);
            if (s.folders.empty()) return;
            const Folder &o = s.folders[0];
            if (o.size == 0 || o.size > kMaxHeader) damaged();
            std::vector<uint8_t> next;
            unpack(o, o.size, [&](const uint8_t *p, size_t n) { next.insert(next.end(), p, p + n); });
            if (o.crc.known && crc32(0, next.data(), uInt(next.size())) != o.crc.value) damaged();
            h.swap(next);
        }
    }

    void readFiles(Bytes &h) {
        Streams s;
        uint64_t type = h.number();
        if (type == kArchiveProperties) {
            while (h.number() != kEnd) h.take(h.number());
            type = h.number();
        }
        if (type == kAdditionalStreams) unsupported();
        if (type == kMainStreams) { s = readStreams(h); type = h.number(); }
        folders = std::move(s.folders);
        if (type == kEnd) return;
        if (type != kFilesInfo) damaged();
        size_t n = h.count();
        std::vector<std::u16string> names(n);
        std::vector<bool> empty(n);
        while ((type = h.number()) != kEnd) {
            uint64_t size = h.number();
            const uint8_t *p = h.take(size);
            Bytes b{p, p + size};
            if (type == kEmptyStream) empty = b.bits(n);
            else if (type == kNames) {
                if (b.byte() != 0) unsupported();
                for (std::u16string &name : names) for (;;) {
                    const uint8_t *c = b.take(2);
                    char16_t u = char16_t(c[0] | c[1] << 8);
                    if (u == 0) break;
                    name += u;
                }
            }
        }
        // Each file that isn't empty is the next piece of the blocks.
        size_t next = 0;
        for (size_t i = 0; i < n; i++) {
            if (empty[i]) continue;
            if (next == s.files.size()) damaged();
            s.files[next].name = std::move(names[i]);
            next++;
        }
        s.files.resize(next);
        entries = std::move(s.files);
    }
};

Archive::Archive(const char *path) : impl(std::make_unique<Impl>()) {
    try {
        impl->open(path);
    } catch (const std::bad_alloc &) { throw Problem("memory"); }
}
Archive::~Archive() = default;

const std::vector<Entry> &Archive::entries() const { return impl->entries; }

void Archive::extract(const Entry &e, const Sink &sink) {
    try {
        uint64_t skip = e.offset;
        uLong crc = crc32(0, nullptr, 0);
        impl->unpack(impl->folders.at(e.folder), add(e.offset, e.size), [&](const uint8_t *p, size_t n) {
            size_t past = size_t(std::min<uint64_t>(skip, n));
            skip -= past;
            if (n == past) return;
            crc = crc32(crc, p + past, uInt(n - past));
            sink(p + past, n - past);
        });
        if (e.hasCrc && uint32_t(crc) != e.crc) damaged();
    } catch (const std::bad_alloc &) { throw Problem("memory"); }
}

}  // namespace sevenzip

#ifdef __ANDROID__
#include <jni.h>

namespace {

void raise(JNIEnv *env, const char *what) {
    if (env->ExceptionCheck()) return;
    env->ThrowNew(env->FindClass("java/io/IOException"), what);
}

std::string pathOf(JNIEnv *env, jstring s) {
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string v = c ? c : "";
    if (c) env->ReleaseStringUTFChars(s, c);
    return v;
}

}  // namespace

extern "C" {

/** Each file as "<size>/<its path inside>", in the archive's order. */
JNIEXPORT jobjectArray JNICALL Java_app_deckard_data_SevenZip_list(JNIEnv *env, jclass, jstring path) {
    try {
        sevenzip::Archive a(pathOf(env, path).c_str());
        const auto &all = a.entries();
        jobjectArray out = env->NewObjectArray(jsize(all.size()), env->FindClass("java/lang/String"), nullptr);
        for (size_t i = 0; out && i < all.size(); i++) {
            std::u16string s;
            for (char c : std::to_string(all[i].size)) s += char16_t(c);
            s += u'/';
            s += all[i].name;
            jstring j = env->NewString(reinterpret_cast<const jchar *>(s.data()), jsize(s.size()));
            if (!j) return nullptr;
            env->SetObjectArrayElement(out, jsize(i), j);
            env->DeleteLocalRef(j);
        }
        return out;
    } catch (const std::exception &e) { raise(env, e.what()); }
    return nullptr;
}

/** Unpacks file number [index] of [list]'s to [to]. */
JNIEXPORT void JNICALL Java_app_deckard_data_SevenZip_extract(JNIEnv *env, jclass, jstring path, jint index, jstring to) {
    FILE *f = nullptr;
    try {
        sevenzip::Archive a(pathOf(env, path).c_str());
        const auto &e = a.entries().at(size_t(index));
        f = fopen(pathOf(env, to).c_str(), "wb");
        if (!f) throw sevenzip::Problem("space");
        a.extract(e, [&](const uint8_t *p, size_t n) { if (fwrite(p, 1, n, f) != n) throw sevenzip::Problem("space"); });
        int bad = fclose(f);
        f = nullptr;
        if (bad) throw sevenzip::Problem("space");
    } catch (const std::exception &e) {
        if (f) fclose(f);
        raise(env, e.what());
    }
}

/** The same into memory. */
JNIEXPORT jbyteArray JNICALL Java_app_deckard_data_SevenZip_read(JNIEnv *env, jclass, jstring path, jint index) {
    try {
        sevenzip::Archive a(pathOf(env, path).c_str());
        const auto &e = a.entries().at(size_t(index));
        if (e.size > uint64_t(INT32_MAX)) throw sevenzip::Problem("memory");
        jbyteArray out = env->NewByteArray(jsize(e.size));
        if (!out) return nullptr;
        jsize at = 0;
        a.extract(e, [&](const uint8_t *p, size_t n) {
            env->SetByteArrayRegion(out, at, jsize(n), reinterpret_cast<const jbyte *>(p));
            at += jsize(n);
        });
        return out;
    } catch (const std::exception &e) { raise(env, e.what()); }
    return nullptr;
}

}  // extern "C"
#endif
