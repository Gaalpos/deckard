// See discs.h. Two ways in, as rcheevos asks for them: 2048-byte sectors of a
// CD's or UMD's game track, and a GameCube disc as one long file.

#include "discs.h"

#include <strings.h>
#include <zlib.h>

#include <algorithm>
#include <cstdio>
#include <cstring>
#include <memory>
#include <vector>

#include "libchdr/chd.h"
#include "zstd.h"

namespace {

using Bytes = std::vector<uint8_t>;

uint32_t le32(const uint8_t *p) { return p[0] | p[1] << 8 | p[2] << 16 | uint32_t(p[3]) << 24; }
uint64_t le64(const uint8_t *p) { return le32(p) | uint64_t(le32(p + 4)) << 32; }
uint32_t be32(const uint8_t *p) { return uint32_t(p[0]) << 24 | p[1] << 16 | p[2] << 8 | p[3]; }
uint64_t be64(const uint8_t *p) { return uint64_t(be32(p)) << 32 | be32(p + 4); }

struct File {
    FILE *f = nullptr;
    explicit File(const char *path) : f(fopen(path, "rb")) {}
    ~File() { if (f) fclose(f); }
    File(const File &) = delete;
    bool at(uint64_t offset, void *to, size_t n) const {
        return f && fseeko(f, off_t(offset), SEEK_SET) == 0 && fread(to, 1, n, f) == n;
    }
};

/** Unpacks deflate data; [bits] < 0: without zlib's header. */
bool inflateTo(const Bytes &in, uint8_t *out, size_t n, int bits, size_t *got = nullptr) {
    z_stream z{};
    if (inflateInit2(&z, bits) != Z_OK) return false;
    z.next_in = const_cast<uint8_t *>(in.data());
    z.avail_in = uInt(in.size());
    z.next_out = out;
    z.avail_out = uInt(n);
    int r = inflate(&z, Z_FINISH);
    size_t done = n - z.avail_out;
    inflateEnd(&z);
    if (got) *got = done;
    return r == Z_STREAM_END || done == n;
}

/** A file kept as equal blocks, each packed on its own; the last one read stays in memory. */
struct Blocks {
    uint64_t size = 0;
    uint32_t blockSize = 0;
    virtual ~Blocks() = default;
    size_t read(uint64_t offset, uint8_t *to, size_t n) {
        size_t done = 0;
        while (done < n && offset < size) {
            uint64_t b = offset / blockSize;
            if (b != have) {
                block.assign(blockSize, 0);
                if (!load(b, block)) { have = UINT64_MAX; break; }
                have = b;
            }
            size_t in = size_t(offset % blockSize);
            size_t part = size_t(std::min<uint64_t>({n - done, blockSize - in, size - offset}));
            memcpy(to + done, block.data() + in, part);
            done += part;
            offset += part;
        }
        return done;
    }

protected:
    virtual bool load(uint64_t index, Bytes &out) = 0;

private:
    Bytes block;
    uint64_t have = UINT64_MAX;
};

constexpr uint32_t MAX_BLOCK = 16 << 20;

// ---- discs read by sector ----

/** 2048 bytes of data in every sector of a CD's track. */
struct Sectors {
    std::unique_ptr<Blocks> from;
    uint32_t stride = 2048;     // from one sector to the next
    uint32_t first = 0;         // sectors before the track's data
    bool raw = false;           // whole 2352-byte sectors, headers and all
    size_t read(uint32_t sector, uint8_t *to, size_t n) const {
        size_t done = 0;
        for (; done < n; sector++) {
            uint64_t at = uint64_t(first + sector) * stride;
            uint32_t skip = 0;
            if (raw) {
                uint8_t mode = 0;
                if (from->read(at + 15, &mode, 1) != 1) break;
                skip = mode == 2 ? 24 : 16;
            }
            size_t part = std::min<size_t>(2048, n - done);
            size_t got = from->read(at + skip, to + done, part);
            done += got;
            if (got < part) break;
        }
        return done;
    }
};

struct ChdBlocks : Blocks {
    chd_file *chd = nullptr;
    ~ChdBlocks() override { if (chd) chd_close(chd); }
    bool load(uint64_t i, Bytes &out) override { return chd_read(chd, uint32_t(i), out.data()) == CHDERR_NONE; }
};

/** [data]: the first track with data, which on a PC Engine CD is the second; else the first track, if it has any. */
std::unique_ptr<Sectors> openChd(const char *path, bool data) {
    auto b = std::make_unique<ChdBlocks>();
    if (chd_open(path, CHD_OPEN_READ, nullptr, &b->chd) != CHDERR_NONE) return nullptr;
    const chd_header *h = chd_get_header(b->chd);
    if (!h || !h->hunkbytes || h->hunkbytes > MAX_BLOCK) return nullptr;
    b->blockSize = h->hunkbytes;
    b->size = uint64_t(h->totalhunks) * h->hunkbytes;

    auto s = std::make_unique<Sectors>();
    uint32_t start = 0;   // where the track begins in the file
    for (uint32_t i = 0; ; i++) {
        char meta[256] = {0}, type[32] = {0}, pregapType[32] = {0};
        int track = 0, frames = 0, pregap = 0;
        uint32_t len = 0;
        if (chd_get_metadata(b->chd, CDROM_TRACK_METADATA2_TAG, i, meta, sizeof meta - 1, &len, nullptr, nullptr) == CHDERR_NONE)
            sscanf(meta, "TRACK:%d TYPE:%31s SUBTYPE:%*s FRAMES:%d PREGAP:%d PGTYPE:%31s", &track, type, &frames, &pregap, pregapType);
        else if (chd_get_metadata(b->chd, CDROM_TRACK_METADATA_TAG, i, meta, sizeof meta - 1, &len, nullptr, nullptr) == CHDERR_NONE)
            sscanf(meta, "TRACK:%d TYPE:%31s SUBTYPE:%*s FRAMES:%d", &track, type, &frames);
        if (!type[0]) {
            if (i > 0) return nullptr;   // all of them music
            break;                       // a DVD's (chdman createdvd): plain sectors
        }
        if (strcmp(type, "AUDIO") == 0) {
            if (!data || frames < 0) return nullptr;
            start += (uint32_t(frames) + 3) / 4 * 4;   // each track is filled up to a multiple of four
            continue;
        }
        s->stride = 2352 + 96;   // a CD's frames, always at full size
        s->raw = strstr(type, "RAW") != nullptr;
        s->first = start + (pregapType[0] == 'V' ? uint32_t(std::max(pregap, 0)) : 0);   // the gap is in the file
        break;
    }
    s->from = std::move(b);
    return s;
}

struct CsoBlocks : Blocks {
    File file;
    std::vector<uint32_t> index;
    int align = 0;
    explicit CsoBlocks(const char *path) : file(path) {}
    bool open() {
        uint8_t h[24];
        if (!file.at(0, h, sizeof h) || memcmp(h, "CISO", 4) != 0 || h[20] > 1) return false;
        size = le64(h + 8);
        blockSize = le32(h + 16);
        align = h[21];
        if (!blockSize || blockSize > MAX_BLOCK || align > 31 || size / blockSize > (1u << 24)) return false;
        size_t n = size_t((size + blockSize - 1) / blockSize) + 1;
        Bytes raw(n * 4);
        if (!file.at(24, raw.data(), raw.size())) return false;
        index.resize(n);
        for (size_t i = 0; i < n; i++) index[i] = le32(&raw[i * 4]);
        return true;
    }
    bool load(uint64_t i, Bytes &out) override {
        if (i + 1 >= index.size()) return false;
        uint64_t from = uint64_t(index[i] & 0x7FFFFFFF) << align, to = uint64_t(index[i + 1] & 0x7FFFFFFF) << align;
        if (index[i] >> 31) return file.at(from, out.data(), size_t(std::min<uint64_t>(blockSize, size - i * blockSize)));
        if (to <= from || to - from > 2 * uint64_t(blockSize) + 4096) return false;
        Bytes in(size_t(to - from));
        // The last block's end can be past the file's (alignment).
        if (fseeko(file.f, off_t(from), SEEK_SET) != 0) return false;
        in.resize(fread(in.data(), 1, in.size(), file.f));
        return inflateTo(in, out.data(), size_t(std::min<uint64_t>(blockSize, size - i * blockSize)), -15);
    }
};

/** A PlayStation game made for the PSP: 16 sectors to a block, deflated. Of several discs, the first. */
struct PbpBlocks : Blocks {
    File file;
    std::vector<std::pair<uint64_t, uint32_t>> index;
    explicit PbpBlocks(const char *path) : file(path) {}
    bool open() {
        uint8_t h[0x28], sig[12] = {0}, w[4];
        if (!file.at(0, h, sizeof h) || memcmp(h, "\0PBP", 4) != 0) return false;
        uint64_t image = le32(h + 0x24);
        if (!file.at(image, sig, 10)) return false;
        if (memcmp(sig, "PSTITLEIMG", 10) == 0) {
            if (!file.at(image + 0x200, w, 4) || le32(w) == 0) return false;
            image += le32(w);
            if (!file.at(image, sig, 10)) return false;
        }
        if (memcmp(sig, "PSISOIMG00", 10) != 0) return false;
        blockSize = 16 * 2352;
        Bytes raw(0x100000 - 0x4000);
        if (!file.at(image + 0x4000, raw.data(), raw.size())) return false;
        for (size_t i = 0; i + 32 <= raw.size(); i += 32) {
            uint32_t n = le32(&raw[i + 4]);
            if (n == 0) break;
            if (n > blockSize) n &= 0xFFFF;
            index.emplace_back(image + 0x100000 + le32(&raw[i]), n);
        }
        size = uint64_t(index.size()) * blockSize;
        return size > 0;
    }
    bool load(uint64_t i, Bytes &out) override {
        if (i >= index.size()) return false;
        auto [at, n] = index[size_t(i)];
        if (n == blockSize) return file.at(at, out.data(), n);
        Bytes in(n);
        return file.at(at, in.data(), n) && inflateTo(in, out.data(), out.size(), -15);
    }
};

bool hasExt(const char *path, const char *ext) {
    const char *dot = strrchr(path, '.');
    return dot && strcasecmp(dot + 1, ext) == 0;
}

std::unique_ptr<Sectors> openPacked(const char *path, bool data) {
    if (hasExt(path, "chd")) return openChd(path, data);
    auto s = std::make_unique<Sectors>();
    if (hasExt(path, "cso")) {
        auto b = std::make_unique<CsoBlocks>(path);
        if (!b->open()) return nullptr;
        s->from = std::move(b);
        return s;
    }
    auto b = std::make_unique<PbpBlocks>(path);
    if (!b->open()) return nullptr;
    s->from = std::move(b);
    s->stride = 2352;
    s->raw = true;
    return s;
}

rc_hash_cdreader_t plainDiscs{};

struct Track {
    std::unique_ptr<Sectors> packed;
    void *plain = nullptr;
};

void *openTrack(const char *path, uint32_t track, const rc_hash_iterator_t *it) {
    auto t = std::make_unique<Track>();
    if (hasExt(path, "chd") || hasExt(path, "cso") || hasExt(path, "pbp")) {
        // Every system Deckard plays keeps its game in the first track, or (PC Engine CD) in the first with data.
        if (track != 1 && track != RC_HASH_CDTRACK_FIRST_DATA) return nullptr;
        t->packed = openPacked(path, track == RC_HASH_CDTRACK_FIRST_DATA);
        if (!t->packed) return nullptr;
    } else if (!it || !(t->plain = plainDiscs.open_track_iterator(path, track, it))) return nullptr;
    return t.release();
}

size_t readSector(void *h, uint32_t sector, void *to, size_t n) {
    auto *t = static_cast<Track *>(h);
    if (!t) return 0;
    return t->packed ? t->packed->read(sector, static_cast<uint8_t *>(to), n) : plainDiscs.read_sector(t->plain, sector, to, n);
}

void closeTrack(void *h) {
    auto *t = static_cast<Track *>(h);
    if (t && t->plain) plainDiscs.close_track(t->plain);
    delete t;
}

uint32_t firstSector(void *h) {
    auto *t = static_cast<Track *>(h);
    return t && t->plain ? plainDiscs.first_track_sector(t->plain) : 0;
}

// ---- GameCube discs, read as one file ----

struct GczBlocks : Blocks {
    File file;
    std::vector<uint64_t> index;
    uint64_t base = 0, packed = 0;
    explicit GczBlocks(const char *path) : file(path) {}
    bool open() {
        uint8_t h[32];
        if (!file.at(0, h, sizeof h) || le32(h) != 0xB10BC001) return false;
        packed = le64(h + 8);
        size = le64(h + 16);
        blockSize = le32(h + 24);
        uint32_t n = le32(h + 28);
        if (!blockSize || blockSize > MAX_BLOCK || !n || n > (1u << 24)) return false;
        Bytes raw(size_t(n) * 8);
        if (!file.at(32, raw.data(), raw.size())) return false;
        index.resize(n);
        for (size_t i = 0; i < n; i++) index[i] = le64(&raw[i * 8]);
        base = 32 + uint64_t(n) * 12;   // the blocks' places, then their checksums
        return true;
    }
    bool load(uint64_t i, Bytes &out) override {
        if (i >= index.size()) return false;
        constexpr uint64_t PLAIN = uint64_t(1) << 63;
        uint64_t from = index[i] & ~PLAIN, to = i + 1 < index.size() ? index[i + 1] & ~PLAIN : packed;
        if (to <= from || to - from > 2 * uint64_t(blockSize)) return false;
        Bytes in(size_t(to - from));
        if (!file.at(base + from, in.data(), in.size())) return false;
        if (index[i] & PLAIN) { memcpy(out.data(), in.data(), std::min(in.size(), out.size())); return true; }
        return inflateTo(in, out.data(), out.size(), 15);
    }
};

/** A GameCube .ciso: a map of the blocks that are there; the rest are empty. */
struct CisoBlocks : Blocks {
    File file;
    std::vector<uint32_t> index;
    explicit CisoBlocks(const char *path) : file(path) {}
    bool open() {
        Bytes h(0x8000);
        if (!file.at(0, h.data(), h.size()) || memcmp(h.data(), "CISO", 4) != 0) return false;
        blockSize = le32(&h[4]);
        if (!blockSize || blockSize > (64u << 20)) return false;
        uint32_t next = 0;
        for (size_t i = 8; i < h.size(); i++) index.push_back(h[i] ? next++ : UINT32_MAX);
        size = uint64_t(index.size()) * blockSize;
        return next > 0;
    }
    bool load(uint64_t i, Bytes &out) override {
        if (i >= index.size()) return false;
        if (index[i] == UINT32_MAX) return true;
        if (fseeko(file.f, off_t(0x8000 + uint64_t(index[i]) * blockSize), SEEK_SET) != 0) return false;
        return fread(out.data(), 1, out.size(), file.f) > 0;   // the last one can be cut short
    }
};

/** Dolphin's .rvz, with Zstandard (what Dolphin makes unless told otherwise) or nothing. */
struct RvzBlocks : Blocks {
    struct Run { uint64_t from, to; uint32_t group, groups; };
    struct Group { uint64_t at; uint32_t size, packed; bool zstd; };
    File file;
    bool zstd = false;
    uint8_t head[0x80]{};
    std::vector<Run> runs;
    std::vector<Group> groups;
    explicit RvzBlocks(const char *path) : file(path) {}

