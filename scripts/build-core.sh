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
    # The folder may already hold a restored build cache (target/), so no `git clone`.
    mkdir -p "$core"
    git -C "$core" init --quiet
    git -C "$core" remote add origin https://github.com/veasna-im/veasna-core.git
  fi
  git -C "$core" fetch --quiet origin "$rev"
  git -C "$core" checkout --quiet --detach FETCH_HEAD
fi

targets=()
for a in $abis; do targets+=(-t "$a"); done
flag=()
[[ "$profile" == release ]] && flag=(--release)

rm -rf "$out/jniLibs" "$out/kotlin" "$out/all"
mkdir -p "$out/jniLibs" "$out/kotlin" "$out/all"
# Small libraries: no debug info, one optimised unit. (Symbols stay: the bindings are read from
# them. The Android build strips them from the APK.)
export CARGO_PROFILE_RELEASE_STRIP=debuginfo CARGO_PROFILE_RELEASE_LTO=true CARGO_PROFILE_RELEASE_CODEGEN_UNITS=1
(cd "$core" && cargo ndk "${targets[@]}" --platform 28 -o "$out/all" build -p veasna-ffi --lib ${flag[@]+"${flag[@]}"})
# cargo-ndk copies every library it finds; the app needs only the engine.
for a in $abis; do
  mkdir -p "$out/jniLibs/$a"
  cp "$out/all/$a/libveasna_ffi.so" "$out/jniLibs/$a/"
done
rm -rf "$out/all"

lib=$(find "$out/jniLibs" -name libveasna_ffi.so | head -1)
(cd "$core" && cargo run --quiet -p veasna-ffi --bin uniffi-bindgen -- generate \
  --library "$lib" --language kotlin --no-format --out-dir "$out/kotlin")
echo "Engine built for: $abis"
