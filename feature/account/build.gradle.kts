plugins {
    id("meel.feature")
}

/** Puts the repository's own license files into the app, so there is no second copy to keep in step. */
abstract class CopyOwnLicense : DefaultTask() {
    @get:InputFile
    abstract val license: RegularFileProperty

    @get:InputFile
    abstract val exception: RegularFileProperty

    @get:OutputDirectory
    abstract val resources: DirectoryProperty

    @TaskAction
    fun copy() {
        val raw = resources.get().dir("raw").asFile.apply { mkdirs() }
        // The licenses screen splits paragraphs at blank lines, whatever line ends the checkout has.
        fun RegularFileProperty.copyAs(name: String) = raw.resolve(name).writeText(get().asFile.readText().replace("\r\n", "\n"))
        license.copyAs("license_gpl.txt")
        exception.copyAs("license_gpl_exception.txt")
    }
}

androidComponents {
    onVariants { variant ->
        val task = tasks.register<CopyOwnLicense>("copy${variant.name.replaceFirstChar(Char::uppercase)}OwnLicense") {
            license = rootProject.layout.projectDirectory.file("LICENSE")
            exception = rootProject.layout.projectDirectory.file("LICENSE-EXCEPTION.md")
        }
        variant.sources.res?.addGeneratedSourceDirectory(task, CopyOwnLicense::resources)
    }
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
