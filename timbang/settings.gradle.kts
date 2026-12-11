// Google's mirror of Maven Central comes first: Central itself rate-limits (HTTP 429) cloud builders.
val centralMirror = "https://maven-central.storage-download.googleapis.com/maven2"

pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven(centralMirror)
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
