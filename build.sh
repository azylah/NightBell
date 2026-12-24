#!/usr/bin/env bash
set -eu
: "${KEY_PASS:?Set KEY_PASS}"
cd "$(dirname "$0")"
BT="${BUILD_TOOLS:-${ANDROID_HOME}/build-tools/35.0.0}"
LIB="$ANDROID_HOME/platforms/android-35/android.jar"
LIB="${ANDROID_JAR:-$LIB}"
OUT=out
mkdir -p "$OUT"
TMP=$(mktemp -d "$PWD/out/run.XXXXXX")
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP"/{gen,classes,dex,unit}
javacmd(){ java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 "$@"; }
javacmd -d "$TMP/unit" src/cn/local/nightbell/Rule.java tests/Checks.java
java -cp "$TMP/unit" cn.local.nightbell.Checks
"$BT/aapt2" compile --dir res -o "$TMP/resources.zip"
"$BT/aapt2" link -I "$LIB" --manifest AndroidManifest.xml --java "$TMP/gen" -o "$TMP/app.apk" "$TMP/resources.zip"
mapfile -d '' -t sources < <(find src "$TMP/gen" -name '*.java' -print0)
javacmd -source 8 -target 8 -Xlint:-options -classpath "$LIB" -d "$TMP/classes" "${sources[@]}"
mapfile -d '' -t classes < <(find "$TMP/classes" -name '*.class' -print0)
"$BT/d8" --min-api 28 --lib "$LIB" --output "$TMP/dex" "${classes[@]}"
(cd "$TMP/dex"; zip -q -0 "$TMP/app.apk" classes.dex)
"$BT/zipalign" -f 4 "$TMP/app.apk" "$TMP/aligned.apk"
if [ ! -e "$OUT/local.p12" ]; then
  (umask 077; keytool -genkeypair -keystore "$OUT/local.p12" -alias night -keyalg RSA -keysize 3072 -validity 10000 -storepass:env KEY_PASS -dname "CN=NightBell Local")
fi
"$BT/apksigner" sign --ks "$OUT/local.p12" --ks-pass env:KEY_PASS --out "$OUT/NightBell.apk" "$TMP/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT/NightBell.apk"
"$BT/zipalign" -c 4 "$OUT/NightBell.apk"
