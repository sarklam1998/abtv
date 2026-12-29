#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
version=$(python3 scripts/version.py show)
mkdir -p releases
umask 077
if [[ ${1:-} == --ci ]]; then
    : "${KEYSTORE_BASE64:?}" "${KEYSTORE_PASSWORD:?}" "${KEY_ALIAS:?}" "${KEY_PASSWORD:?}"
    store=$(mktemp "${RUNNER_TEMP:?}/abtv.XXXXXX")
    trap 'rm -f -- "$store"' EXIT
    printf '%s' "$KEYSTORE_BASE64" | base64 --decode > "$store"
    unset KEYSTORE_BASE64
    options=(--ks-key-alias "$KEY_ALIAS" --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD)
else
    dir=$(realpath "${1:?指定工程外的现有签名目录}")
    [[ "$dir/" != "$PWD/"* ]] || exit 1
    store="$dir/abtv.p12"
    file="$dir/签名说明.txt"
    [[ -s "$store" && -s "$file" ]] || { echo '需要现有签名与密码文件' >&2; exit 1; }
    options=(--ks-key-alias abtv --ks-pass "file:$file")
fi
for abi in arm64-v8a armeabi-v7a; do
    unsigned="app/build/outputs/apk/release/app-$abi-release-unsigned.apk"
    apk="releases/abtv-$version-$abi.apk"
    "$tools/apksigner" sign --ks "$store" "${options[@]}" --v4-signing-enabled false --out "$apk" "$unsigned"
    chmod 644 "$apk"
done
unset KEYSTORE_PASSWORD KEY_PASSWORD
umask 022
scripts/verify.sh
