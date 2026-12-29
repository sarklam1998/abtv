#!/usr/bin/env bash
# Usage: ANDROID_HOME=... scripts/sign.sh /absolute/path/outside/project
set -euo pipefail
cd "$(dirname "$0")/.."
dir=${1:?指定项目外的签名目录}
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
mkdir -p releases
(
    umask 077
    mkdir -p "$dir"
    dir=$(realpath "$dir")
    [[ "$dir/" != "$PWD/"* ]] || { echo '签名目录必须在工程外'; exit 1; }
    file="$dir/签名说明.txt"
    store="$dir/abtv.p12"
    if [[ ! -e "$store" && ! -e "$file" ]]; then
        python3 - "$file" <<'PY'
import secrets, sys
with open(sys.argv[1], 'x') as f:
    f.write(secrets.token_urlsafe(36) + '\n')
    f.write('第一行为 abtv.p12 的密码，密钥别名为 abtv。请将本说明与签名文件一起离线备份，勿上传或加入版本控制。\n')
PY
        chmod 600 "$file"
        keytool -genkeypair -alias abtv -keyalg RSA -keysize 3072 -validity 10000 \
            -dname "CN=abtv, O=Sark Lam" -storetype PKCS12 -keystore "$store" -storepass:file "$file"
        chmod 600 "$store"
    fi
    [[ -f "$store" && -f "$file" ]]
    for abi in arm64-v8a armeabi-v7a; do
        unsigned="app/build/outputs/apk/release/app-$abi-release-unsigned.apk"
        apk="releases/abtv-1.0.0-$abi.apk"
        "$tools/apksigner" sign --ks "$store" --ks-key-alias abtv --ks-pass "file:$file" \
            --v4-signing-enabled false --out "$apk" "$unsigned"
        chmod 644 "$apk"
    done
)
scripts/verify.sh
