import java.util.Properties
import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuiltArtifactsLoader
import com.android.build.api.variant.FilterConfiguration

// Copies every APK of a variant to build/outputs/named/<variant>/ as Voffice-v<version>-<abi>[-debug].apk
// (arm64-v8a, armeabi-v7a, x64 for x86_64, x86, universal), so the files are recognisable without opening the folder AGP writes them to.
abstract class NameApksTask : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val apkFolder: DirectoryProperty
    @get:Internal abstract val builtArtifactsLoader: Property<BuiltArtifactsLoader>
    @get:Input abstract val baseName: Property<String>
    @get:Input abstract val suffix: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun run() {
        val built = builtArtifactsLoader.get().load(apkFolder.get()) ?: throw GradleException("No APKs found in ${apkFolder.get().asFile}")
        val dest = outputDir.get().asFile
        dest.mkdirs()
        dest.listFiles { f -> f.name.endsWith(".apk") }?.forEach { it.delete() } // old APKs only; the bundle copy stays
        for (el in built.elements) {
            val file = File(el.outputFile)
            // AGP names split APKs app-<abi>-<type>.apk; check x86_64 before x86 because the second name is a prefix of the first.
            val abi = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86").firstOrNull { file.name.contains("-$it") } ?: "universal"
            val label = if (abi == "x86_64") "x64" else abi
            val target = File(dest, "${baseName.get()}-$label${suffix.get()}.apk")
            file.copyTo(target, overwrite = true)
            logger.lifecycle("APK: ${target.absolutePath}")
        }
    }
}

// Copies the app bundle of a variant to build/outputs/named/<variant>/ as Voffice-v<version>[-debug].aab.
abstract class NameBundleTask : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val bundle: RegularFileProperty
    @get:Input abstract val baseName: Property<String>
    @get:Input abstract val suffix: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun run() {
        val dest = outputDir.get().asFile
        dest.mkdirs()
        dest.listFiles { f -> f.name.endsWith(".aab") }?.forEach { it.delete() }
        val target = File(dest, "${baseName.get()}${suffix.get()}.aab")
        bundle.get().asFile.copyTo(target, overwrite = true)
        logger.lifecycle("Bundle: ${target.absolutePath}")
    }
}

val appVersion = "2.5.4"

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// ABIs and APK layout (see README "Building"):
//   -Pabis=arm64-v8a,armeabi-v7a,x86_64,x86   which CPU architectures to build (default: all four)
//   -Psplits=false                            one APK holding every selected ABI instead of one APK per ABI
//   -Puniversal=false                         do not also write the extra "universal" APK next to the per-ABI ones
val abiList = ((findProperty("abis") as String?) ?: "arm64-v8a,armeabi-v7a,x86_64,x86").split(",").map { it.trim() }.filter { it.isNotEmpty() }
// An app bundle (.aab) cannot be built with ABI splits on (AGP fails with "Multiple shrunk-resources files"); Play splits a bundle
// by ABI itself. So splits are switched off whenever a bundle task is asked for, e.g. :app:bundleRelease.
val buildingBundle = gradle.startParameter.taskNames.any { it.substringAfterLast(':').startsWith("bundle") }
val splitApks = (findProperty("splits") as String?) != "false" && !buildingBundle
val universalApk = (findProperty("universal") as String?) != "false"

