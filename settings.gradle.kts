pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "dualsense-update"

include(":domain")
include(":protocol")
include(":firmware")
include(":transport-usb")
include(":update-service")
include(":transport-bt")
include(":app")
