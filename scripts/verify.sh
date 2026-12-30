#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
version=$(python3 scripts/version.py show)
number=$(cat build.number)
[[ $number =~ ^[1-9][0-9]*$ ]]
tools="${ANDROID_HOME:?}/build-tools/35.0.0"
cd releases
for abi in arm64-v8a armeabi-v7a; do
    apk="abtv-$version-$abi.apk"
    badging=$("$tools/aapt2" dump badging "$apk")
    tree=$("$tools/aapt2" dump xmltree --file AndroidManifest.xml "$apk")
    grep -E "^package:|^native-code:|^minSdkVersion:|^targetSdkVersion:|^launchable-activity:|^leanback-launchable-activity:" <<<"$badging"
    grep -Fq "package: name='com.sarklam.abtv' versionCode='$number' versionName='$version'" <<<"$badging"
    grep -Fxq "native-code: '$abi'" <<<"$badging"
    grep -Fxq "minSdkVersion:'28'" <<<"$badging"
    grep -Eq "^application: label='ABTV' icon='[^']+' banner='[^']+'" <<<"$badging"
    grep -Eq "^leanback-launchable-activity: name='com.sarklam.abtv.MainActivity'.*banner='[^']+'" <<<"$badging"
    python3 ../scripts/verify_banner.py "$tools/aapt2" "$apk"
    # Android ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE = 0.
    grep -Eq 'android:screenOrientation\([^)]*\)=0$' <<<"$tree"
    grep -Eq 'android:resizeableActivity\([^)]*\)=false$' <<<"$tree"
    grep -Fq "uses-feature: name='android.hardware.screen.landscape'" <<<"$badging"
    grep -Fq "uses-feature-not-required: name='android.hardware.touchscreen'" <<<"$badging"
    if grep -Fq 'android.hardware.screen.portrait' <<<"$tree"; then exit 1; fi
    for category in LEANBACK_LAUNCHER LAUNCHER; do
        grep -Fq "android.intent.category.$category" <<<"$tree"
    done
    "$tools/zipalign" -c -P 16 4 "$apk"
    "$tools/apksigner" verify --verbose "$apk"
    cert=$("$tools/apksigner" verify --print-certs "$apk" | grep 'certificate SHA-256 digest:')
    [[ "$cert" == 'Signer #1 certificate SHA-256 digest: dc44635fab28203194c02ff7abbcf3d6ea8cdc079156102aa43ef7b26f8be092' ]]
    echo "$cert"
done
cp ../build.number .
sha256sum abtv-"$version"-{arm64-v8a,armeabi-v7a}.apk | tee SHA256SUMS
sha256sum -c SHA256SUMS
