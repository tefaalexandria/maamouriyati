#!/usr/bin/env bash
# يجهّز بيئة البناء من الصفر على لينكس (x64): JDK 17 + Gradle 8.7 + Android SDK 34.
# الاستخدام:  bash setup.sh   ثم   ./gradlew assembleDebug
set -euo pipefail

ROOT="${HOME}/maam"
DL="${ROOT}/dl"
mkdir -p "$DL"

if [ ! -x "${ROOT}/jdk/bin/java" ]; then
  echo "== تحميل JDK 17 =="
  curl -sL --retry 3 -o "$DL/jdk17.tar.gz" \
    "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jdk/hotspot/normal/eclipse"
  mkdir -p "${ROOT}/jdk"
  tar -xzf "$DL/jdk17.tar.gz" -C "${ROOT}/jdk" --strip-components=1
fi

if [ ! -x "${ROOT}/gradle-8.7/bin/gradle" ]; then
  echo "== تحميل Gradle 8.7 =="
  curl -sL --retry 3 -o "$DL/gradle-8.7-bin.zip" "https://services.gradle.org/distributions/gradle-8.7-bin.zip"
  unzip -q -o "$DL/gradle-8.7-bin.zip" -d "$ROOT"
  chmod +x "${ROOT}/gradle-8.7/bin/gradle"
fi

export JAVA_HOME="${ROOT}/jdk"
export ANDROID_HOME="${ROOT}/android-sdk"
export ANDROID_SDK_ROOT="${ANDROID_HOME}"
export PATH="${JAVA_HOME}/bin:${PATH}"

if [ ! -x "${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager" ]; then
  echo "== تحميل Android cmdline-tools =="
  curl -sL --retry 3 -o "$DL/cmdline-tools.zip" \
    "https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"
  mkdir -p "${ANDROID_HOME}/cmdline-tools"
  unzip -q -o "$DL/cmdline-tools.zip" -d "${ANDROID_HOME}/cmdline-tools"
  mv "${ANDROID_HOME}/cmdline-tools/cmdline-tools" "${ANDROID_HOME}/cmdline-tools/latest"
fi

echo "== قبول تراخيص الـSDK وتحميل المنصات =="
yes | "${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager" --sdk_root="${ANDROID_HOME}" --licenses >/dev/null
"${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager" --sdk_root="${ANDROID_HOME}" \
  "platform-tools" "platforms;android-34" "build-tools;34.0.0"

echo "sdk.dir=${ANDROID_HOME}" > "$(dirname "$0")/local.properties"

echo "== جاهز =="
echo "شغّل: export JAVA_HOME=${JAVA_HOME} ANDROID_HOME=${ANDROID_HOME}"
echo "ثم:   ./gradlew assembleDebug"
echo "الملف: app/build/outputs/apk/debug/app-debug.apk"
