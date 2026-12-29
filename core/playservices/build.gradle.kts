// Everything that needs Google Play services. Builds free of them leave this module out.
plugins {
    id("meel.android.library")
    id("meel.hilt")
}

dependencies {
    implementation(project(":core:sensors"))
    implementation(libs.androidx.core)
    implementation(libs.coroutines.play.services)
    implementation(libs.play.fitness)
    implementation(libs.play.location)
}
