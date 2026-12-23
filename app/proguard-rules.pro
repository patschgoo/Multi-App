# R8 for Multi-App (picked 3B): shrink, but never rename, so crash reports (Einstellungen › Hilfe und Über ›
# Fehlerberichte) show real class and method names.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*,Exceptions
-keep class kotlin.Metadata { *; }

# The app's own code is shrunk and optimised too (picked size 2A). Activities, receivers, services and widget providers
# are kept through the manifest (WidgetSetup finds providers by name), StorageVolume is a framework class, WebView
# bridges are kept below. Enums keep values()/valueOf() through the default rules.
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }

# Native code (JNI) and libraries that load classes by name
-keep class net.sf.sevenzipjbinding.** { *; }
-keep class org.opencv.** { *; }
-keep class com.tom_roush.** { *; }
-keep class com.jcraft.jsch.** { *; }
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
# Bouncy Castle: only what the network clients use (smbj's MD4/HMAC, jsch's ChaCha20/Poly1305 …); the rest, including
# 900 post-quantum classes, is removed (picked size 2A)
-keep class org.bouncycastle.crypto.digests.** { *; }
-keep class org.bouncycastle.crypto.engines.** { *; }
-keep class org.bouncycastle.crypto.macs.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.net.** { *; }
-keep class org.tukaani.xz.** { *; }
-keep class net.lingala.zip4j.** { *; }
-keep class org.commonmark.** { *; }
-keep class com.caverock.androidsvg.** { *; }
-keep class com.google.zxing.** { *; }
# jaudiotagger finds its frame classes by name (FrameBody + id)
-keep class org.jaudiotagger.** { *; }
# zxing-cpp: JNI creates its Result/Options/Position classes by name (its own consumer rule says the same)
-keep class zxingcpp.** { *; }
# ML Kit: text recognition (scanner, screenshots, notes), barcodes, things in photos
-keep class com.google.mlkit.** { *; }

# Optional parts of libraries that are not in the app
-dontwarn org.slf4j.**
-dontwarn org.apache.logging.**
-dontwarn org.apache.log4j.**
-dontwarn org.ietf.jgss.**
-dontwarn javax.**
-dontwarn java.awt.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.objectweb.asm.**
-dontwarn org.osgi.**
-dontwarn com.sun.jna.**
-dontwarn org.newsclub.net.unix.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
-dontwarn net.engio.mbassy.**
-dontwarn kotlinx.coroutines.debug.**
-dontwarn sun.**
-dontwarn jdk.**
-dontwarn org.w3c.dom.bootstrap.**
# Anything else R8 can't find only gets reported (CI prints missing_rules.txt), it doesn't stop the build.
-ignorewarnings
