import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

/** versionCode = X*10000 + Y*100 + Z for versionName "X.Y.Z". Anything else fails the build. */
fun versionCodeOf(name: String): Int {
    val match = Regex("""^(\d+)\.(\d+)\.(\d+)$""").matchEntire(name)
        ?: throw GradleException("kattappa.versionName must be X.Y.Z (digits only), but was '$name'.")
    val (major, minor, patch) = match.destructured
    return major.toInt() * 10000 + minor.toInt() * 100 + patch.toInt()
}

fun prop(name: String): String = providers.gradleProperty(name).getOrElse("")

/** Quote a value for a BuildConfig String field. */
fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val kattappaVersionName: String = prop("kattappa.versionName")

/**
 * Release signing: environment variables (CI) win, else the git-ignored keystore.properties
 * (this PC). With neither, release builds are produced unsigned.
 */
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use(::load)
}
fun signing(env: String, key: String): String? =
    providers.environmentVariable(env).orNull?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(key)
val releaseStoreFile = signing("KATTAPPA_KEYSTORE_FILE", "storeFile")

android {
    namespace = "com.kattappa.assistant"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.kattappa.assistant"
        minSdk = 31
        targetSdk = 36
        versionName = kattappaVersionName
        versionCode = versionCodeOf(kattappaVersionName)

        buildConfigField("String", "UPDATE_REPO", quoted(prop("kattappa.updateRepo")))
        buildConfigField("String", "UPDATE_API_BASE", quoted(prop("kattappa.updateApiBase")))
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = signing("KATTAPPA_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signing("KATTAPPA_KEY_ALIAS", "keyAlias")
                keyPassword = signing("KATTAPPA_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            // `-Pkattappa.minifyDebug=true` runs the release shrinker on a debug build (it has the emulator's x86_64
            // libraries), so shrinker mistakes can be found on the emulator; the release build only runs on an arm64 phone.
            if (project.findProperty("kattappa.minifyDebug") == "true") {
                isMinifyEnabled = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            }
            // Debug builds are signed with the per-machine debug key: no pin (the installed-key check still applies).
            buildConfigField("String", "UPDATE_CERT_SHA256", quoted(""))
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("String", "UPDATE_CERT_SHA256", quoted(prop("kattappa.releaseCertSha256")))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":domain"))
    implementation(project(":integration"))
    implementation(project(":updater"))
    implementation(project(":voice"))
    implementation(project(":feature:launcher"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:onboarding"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.kotlinx.coroutines.test)
}
