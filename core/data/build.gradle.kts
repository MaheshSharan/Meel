plugins {
    id("meel.android.library")
    id("meel.hilt")
    id("meel.room")
    id("meel.serialization")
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
}
