plugins {
    id("com.android.application")
}

val meelVersion = providers.gradleProperty("meel.version").get()

android {
    namespace = "app.meel"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    defaultConfig {
        applicationId = "app.meel"
        targetSdk = 37
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        versionName = meelVersion
        // x.y or x.y.z: a version without a patch number counts as patch 0.
        versionCode = (meelVersion.split('.').map(String::toInt) + 0).let { (major, minor, patch) -> major * 10_000 + minor * 100 + patch }
    }
}
