// Plugin versions are declared once here. Modules apply them without versions.
// AGP 9 compiles Kotlin itself ("built-in Kotlin"); declaring kotlin.android here only
// pins the Kotlin Gradle plugin version — modules must never apply kotlin.android.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}
