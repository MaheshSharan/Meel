plugins {
    id("meel.android.library")
    id("meel.compose")
}

dependencies {
    testImplementation(libs.junit)
    api(project(":core:model"))
    implementation(project(":core:design"))
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.coroutines.android)
    implementation(libs.maplibre)
    testImplementation(libs.junit)
}
