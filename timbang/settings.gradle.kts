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
        // Google's mirror of Maven Central, for Robolectric's large runtime jar (Central rate-limits it).
        exclusiveContent {
            forRepository { maven("https://maven-central.storage-download.googleapis.com/maven2") }
            filter { includeModule("org.robolectric", "android-all-instrumented") }
        }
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
