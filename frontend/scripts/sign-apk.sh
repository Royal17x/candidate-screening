#!/usr/bin/env bash
set -euo pipefail

input_apk=${1:?Unsigned APK path required}
output_apk=${2:?Signed APK path required}
expected_certificate=${3:?Signing certificate SHA-256 required}
build_tools="${ANDROID_HOME:?Android SDK path required}/build-tools/36.0.0"

"$build_tools/zipalign" -f -P 16 4 "$input_apk" "${output_apk}.aligned"
"$build_tools/apksigner" sign \
    --ks "${ANDROID_KEYSTORE_PATH:?Keystore path required}" \
    --ks-key-alias "${ANDROID_KEY_ALIAS:?Key alias required}" \
    --ks-pass env:ANDROID_KEYSTORE_PASSWORD \
    --key-pass env:ANDROID_KEY_PASSWORD \
    --out "$output_apk" "${output_apk}.aligned"
rm -- "${output_apk}.aligned"

signature=$("$build_tools/apksigner" verify --print-certs "$output_apk")
certificate=$(awk -F ': ' '/^Signer #[0-9]+ certificate SHA-256 digest:/ {print $2}' <<< "$signature")
if [[ "$certificate" != "$expected_certificate" ]]; then
    echo "::error::Подпись APK не совпадает с ожидаемым сертификатом."
    exit 1
fi
echo "Подпись APK проверена."
