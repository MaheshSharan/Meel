plugins {
    id("meel.feature")
}

dependencies {
    implementation(project(":core:map"))
    implementation(project(":core:sensors"))
    testImplementation(libs.junit)
}
