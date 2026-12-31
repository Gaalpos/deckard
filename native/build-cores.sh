#!/usr/bin/env bash
# Builds Deckard's built-in libretro cores from source for arm64-v8a and
# copies them to app/src/main/jniLibs/arm64-v8a/ as libcore_<name>.so.
#
#   native/build-cores.sh            build all cores (checks out missing submodules)
#   native/build-cores.sh fceumm     build one (fceumm, mgba, mesens, melondsds, joey64, ppsspp, pcsx, dolphin, blastem, pcefast, ngp, wswan, wideds)
#
# Needs the Android NDK and the SDK's CMake (for mGBA and melonDS DS). Each core's source is a
# git submodule under native/cores/ at a pinned commit, and so are the libraries melonDS DS
# would otherwise download while configuring (native/cores/melonds-deps/), so the build
# needs no network (F-Droid builds it this way). Each core keeps its own license (see README).
set -euo pipefail

SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
NDK="${ANDROID_NDK:-$(ls -d "$SDK"/ndk/* | sort -V | tail -1)}"
CMAKE="${CMAKE:-$(ls -d "$SDK"/cmake/* | sort -V | tail -1)/bin/cmake}"
ABI=arm64-v8a
API=30
HERE="$(cd "$(dirname "$0")" && pwd)"
SRC="$HERE/cores"
OUT="$HERE/../app/src/main/jniLibs/$ABI"
JOBS="$(nproc)"

# name  source folder in native/cores/ (a submodule; its commit is pinned in the Deckard repo)
CORES=(
  "fceumm      libretro-fceumm"
  "mgba        mgba"
  "mesens      Mesen-S"
  "melondsds   melonds-es3"
  "joey64      joey64-core"
  "ppsspp      ppsspp"
  "pcsx        pcsx_rearmed"
  "dolphin     dolphin"
  "blastem     blastem"
  "pcefast     beetle-pce-fast"
  "ngp         beetle-ngp"
  "wswan       beetle-wswan"
  "wideds      WideDS"
)

# Checks out a core's submodule (and its own submodules) if it isn't there yet.
fetch() {  # dir
  local rel="native/cores/$(basename "$1")"
  if [ ! -e "$1/.git" ]; then
    git -C "$HERE/.." submodule update --init --recursive "$rel" >&2
  fi
}

ndk_build() {  # jni dir, more settings -> libretro .so path
  "$NDK/ndk-build" -s -C "$1" "${@:2}" APP_ABI=$ABI APP_PLATFORM=android-$API -j"$JOBS" >&2
  echo "$1/../libs/$ABI/libretro.so"
}

# Joey64's N64 core (a Mupen64Plus-Next fork): GLideN64 on OpenGL ES 3, plus
# parallel-RSP and the arm64 dynarec. parallel-RDP is built in but unused (Vulkan).
build_joey64() {
  # Where the game's picture is in the output, for leaving out the black border around it
  git -C "$SRC/joey64-core" apply --check "$HERE/patches/joey64-trim.patch" 2>/dev/null \
    && git -C "$SRC/joey64-core" apply "$HERE/patches/joey64-trim.patch"
  "$NDK/ndk-build" -s -C "$SRC/joey64-core/libretro/jni" APP_ABI=$ABI APP_PLATFORM=android-$API GLES3=1 -j"$JOBS" >&2
  echo "$SRC/joey64-core/libretro/libs/$ABI/libretro.so"
}

