plugins {
    // AGP 9 has built-in Kotlin, so org.jetbrains.kotlin.android is intentionally NOT applied.
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    // The shared module (document, sheet and slide models, readers and writers, the Rust core's bindings) is plain Kotlin/JVM so a
    // desktop build can use it as it is.
    alias(libs.plugins.kotlin.jvm) apply false
}
