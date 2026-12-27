plugins {
    id("meel.android.library")
    id("meel.hilt")
}

dependencies {
    implementation(libs.argon2)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
