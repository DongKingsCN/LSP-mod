# 通用 Gradle 构建脚本（可选）
#
# 本机没有 Android SDK 时，用 GitHub Actions（.github/workflows/build.yml）即可。
# 如果以后在 Linux/macOS 上装了 Android SDK，可直接执行：
#   gradle :app:assembleRelease
#
# 需要的环境：
#   JDK 17
#   ANDROID_HOME 指向包含 platforms/android-34 与 build-tools/34.0.0 的 SDK
#
set -e
gradle :app:assembleRelease --no-daemon
echo "APK: app/build/outputs/apk/release/"
