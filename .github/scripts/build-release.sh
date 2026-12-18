#!/usr/bin/env bash
set -euo pipefail

version="$1"
bundle="build/Bzz-$version.aab"
keystore="$(mktemp)"
trap 'rm -f "$keystore"' EXIT
printf '%s' "${ANDROID_KEYSTORE_BASE64:?}" | base64 --decode > "$keystore"

./gradlew --no-daemon bundleRelease \
  -PreleaseVersionName="$version" -PreleaseVersionCode="$GITHUB_RUN_NUMBER"

jarsigner -keystore "$keystore" \
  -storepass:env ANDROID_KEYSTORE_PASSWORD -keypass:env ANDROID_KEY_PASSWORD \
  -signedjar "$bundle" build/outputs/bundle/release/Bzz-release.aab "${ANDROID_KEY_ALIAS:?}"
jarsigner -verify "$bundle"
