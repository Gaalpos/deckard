#pragma once
#include <string>
#include "rc_hash.h"

// Discs in packed files, for RetroAchievements' hash: rcheevos itself reads
// only plain ones (.cue, .iso, .bin).
namespace discs {
/** Fills in the readers: CHD, CSO and PlayStation .pbp for CD systems, RVZ, GCZ and CISO for the GameCube. */
void readers(rc_hash_callbacks_t &callbacks);
/** The game's RetroAchievements hash, or "" when it can't be worked out. */
std::string hash(uint32_t console, const std::string &path);
}
