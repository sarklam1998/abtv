#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../releases"
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
for abi in arm64-v8a armeabi-v7a; do
    apk="abtv-1.0.0-$abi.apk"
    badging=$("$tools/aapt2" dump badging "$apk")
    tree=$("$tools/aapt2" dump xmltree --file AndroidManifest.xml "$apk")
    echo "$badging" | grep -E "^package:|^native-code:|^sdkVersion:|^targetSdkVersion:|^launchable-activity:|^leanback-launchable-activity:"
    grep -Fq "package: name='com.sarklam.abtv' versionCode='1' versionName='1.0.0'" <<<"$badging"
    grep -Fxq "native-code: '$abi'" <<<"$badging"
    for category in LEANBACK_LAUNCHER LAUNCHER; do
        grep -F "android.intent.category.$category" <<<"$tree"
    done
    "$tools/zipalign" -c -P 16 4 "$apk"
    "$tools/apksigner" verify --verbose "$apk"
    cert=$("$tools/apksigner" verify --print-certs "$apk" | grep 'certificate SHA-256 digest:')
    [[ "$cert" == "${first:-$cert}" ]]
    first="$cert"
    echo "$cert"
done
sha256sum abtv-1.0.0-{arm64-v8a,armeabi-v7a}.apk | tee SHA256SUMS
