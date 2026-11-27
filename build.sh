#!/usr/bin/env bash
set -euo pipefail

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$DIR"

BUILD_ENV="/home/ak1o/Projects/Android/NothingBlurIcons/build_env"
ANDROID_JAR="$BUILD_ENV/android.jar"
R8_JAR="$BUILD_ENV/r8.jar"
SIGNER_JAR="$BUILD_ENV/uber-apk-signer.jar"
AAPT2_BIN="$BUILD_ENV/aapt2"
JAVA_BIN="$BUILD_ENV/jdk/bin/java"
JAVAC_BIN="$BUILD_ENV/jdk/bin/javac"
KOTLINC="$DIR/tools/kotlinc/bin/kotlinc"
SHIZUKU_JARS="$DIR/libs/shizuku-api.jar:$DIR/libs/shizuku-provider.jar:$DIR/libs/shizuku-aidl.jar"
KOTLIN_STDLIB="$DIR/tools/kotlinc/lib/kotlin-stdlib.jar"

rm -rf bin/classes bin/dex bin/compiled_res bin/gen bin/app-base.apk bin/unaligned.apk
mkdir -p bin/classes bin/dex bin/compiled_res bin/gen

echo "[1/5] Compiling resources (aapt2)..."
"$AAPT2_BIN" compile --dir res -o bin/compiled_res/
"$AAPT2_BIN" link -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets --java bin/gen bin/compiled_res/*.flat -o bin/app-base.apk

echo "[2/5] Compiling R.java & Kotlin sources..."
"$JAVAC_BIN" -cp "$ANDROID_JAR" -d bin/classes $(find bin/gen -name "*.java")
JAVA_HOME="$BUILD_ENV/jdk" "$KOTLINC" \
    -classpath "$ANDROID_JAR:$SHIZUKU_JARS:bin/classes" \
    -jvm-target 17 \
    -d bin/classes \
    $(find src -name "*.kt")

echo "[3/5] Shrinking & compiling to DEX (R8)..."
"$JAVA_BIN" -cp "$R8_JAR" com.android.tools.r8.R8 \
    --release \
    --min-api 31 \
    --lib "$ANDROID_JAR" \
    --pg-conf "$DIR/proguard-rules.pro" \
    --output bin/dex \
    $(find bin/classes -name "*.class") \
    "$KOTLIN_STDLIB" \
    "$DIR/libs/shizuku-api.jar" \
    "$DIR/libs/shizuku-provider.jar" \
    "$DIR/libs/shizuku-aidl.jar"

echo "[4/5] Packaging APK..."
cp bin/app-base.apk bin/unaligned.apk
(cd bin/dex && zip -q -u ../unaligned.apk classes*.dex)

echo "[5/5] Aligning & Signing APK..."
"$JAVA_BIN" -jar "$SIGNER_JAR" -a bin/unaligned.apk --allowResign -o bin/
mv bin/unaligned-aligned-debugSigned.apk bin/NothingEssentialRemapper.apk
rm -f bin/unaligned.apk bin/app-base.apk

ls -lh bin/NothingEssentialRemapper.apk
echo "=== Build complete: bin/NothingEssentialRemapper.apk ==="
