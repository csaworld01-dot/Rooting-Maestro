#!/usr/bin/env bash
set -euo pipefail

# Builds standalone static maestro-su binaries for Android using NDK Clang.
# Usage: ANDROID_NDK_HOME=/path/to/ndk ./build_ndk.sh

NDK="${ANDROID_NDK_HOME:-${NDK_HOME:-}}"
if [ -z "$NDK" ]; then
  echo "ERROR: Set ANDROID_NDK_HOME to your Android NDK path." >&2
  exit 1
fi

HOST_TAG="linux-x86_64"
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/$HOST_TAG/bin"
if [ ! -d "$TOOLCHAIN" ]; then
  echo "ERROR: Toolchain not found at $TOOLCHAIN" >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
OUT_DIR="$SCRIPT_DIR/out"
mkdir -p "$OUT_DIR"

echo "Building maestro-su (arm64-v8a, API 24+)..."
"$TOOLCHAIN/aarch64-linux-android24-clang" \
  -O2 -Wall -Wextra -fPIE -pie \
  "$SCRIPT_DIR/maestro_su.c" -o "$OUT_DIR/maestro-su-arm64-v8a"

echo "Building maestro-su (armeabi-v7a, API 24+)..."
"$TOOLCHAIN/armv7a-linux-androideabi24-clang" \
  -O2 -Wall -Wextra -fPIE -pie \
  "$SCRIPT_DIR/maestro_su.c" -o "$OUT_DIR/maestro-su-armeabi-v7a"

sha256sum "$OUT_DIR"/maestro-su-* > "$OUT_DIR/SHA256SUMS.txt"
cat "$OUT_DIR/SHA256SUMS.txt"
