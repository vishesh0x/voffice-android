plugins {
    // AGP 9 has built-in Kotlin, so org.jetbrains.kotlin.android is intentionally NOT applied.
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    // The shared module (document, sheet and slide models + UniFFI glue over the Rust core) is plain Kotlin/JVM.
    alias(libs.plugins.kotlin.jvm) apply false
}
