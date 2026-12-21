#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
dest="${1:-$PWD/.toolchain}"
mkdir -p "$dest"
dest="$(cd "$dest" && pwd)"
download() {
    local url="$1" file="$2" expected="$3"
    if [[ ! -f "$file" ]] || ! printf '%s  %s\n' "$expected" "$file" | sha256sum -c --status; then
        curl --fail --location --retry 3 --max-time 240 "$url" -o "$file.part"
        printf '%s  %s\n' "$expected" "$file.part" | sha256sum -c >&2
        mv "$file.part" "$file"
    fi
    printf '%s  %s\n' "$expected" "$file" | sha256sum -c >&2
}
download 'https://dl.google.com/android/repository/platform-35_r02.zip' "$dest/platform.zip" '0988cacad01b38a18a47bac14a0695f246bc76c1b06c0eeb8eb0dc825ab0c8e0'
download 'https://dl.google.com/android/repository/build-tools_r34-linux.zip' "$dest/build-tools.zip" 'e858c4b60069d0431051b225d384413b1643e1289b00a4825aed347f25bd510f'
download 'https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.37.0/ecj-3.37.0.jar' "$dest/ecj.jar" 'cde026ff966b48b5e5f148b6f041ceff3cf4f85cf75155f4ec0f40e4ee14b545'
unzip -oq "$dest/platform.zip" -d "$dest/platform"
unzip -oq "$dest/build-tools.zip" -d "$dest/build-tools"
printf 'export ANDROID_JAR=%q\nexport BUILD_TOOLS=%q\nexport ECJ_JAR=%q\n' \
  "$dest/platform/android-35/android.jar" "$dest/build-tools/android-14" "$dest/ecj.jar" > "$dest/env.sh"
printf 'Build environment ready. Source %s/env.sh before running test.sh or build.sh.\n' "$dest"
