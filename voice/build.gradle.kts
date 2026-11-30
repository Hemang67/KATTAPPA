plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.kattappa.assistant.voice"
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
}

// The sherpa-onnx native libraries are fetched by tools/fetch-sherpa.sh (pinned version and SHA-256), not committed.
val sherpaLibs = listOf("src/main/jniLibs/arm64-v8a/libsherpa-onnx-jni.so", "src/main/jniLibs/arm64-v8a/libonnxruntime.so")
tasks.named("preBuild") {
    doFirst {
        val missing = sherpaLibs.filterNot { project.file(it).isFile }
        if (missing.isNotEmpty()) throw GradleException("sherpa-onnx libraries missing ($missing). Run: bash tools/fetch-sherpa.sh")
    }
}

dependencies {
    api(project(":domain"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.commons.compress)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.commons.compress)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.truth)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}
