plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The Studio app rewrites these placeholders inside the built APK.
// Keep them in sync with ApkBuilder.kt.
android {
    namespace = "com.bitdroid.homestudio.template"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.bithome.gen.p0000000000000000000000000000000"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false; abortOnError = false }
}
