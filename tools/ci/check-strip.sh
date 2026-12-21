#!/usr/bin/env bash
# Fails the build if a native library in the APK still has debug info (picked size 1B): in Dec 2026 the 7-Zip
# library shipped unstripped (16.6 MB instead of 2.7 MB) because the build had no NDK to strip with.
set -u
apk="$1"; d=$(mktemp -d)
unzip -q -o "$apk" 'lib/*' -d "$d" 2>/dev/null || { echo "No native libraries in $apk"; exit 0; }
re="${NDK_DIR:-}/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"; [ -x "$re" ] || re=readelf
bad=0
for so in $(find "$d/lib" -name '*.so' | sort); do
  name="${so#$d/}"; size=$(stat -c %s "$so")
  if "$re" -SW "$so" 2>/dev/null | grep -q '\.debug_info'; then
    bad=$((bad+1)); echo "::error::$name still has debug info ($((size/1024)) KB). Is the NDK set (ndkVersion)?"
  else
    echo "OK stripped: $name ($((size/1024)) KB)"
  fi
done
# Every library a native library needs must be in the APK or on every phone (else it fails to load at runtime,
# e.g. OpenCV without libc++_shared.so).
sys=" libc.so libm.so libdl.so liblog.so libz.so libandroid.so libjnigraphics.so libEGL.so libGLESv1_CM.so libGLESv2.so libGLESv3.so libmediandk.so libcamera2ndk.so libvulkan.so libOpenSLES.so libaaudio.so libnativewindow.so libsync.so libbinder_ndk.so libneuralnetworks.so libstdc++.so libicu.so "
have=" $(find "$d/lib" -name '*.so' -printf '%f ') "
for so in $(find "$d/lib" -name '*.so' | sort); do
  for need in $("$re" -dW "$so" 2>/dev/null | sed -n 's/.*(NEEDED).*\[\(.*\)\]/\1/p'); do
    case "$sys$have" in *" $need "*) ;; *) bad=$((bad+1)); echo "::error::${so#$d/} needs $need, which is not in the APK";; esac
  done
done
exit $bad
