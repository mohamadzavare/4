#!/bin/bash
# Sandbox verification for KelasEMan: aapt2 resources + kotlinc compile (no Gradle).
# Full Gradle build happens on GitHub Actions (Java TCP is blocked here).
set -e
cd "$(dirname "$0")"
JDK=~/tools/jdk17
AAPT2=~/android-sdk/build-tools/34.0.0/aapt2
ANDROID_JAR=~/android-sdk/platforms/android-34/android.jar
KOTLINC_LIB=~/tools/kotlinc/kotlinc/lib
DEPS=~/tools/deps
OUT=build-check
# WebRTC نیتیو (Infobip) — classes.jar استخراج‌شده از AAR؛ حلقه‌ی classpath
# پایین هم آن را می‌گیرد، ولی اینجا صریح چک می‌شود تا اگر نبود بیلد با پیام
# واضح بایستد نه با خطای import. دانلود:
#   curl -L -o $DEPS/google-webrtc-1.0.39061.aar \
#     https://repo1.maven.org/maven2/com/infobip/google-webrtc/1.0.39061/google-webrtc-1.0.39061.aar
#   unzip -o $DEPS/google-webrtc-1.0.39061.aar classes.jar -d /tmp/webrtc-aar
#   cp /tmp/webrtc-aar/classes.jar $DEPS/google-webrtc-1.0.39061-classes.jar
if [ ! -f "$DEPS/google-webrtc-1.0.39061-classes.jar" ]; then
  echo "missing $DEPS/google-webrtc-1.0.39061-classes.jar — see the comment above" >&2
  exit 1
fi
rm -rf $OUT && mkdir -p $OUT/compiled $OUT/gen-r $OUT/r-classes $OUT/classes

echo "== aapt2 compile =="
$AAPT2 compile --dir app/src/main/res -o $OUT/compiled.zip
echo "== aapt2 link =="
# Real manifest has no package attr (AGP 8 namespace in build.gradle.kts);
# aapt2 needs one, so link against a temp copy with it injected.
sed 's|<manifest |<manifest package="com.remy.kelaseman" |' \
  app/src/main/AndroidManifest.xml > $OUT/AndroidManifest-check.xml
$AAPT2 link -o $OUT/app-check.apk --manifest $OUT/AndroidManifest-check.xml \
  -I "$ANDROID_JAR" --java $OUT/gen-r -R $OUT/compiled.zip --auto-add-overlay
echo "== javac R.java =="
find $OUT/gen-r -name "*.java" > $OUT/r-sources.txt
"$JDK/bin/javac" -cp "$ANDROID_JAR" -d $OUT/r-classes @$OUT/r-sources.txt

echo "== kotlinc =="
CP="$OUT/r-classes:$ANDROID_JAR:$DEPS/okhttp-4.12.0.jar:$DEPS/okio-jvm-3.6.0.jar"
for j in "$DEPS"/*-classes.jar "$DEPS"/*.jar; do
  case "$j" in
    *kotlin-compiler-embeddable*|*kotlin-compose-compiler-plugin*|*r8-*|*room*|*sqlite*|*datastore*|*jadx*|*okhttp*|*okio*) continue;;
  esac
  CP="$CP:$j"
done
CP="$CP:$KOTLINC_LIB/kotlin-stdlib.jar:$KOTLINC_LIB/kotlinx-coroutines-core-jvm.jar"
find app/src/main/java -name "*.kt" > $OUT/kotlin-sources.txt
"$JDK/bin/java" -cp "$DEPS/kotlin-compiler-embeddable-2.0.20.jar:$KOTLINC_LIB/kotlin-stdlib.jar:$KOTLINC_LIB/kotlinx-coroutines-core-jvm.jar:$KOTLINC_LIB/trove4j.jar:$KOTLINC_LIB/annotations-13.0.jar" \
  org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -Xplugin="$DEPS/kotlin-compose-compiler-plugin-embeddable-2.0.20.jar" \
  -jvm-target 17 -cp "$CP" -d $OUT/classes @$OUT/kotlin-sources.txt
echo "== BUILD CHECK OK =="
