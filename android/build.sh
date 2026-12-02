#!/bin/sh
# 构建 APK。不需要 Android Studio / Gradle，只用命令行工具。
# Ubuntu: sudo apt install default-jdk aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
# 签名：KEYSTORE=密钥库路径 KS_PASS=密码 ./build.sh   （同一个 App 以后更新必须用同一个密钥库）
set -e
cd "$(dirname "$0")"
ANDROID_JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
KEY_ALIAS=${KEY_ALIAS:-ssy2901}
[ -n "$KEYSTORE" ] && [ -n "$KS_PASS" ] || { echo "请设置 KEYSTORE 和 KS_PASS"; exit 1; }
OUT=build; rm -rf $OUT; mkdir -p $OUT/gen $OUT/classes $OUT/res
python3 -I tools/web.py
aapt2 compile --dir res -o $OUT/res/res.zip
aapt2 link -o $OUT/base.apk -I "$ANDROID_JAR" -A assets --manifest AndroidManifest.xml --java $OUT/gen $OUT/res/res.zip
# 编译目标是 Java 8 字节码；dx 不支持 lambda，代码里请用匿名类
javac -encoding utf-8 -source 8 -target 8 -nowarn -bootclasspath "$ANDROID_JAR" -classpath "$ANDROID_JAR" -d $OUT/classes $(find src $OUT/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=24 --output=$OUT/classes.dex $OUT/classes
cp $OUT/base.apk $OUT/unsigned.apk
(cd $OUT && zip -q -j unsigned.apk classes.dex)
zipalign -f 4 $OUT/unsigned.apk $OUT/aligned.apk
apksigner sign --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" --ks-pass env:KS_PASS --key-pass env:KS_PASS --out $OUT/2901.apk $OUT/aligned.apk
apksigner verify $OUT/2901.apk
mkdir -p ../download && cp $OUT/2901.apk ../download/2901.apk
VC=$(sed -n 's/.*android:versionCode="\([0-9]*\)".*/\1/p' AndroidManifest.xml)
VN=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
printf '{\n  "versionCode": %s,\n  "versionName": "%s",\n  "sha256": "%s",\n  "notes": ""\n}\n' "$VC" "$VN" "$(sha256sum ../download/2901.apk | cut -d' ' -f1)" > ../download/version.json
echo "OK -> download/2901.apk"
