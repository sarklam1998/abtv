#!/usr/bin/env bash
# Offline build for the supplied low-memory workstation.
set -euo pipefail
cd "$(dirname "$0")/.."
export GRADLE_USER_HOME=${GRADLE_USER_HOME:-/home/hatch/workspace/tools/gradle-home}
export JAVA_HOME=${JAVA_HOME:-/home/hatch/workspace/tools/jdk}
export ANDROID_HOME=${ANDROID_HOME:-/home/hatch/workspace/tools/android-sdk}
export ANDROID_USER_HOME="$GRADLE_USER_HOME/abtv-user/.android"
mkdir -p "$ANDROID_USER_HOME"
export JAVA_TOOL_OPTIONS="-Djava.net.preferIPv4Stack=true -Duser.home=$GRADLE_USER_HOME/abtv-user"
args=(--no-daemon --offline --max-workers=1 -I scripts/cached.gradle
  '-Dorg.gradle.jvmargs=-Xmx920m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC -XX:ReservedCodeCacheSize=96m -Dfile.encoding=UTF-8')
./gradlew "${args[@]}" :app:mergeExtDexRelease
./gradlew "${args[@]}" :network:test :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
