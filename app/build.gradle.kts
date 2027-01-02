plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("androidx.baselineprofile")
}

val smallOpenCv: File? = System.getenv("OPENCV_SDK")?.let { file(it) }?.takeIf { it.resolve("java/src").exists() }

// English (long-run 7B): the code keeps its German texts, tools/lang/weave.py puts the ones of tools/lang/en.json next to
// them in a copy, and that copy is compiled.
val woven = layout.buildDirectory.dir("woven")
val weaveTexts = tasks.register<Exec>("weaveTexts") {
    val tools = rootProject.file("tools/lang")
    inputs.dir("src/main/java"); inputs.files(tools.resolve("weave.py"), tools.resolve("kt.py"), tools.resolve("en.json"))
    outputs.dir(woven)
    commandLine("python3", tools.resolve("weave.py").path, file("src/main/java").path, tools.resolve("en.json").path, woven.get().asFile.path)
}
tasks.matching { it != weaveTexts.get() && (it.name.startsWith("compile") || it.name.startsWith("lint") || it.name.startsWith("generate") || it.name.startsWith("extract") || it.name.startsWith("process") || it.name.startsWith("merge")) }
    .configureEach { dependsOn(weaveTexts) }

android {
    namespace = "com.multiapp"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    // CI passes the runner's NDK (-PndkVer / ORG_GRADLE_PROJECT_ndkVer) so the build can strip debug info from native
    // libraries (7-Zip shipped 14 MB of it before, picked size 1A). Without it the build still works, unstripped.
    (project.findProperty("ndkVer") as String?)?.let { ndkVersion = it }

    defaultConfig {
        applicationId = "com.multiapp"
        minSdk = 29
        targetSdk = 36
        // CI passes the build number; every release gets a higher versionCode and "1.0.<n>".
        val build = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionCode = build
        versionName = "1.0.$build"
        // 64-bit phones only (every phone since ~2017): halves the APK and update size.
        ndk {
            abiFilters += listOf("arm64-v8a")
            // CI's emulator smoke test (x86_64 runners) adds x86_64: gradle -PsmokeAbi=x86_64. Real releases stay arm64-only.
            (project.findProperty("smokeAbi") as String?)?.let { abiFilters += it }
        }
    }

    // Release key from CI secrets (KEYSTORE_FILE + KEYSTORE_PASSWORD). Without them, release
    // builds fall back to the debug key so pull requests and local builds still work.
    val keystore = System.getenv("KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = keystore
            storeType = "pkcs12"
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "multiapp"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            // R8 shrinks code and resources (smaller APK and updates), names stay readable (-dontobfuscate in proguard-rules.pro)
            // so crash reports show real class and function names.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    // The app's own small OpenCV (picked size 3A): CI builds it (tools/opencv/build.sh) and passes OPENCV_SDK.
    // Without it (local builds) the full OpenCV from Maven is used, see dependencies.
    sourceSets["main"].java.setSrcDirs(listOf(woven.get().asFile))
    sourceSets["main"].kotlin.setSrcDirs(listOf(woven.get().asFile))
    smallOpenCv?.let { sdk ->
        sourceSets["main"].java.srcDir(sdk.resolve("java/src"))
        sourceSets["main"].aidl.srcDir(sdk.resolve("java/src"))
        sourceSets["main"].jniLibs.srcDir(sdk.resolve("native/libs"))
        buildFeatures.aidl = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    lint {
        checkReleaseBuilds = false
        // Known findings live in lint-baseline.xml; only new errors stop the build. Without the file, lint writes it
        // first (CI uploads it as an artifact to commit) and does not fail.
        baseline = file("lint-baseline.xml")
        abortOnError = file("lint-baseline.xml").exists()
        textReport = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources.excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/DEPENDENCIES",
            "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
        // Native libraries are compressed in the APK (picked size 8A): about 35 MB smaller download and update; Android
        // unpacks them once at install (about 20 MB more space on the phone). CI still checks every .so for 16 KB pages.
        jniLibs.useLegacyPackaging = true
        // several libraries bring the same C++ runtime
        jniLibs.pickFirsts += "**/libc++_shared.so"
        // Data files and library metadata nobody reads on the phone (picked size 5A): Bouncy Castle's post-quantum
        // tables (the app uses none), Kotlin/coroutines debug metadata, library version stamps.
        resources.excludes += listOf("org/bouncycastle/pqc/**", "org/bouncycastle/x509/*.properties", "DebugProbesKt.bin",
            "kotlin/**", "META-INF/*.version", "META-INF/*.kotlin_module")
    }
}

// Normal builds only read the committed profile; only the "Baseline-Profil" workflow generates it on an emulator.
baselineProfile {
    automaticGenerationDuringBuild = false
    saveInSrc = true
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.media:media:1.8.0")
    implementation("androidx.biometric:biometric:1.4.0")
    // passkeys from the Tresor (Android 14+)
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.fragment:fragment-ktx:1.9.2")
    implementation("net.lingala.zip4j:zip4j:2.12.0")
    // 7-Zip: RAR 4/5, 7z, TAR, GZ, BZ2, ISO, CAB, ARJ, LZH, … (native, arm only below)
    implementation("com.sorrowblue.sevenzipjbinding:7-Zip-JBinding-4Android:16.02-2.4")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.13")
    // PDF tools (merge, split, pages, signature, forms), offline
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") {
        // Bouncy Castle comes with the network clients already (bcprov-jdk18on from smbj/jsch has the same classes)
        exclude(group = "org.bouncycastle")
    }
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    // Document scanner (camera, edge detection and clean-up as in Docs+)
    val camerax = "1.7.0"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    if (smallOpenCv == null) implementation("org.opencv:opencv:4.10.0")
    // QR and barcode reading (scanner, wake-up task, screenshots): zxing-cpp first, and ML Kit's bundled reader when it finds
    // nothing (quality 4B: far or blurry product codes). Both native and offline
    implementation("io.github.zxing-cpp:android:3.2.2")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    // Text recognition for scans (on the device, no internet)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // what is in a photo (Hund, Auto, Essen …) and faces for „Gleiche Person“ in the Galerie: OpenCV dnn with small models in
    // assets/models (MobileNetV2 ImageNet int8, YuNet), offline (picks 6B, 7A; replace ML Kit face-detection). ML Kit's bundled
    // image-labeling looks too: it knows scenes and food the first one has no class for (quality 3A)
    implementation("com.google.mlkit:image-labeling:17.0.9")
    // reminders at a place (17A): Android watches the circles through Google Play services; without them its own proximity alerts
    implementation("com.google.android.gms:play-services-location:21.4.0")
    // Network: SFTP (Raspberry Pi, Linux), SMB (Windows/NAS shares), FTP, WebDAV (Nextcloud)
    implementation("com.github.mwiede:jsch:2.28.10")
    implementation("com.hierynomus:smbj:0.15.0")
    // Argon2, Twofish and ChaCha20 for reading KeePass files; comes with the two above, named because it is used directly
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    implementation("commons-net:commons-net:3.13.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")

    // Readers and viewers (all offline): video player with subtitles, PDF text search, Markdown, SVG, ticket barcodes
    val media3 = "1.11.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    // Werkzeuge › Videos › Verkleinern (picked 14A): re-encode offline with the phone's own encoder
    implementation("androidx.media3:media3-transformer:$media3")
    implementation("androidx.media3:media3-effect:$media3")
    val commonmark = "0.33.0"
    implementation("org.commonmark:commonmark:$commonmark")
    implementation("org.commonmark:commonmark-ext-gfm-tables:$commonmark")
    implementation("org.commonmark:commonmark-ext-gfm-strikethrough:$commonmark")
    implementation("org.commonmark:commonmark-ext-task-list-items:$commonmark")
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("com.google.zxing:core:3.6.0")
    // Musik › „Infos bearbeiten“ and lyrics in the song (features 22B): reads and writes the tags of MP3, M4A, FLAC, OGG …
    implementation("net.jthink:jaudiotagger:3.0.1")

    // installs the Baseline Profile (app/src/release/generated/baselineProfiles) on phones that don't get it from a store
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    baselineProfile(project(":baselineprofile"))

    testImplementation("junit:junit:4.13.2")
    // real org.json for parser tests (Android's is only a stub in unit tests)
    testImplementation("org.json:json:20261213")
}
