plugins {
    id("meel.feature")
}

android {
    buildFeatures { buildConfig = true }
    defaultConfig {
        // Google sign-in stays hidden until this OAuth web client id is set.
        val clientId = providers.gradleProperty("meel.googleClientId").getOrElse("")
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"$clientId\"")
    }
}

dependencies {
    implementation(project(":core:map"))
    implementation(project(":core:sensors"))
    implementation(project(":core:update"))
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.googleid)
    testImplementation(libs.junit)
}