android {
    namespace = "in.visheshraghuvanshi.voffice"
    // Without an installed NDK of this version AGP cannot strip the release libraries ("Unable to strip the following libraries").
    ndkVersion = providers.gradleProperty("voffice.ndkVersion").get()
    // Android 17 QPR2 (SDK 37.2). Minor SDK levels add APIs only, so targetSdk stays 37 (it takes no minor level).
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "in.visheshraghuvanshi.voffice"
        minSdk = 29
        targetSdk = 37
        versionCode = 19
        versionName = appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The Rust core and the ML Kit text recognition models ship native code for 4 ABIs, which is most of the APK size, so by default every ABI gets its own APK
        // (app-arm64-v8a-debug.apk, app-armeabi-v7a-debug.apk, app-x86_64-debug.apk, app-x86-debug.apk, plus a
        // universal one). With -Psplits=false there is a single APK with the selected ABIs. A Play bundle (.aab) is split by the store.
        if (!splitApks) ndk { abiFilters += abiList }
    }
    splits {
        abi {
            isEnable = splitApks
            if (splitApks) {
                reset()
                include(*abiList.toTypedArray())
                isUniversalApk = universalApk
            }
        }
    }

    // One build, for Google Play.
    // The dependency metadata stays in the bundle (Google Play reads it for SDK notices) and out of the APKs.
    dependenciesInfo { includeInApk = false; includeInBundle = true }
    testOptions { unitTests { isReturnDefaultValues = true; isIncludeAndroidResources = true } }
    sourceSets {
        // The corpus of real files lives once, in voffice-core (rust/core/tests/fixtures); the app tests open it from the
        // classpath, and the shared tests open the same files through corpus.dir. :shared keeps a few files of its own.
        getByName("test") {
            resources.directories.add(project(":shared").projectDir.resolve("src/test/resources").path)
            resources.directories.add((project.extensions.extraProperties.get("vofficeCoreDir") as File).resolve("rust/core/tests/fixtures").path)
        }
        // The emulator tests open a few of them too (form.pdf is the one of the app tests).
        getByName("androidTest") {
            assets.directories.add((project.extensions.extraProperties.get("vofficeCoreDir") as File).resolve("rust/core/tests/fixtures/corpus").path)
            assets.directories.add((project.extensions.extraProperties.get("vofficeCoreDir") as File).resolve("rust/core/tests/fixtures/encrypted").path)
            assets.directories.add(projectDir.resolve("src/test/resources/pdf").path)
        }
    }

    androidResources { generateLocaleConfig = true } // lets Android 13+ show per-app language choices
    // The in-app language picker can switch to any translation, so a Play bundle must keep every language in the base APK.
    bundle { language { enableSplit = false } }

    // Release signing from the environment or a git-ignored keystore.properties (see fastlane/README or
    // keystore.properties.example); without either, release builds are unsigned, as before.
    signingConfigs {
        create("release") {
            val propsFile = rootProject.file("keystore.properties")
            val props = if (propsFile.isFile) Properties().apply { propsFile.inputStream().use { load(it) } } else null
            fun setting(name: String, env: String) = props?.getProperty(name) ?: System.getenv(env)
            val store = setting("storeFile", "VOFFICE_KEYSTORE")
            if (store != null) {
                storeFile = rootProject.file(store)
                storePassword = setting("storePassword", "VOFFICE_KEYSTORE_PASSWORD")
                keyAlias = setting("keyAlias", "VOFFICE_KEY_ALIAS")
                keyPassword = setting("keyPassword", "VOFFICE_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingConfigs.getByName("release").storeFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    // Android lint is a CI gate: a new error fails the build. The issues that were there when the gate came are listed in
    // lint-baseline.xml (made by the "Lint baseline" workflow, or ./gradlew :app:updateLintBaseline) and fixed over time.
    lint {
        baseline = file("lint-baseline.xml")
        abortOnError = true
        checkDependencies = false
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        jniLibs.useLegacyPackaging = true // compress native libs inside the APK (smaller download; installs a little larger)
        // JNA ships libjnidispatch.so prebuilt, and the NDK strip tool cannot process it: package it as it is, without the build note.
        jniLibs.keepDebugSymbols += "**/libjnidispatch.so"
    }
}

// Every per-ABI APK needs its own versionCode (stores and `adb install -r` compare them): base * 10 + ABI number, universal = base * 10.
if (splitApks) {
    val abiNumbers = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2, "x86" to 3, "x86_64" to 4)
    androidComponents {
        onVariants { variant ->
            variant.outputs.forEach { output ->
                val abi = output.filters.find { it.filterType == FilterConfiguration.FilterType.ABI }?.identifier
                output.versionCode.set((output.versionCode.orNull ?: 1) * 10 + (abiNumbers[abi] ?: 0))
            }
        }
    }
}

androidComponents {
    onVariants { variant ->
        val cap = variant.name.replaceFirstChar { it.uppercase() }
        // The name comes from the variant's own versionName, so it stays correct when the version changes.
        val name = variant.outputs.first().versionName.map { "Voffice-v$it" }.orElse("Voffice-v$appVersion")
        val typeSuffix = if (variant.buildType == "release") "" else "-${variant.buildType}"
        val outDir = layout.buildDirectory.dir("outputs/named/${variant.name}")
        val naming = tasks.register<NameApksTask>("nameApks$cap") {
            apkFolder.set(variant.artifacts.get(SingleArtifact.APK))
            builtArtifactsLoader.set(variant.artifacts.getBuiltArtifactsLoader())
            baseName.set(name)
            suffix.set(typeSuffix)
            outputDir.set(outDir)
        }
        tasks.matching { it.name == "assemble$cap" }.configureEach { finalizedBy(naming) }
        val bundleNaming = tasks.register<NameBundleTask>("nameBundle$cap") {
            bundle.set(variant.artifacts.get(SingleArtifact.BUNDLE))
            baseName.set(name)
            suffix.set(typeSuffix)
            outputDir.set(outDir)
        }
        tasks.matching { it.name == "bundle$cap" }.configureEach { finalizedBy(bundleNaming) }
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(platform(libs.compose.bom))
    // ui, foundation and animation come with material3.
    // Expressive components (ButtonGroup, FAB menu, floating toolbar, LoadingIndicator, MaterialShapes...) are in the 1.5 line,
    // stable since November 2026. Pinned so that an older BOM mapping can never pull it back (the higher version wins).
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended) // trimmed by R8 in release

    implementation(libs.androidx.core)                         // core-ktx is empty since 1.19; its extensions are in core
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.window)                       // fold / posture awareness

    // PDF, image and spreadsheet work runs in the Rust core (rust/); the UniFFI Kotlin bindings call it through JNA.
    implementation(libs.jna) { artifact { type = "aar" } }

    // Scanner: CameraX.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // Text recognition: ML Kit Text Recognition v2 with the bundled models (in the APK, so no download and no Google Play services).
    // The non-Latin models also read Latin text. ML Kit's usage logging adds the INTERNET permission, which the manifest removes.
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.text.recognition.devanagari)
    implementation(libs.mlkit.text.recognition.chinese)
    implementation(libs.mlkit.text.recognition.japanese)
    implementation(libs.mlkit.text.recognition.korean)

    testImplementation(libs.junit)
    // Unit tests call the real Rust core on the host: the desktop JNA jar (the app uses the Android AAR) plus the host library that
    // rust/build-android.sh builds for binding generation (rust/target/debug/libdocuments_ffi.so).
    testImplementation(libs.jna)
    // Robolectric runs Android code (XML parsers, bitmaps, Compose screens) on the JVM; Roborazzi saves screenshots of screens.
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.espresso.core)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.compose.ui.test.manifest)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

