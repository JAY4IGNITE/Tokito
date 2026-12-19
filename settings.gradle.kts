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
        // The speech engine (sherpa-onnx) is an AAR that scripts/fetch-voices.sh puts here.
        flatDir { dirs("app/libs") }
    }
}
rootProject.name = "Tokito"
include(":app")
