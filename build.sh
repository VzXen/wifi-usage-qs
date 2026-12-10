#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail
cd "$(dirname "$0")"

ANDROID_JAR="libs/android.jar"
XPOSED_JAR="libs/api-82.jar"

rm -rf build
mkdir -p build/classes build/dex build/res

javac -source 8 -target 8 -encoding UTF-8 \
    -classpath "$ANDROID_JAR:$XPOSED_JAR" \
    -d build/classes $(find src -name '*.java')

d8 --min-api 29 --lib "$ANDROID_JAR" \
    --output build/dex $(find build/classes -name '*.class')

aapt2 compile --dir res -o build/res.zip

aapt2 link -o build/unsigned.apk \
    -I "$ANDROID_JAR" \
    --manifest AndroidManifest.xml \
    -R build/res.zip \
    -A assets \
    --min-sdk-version 29 \
    --target-sdk-version 36 \
    --auto-add-overlay

(cd build/dex && zip -qj ../unsigned.apk classes.dex)

if [ ! -f keystore.jks ]; then
    keytool -genkeypair -keystore keystore.jks -storepass android -keypass android \
        -alias wifi -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Wi-Fi Usage QS,O=HalcyonMod,C=ID" >/dev/null 2>&1
fi

apksigner sign --ks keystore.jks --ks-pass pass:android --key-pass pass:android \
    --out WifiUsageQs.apk build/unsigned.apk

apksigner verify --print-certs WifiUsageQs.apk | head -4
echo "Built: $(pwd)/WifiUsageQs.apk"
