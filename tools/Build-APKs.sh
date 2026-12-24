#!/bin/sh
set -eu

root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
source_dir="$root/.tooling/receiver-source"
revision=4ee1d58f6cf7f39f7dc0a6ef93509553401ec6aa
patch="$root/third_party/open-headunit/receiver.patch"
version=1.4.3

if [ -z "${JAVA_HOME:-}" ] && [ -x "$root/.tooling/jdk/Contents/Home/bin/java" ]; then
    export JAVA_HOME="$root/.tooling/jdk/Contents/Home"
fi
ANDROID_HOME=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${ANDROID_HOME:?Set ANDROID_HOME or ANDROID_SDK_ROOT to your Android SDK}"
export ANDROID_HOME

if [ ! -e "$source_dir" ]; then
    git init -q "$source_dir"
fi
# Retry a failed initial fetch without switching an existing checkout.
if [ -d "$source_dir/.git" ] && ! git -C "$source_dir" rev-parse --verify -q HEAD >/dev/null; then
    git -C "$source_dir" fetch --depth 1 https://github.com/andreknieriem/open-headunit.git "$revision"
    git -C "$source_dir" checkout --detach --no-overwrite-ignore "$revision"
fi
if [ "$(git -C "$source_dir" rev-parse HEAD)" != "$revision" ]; then
    echo "Expected Open Headunit $revision in $source_dir. Existing files preserved." >&2
    exit 1
fi
if ! git -C "$source_dir" apply --reverse --check "$patch" 2>/dev/null; then
    git -C "$source_dir" apply --check "$patch"
    git -C "$source_dir" apply "$patch"
fi

build_apk() {
    headless=$1
    build_dir=$2
    package=$3
    name=$4
    "$source_dir/gradlew" -p "$source_dir" :app:assembleGithubDebug --max-workers=2 \
        -Pkotlin.compiler.execution.strategy=in-process \
        -Pandroid.injected.build.abi=arm64-v8a -Pkotlin.incremental=false \
        "-PteslaHubControllerRoot=$root" "-PteslinkHeadless=$headless"
    # AGP can place ABI-specific APKs under intermediates instead of outputs.
    set -- "$source_dir/$build_dir"/*/apk/github/debug/"${package}_${version}_debug.apk"
    if [ "$#" -ne 1 ] || [ ! -f "$1" ]; then
        echo "Expected exactly one debug APK for $package $version" >&2
        exit 1
    fi
    cp "$1" "$root/.tooling/$name-$version-debug.apk"
}

build_apk false app/build com.teslahub.app Teslink
build_apk true build/teslink-receiver com.teslahub.receiver Teslink-Receiver
