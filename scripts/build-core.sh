#!/usr/bin/env bash
# Builds the Veasna engine (veasna-core's `veasna-ffi` crate) for Android and writes its Kotlin
# bindings. Gradle picks both up from build/rust/.
#
#   VEASNA_CORE_DIR  a veasna-core checkout to use as it is (default: clone the rev in core.rev)
#   ABIS             which Android ABIs (default: arm64-v8a armeabi-v7a x86_64)
#   PROFILE          release (default) or debug
#
# Needs: the Android NDK (ANDROID_NDK_HOME), Rust with the Android targets, cargo-ndk.
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
out=${VEASNA_BUILD_DIR:-$root/build}/rust
abis=${ABIS:-arm64-v8a armeabi-v7a x86_64}
profile=${PROFILE:-release}

core=${VEASNA_CORE_DIR:-}
if [[ -z "$core" ]]; then
  rev=$(tr -d '[:space:]' < core.rev)
  core=${VEASNA_BUILD_DIR:-$root/build}/veasna-core
  if [[ ! -d "$core/.git" ]]; then
    git clone --quiet https://github.com/veasna-im/veasna-core.git "$core"
  fi
  git -C "$core" fetch --quiet origin "$rev"
  git -C "$core" checkout --quiet --detach FETCH_HEAD
fi

targets=()
for a in $abis; do targets+=(-t "$a"); done
flag=()
[[ "$profile" == release ]] && flag=(--release)

rm -rf "$out/jniLibs" "$out/kotlin"
mkdir -p "$out/jniLibs" "$out/kotlin"
(cd "$core" && cargo ndk "${targets[@]}" --platform 28 -o "$out/jniLibs" build -p veasna-ffi --lib "${flag[@]}")

lib=$(find "$out/jniLibs" -name libveasna_ffi.so | head -1)
(cd "$core" && cargo run --quiet -p veasna-ffi --bin uniffi-bindgen -- generate \
  --library "$lib" --language kotlin --no-format --out-dir "$out/kotlin")
echo "Engine built for: $abis"
