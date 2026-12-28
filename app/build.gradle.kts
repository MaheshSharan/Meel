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