# PPSSPP (needs its submodules), plus the assets it reads from <BIOS>/PPSSPP:
# only what the core uses, copied to app/src/main/assets/ppsspp/.
build_ppsspp() {
  git -C "$SRC/ppsspp" submodule update --init --recursive --depth 1 >&2
  # Deckard's settings the libretro core lacks (the standalone app's date and time formats, volumes…)
  git -C "$SRC/ppsspp" apply --check "$HERE/patches/ppsspp-settings.patch" 2>/dev/null \
    && git -C "$SRC/ppsspp" apply "$HERE/patches/ppsspp-settings.patch"
  # CMake with LIBRETRO=ON: the maintained build (libretro/jni's Android.mk lags behind the code).
  local b="$SRC/ppsspp/build-libretro-android"
  "$CMAKE" -S "$SRC/ppsspp" -B "$b" -G Ninja -DCMAKE_MAKE_PROGRAM="$(dirname "$CMAKE")/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=$ABI -DANDROID_PLATFORM=$API -DCMAKE_BUILD_TYPE=Release \
    -DLIBRETRO=ON -DUSING_GLES2=ON -DUSING_EGL=OFF >&2
  "$CMAKE" --build "$b" --target ppsspp_libretro -j"$JOBS" >&2
  local a="$SRC/ppsspp/assets" to="$HERE/../app/src/main/assets/ppsspp"
  rm -rf "$to" && mkdir -p "$to/lang"
  cp -r "$a/flash0" "$a/shaders" "$to/"
  cp "$a"/compat.ini "$a"/compatvr.ini "$a"/knownfuncs.ini "$a"/langregion.ini "$a"/*_atlas.zim "$a"/*_atlas.meta "$to/"
  cp "$a/lang/en_US.ini" "$to/lang/"
  echo "$b/ppsspp_libretro_android.so"
}

# PS1: its own jni build (NEON GPU, the ARM dynarec); HLE BIOS when there's no real one.
build_pcsx() {
  git -C "$SRC/pcsx_rearmed" submodule update --init --recursive --depth 1 >&2
  ndk_build "$SRC/pcsx_rearmed/jni"
}

# GameCube and Wii: libretro's Dolphin, on OpenGL ES 3.2 (its own Android CMake build).
build_dolphin() {
  git -C "$SRC/dolphin" submodule update --init --recursive --depth 1 >&2
  local b="$SRC/dolphin/build-android"
  "$CMAKE" -S "$SRC/dolphin" -B "$b" -G Ninja -DCMAKE_MAKE_PROGRAM="$(dirname "$CMAKE")/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=$ABI -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release -DLIBRETRO=ON >&2
  "$CMAKE" --build "$b" -j"$JOBS" >&2
  # Its Sys folder (game settings, fonts, shaders), copied to <BIOS folder>/dolphin-emu by the player;
  # without the menu themes and the other languages' title lists.
  local to="$HERE/../app/src/main/assets/dolphin"
  rm -rf "$to" && mkdir -p "$to"
  cp -r "$SRC/dolphin/Data/Sys" "$to/"
  rm -rf "$to/Sys/Themes"
  find "$to/Sys" -maxdepth 1 -name 'wiitdb-*.txt' ! -name 'wiitdb-en.txt' -delete
  find "$b" -name 'dolphin_libretro*.so' | head -1
}

# Sega's consoles, from the SG-1000 to the 32X. Its CPU cores are generated by Python scripts while
# building, into one enormous file each (the Mega Drive's has 1.9 million lines), so they compile side by
# side: optimized all together when linking, they'd take one processor and 7 GB of memory for much longer.
build_blastem() {
  # The Mega Drive's usual buttons, the Master System's Pause and saves, and where achievements look
  git -C "$SRC/blastem" apply --check "$HERE/patches/blastem-deckard.patch" 2>/dev/null \
    && git -C "$SRC/blastem" apply "$HERE/patches/blastem-deckard.patch"
  make -C "$SRC/blastem" -f Makefile.libretro platform=android-arm64 ANDROID_API=$API \
    NDK_LLVM="$NDK/toolchains/llvm/prebuilt/linux-x86_64" CORE_ARGS="NEW_CORE=1 NOLTO=1" -j"$JOBS" >&2
  echo "$SRC/blastem/blastem_libretro_android.so"
}

build_fceumm() { ndk_build "$SRC/libretro-fceumm/jni"; }
build_mesens() { ndk_build "$SRC/Mesen-S/Libretro/jni"; }

# PC Engine, Neo Geo Pocket and WonderSwan: libretro's Beetle cores, from Mednafen.
build_pcefast() { ndk_build "$SRC/beetle-pce-fast/jni" APP_CFLAGS=-DUSE_CHEATS; }   # its Android build leaves cheats out
build_ngp() {
  # Its saves handed to the player, instead of a file of its own written only when a game closes
  git -C "$SRC/beetle-ngp" apply --check "$HERE/patches/ngp-saves.patch" 2>/dev/null \
    && git -C "$SRC/beetle-ngp" apply "$HERE/patches/ngp-saves.patch"
  ndk_build "$SRC/beetle-ngp/jni"
}
build_wswan() {
  # Games played with the console upright start that way
  git -C "$SRC/beetle-wswan" apply --check "$HERE/patches/wswan-upright.patch" 2>/dev/null \
    && git -C "$SRC/beetle-wswan" apply "$HERE/patches/wswan-upright.patch"
  ndk_build "$SRC/beetle-wswan/jni"
}

build_mgba() {
  local b="$SRC/mgba/build-android"
  "$CMAKE" -S "$SRC/mgba" -B "$b" -G Ninja -DCMAKE_MAKE_PROGRAM="$(dirname "$CMAKE")/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=$ABI -DANDROID_PLATFORM=$API -DCMAKE_BUILD_TYPE=Release \
    -DBUILD_LIBRETRO=ON -DBUILD_QT=OFF -DBUILD_SDL=OFF -DBUILD_SHARED=OFF -DBUILD_STATIC=OFF \
    -DBUILD_GL=OFF -DBUILD_GLES2=OFF -DBUILD_GLES3=OFF -DSKIP_LIBRARY=ON -DUSE_DEBUGGERS=OFF \
    -DUSE_FFMPEG=OFF -DUSE_ZLIB=OFF -DUSE_MINIZIP=OFF -DUSE_PNG=OFF -DUSE_LIBZIP=OFF \
    -DUSE_SQLITE3=OFF -DUSE_ELF=OFF -DUSE_LUA=OFF -DUSE_JSON_C=OFF -DUSE_FREETYPE=OFF \
    -DUSE_LZMA=OFF -DUSE_DISCORD_RPC=OFF -DUSE_EDITLINE=OFF -DUSE_EPOXY=OFF >&2
  "$CMAKE" --build "$b" --target mgba_libretro -j"$JOBS" >&2
  echo "$b/mgba_libretro.so"
}

# Software rendering (no OpenGL on Android); the JIT stays on. melonDS and
# its other dependencies are fetched by CMake at configure time.
# melonDS DS with OpenGL ES 3 rendering (melonDS ES3, same 1.4.0 base): the
# software renderer stays the default; OpenGL (Classic or Compute) scales the
# 3D up to 8x. Its GL calls come through the player's get_proc_address.
build_melondsds() {
  local b="$SRC/melonds-es3/build-android" d="$SRC/melonds-deps" dep deps=()
  # Textures swirling on the ground with "Improved Polygon Splitting" (Animal Crossing)
  git -C "$SRC/melonds-es3" apply --check "$HERE/patches/melondsds-texcoords.patch" 2>/dev/null \
    && git -C "$SRC/melonds-es3" apply "$HERE/patches/melondsds-texcoords.patch"
  for dep in libretro-common embed-binaries glm libslirp pntr fmt yamc span-lite date zlib; do
    [ -e "$d/$dep/.git" ] || git -C "$HERE/.." submodule update --init "native/cores/melonds-deps/$dep" >&2
    # FetchContent reads FETCHCONTENT_SOURCE_DIR_<NAME> with the hyphen kept (SPAN-LITE);
    # melonDS DS's own check uses an underscore (SPAN_LITE). Set both.
    local v="${dep^^}"; deps+=("-DFETCHCONTENT_SOURCE_DIR_$v=$d/$dep" "-DFETCHCONTENT_SOURCE_DIR_${v//-/_}=$d/$dep")
  done
  "$CMAKE" -S "$SRC/melonds-es3" -B "$b" -G Ninja -DCMAKE_MAKE_PROGRAM="$(dirname "$CMAKE")/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=$ABI -DANDROID_PLATFORM=$API -DCMAKE_BUILD_TYPE=Release \
    -DENABLE_OPENGL=ON -DOPENGL_PROFILE=OpenGLES32 -DENABLE_COMPUTE_RENDERER=ON -DBUILD_TESTING=OFF \
    -DFETCHCONTENT_FULLY_DISCONNECTED=ON "${deps[@]}" -DCMAKE_MODULE_PATH="$d/embed-binaries/cmake" >&2
  "$CMAKE" --build "$b" -j"$JOBS" >&2
  find "$b/src/libretro" -maxdepth 1 -name '*_libretro*.so' | head -1
}

# Nintendo DS on one screen in true 16:9 (Gaalpos's melonDS fork), on OpenGL ES 3.2.
# No submodules and nothing downloaded.
build_wideds() {
  local b="$SRC/WideDS/build-android"
  "$CMAKE" -S "$SRC/WideDS" -B "$b" -G Ninja -DCMAKE_MAKE_PROGRAM="$(dirname "$CMAKE")/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=$ABI -DANDROID_PLATFORM=$API -DCMAKE_BUILD_TYPE=Release \
    -DBUILD_QT_SDL=OFF -DENABLE_GDBSTUB=OFF -DBUILD_LIBRETRO=ON >&2
  "$CMAKE" --build "$b" --target wideds_libretro -j"$JOBS" >&2
  find "$b" -maxdepth 1 -name 'wideds_libretro*.so' | head -1
}

mkdir -p "$SRC" "$OUT"
for line in "${CORES[@]}"; do
  read -r name repo <<<"$line"
  [ $# -gt 0 ] && [[ " $* " != *" $name "* ]] && continue
  dir="$SRC/$repo"
  echo "== $name ($repo)"
  fetch "$dir"
  so="$("build_$name")"
  "$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded -o "$OUT/libcore_$name.so" "$so"
  ls -lh "$OUT/libcore_$name.so" | awk '{print "   " $5 "  " $9}'
done
