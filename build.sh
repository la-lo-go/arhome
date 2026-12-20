#!/bin/bash
# Build AR Home APK without Gradle: aapt2 + javac + d8 + zipalign + apksigner
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME=$(ls -d ~/tools/jdk-17*)
export PATH="$JAVA_HOME/bin:$PATH"
BT=~/tools/sdk/build-tools/34.0.0
JAR=~/tools/sdk/platforms/android-34/android.jar
rm -rf build && mkdir -p build/classes build/res
$BT/aapt2 compile --dir res -o build/res/res.zip
$BT/aapt2 link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml \
  --min-sdk-version 28 --target-sdk-version 30 build/res/res.zip --java build/gen
javac -nowarn -Xlint:-options -source 8 -target 8 -classpath "$JAR" -d build/classes $(find src build/gen -name '*.java')
$BT/d8 --lib "$JAR" --min-api 28 --output build $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk
(cd build && zip -q -j unsigned.apk classes.dex 2>/dev/null || python3 -c "import zipfile;z=zipfile.ZipFile('unsigned.apk','a');z.write('classes.dex','classes.dex');z.close()")
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias arhome -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=AR Home" >/dev/null 2>&1
$BT/zipalign -f 4 build/unsigned.apk build/aligned.apk
$BT/apksigner sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out build/arhome.apk build/aligned.apk
echo "Built: $(pwd)/build/arhome.apk"
