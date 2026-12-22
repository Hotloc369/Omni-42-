#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../modules/buddy"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the Android NDK 27.2.12479018 directory}"
fetch_component() {
  local name=$1 ref=$2 witness=$3
  if [[ ! -f "third_party/$name/$witness" ]]; then
    git clone --depth 1 --branch "$ref" "https://github.com/termux/$name.git" "third_party/$name"
  fi
  test -s "third_party/$name/$witness"
}
fetch_component proot v5.1.107.102 src/GNUmakefile
fetch_component libandroid-shmem v0.7 shmem.c
bash native/build.sh
bash tools/engine_for_gradle.sh
test -s app/src/main/jniLibs/arm64-v8a/libproot.so
test -s app/src/github/jniLibs/arm64-v8a/libbuddyengine.so
