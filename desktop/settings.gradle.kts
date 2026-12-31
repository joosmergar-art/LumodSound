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
        // NewPipeExtractor is distributed through JitPack
        maven("https://jitpack.io")
    }
}

rootProject.name = "LumodSoundDesktop"
