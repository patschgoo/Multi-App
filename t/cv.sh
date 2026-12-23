#!/usr/bin/env bash
# cv.sh <out.so> [version script]: OpenCV 4.10.0 like the Maven one (same NDK, same -O3, TBB, NEON), but only core + imgproc.
set -euo pipefail
out="$(realpath -m "$1")"; vs="${2:-}"
src="$RUNNER_TEMP/opencv"; b="$RUNNER_TEMP/cvb-$(basename "$out" .so)"
[ -d "$src" ] || git clone -q --depth 1 --branch 4.10.0 https://github.com/opencv/opencv.git "$src"
ld="-Wl,-z,max-page-size=16384"; stl=c++_shared
if [ -n "$vs" ]; then ld="$ld -Wl,--version-script=$(realpath "$vs")"; stl=c++_static; fi
cmake -S "$src" -B "$b" -GNinja \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DANDROID_STL=$stl \
  -DCMAKE_BUILD_TYPE=Release -DBUILD_LIST=core,imgproc,java,java_bindings_generator -DBUILD_JAVA=ON -DANDROID_PROJECTS_BUILD_TYPE=GRADLE -DBUILD_ANDROID_PROJECTS=OFF -DBUILD_ANDROID_EXAMPLES=OFF \
  -DBUILD_TESTS=OFF -DBUILD_PERF_TESTS=OFF -DBUILD_DOCS=OFF -DBUILD_KOTLIN_EXTENSIONS=OFF -DBUILD_FAT_JAVA_LIB=ON -DBUILD_SHARED_LIBS=OFF \
  -DWITH_OPENCL=OFF -DWITH_IPP=OFF -DWITH_TBB=ON -DWITH_ITT=OFF -DCMAKE_SHARED_LINKER_FLAGS="$ld"
cmake --build "$b" --target opencv_java
so=$(find "$b" -name libopencv_java4.so | head -1); mkdir -p "$(dirname "$out")"; cp "$so" "$out"; ls -l "$out"
R="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
"$R" -d "$out" | grep NEEDED; "$R" -lW "$out" | grep LOAD; "$R" --dyn-syms -W "$out" | grep -c Java_org || true
strings "$out" | grep -E 'Baseline:|Dispatched|3rdparty dep|To be built|Parallel framework|C\+\+ flags \(Release' || true
