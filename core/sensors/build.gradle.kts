plugins {
    id("meel.android.library")
    id("meel.hilt")
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:data"))
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.coroutines.play.services)
    implementation(libs.play.fitness)
    implementation(libs.play.location)
}
