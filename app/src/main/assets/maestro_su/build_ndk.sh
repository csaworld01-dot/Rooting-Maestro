#!/usr/bin/env bash
set -euo pipefail

# Builds standalone maestro-su / maestrod multi-call binaries for all four Android ABIs
# (arm64-v8a, armeabi-v7a, x86_64, x86) using NDK Clang targeting API 24+ (Android 7.0/7.1.2+).
# Usage: ANDROID_NDK_HOME=/path/to/ndk ./build_ndk.sh

NDK="${ANDROID_NDK_HOME:-${NDK_HOME:-}}"
if [ -z "$NDK" ]; then
  echo "ERROR: Set ANDROID_NDK_HOME to your Android NDK path." >&2
  exit 1
fi

HOST_OS="$(uname -s | tr '[:upper:]' '[:lower:]')"
HOST_ARCH="$(uname -m)"
case "$HOST_OS" in
  linux*) HOST_TAG="linux-x86_64" ;;
  darwin*)
    if [ "$HOST_ARCH" = "arm64" ] && [ -d "$NDK/toolchains/llvm/prebuilt/darwin-arm64/bin" ]; then
      HOST_TAG="darwin-arm64"
    else
      HOST_TAG="darwin-x86_64"
    fi
    ;;
  *) HOST_TAG="linux-x86_64" ;;
esac

TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/$HOST_TAG/bin"
if [ ! -d "$TOOLCHAIN" ]; then
  echo "ERROR: Toolchain not found at $TOOLCHAIN" >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
OUT_DIR="$SCRIPT_DIR/out"
API_LEVEL="${ANDROID_API_LEVEL:-24}"
mkdir -p "$OUT_DIR"
rm -f "$OUT_DIR"/maestro-su-* "$OUT_DIR"/SHA256SUMS.txt

build_abi() {
  local abi="$1"
  local compiler="$2"
  local cc_path="$TOOLCHAIN/$compiler"
  if [ ! -x "$cc_path" ]; then
    echo "ERROR: Missing NDK compiler for $abi at $cc_path" >&2
    exit 1
  fi
  echo "Building maestro-su ($abi, API ${API_LEVEL}+)..."
  "$cc_path" \
    -O2 -Wall -Wextra -fPIE -pie \
    "$SCRIPT_DIR/maestro_su.c" -o "$OUT_DIR/maestro-su-$abi"
}

build_abi "arm64-v8a"   "aarch64-linux-android${API_LEVEL}-clang"
build_abi "armeabi-v7a" "armv7a-linux-androideabi${API_LEVEL}-clang"
build_abi "x86_64"      "x86_64-linux-android${API_LEVEL}-clang"
build_abi "x86"         "i686-linux-android${API_LEVEL}-clang"

(
  cd "$OUT_DIR"
  sha256sum maestro-su-arm64-v8a maestro-su-armeabi-v7a maestro-su-x86_64 maestro-su-x86 > SHA256SUMS.txt
)
cat "$OUT_DIR/SHA256SUMS.txt"
