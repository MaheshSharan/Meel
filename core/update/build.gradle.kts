plugins {
    id("meel.android.library")
    id("meel.hilt")
}

dependencies {
    api(libs.coroutines.android)
    // Holds the older AndroidX libraries that Hilt brings in at the versions the app uses.
    implementation(libs.androidx.core)
    testImplementation(libs.junit)
}
