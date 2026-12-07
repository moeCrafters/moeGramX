#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/../app/jni/plugins/lsplant"

if [ ! -f lsplant/src/main/jni/external/dex_builder/CMakeLists.txt ]; then
  git submodule update --init --recursive
fi

if [ -d /usr/lib/jvm/java-21-openjdk-amd64 ]; then
  export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
fi
: "${ANDROID_HOME:=${ANDROID_SDK_ROOT:-}}"

./gradlew :lsplant:publishLsplantPublicationToMavenLocal