// Native core (Rust): built by the shared module's buildRustCore task (bindings there, libraries into src/rust/jniLibs here).
run {
    // rust/ lives in voffice-core (see settings.gradle.kts for how that checkout is found).
    val rustDir = (extensions.extraProperties.get("vofficeCoreDir") as java.io.File).resolve("rust")
    val buildRustCore = ":shared:buildRustCore"
    tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(buildRustCore) }
    tasks.withType<Test>().configureEach {
        dependsOn(buildRustCore)
        // RUSTLIB=<folder> runs the tests against another build of the library (for example target/release, for large files).
        systemProperty("jna.library.path", (System.getenv("RUSTLIB") ?: rustDir.resolve("target/debug").absolutePath))
        // Screenshots: ./gradlew testDebugUnitTest -Pshots  writes PNGs to app/build/outputs/roborazzi
        systemProperty("roborazzi.test.record", if (project.hasProperty("shots")) "true" else "false")
        // -Pdark runs the screen tests in dark mode; with -Pshots it also writes a picture of each step to app/build/outputs/dark-steps.
        systemProperty("shots.dark", if (project.hasProperty("dark")) "true" else "false")
        systemProperty("robolectric.graphicsMode", "NATIVE")
        // Real-world files outside git: -Psamples=/path/to/folder (SampleScreensTest opens each one in its screen).
        project.findProperty("samples")?.let { systemProperty("samples.dir", it.toString()) }
        // Which damaged files DamagedNumbersTest makes: -Pdamaged.first=<seed> -Pdamaged.files=<how many of each file>.
        for (k in listOf("damaged.first", "damaged.files")) project.findProperty(k)?.let { systemProperty(k, it.toString()) }
        maxHeapSize = "3g"
        // UniFFI's Android cleaner uses android.system.SystemCleaner (API 34+); Robolectric implements it with a JDK-internal class.
        jvmArgs("--add-exports=java.base/jdk.internal.ref=ALL-UNNAMED", "--add-opens=java.base/jdk.internal.ref=ALL-UNNAMED")
        // Full failure messages and stack traces in the console (the XML reports are easy to lose).
        testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; showStackTraces = true }
    }
    androidComponents {
        onVariants { variant ->
            variant.sources.jniLibs?.addStaticSourceDirectory("src/rust/jniLibs")
        }
    }
}
