#!/usr/bin/env bash
# Builds Deckard's built-in libretro cores from source for arm64-v8a and
# copies them to app/src/main/jniLibs/arm64-v8a/ as libcore_<name>.so.
#
#   native/build-cores.sh            clone (if missing) and build all cores
#   native/build-cores.sh fceumm     build one (fceumm, mgba, mesens, melondsds, joey64, ppsspp)
#
# Needs the Android NDK and the SDK's CMake (for mGBA and melonDS DS). Sources go to
# native/cores/ (not in git). Each core keeps its own license (see README).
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

# name  repo (github.com/..., libretro/ if no owner)  commit (pinned; "" = latest)
CORES=(
  "fceumm      libretro-fceumm     fb919fb"
  "mgba        mgba                1cf9aba"
  "mesens      Mesen-S             9e4fdeb"
  "melondsds   Rodrigo14090/melonds-es3  f1bcafeb"
  "joey64      JoeysRetroHandhelds/joey64-core  ad57eeb"
  "ppsspp      hrydgard/ppsspp     cff8ff8"
  "pcsx        pcsx_rearmed        e18c5746"
  "dolphin     dolphin             255dd775"
)

fetch() {  # repo dir commit
  local repo=$1 dir=$2 commit=$3
  [[ "$repo" == */* ]] || repo="libretro/$repo"
  if [ ! -d "$dir/.git" ]; then
    git clone --quiet "https://github.com/$repo.git" "$dir"
  fi
  if [ -n "$commit" ] && ! git -C "$dir" rev-parse --short HEAD | grep -q "^$commit"; then
    git -C "$dir" fetch --quiet --unshallow 2>/dev/null || git -C "$dir" fetch --quiet
    git -C "$dir" checkout --quiet "$commit"
  fi
}

ndk_build() {  # jni dir -> libretro .so path
  "$NDK/ndk-build" -s -C "$1" APP_ABI=$ABI APP_PLATFORM=android-$API -j"$JOBS" >&2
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

build_fceumm() { ndk_build "$SRC/libretro-fceumm/jni"; }
build_mesens() { ndk_build "$SRC/Mesen-S/Libretro/jni"; }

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
  local b="$SRC/melonds-es3/build-android"
  "$CMAKE" -S "$SRC/melonds-es3" -B "$b" -G Ninja -DCMAKE_MAKE_PROGRAM="$(dirname "$CMAKE")/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=$ABI -DANDROID_PLATFORM=$API -DCMAKE_BUILD_TYPE=Release \
    -DENABLE_OPENGL=ON -DOPENGL_PROFILE=OpenGLES32 -DENABLE_COMPUTE_RENDERER=ON -DBUILD_TESTING=OFF >&2
  "$CMAKE" --build "$b" -j"$JOBS" >&2
  find "$b/src/libretro" -maxdepth 1 -name '*_libretro*.so' | head -1
}

mkdir -p "$SRC" "$OUT"
for line in "${CORES[@]}"; do
  read -r name repo commit <<<"$line"
  [ $# -gt 0 ] && [[ " $* " != *" $name "* ]] && continue
  dir="$SRC/${repo##*/}"
  echo "== $name ($repo)"
  fetch "$repo" "$dir" "$commit"
  so="$("build_$name")"
  "$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded -o "$OUT/libcore_$name.so" "$so"
  ls -lh "$OUT/libcore_$name.so" | awk '{print "   " $5 "  " $9}'
done
