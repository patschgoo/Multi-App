#!/usr/bin/env bash
# Builds a small OpenCV 4.10 for Android with only what the app uses (picked size 3A, 6B, 7A):
#   core + imgproc (scanner), imgcodecs + videoio without any codecs (only because OpenCV's Android helper classes
#   need them to compile), dnn + objdetect (faces with YuNet, "Dinge" with MobileNet) and the Java bindings.
# The full Maven OpenCV was 21 MB of native code. Output: $1/OpenCV-android-sdk/sdk/{java/src,native/libs}.
# Run in CI (needs the Android SDK + NDK); the result is cached, so this only runs when this folder changes.
set -euo pipefail
out="$(realpath -m "$1")"; ver=4.10.0
src="$RUNNER_TEMP/opencv-$ver"
if [ ! -d "$src" ]; then
  git clone -q --depth 1 --branch "$ver" https://github.com/opencv/opencv.git "$src"
fi
mkdir -p "$out"
python3 "$src/platforms/android/build_sdk.py" "$out" "$src" \
  --config "$(dirname "$(realpath "$0")")/ndk.config.py" \
  --sdk_path "$ANDROID_HOME" --ndk_path "$NDK_DIR" \
  --modules_list "core,imgproc,imgcodecs,videoio,dnn,objdetect,java" \
  --no_samples_build --no_kotlin --no_media_ndk --no_ccache \
  --disable TBB --disable VULKAN --disable JPEG --disable PNG --disable TIFF --disable WEBP --disable OPENJPEG \
  --disable JASPER --disable OPENEXR --disable AVIF --disable SPNG --disable ANDROID_NATIVE_CAMERA
rm -rf "$out/o4a"
find "$out/OpenCV-android-sdk/sdk/native/libs" -name '*.so' -exec ls -l {} \;
