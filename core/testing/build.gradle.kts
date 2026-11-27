plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Fakes shared by unit tests across modules. Never a production dependency.
dependencies {
    api(project(":domain"))
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
}
