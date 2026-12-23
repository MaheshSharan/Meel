plugins {
    id("com.google.devtools.ksp")
    id("androidx.room3")
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    "implementation"(lib("room3-runtime"))
    "ksp"(lib("room3-compiler"))
}
