#!/usr/bin/env bash
# Fetches the pinned sherpa-onnx native libraries into the :voice module (they are not committed to git).
# Release builds use arm64-v8a only; debug builds also get x86_64 for the emulator.
# Re-running is safe: an existing, verified copy is kept.
set -euo pipefail
VERSION="v2.0.3"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/${VERSION}/sherpa-onnx-${VERSION}-android.tar.bz2"
SHA256="2a30b222abae6d5cf544df4a1c27944279449c25dbb9c755097189cb45db1df0"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MAIN="$ROOT/voice/src/main/jniLibs/arm64-v8a"
DEBUG="$ROOT/voice/src/debug/jniLibs/x86_64"
LIBS="libonnxruntime.so libsherpa-onnx-jni.so"

have_all() { for l in $LIBS; do [ -s "$MAIN/$l" ] && [ -s "$DEBUG/$l" ] || return 1; done; }
if have_all && [ "${1:-}" != "--force" ]; then echo "sherpa-onnx ${VERSION} libraries already present"; exit 0; fi

TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
echo "Downloading sherpa-onnx ${VERSION} Android libraries..."
curl -fsSL --retry 3 -o "$TMP/android.tar.bz2" "$URL"
echo "${SHA256}  $TMP/android.tar.bz2" | sha256sum -c - >/dev/null || { echo "SHA-256 mismatch for $URL" >&2; exit 1; }
tar -xjf "$TMP/android.tar.bz2" -C "$TMP" ./jniLibs/arm64-v8a ./jniLibs/x86_64
mkdir -p "$MAIN" "$DEBUG"
for l in $LIBS; do
  cp "$TMP/jniLibs/arm64-v8a/$l" "$MAIN/$l"
  cp "$TMP/jniLibs/x86_64/$l" "$DEBUG/$l"
done
echo "sherpa-onnx ${VERSION}: libraries installed in voice/src/{main,debug}/jniLibs"
