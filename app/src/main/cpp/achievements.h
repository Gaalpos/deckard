// RetroAchievements in the built-in player, through rcheevos' rc_client.
// player.cpp calls these with coreLock held; everything runs on the GL
// thread except start() (the loading thread, also under coreLock).
#pragma once

#include <cstddef>
#include <cstdint>
#include <string>

#include "libretro.h"

namespace ach {

/** Hooks into the core: how to reach its memory. */
struct CoreMemory {
    void *(*data)(unsigned id);
    size_t (*size)(unsigned id);
};

/** The core's RETRO_ENVIRONMENT_SET_MEMORY_MAPS (copied). */
void setMemoryMaps(const retro_memory_map *maps);

/** Forgets the memory maps (a new core is loading). */
void clearMemoryMaps();

/**
 * Signs in with [token] and loads the game's achievements. [rom] is the
 * game's file (and [data] its bytes when the core read them) for the hash.
 */
void start(const CoreMemory &mem, const std::string &user, const std::string &token, bool hardcore,
           uint32_t consoleId, const std::string &rom, const uint8_t *data, size_t size);

/** Delivers finished server requests. Call every displayed frame, paused or not. */
void pump();

/** After each core frame. */
void frame();

/** While the game is paused (keeps rich presence pings going). */
void idle();

void reset();
void stop();

bool active();
bool hardcore();
void leaveHardcore();

/** Achievement progress to keep next to a save state, and to restore with it. */
bool saveProgress(const std::string &path);
void loadProgress(const std::string &path);

/** A server request finished (any thread). [status] < 0: no answer. */
void response(int id, const char *body, size_t len, int status);

/**
 * The game's achievements as JSON: [{id, title, description, badge, locked,
 * points, unlocked, progress, percent}…]; "[]" without a game.
 */
std::string listJson();

/** "rcheevos/x.y" for the User-Agent. */
std::string userAgentClause();

}  // namespace ach
