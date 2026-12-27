plugins {
    id("meel.android.library")
    id("meel.hilt")
}

dependencies {
    api(project(":core:model"))
    api(project(":core:tracking"))
    implementation(project(":core:data"))
    implementation(project(":core:design"))
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.coroutines.play.services)
    api(libs.health.connect)
    implementation(libs.play.fitness)
    implementation(libs.play.location)
    testImplementation(libs.junit)
}
