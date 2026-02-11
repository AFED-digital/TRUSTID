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

rootProject.name = "TrustID Android SDK"

include(":trustid-sdk-core")
include(":trustid-sdk-camera")
include(":trustid-sdk-ml")
include(":trustid-sdk-ui")
include(":trustid-sdk")
include(":sample-app")
