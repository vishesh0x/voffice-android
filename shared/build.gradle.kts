// Kotlin model/glue layer of the Android app: document / sheet / slide models, observable state, and the UniFFI
// record glue over the Rust engine in voffice-core (all format codecs and logic are Rust there). No Android
// framework classes, but this module is Android's: it moved here from voffice-core on 2026-12-18 when core became
// pure Rust (history: the module was written in the monorepo, then lived in voffice-core, now here).
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// ABIs of the native libraries, the same -Pabis property as the app (see app/build.gradle.kts).
val abiList = ((findProperty("abis") as String?) ?: "arm64-v8a,armeabi-v7a,x86_64,x86").split(",").map { it.trim() }.filter { it.isNotEmpty() }
// rust/ lives in voffice-core; settings.gradle.kts resolves that checkout (-PvofficeCoreDir, $VOFFICE_CORE_DIR,
// sibling ../voffice-core, or the voffice-core submodule) and passes it as the vofficeCoreDir extra property.
val coreDir = extensions.extraProperties.get("vofficeCoreDir") as java.io.File
val rustDir = coreDir.resolve("rust")
// Where the Android native libraries go: voffice.jniLibsDir in gradle.properties (app/src/rust/jniLibs);
// without it, they land in shared/build/jniLibs.
val jniLibsDir = (findProperty("voffice.jniLibsDir") as String?)?.let { rootProject.file(it) }
    ?: layout.buildDirectory.dir("jniLibs").get().asFile

// Native core (Rust): builds rust/ for the app's ABIs into jniLibsDir and generates the UniFFI Kotlin bindings into
// src/rust/kotlin. Needs rustup, cargo-ndk and the Android NDK (see rust/README.md); missing Rust targets are installed.
// With -PhostOnly=true it builds only the host library and bindings (rust/build-host.sh): no NDK, no cargo-ndk —
// that is all the shared JVM tests need (no NDK), and what Android CI runs for :shared:test.
val hostOnly = findProperty("hostOnly") == "true" || findProperty("voffice.hostOnly") == "true"
val buildRustCore = tasks.register<Exec>("buildRustCore") {
    group = "build"
    description = "Builds the Rust core (Android ABIs, or host-only with -PhostOnly=true) and generates the UniFFI Kotlin bindings"
    workingDir = rustDir
    if (hostOnly) {
        commandLine("bash", "build-host.sh", file("src/rust/kotlin").absolutePath)
    } else {
        environment("ABIS", abiList.joinToString(" "))
        environment("NDK_VERSION", providers.gradleProperty("voffice.ndkVersion").get())
        commandLine("bash", "build-android.sh", file("src/rust/kotlin").absolutePath, jniLibsDir.absolutePath)
    }
    inputs.dir(rustDir.resolve("core/src"))
    inputs.dir(rustDir.resolve("ffi/src"))
    inputs.dir(rustDir.resolve("uniffi-bindgen/src"))
    inputs.files(rustDir.resolve("Cargo.toml"), rustDir.resolve("Cargo.lock"), rustDir.resolve("core/Cargo.toml"), rustDir.resolve("ffi/Cargo.toml"),
        rustDir.resolve("ffi/uniffi.toml"), rustDir.resolve("build-android.sh"), rustDir.resolve("build-host.sh"), rustDir.resolve("paths.sh"))
    inputs.property("abis", abiList)
    inputs.property("hostOnly", hostOnly)
    if (!hostOnly) {
        inputs.property("ndk", providers.gradleProperty("voffice.ndkVersion"))
        outputs.dir(jniLibsDir)
    }
    outputs.dir(file("src/rust/kotlin/documents"))
}
sourceSets { main { kotlin.srcDir("src/rust/kotlin") } }
tasks.named("compileKotlin") { dependsOn(buildRustCore) }

dependencies {
    // Editable models are Compose snapshot state (the screens observe them); runtime and ui-text exist for Android and desktop JVM.
    api(platform(libs.compose.bom))
    api(libs.compose.runtime)
    api(libs.compose.ui.text)
    // Supplied by the platform: Android has its own JNA (the app adds the AAR) and the XmlPull parser; a desktop app adds jna + kxml2.
    compileOnly(libs.jna)
    compileOnly(libs.xmlpull)

    testImplementation(libs.junit)
    // ModelSyncTest builds every FFI record with all its fields set, by reflection.
    testImplementation(kotlin("reflect"))
    testImplementation(libs.jna)
    testImplementation(libs.kxml2)
}

// The test files of voffice-core: on the test classpath (getResource("/corpus/...")) and as fixtures.dir. This module keeps
// only the few files that the core does not have (src/test/resources).
val coreFixtures = coreDir.resolve("rust/core/tests/fixtures")
sourceSets["test"].resources.srcDir(coreFixtures)

tasks.test {
    dependsOn(buildRustCore)
    // RUSTLIB=<folder> runs the tests against another build of the library (for example target/release, for EngineBenchmark).
    systemProperty("jna.library.path", (System.getenv("RUSTLIB") ?: rustDir.resolve("target/debug").absolutePath))
    // The corpus of real files the format tests open: the single copy in voffice-core (rust/core/tests/fixtures), which
    // the core's own tests use too, so the two cannot drift. voffice.corpusDir can override it.
    systemProperty("corpus.dir", ((findProperty("voffice.corpusDir") as String?)?.let { rootProject.file(it) }
        ?: coreFixtures.resolve("corpus")).absolutePath)
    systemProperty("fixtures.dir", coreFixtures.absolutePath)
    // Optional folder of real-world files (too large to keep in git): ./gradlew :shared:test -Psamples=/path/to/folder
    providers.gradleProperty("samples").orNull?.let { systemProperty("samples.dir", it); outputs.upToDateWhen { false } }
    // The cases both engines must agree on (SharedCasesTest, OracleParityTest), from the core submodule.
    systemProperty("engine.cases", rustDir.resolve("testdata/engine_cases.tsv").absolutePath)
    maxHeapSize = "2g"
}
