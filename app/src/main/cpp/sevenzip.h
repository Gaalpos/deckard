#pragma once
#include <cstdint>
#include <functional>
#include <memory>
#include <stdexcept>
#include <string>
#include <vector>

// Reads .7z archives (LZMA, LZMA2 and stored, which is what 7-Zip makes of a ROM),
// with libchdr's copy of the LZMA SDK's decoder.
namespace sevenzip {

/** What's wrong with an archive; what() is one of GameArchive.kt's words: "damaged", "unsupported", "password", "memory", "space". */
struct Problem : std::runtime_error {
    using std::runtime_error::runtime_error;
};

struct Entry {
    std::u16string name;
    uint64_t size = 0;
    bool hasCrc = false;
    uint32_t crc = 0;
    size_t folder = 0;     // the packed block it's in
    uint64_t offset = 0;   // and where it starts, unpacked
};

class Archive {
public:
    /** Throws Problem. */
    explicit Archive(const char *path);
    ~Archive();
    /** The files with something in them (no folders). */
    const std::vector<Entry> &entries() const;
    /** Unpacks one, piece by piece; throws Problem, also when what came out isn't what went in (its CRC). */
    void extract(const Entry &e, const std::function<void(const uint8_t *, size_t)> &sink);

private:
    struct Impl;
    std::unique_ptr<Impl> impl;
};

}  // namespace sevenzip
