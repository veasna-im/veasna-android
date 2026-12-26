#!/usr/bin/env bash
# Signs the release APKs. The "sign" job of .github/workflows/release.yml runs it, inside the
# "android-release" environment.
#   sign-apks.sh <dir with unsigned APKs> <output dir>
#
#   SUMS                      sha256sum lines from the build job: exactly these files are signed
#   VEASNA_KEYSTORE_B64       the keystore, base64      (secret, only in "android-release")
#   VEASNA_KEYSTORE_PASSWORD  its password              (secret, only in "android-release")
set -euo pipefail
fail() { echo "::error::$1" >&2; exit 1; }
# SHA-256 of the certificate every release so far was signed with (public, it is in each APK). An
# APK signed with another key could not update the app people have.
want="${EXPECTED_CERT_SHA256:-f83dd86870ec5750f1da073454aa81d1f698dc10350db464fa0c2290c0f5533d}"

missing=()
for name in SUMS VEASNA_KEYSTORE_B64 VEASNA_KEYSTORE_PASSWORD; do [ -n "${!name:-}" ] || missing+=("$name"); done
[ "${#missing[@]}" -eq 0 ] || fail "Nothing was signed or published. Missing in the android-release environment: ${missing[*]}"

in="$(cd "$1" && pwd)"
mkdir -p "$2"
out="$(cd "$2" && pwd)"
(cd "$in" && sha256sum --check --strict <<< "$SUMS") || fail "These are not the APKs the build job made."
[ "$(find "$in" -type f | wc -l)" -eq "$(wc -l <<< "$SUMS")" ] || fail "There are more files than the build job made."

apksigner="$(find "$ANDROID_HOME/build-tools" -name apksigner -type f | sort -V | tail -n 1)"
[ -n "$apksigner" ] || fail "No apksigner on this machine."
umask 077
key="$(mktemp)"
trap 'rm -f "$key"' EXIT
base64 -d <<< "$VEASNA_KEYSTORE_B64" > "$key"
for apk in "$in"/*.apk; do
  signed="$out/$(basename "$apk")"
  "$apksigner" sign --ks "$key" --ks-key-alias veasna-test --ks-pass env:VEASNA_KEYSTORE_PASSWORD \
    --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled false --v4-signing-enabled false \
    --out "$signed" "$apk"
  "$apksigner" verify --print-certs "$signed" | grep -qi "certificate SHA-256 digest: $want" \
    || { rm -f "$signed"; fail "Signed with a different key than the earlier releases."; }
done
(cd "$out" && sha256sum -- *.apk > SHA256SUMS.txt)
ls -l "$out"
