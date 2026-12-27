plugins {
    id("meel.android.library")
    id("meel.hilt")
    id("meel.serialization")
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
