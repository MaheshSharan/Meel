plugins {
    id("meel.android.library")
    id("meel.hilt")
    id("meel.room")
    id("meel.serialization")
}

android {
    // The backup test builds the real database, whose Context is never touched but must be constructible.
    testOptions.unitTests.isReturnDefaultValues = true
}

dependencies {
    api(project(":core:model"))
    api(project(":core:tracking"))
    api(project(":core:security"))
    implementation(libs.androidx.sqlite)
    implementation(libs.coroutines.android)
    implementation(libs.sqlcipher)
    testImplementation(libs.androidx.sqlite.bundled)
    testImplementation(libs.junit)
    // The parser Android has built in, for reading GPX files off-device.
    testImplementation(libs.kxml)
}
