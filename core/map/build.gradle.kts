plugins {
    id("meel.android.library")
    id("meel.compose")
}

dependencies {
    api(project(":core:model"))
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.maplibre)
}
