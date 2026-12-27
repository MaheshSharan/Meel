plugins {
    id("meel.feature")
}

dependencies {
    implementation(project(":core:map"))
    implementation(libs.androidx.core)
    testImplementation(libs.junit)
}
