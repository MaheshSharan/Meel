// Only in builds that have an OAuth web client id.
plugins {
    // The screens' base, so the libraries shared with the app resolve at the versions the app ships.
    id("meel.feature")
}

android {
    buildFeatures { buildConfig = true }
    defaultConfig {
        val clientId = providers.gradleProperty("meel.googleClientId").getOrElse("")
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"$clientId\"")
    }
}

dependencies {
    implementation(project(":core:map"))
    implementation(project(":core:security"))
    implementation(project(":core:playservices"))
    implementation(project(":core:sensors"))
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.googleid)
}
