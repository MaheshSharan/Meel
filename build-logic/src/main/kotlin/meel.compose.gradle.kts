plugins {
    id("org.jetbrains.kotlin.plugin.compose")
}

dependencies {
    "implementation"(platform(lib("compose-bom")))
    "implementation"(lib("compose-ui"))
    "implementation"(lib("compose-material3"))
}
