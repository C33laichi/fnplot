#!/usr/bin/env bash
# 无 Gradle 的极简 APK 构建脚本（aapt2 + ecj/javac + d8 + zipalign + apksigner）
# 依赖：JDK(含 javac 或 ecj.jar)、Android build-tools、android.jar
set -e
SDK=${SDK:-/tmp/sdk}
BT=${BT:-$SDK/bt/android-14}
AJ=${AJ:-$SDK/plat/android-35/android.jar}
ECJ=${ECJ:-/tmp/ecj.jar}
OUT=${OUT:-函数图像.apk}

cd "$(dirname "$0")"
rm -rf build && mkdir -p build/res build/classes build/dex

echo "[-] 编译资源"
"$BT/aapt2" compile --dir res -o build/res/res.zip

echo "[-] 链接 APK（含 assets）"
"$BT/aapt2" link -o build/base.apk -I "$AJ" --manifest AndroidManifest.xml \
  -A assets build/res/res.zip

echo "[-] 编译 Java"
if command -v javac >/dev/null 2>&1; then
  javac -source 8 -target 8 -nowarn -bootclasspath "$AJ" -d build/classes \
    $(find java -name "*.java")
else
  java -jar "$ECJ" -source 8 -target 8 -nowarn -bootclasspath "$AJ" -d build/classes \
    $(find java -name "*.java")
fi

echo "[-] 生成 DEX"
"$BT/d8" --min-api 21 --lib "$AJ" --output build/dex $(find build/classes -name "*.class")

echo "[-] 组装 + 对齐"
cp build/base.apk build/unsigned.apk
(cd build && zip -q -j unsigned.apk dex/classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk

echo "[-] 签名"
if [ ! -f build/fnplot.keystore ]; then
  keytool -genkeypair -v -keystore build/fnplot.keystore -storepass fnplot2026 \
    -keypass fnplot2026 -alias fnplot -keyalg RSA -keysize 2048 -validity 10950 \
    -dname "CN=FnPlot, O=FnPlot, C=CN"
fi
"$BT/apksigner" sign --ks build/fnplot.keystore --ks-pass pass:fnplot2026 \
  --key-pass pass:fnplot2026 --ks-key-alias fnplot --out "$OUT" build/aligned.apk

"$BT/apksigner" verify "$OUT" && echo "[✓] $OUT"
"$BT/aapt2" dump badging "$OUT" | head -4