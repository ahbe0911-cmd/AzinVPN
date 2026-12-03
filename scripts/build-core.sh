#!/usr/bin/env bash
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
: "${ANDROID_HOME:?Set ANDROID_HOME to Android SDK}"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to NDK r28 or newer}"
export ANDROID_SDK_ROOT="$ANDROID_HOME" ANDROID_NDK_ROOT="$ANDROID_NDK_HOME"
export PATH="$(go env GOPATH)/bin:$PATH"
DIR=$(mktemp -d); trap 'rm -rf "$DIR"' EXIT
git clone --depth 1 --branch v1.12.0 https://github.com/SagerNet/sing-box.git "$DIR/core"
cd "$DIR/core"
git rev-parse HEAD > "$ROOT/app/libs/core-revision.txt"
make lib_install
make lib_android
mkdir -p "$ROOT/app/libs"
cp libbox.aar "$ROOT/app/libs/libbox.aar"
sha256sum "$ROOT/app/libs/libbox.aar" > "$ROOT/app/libs/libbox.sha256"
