pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "tradebot"

include(":core")
include(":cli")

// The Android app needs the Android SDK. Phones running Termux don't have one, so the app module
// is only included where an SDK exists (GitHub CI sets ANDROID_HOME).
if (System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null) {
    include(":app")
}