    static bool unzstd(const Bytes &in, Bytes &out) {
        size_t r = ZSTD_decompress(out.data(), out.size(), in.data(), in.size());
        if (ZSTD_isError(r)) return false;
        out.resize(r);
        return true;
    }
    bool table(uint64_t at, uint32_t stored, size_t full, Bytes &out) {
        if (stored > MAX_BLOCK || full > 4 * size_t(MAX_BLOCK)) return false;
        Bytes in(stored);
        if (!file.at(at, in.data(), in.size())) return false;
        if (!zstd) { out = std::move(in); return out.size() >= full; }
        out.resize(full);
        return unzstd(in, out) && out.size() == full;
    }
    bool open() {
        uint8_t h1[0x48], h2[0xDC];
        if (!file.at(0, h1, sizeof h1) || memcmp(h1, "RVZ\1", 4) != 0 || be32(h1 + 12) < sizeof h2) return false;
        if (!file.at(sizeof h1, h2, sizeof h2)) return false;
        uint32_t method = be32(h2 + 4);
        if (be32(h2) != 1 || (method != 0 && method != 5)) return false;   // the GameCube's only
        zstd = method == 5;
        size = be64(h1 + 0x24);
        blockSize = be32(h2 + 12);
        if (blockSize < 0x8000 || blockSize > MAX_BLOCK || blockSize % 0x8000) return false;
        memcpy(head, h2 + 16, sizeof head);
        uint32_t nRuns = be32(h2 + 0xB4), nGroups = be32(h2 + 0xC4);
        if (nRuns > 4096 || nGroups > (1u << 22)) return false;
        Bytes t;
        if (!table(be64(h2 + 0xB8), be32(h2 + 0xC0), size_t(nRuns) * 24, t)) return false;
        for (size_t i = 0; i < nRuns; i++) {
            const uint8_t *p = &t[i * 24];
            uint64_t from = be64(p), len = be64(p + 8), extra = from % 0x8000;
            runs.push_back({from - extra, from + len, be32(p + 16), be32(p + 20)});
        }
        if (!table(be64(h2 + 0xC8), be32(h2 + 0xD0), size_t(nGroups) * 12, t)) return false;
        for (size_t i = 0; i < nGroups; i++) {
            const uint8_t *p = &t[i * 12];
            uint32_t n = be32(p + 4);
            groups.push_back({uint64_t(be32(p)) << 2, n & 0x7FFFFFFF, be32(p + 8), (n >> 31) != 0});
        }
        return true;
    }
    bool load(uint64_t i, Bytes &out) override {
        uint64_t at = i * blockSize;
        for (const Run &r : runs) {
            // A run's groups start where it does, which is a whole block on a GameCube disc.
            if (at < r.from || at >= r.to || (at - r.from) % blockSize) continue;
            uint64_t g = (at - r.from) / blockSize;
            if (g >= r.groups || r.group + g >= groups.size()) return false;
            if (!group(groups[size_t(r.group + g)], out)) return false;
            if (i == 0) memcpy(out.data(), head, sizeof head);
            return true;
        }
        return false;
    }
    bool group(const Group &g, Bytes &out) const {
        if (g.size == 0) return true;   // all zeros
        if (g.size > 2 * MAX_BLOCK || g.packed > 2 * MAX_BLOCK) return false;
        Bytes in(g.size);
        if (!file.at(g.at, in.data(), in.size())) return false;
        if (g.zstd) {
            Bytes full(g.packed ? g.packed : out.size());
            if (!unzstd(in, full)) return false;
            in = std::move(full);
        }
        if (!g.packed) { memcpy(out.data(), in.data(), std::min(in.size(), out.size())); return true; }
        // Runs of data, and of the disc's padding kept as the seed that makes it. The padding is
        // never part of a game's hash, so it stays zero here.
        size_t from = 0, to = 0;
        while (from + 4 <= in.size() && to < out.size()) {
            uint32_t n = be32(&in[from]);
            from += 4;
            bool padding = n >> 31;
            n &= 0x7FFFFFFF;
            if (n > out.size() - to) return false;
            if (padding) from += 17 * 4;
            else {
                if (n > in.size() - from) return false;
                memcpy(&out[to], &in[from], n);
                from += n;
            }
            to += n;
        }
        return true;
    }
};

struct Stream {
    FILE *plain = nullptr;
    std::unique_ptr<Blocks> packed;
    int64_t at = 0;
    ~Stream() { if (plain) fclose(plain); }
};

template <typename T>
std::unique_ptr<Blocks> opened(const char *path) {
    auto b = std::make_unique<T>(path);
    if (!b->open()) return nullptr;
    return b;
}

void *openFile(const char *path) {
    auto s = std::make_unique<Stream>();
    uint8_t magic[4] = {0};
    {
        File f(path);
        if (!f.f) return nullptr;
        f.at(0, magic, 4);
    }
    // By what they hold, for the names that say so; everything else is read as it is.
    if (hasExt(path, "rvz") && memcmp(magic, "RVZ\1", 4) == 0) s->packed = opened<RvzBlocks>(path);
    else if (hasExt(path, "gcz")) s->packed = opened<GczBlocks>(path);
    else if (hasExt(path, "ciso")) s->packed = opened<CisoBlocks>(path);
    if (!s->packed && !(s->plain = fopen(path, "rb"))) return nullptr;
    return s.release();
}

void seekFile(void *h, int64_t offset, int origin) {
    auto *s = static_cast<Stream *>(h);
    if (s->plain) { fseeko(s->plain, off_t(offset), origin); return; }
    s->at = origin == SEEK_SET ? offset : origin == SEEK_CUR ? s->at + offset : int64_t(s->packed->size) + offset;
}

int64_t tellFile(void *h) {
    auto *s = static_cast<Stream *>(h);
    return s->plain ? int64_t(ftello(s->plain)) : s->at;
}

size_t readFile(void *h, void *to, size_t n) {
    auto *s = static_cast<Stream *>(h);
    size_t got = 0;
    if (s->plain) got = fread(to, 1, n, s->plain);
    else if (s->at >= 0) {
        got = s->packed->read(uint64_t(s->at), static_cast<uint8_t *>(to), n);
        s->at += int64_t(got);
    }
    // rcheevos doesn't look at how much came: from a cut-off file it would take what was in its
    // buffer for sizes, and hash gigabytes of nothing.
    if (got < n) memset(static_cast<uint8_t *>(to) + got, 0, n - got);
    return got;
}

void closeFile(void *h) { delete static_cast<Stream *>(h); }

}  // namespace

namespace discs {

void readers(rc_hash_callbacks_t &c) {
    static const bool once = [] { rc_hash_get_default_cdreader(&plainDiscs); return true; }();
    (void)once;
    c.filereader = {openFile, seekFile, tellFile, readFile, closeFile};
    c.cdreader = plainDiscs;
    // rc_client takes the readers only with this one set; the one with the iterator is what it calls.
    c.cdreader.open_track = [](const char *path, uint32_t track) { return openTrack(path, track, nullptr); };
    c.cdreader.open_track_iterator = openTrack;
    c.cdreader.read_sector = readSector;
    c.cdreader.close_track = closeTrack;
    c.cdreader.first_track_sector = firstSector;
}

std::string hash(uint32_t console, const std::string &path) {
    rc_hash_iterator_t it;
    rc_hash_initialize_iterator(&it, path.c_str(), nullptr, 0);
    readers(it.callbacks);
    char h[33] = {0};
    int ok = rc_hash_generate(h, console, &it);
    rc_hash_destroy_iterator(&it);
    return ok ? h : "";
}

}  // namespace discs
