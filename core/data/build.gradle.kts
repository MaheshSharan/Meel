plugins {
    id("meel.android.library")
    id("meel.hilt")
    id("meel.room")
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:security"))
    implementation(project(":core:tracking"))
    implementation(libs.androidx.sqlite)
    implementation(libs.sqlcipher)
}
