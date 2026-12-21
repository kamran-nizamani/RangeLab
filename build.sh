#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
# Set these paths to the Android platform, SDK build-tools directory, and Eclipse Java compiler jar.
: "${ANDROID_JAR:?Set ANDROID_JAR to platform 35 android.jar}"
: "${BUILD_TOOLS:?Set BUILD_TOOLS to Android build tools 34.0.0}"
: "${ECJ_JAR:?Set ECJ_JAR to Eclipse compiler 3.37.0 jar}"
mkdir -p build
stage="$(mktemp -d build/staging-XXXXXX)"
trap 'rm -rf -- "$stage"' EXIT
mkdir -p "$stage/classes" "$stage/dex"
"$BUILD_TOOLS/aapt2" compile --dir res -o "$stage/resources.zip"
"$BUILD_TOOLS/aapt2" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -o "$stage/resources.apk" "$stage/resources.zip"
java -jar "$ECJ_JAR" -8 -proc:none -encoding UTF-8 -classpath "$ANDROID_JAR" -d "$stage/classes" $(find src -name '*.java' | sort)
"$BUILD_TOOLS/d8" --release --min-api 26 --lib "$ANDROID_JAR" --output "$stage/dex" $(find "$stage/classes" -name '*.class' | sort)
python3 - "$stage" <<'PY'
from zipfile import ZipFile, ZIP_DEFLATED
from shutil import copyfile
from pathlib import Path
import sys
stage=Path(sys.argv[1])
copyfile(stage/'resources.apk',stage/'unsigned.apk')
with ZipFile(stage/'unsigned.apk','a',compression=ZIP_DEFLATED) as z:
    z.write(stage/'dex/classes.dex','classes.dex')
PY
"$BUILD_TOOLS/zipalign" -f 4 "$stage/unsigned.apk" "$stage/aligned.apk"
# Only a development certificate; key stays outside the delivered source archive.
: "${SIGNING_KEY:=build/debug.keystore}"
if [[ ! -f "$SIGNING_KEY" ]]; then
    keytool -genkeypair -keystore "$SIGNING_KEY" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=RangeLab Development,O=RangeLab,C=PK"
fi
"$BUILD_TOOLS/apksigner" sign --ks "$SIGNING_KEY" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android --out build/RangeLab-v0.3.2.apk "$stage/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose --print-certs build/RangeLab-v0.3.2.apk
"$BUILD_TOOLS/aapt2" dump badging build/RangeLab-v0.3.2.apk
"$BUILD_TOOLS/zipalign" -c 4 build/RangeLab-v0.3.2.apk
