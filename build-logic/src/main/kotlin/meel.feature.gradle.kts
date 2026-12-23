plugins {
    id("meel.android.library")
    id("meel.compose")
    id("meel.hilt")
}

dependencies {
    "implementation"(project(":core:model"))
    "implementation"(project(":core:design"))
    "implementation"(project(":core:data"))
    "implementation"(lib("androidx-activity-compose"))
    "implementation"(lib("androidx-hilt-viewmodel-compose"))
    "implementation"(lib("androidx-lifecycle-runtime-compose"))
}
