import pathlib,sys
r=pathlib.Path(sys.argv[1])
g=r/'app/build.gradle.kts';s=g.read_text()
a='''        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // Compress native libraries in the APK (they get unpacked on install).
        jniLibs.useLegacyPackaging = true
'''
b='''        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "**/*.kotlin_builtins", "**/*.kotlin_module", "META-INF/*.version", "META-INF/**/*.version", "DebugProbesKt.bin", "kotlin-tooling-metadata.json")
        // Compress native libraries in the APK (they get unpacked on install).
        jniLibs.useLegacyPackaging = true
        // The small OpenCV from tools/opencv/build.sh replaces the full one and needs no separate C++ library.
        if (file("src/main/jniLibs/arm64-v8a/libopencv_java4.so").exists()) {
            jniLibs.pickFirsts += "**/libopencv_java4.so"
            jniLibs.excludes += "**/libc++_shared.so"
        }
'''
assert a in s; g.write_text(s.replace(a,b))
p=r/'app/proguard-rules.pro';s=p.read_text()
a='''# OpenCV's native code looks up Java classes and fields by name.
-keep class org.opencv.** { *; }
'''
b='''# OpenCV's native code finds these by name. What the app never calls may be removed.
-keepclasseswithmembernames,includedescriptorclasses class org.opencv.** { native <methods>; }
-keep class org.opencv.core.CvException { <init>(...); }
'''
assert a in s; p.write_text(s.replace(a,b))
