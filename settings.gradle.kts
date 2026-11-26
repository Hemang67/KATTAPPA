pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "kattappa"

include(":app")
include(":core:common")
include(":core:data")
include(":core:designsystem")
include(":core:testing")
include(":domain")
include(":integration")
include(":updater")
include(":voice")
include(":feature:launcher")
include(":feature:settings")
include(":feature:onboarding")
