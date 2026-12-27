cmake_minimum_required(VERSION 3.22)
project(deckard_player C CXX)

# rcheevos (RetroAchievements' client library, MIT), vendored unmodified.
file(GLOB RCHEEVOS_SOURCES
    rcheevos/src/*.c
    rcheevos/src/rapi/*.c
    rcheevos/src/rcheevos/*.c
    rcheevos/src/rhash/*.c)
add_library(rcheevos STATIC ${RCHEEVOS_SOURCES})
target_include_directories(rcheevos PUBLIC rcheevos/include PRIVATE rcheevos/src ${CMAKE_CURRENT_SOURCE_DIR})
target_compile_definitions(rcheevos PUBLIC RC_CLIENT_SUPPORTS_HASH RC_STATIC)
target_compile_options(rcheevos PRIVATE -O2 -w)

# libchdr (BSD) with its decoders, for the hash of games in .chd (and zstd for .rvz); see libchdr/VERSION.
add_library(chdr STATIC libchdr/unity.c)
target_include_directories(chdr PUBLIC libchdr/include libchdr/deps/zstd-1.5.7
    PRIVATE libchdr libchdr/deps/lzma-26.02/include libchdr/deps/miniz-3.1.2)
target_compile_definitions(chdr PRIVATE WANT_RAW_DATA_SECTOR=1 WANT_SUBCODE=0 VERIFY_BLOCK_CRC=1 LOWRAM_MAP=0)
target_compile_options(chdr PRIVATE -O2 -w)

# The built-in player's libretro frontend. The cores themselves are built
# separately (native/build-cores.sh) and shipped as jniLibs.
add_library(deckard_player SHARED player.cpp achievements.cpp discs.cpp sevenzip.cpp)
target_compile_features(deckard_player PRIVATE cxx_std_17)
target_compile_options(deckard_player PRIVATE -O2 -Wall)
target_include_directories(deckard_player PRIVATE rcheevos/src ${CMAKE_CURRENT_SOURCE_DIR}
    libchdr/deps/lzma-26.02/include)
target_link_libraries(deckard_player rcheevos chdr z GLESv3 EGL aaudio log dl)
