#!/bin/bash
# 纯命令行出包：aapt2 → javac → d8 → 合并 dex → zipalign → apksigner
set -e
cd "$(dirname "$0")"

TC=/home/user/.local/opt/apk-toolchain
BT="$TC/build-tools"
AJ="$TC/platform/android.jar"
JDK="$TC/jdk17/bin"
KS="$TC/debug.keystore"
OUT="build/AutoBrowserPro-4.14.78.apk"

rm -rf build/res build/gen build/classes build/dex build/base.apk build/aligned.apk
mkdir -p build/res build/gen build/classes build/dex

echo "[1/6] aapt2 compile"
"$BT/aapt2" compile --dir res -o build/res/res.zip

echo "[2/6] aapt2 link"
"$BT/aapt2" link -o build/base.apk -I "$AJ" \
  --min-sdk-version 24 --target-sdk-version 34 --manifest AndroidManifest.xml -A assets --java build/gen build/res/res.zip

echo "[3/6] javac"
find src build/gen -name '*.java' > build/srcs.txt
"$JDK/javac" -source 8 -target 8 -encoding UTF-8 -cp "$AJ:libs/onnxruntime.jar" -d build/classes @build/srcs.txt
test -f build/classes/com/vmb/auto/MainActivity.class

echo "[4/6] d8 生成 dex"
find build/classes -name '*.class' > build/cls.txt
"$BT/d8" --min-api 24 --lib "$AJ" --classpath libs/onnxruntime.jar --output build/dex @build/cls.txt libs/onnxruntime.jar

echo "[5/6] 合并 dex 并签名"
cp build/base.apk build/merged.apk
( cd build && zip -q -j merged.apk dex/classes*.dex )
mkdir -p build/lib/arm64-v8a
cp libs/arm64-v8a/*.so build/lib/arm64-v8a/
# .so 必须“不压缩 + 4 字节对齐”才能让 extractNativeLibs=false 直接从 APK 映射，省掉 16M 解压副本
( cd build && zip -q -0 merged.apk lib/arm64-v8a/*.so )
"$BT/zipalign" -f -p 4 build/merged.apk build/aligned.apk
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT" build/aligned.apk

echo "[6/6] 校验"
"$BT/aapt2" dump badging "$OUT" | head -3
