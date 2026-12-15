// The Windows app. A build of its own, so the Android one is left alone: run it with ..\gradlew -p desktop run
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
        maven("https://jitpack.io")
    }
}

rootProject.name = "tachiredo-desktop"
