plugins {
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

// shortcut: Hilt 2.61 reads Kotlin metadata only up to 2.4, drop this once Hilt supports 2.5
configurations.configureEach {
    resolutionStrategy.force(lib("kotlin-metadata"))
}

dependencies {
    "implementation"(lib("hilt-android"))
    "ksp"(lib("hilt-compiler"))
}
