plugins {
    id("meel.android.app")
    id("meel.compose")
    id("meel.hilt")
}

android {
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:map"))
    implementation(project(":core:sensors"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.hilt.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
