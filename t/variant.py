#!/usr/bin/env python3
"""variant.py <docsplus checkout> <options...>: applies one set of size changes to a Docs+ checkout (measuring only)."""
import sys, shutil, pathlib, re
root = pathlib.Path(sys.argv[1]); opts = sys.argv[2:]
g = root/'app/build.gradle.kts'; s = g.read_text()
pk = 'jniLibs.useLegacyPackaging = true'
def sub(a, b):
    global s
    assert a in s, a
    s = s.replace(a, b, 1)
for o in opts:
    if o.startswith('cv='):
        d = root/'app/src/main/jniLibs/arm64-v8a'; d.mkdir(parents=True, exist_ok=True)
        shutil.copy(o[3:], d/'libopencv_java4.so')
        sub(pk, pk + '\n        jniLibs.pickFirsts += "**/libopencv_java4.so"')
    elif o == 'nocxx': sub(pk, pk + '\n        jniLibs.excludes += "**/libc++_shared.so"')
    elif o == 'keep':
        (root/'app/proguard-rules.pro').write_text('''# OpenCV's native code finds these by name; everything else in OpenCV that the app never calls may go.
-keepclasseswithmembernames,includedescriptorclasses class org.opencv.** { native <methods>; }
-keep class org.opencv.core.CvException { <init>(...); }
-dontwarn org.opencv.**

# Keep app model classes readable in crash reports.
-keepattributes SourceFile,LineNumberTable
''')
    elif o == 'nolines': p = root/'app/proguard-rules.pro'; p.write_text(p.read_text().replace('-keepattributes SourceFile,LineNumberTable', ''))
    elif o == 'junk': sub('resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"', 'resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "**/*.kotlin_builtins", "**/*.kotlin_module", "META-INF/*.version", "META-INF/**/*.version", "DebugProbesKt.bin", "kotlin-tooling-metadata.json")')
    elif o == 'locales': sub('buildFeatures {', 'androidResources { localeFilters += listOf("en", "de") }\n    buildFeatures {')
    elif o == 'direct': sub(pk, 'jniLibs.useLegacyPackaging = false')
    elif o == 'gms': sub('com.google.mlkit:text-recognition:16.0.1', 'com.google.android.gms:play-services-mlkit-text-recognition:19.0.1')
    elif o == 'nostats':
        m = root/'app/src/main/AndroidManifest.xml'; x = m.read_text()
        x = x.replace('<manifest xmlns:android="http://schemas.android.com/apk/res/android">', '<manifest xmlns:android="http://schemas.android.com/apk/res/android"\n    xmlns:tools="http://schemas.android.com/tools">', 1)
        x = x.replace('    </application>', '''
        <!-- Works offline only: without this service, ML Kit cannot send usage statistics to Google. -->
        <service
            android:name="com.google.android.datatransport.runtime.backends.TransportBackendDiscovery"
            tools:node="remove" />
    </application>''', 1)
        assert 'xmlns:tools' in x and 'tools:node' in x; m.write_text(x)
    elif o == 'test':
        shutil.copy(pathlib.Path(__file__).parent/'SelfTest.kt', root/'app/src/main/java/io/github/patschgoo/docsplus/SelfTest.kt')
        m = root/'app/src/main/AndroidManifest.xml'
        m.write_text(m.read_text().replace('</application>', '<activity android:name=".SelfTest" android:exported="true" />\n    </application>'))
    else: sys.exit('unknown option ' + o)
g.write_text(s)
