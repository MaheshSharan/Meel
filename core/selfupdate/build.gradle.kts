// Only in builds that update themselves; a store does it for the others.
plugins {
    id("meel.android.library")
    id("meel.hilt")
    id("meel.serialization")
}

dependencies {
    implementation(project(":core:update"))
    implementation(libs.androidx.core)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
