# ABIs for the app's own small OpenCV (tools/opencv/build.sh, picked size 3A): arm64 for phones, x86_64 only for
# CI's emulator smoke test. 16 KB pages for newer phones.
_vars = {'ANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES': 'ON', 'CMAKE_SHARED_LINKER_FLAGS': '-Wl,-z,max-page-size=16384'}
ABIs = [
    ABI("3", "arm64-v8a", None, ndk_api_level=29, cmake_vars=dict(_vars)),
    ABI("5", "x86_64",    None, ndk_api_level=29, cmake_vars=dict(_vars)),
]
