#!/data/data/com.dsharnessmobile.shell/files/usr/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="$HOME/android-sdk"
BT="$SDK/build-tools/34.0.0"
AJ="$SDK/platforms/android-35/android.jar"
AAPT2="$HOME/bin/aapt2"
export JAVA_HOME=/data/data/com.dsharnessmobile.shell/files/usr/lib/jvm/java-17-openjdk
export PATH="$JAVA_HOME/bin:$PATH"
cd "$ROOT"

rm -rf build out
mkdir -p build/gen build/obj build/dex out

echo "[1/6] aapt2 compile"
"$AAPT2" compile --dir res -o build/res.zip

echo "[2/6] aapt2 link"
"$AAPT2" link -o build/base.apk -I "$AJ" --manifest AndroidManifest.xml -A assets \
  build/res.zip --java build/gen \
  --min-sdk-version 29 --target-sdk-version 34 --version-code 14 --version-name 2.3

echo "[3/6] javac"
javac -encoding UTF-8 -nowarn -source 11 -target 11 -classpath "$AJ" -d build/obj \
  $(find build/gen src -name '*.java')

echo "[4/6] d8"
"$BT/d8" --min-api 29 --lib "$AJ" --output build/dex $(find build/obj -name '*.class')

echo "[5/6] package"
cp build/base.apk build/app.apk
( cd build/dex && zip -q -X ../app.apk classes.dex )

echo "[6/6] sign"
"$BT/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android \
  --key-pass pass:android --ks-key-alias androiddebugkey --min-sdk-version 29 \
  --out out/DS-Chat-v2.3.apk build/app.apk

"$BT/apksigner" verify --print-certs out/DS-Chat-v2.3.apk
echo "--- done ---"
ls -l out/
