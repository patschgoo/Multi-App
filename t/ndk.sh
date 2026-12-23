#!/usr/bin/env bash
# The same NDK as OpenCV's own release build.
yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "ndk;25.2.9519653" > /dev/null
echo "NDK=$ANDROID_HOME/ndk/25.2.9519653" >> "$GITHUB_ENV"
sudo apt-get install -y -q ninja-build > /dev/null
