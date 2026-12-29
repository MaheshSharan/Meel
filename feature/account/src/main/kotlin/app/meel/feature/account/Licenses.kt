package app.meel.feature.account

/** Something the app ships that someone else made. [texts] are the notices that have to travel with it. */
internal class Component(
    val name: String,
    val license: String,
    val texts: List<Int> = emptyList(),
    /** Left out of builds without Google's libraries. */
    val isGoogles: Boolean = false,
)

/** Checked against the release dependency graph. Update it when a dependency changes. */
internal val components = listOf(
    Component(
        "Meel", "GPL 3.0 only, with an additional permission for Google libraries. Source: github.com/MaheshSharan/Meel",
        listOf(R.raw.license_gpl_exception, R.raw.license_gpl),
    ),
    Component("MapLibre Native", "BSD 2-Clause, with the libraries built into it", listOf(R.raw.license_maplibre)),
    Component("SQLCipher", "BSD 3-Clause, © Zetetic LLC. Includes SQLite, public domain", listOf(R.raw.license_sqlcipher)),
    Component("LibTomCrypt", "Public domain, inside SQLCipher", listOf(R.raw.license_libtomcrypt)),
    Component("Argon2kt", "MIT, © Daniel Hugenroth", listOf(R.raw.license_argon2kt)),
    Component("Argon2", "CC0 or Apache 2.0, inside Argon2kt", listOf(R.raw.license_argon2)),
    Component("Protocol Buffers", "BSD 3-Clause, inside Health Connect", listOf(R.raw.license_protobuf)),
    Component("Checker Framework qualifiers", "MIT", listOf(R.raw.license_checker)),
    Component("Phosphor icons", "MIT", listOf(R.raw.license_phosphor)),
    Component("Mona Sans", "SIL Open Font License 1.1, © GitHub", listOf(R.raw.license_mona_sans)),
    Component(
        "Apache 2.0 libraries",
        "AndroidX and Jetpack Compose, Kotlin and kotlinx, Dagger and Hilt, Guava, Gson, OkHttp, Okio, Timber, javax and Jakarta Inject, JSpecify, JSR-305, Error Prone and J2ObjC annotations",
        listOf(R.raw.license_apache_2),
    ),
    Component("Building footprints", "Google Open Buildings and Microsoft, combined by VIDA. Open Database License (ODbL) 1.0"),
    Component("Esri World Imagery", "Optional, with your own key. Proprietary service under Esri's terms. Powered by Esri"),
    Component("Google Play services and Google ID", "Not open source. Android Software Development Kit License: developer.android.com/studio/terms", isGoogles = true),
)
