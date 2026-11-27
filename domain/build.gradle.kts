plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":core:common"))
    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.icu4j)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(project(":core:testing"))
}
