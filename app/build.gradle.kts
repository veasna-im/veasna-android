import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Big build output can live elsewhere (VEASNA_BUILD_DIR), like the engine build.
val buildRoot: File = System.getenv("VEASNA_BUILD_DIR")?.let { File(it) } ?: rootProject.file("build")
val rustOut = File(buildRoot, "rust")
System.getenv("VEASNA_BUILD_DIR")?.let { layout.buildDirectory.set(File(it, "app")) }

// Where the first signed relay list comes from. Never written in the source: it comes from the
// build (VEASNA_RELAY_LIST_URLS, or veasna.relayListUrls in local.properties).
val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val relayListUrls: String =
    System.getenv("VEASNA_RELAY_LIST_URLS") ?: local.getProperty("veasna.relayListUrls") ?: ""

android {
    namespace = "im.veasna.lite"
    ndkVersion = "29.0.14206865"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "im.veasna.lite"
        minSdk = 28
        targetSdk = 37
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "0.0.1"
        buildConfigField("String", "RELAY_LIST_URLS", "\"${relayListUrls.replace("\"", "")}\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Test builds are signed with a key from the build machine (VEASNA_KEYSTORE …), so one
        // test build can update the next. Without it, release builds use the debug key.
        val ks = System.getenv("VEASNA_KEYSTORE")
        if (ks != null) {
            create("veasna") {
                storeFile = file(ks)
                storePassword = System.getenv("VEASNA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("VEASNA_KEY_ALIAS")
                keyPassword = System.getenv("VEASNA_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The release workflow builds unsigned (VEASNA_UNSIGNED) and signs in a job of its own.
            signingConfig = if (System.getenv("VEASNA_UNSIGNED") != null) null
                else signingConfigs.findByName("veasna") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            kotlin.directories.add(File(rustOut, "kotlin").path)
            jniLibs.directories.add(File(rustOut, "jniLibs").path)
        }
    }

    // One APK per phone type (smaller downloads), and one that fits all.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    packaging {
        jniLibs.useLegacyPackaging = false
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.process)
    implementation(libs.navigation.compose)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.coroutines.android)
    implementation(libs.jna) { artifact { type = "aar" } }
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
}
