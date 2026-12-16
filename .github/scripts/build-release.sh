#!/usr/bin/env bash
set -euo pipefail

version="$1"
apk="build/Bzz-$version.apk"
apksigner="$ANDROID_HOME/build-tools/36.0.0/apksigner"
keystore="$(mktemp)"
trap 'rm -f "$keystore"' EXIT
printf '%s' "${ANDROID_KEYSTORE_BASE64:?}" | base64 --decode > "$keystore"

./gradlew --no-daemon assembleRelease \
  -PreleaseVersionName="$version" -PreleaseVersionCode="$GITHUB_RUN_NUMBER"

"$apksigner" sign --ks "$keystore" --ks-key-alias "${ANDROID_KEY_ALIAS:?}" \
  --ks-pass env:ANDROID_KEYSTORE_PASSWORD --key-pass env:ANDROID_KEY_PASSWORD \
  --out "$apk" build/outputs/apk/release/Bzz-release-unsigned.apk
"$apksigner" verify "$apk"
