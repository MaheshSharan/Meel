import java.util.Properties

plugins {
    id("meel.android.app")
    id("meel.compose")
    id("meel.hilt")
    id("meel.serialization")
}

// Signing keys stay outside git. Without them the release build is unsigned.
val signing = providers.fileContents(rootProject.layout.projectDirectory.file("keystore.properties")).asText.map { text ->
    Properties().apply { load(text.reader()) }
}.orNull

android {
    signingConfigs {
        if (signing != null) {
            create("release") {
                storeFile = rootProject.file(signing.getProperty("file"))
                storePassword = signing.getProperty("password")
                keyAlias = signing.getProperty("alias")
                keyPassword = signing.getProperty("password")
            }
        }
    }
    // Where a build is handed out from. Each leaves out what that place does not allow.
    flavorDimensions += "store"
    productFlavors {
        // The APK on GitHub, which updates itself.
        create("github") {
            dimension = "store"
            isDefault = true
        }
        // Google Play does the updating.
        create("play") { dimension = "store" }
        // F-Droid and others that take free software only: no Google libraries, and they do the updating.
        create("foss") { dimension = "store" }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
}

dependencies {
    "githubImplementation"(project(":core:selfupdate"))
    "githubImplementation"(project(":core:playservices"))
    "playImplementation"(project(":core:playservices"))
    // Without a client id there is nothing to sign in to, so its libraries stay out too.
    if (!providers.gradleProperty("meel.googleClientId").orNull.isNullOrEmpty()) {
        "githubImplementation"(project(":core:googlesignin"))
        "playImplementation"(project(":core:googlesignin"))
    }
    implementation(project(":core:data"))
    implementation(project(":core:design"))
    implementation(project(":core:map"))
    implementation(project(":core:sensors"))
    implementation(project(":core:update"))
    implementation(project(":feature:account"))
    implementation(project(":feature:activities"))
    implementation(project(":feature:progress"))
    implementation(project(":feature:record"))
    implementation(project(":feature:today"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.hilt.viewmodel.compose)
    implementation(libs.androidx.lifecycle.navigation3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    testImplementation(libs.junit)
}
