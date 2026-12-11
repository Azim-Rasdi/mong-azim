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
rootProject.name = "timbang"
include(":core")

// :app needs the Android SDK; include it only where one is installed.
val localSdk = file("local.properties").takeIf { it.exists() }
    ?.readLines()?.any { it.startsWith("sdk.dir=") } == true
if (System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null || localSdk) {
    include(":app")
}
