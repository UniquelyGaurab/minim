import java.util.Properties

plugins {
    id("com.android.application")
}

// V6 (5.10.1): no Firebase, no Google sign-in. Minim collects nothing and needs no
// google-services.json: the library stays on the phone and backs up to a folder you pick (Fermata).

// Optional signing key. Put a keystore.properties file (never committed) in the project root
// with storeFile, storePassword, keyAlias and keyPassword to sign builds with your own key.
// Without it, Gradle signs debug builds with the standard Android debug key on your machine.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.minim.music"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.minim.music"
        minSdk = 28
        targetSdk = 34
        versionCode = 81
        versionName = "7.5.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    androidResources {
        // v5.0: Minim is English only; drops the translations the support libraries bring
        localeFilters += listOf("en")
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("minim") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        } else if (rootProject.file("debug.keystore").exists()) {
            // Google AI Studio signs its own local builds with an auto-made debug.keystore in the
            // project root (gitignored). Used only when keystore.properties is absent, so GitHub
            // Actions and Minim's own builds always use Minim's key (checked by fingerprint in CI).
            create("localDebug") {
                storeFile = rootProject.file("debug.keystore")
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        debug {
            (signingConfigs.findByName("minim") ?: signingConfigs.findByName("localDebug"))
                ?.let { signingConfig = it }
            // Shrunk with R8 to keep the APK small
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // 6.9.0 (75): the Robolectric Stats tests need more than Gradle's default 512 MB test heap
        unitTests.all { it.maxHeapSize = "1536m" }
    }

    packaging {
        // Compress dex inside the APK to keep the download small
        dex {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // v5.0: some libraries ship .proto sources nothing reads (Firestore did; kept for the rest)
            excludes += "**/*.proto"
            excludes += "META-INF/DEPENDENCIES"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Core library desugaring required by NewPipeExtractor on Android 9 (API 28)
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.0.4")

    // Core AndroidX & Traditional Views
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")

    // Coroutines for off-main-thread extraction, database, and bitmap work
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    // Media3 ExoPlayer & MediaSessionService (Single authoritative playback engine)
    val media3Version = "1.2.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("androidx.media3:media3-datasource-okhttp:$media3Version")

    // v4.9.5: NewPipeExtractor dev commit e8f8914 (22 Oct 2026), the same one NewPipe Nightly uses.
    // It has the October n-parameter fix (PR #1545 + #1556) and streams from the VISIONOS client.
    implementation("com.github.TeamNewPipe:NewPipeExtractor:e8f89145a830b4d6cae32412007f24ea8b36c73a")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // v5.10.0: Fermata, built from source in fermata/ (a git subtree, see settings.gradle.kts).
    // The version here is only a placeholder: the included build always supplies the modules.
    // It brings WorkManager (work-runtime 2.9.0, which brings Room for its own job database).
    implementation("com.github.UniquelyGaurab.minim-fermata:android:0.2.0-SNAPSHOT")
    // 5.10.1: the same work-runtime Fermata already brings (so no size change), declared here
    // because Settings watches Fermata's backup jobs to keep the status line current.
    // work-runtime-ktx 2.9 is an empty artifact, so it's the plain one.
    implementation("androidx.work:work-runtime:2.9.0")

    // Unit testing
    testImplementation("junit:junit:4.13.2")
    // v4.9.5: fake googlevideo server for the chunked reader tests
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    // hotfix 4.9.10: real Android views in JVM tests (the crash reproduction + crash catcher tests)
    testImplementation("org.robolectric:robolectric:4.11.1")
    testImplementation("androidx.test:core:1.5.0")
    //noinspection GradleDependency
    testImplementation("androidx.work:work-testing:2.9.0")
}
