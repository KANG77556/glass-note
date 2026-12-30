#!/usr/bin/env bash
# Build a side-by-side trial. No changes to release/ or production package.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?Set Android SDK 36 android.jar}"
: "${BUILD_TOOLS:?Set Android SDK build-tools 36 path}"
: "${TRIAL_KEYSTORE:?Set dedicated trial PKCS12 keystore outside repo}"
: "${TRIAL_KEYSTORE_PASS:?Set trial keystore password}"
export TRIAL_KEYSTORE_PASS
ROOT="$(pwd)"
case "$(realpath "$TRIAL_KEYSTORE")" in "$ROOT"/*) echo "Keep signing key outside the repository"; exit 1;; esac
B="$(realpath -m "${1:-build/trial-build}")"
python3 scripts/prepare_trial.py "$B"
python3 test/TrialIsolationTest.py "$B"
mkdir -p "$B"/out/{gen,stubs,classes,dex,test}
cd "$B"
if command -v javac >/dev/null; then JAVAC=(javac); else JAVAC=(java -m jdk.compiler/com.sun.tools.javac.Main); fi
"$BUILD_TOOLS/aapt2" compile --dir res -o out/res.zip
"$BUILD_TOOLS/aapt2" link -A assets -I "$ANDROID_JAR" --manifest AndroidManifest.xml --java out/gen -o out/raw.apk out/res.zip
"${JAVAC[@]}" -encoding UTF-8 -source 8 -target 8 -Xlint:-options -cp "$ANDROID_JAR" -d out/stubs $(find stubs -name '*.java')
"${JAVAC[@]}" -encoding UTF-8 -source 8 -target 8 -Xlint:-options -cp "out/stubs:$ANDROID_JAR" -d out/classes $(find src out/gen -name '*.java')
java -cp "$BUILD_TOOLS/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 31 --lib "$ANDROID_JAR" --classpath out/stubs --output out/dex $(find out/classes -name '*.class')
(cd out/dex && zip -q -0 ../raw.apk classes.dex)
"$BUILD_TOOLS/zipalign" -f -p 4 out/raw.apk out/aligned.apk
V=$(grep -oP 'versionName="\K[^"]+' AndroidManifest.xml)
APK="out/glass-note-trial-$V.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$TRIAL_KEYSTORE" --ks-type PKCS12 --ks-key-alias glass-note-trial --ks-pass env:TRIAL_KEYSTORE_PASS --min-sdk-version 31 --out "$APK" out/aligned.apk
"$BUILD_TOOLS/apksigner" verify --min-sdk-version 31 --verbose --print-certs "$APK"
"$BUILD_TOOLS/zipalign" -c -p 4 "$APK"
"$BUILD_TOOLS/aapt2" dump badging "$APK" > out/badging.txt
grep -q "package: name='kr.glassnote.trial'" out/badging.txt
if grep -qE 'REQUEST_INSTALL_PACKAGES|UPDATE_PACKAGES_WITHOUT_USER_ACTION' out/badging.txt; then echo "Unexpected installer permission"; exit 1; fi
"${JAVAC[@]}" -encoding UTF-8 -cp "out/classes:$ANDROID_JAR" -d out/test test/SorterTest.java
java -cp "out/classes:out/test:$ANDROID_JAR" kr.glassnote.trial.SorterTest
sha256sum "$APK"
stat -c '%s bytes' "$APK"
