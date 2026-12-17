pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
rootProject.name = "voffice-android"
include(":app")

// The shared logic (Kotlin models/codecs + the Rust core) lives in voffice-core and is included as :shared, so
// implementation(project(":shared")) and :shared:buildRustCore work exactly as they did in the monorepo.
// It is found, in order: -PvofficeCoreDir=<path>, $VOFFICE_CORE_DIR, a sibling ../voffice-core checkout (the usual
// local layout, so core edits are picked up live), then the voffice-core git submodule inside this repository
// (git clone --recurse-submodules, or git submodule update --init).
val coreDir = listOfNotNull(
    (gradle.startParameter.projectProperties["vofficeCoreDir"])?.let { file(it) },
    System.getenv("VOFFICE_CORE_DIR")?.let { file(it) },
    file("../voffice-core"),
    file("voffice-core"),
).firstOrNull { it.resolve("shared/build.gradle.kts").isFile }
    ?: throw GradleException(
        "voffice-core not found. Clone it next to this repository " +
            "(git clone https://github.com/vishesh0x/voffice-core ../voffice-core), " +
            "initialise the submodule (git submodule update --init), or pass -PvofficeCoreDir=<path>."
    )
include(":shared")
project(":shared").projectDir = coreDir.resolve("shared")

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
    // One version catalog for every repository, kept in voffice-core so versions cannot drift.
    versionCatalogs {
        create("libs") { from(files(coreDir.resolve("gradle/libs.versions.toml"))) }
    }
}

// Warn (never fail) when the core checkout is not the version this app declares in gradle.properties: a sibling
// checkout ahead of the app is normal during development, a stale submodule is not.
val coreVersion = coreDir.resolve("VERSION").takeIf { it.isFile }?.readText()?.trim()
val expectedCoreVersion = file("gradle.properties").readLines()
    .firstOrNull { it.startsWith("voffice.coreVersion=") }?.substringAfter('=')?.trim()
if (coreVersion != null && expectedCoreVersion != null && coreVersion != expectedCoreVersion) {
    val message = "voffice: using voffice-core $coreVersion from $coreDir, but gradle.properties declares voffice.coreVersion=$expectedCoreVersion"
    // CI and release builds pass -Pvoffice.strictCoreVersion=true so a stale submodule fails instead of warning.
    if (gradle.startParameter.projectProperties["voffice.strictCoreVersion"] == "true") throw GradleException(message)
    println(message)
}
