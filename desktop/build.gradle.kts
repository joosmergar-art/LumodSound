import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

// These files are shared with the Android app: fix them there and both apps get the fix
val shared = listOf(
    "Models.kt", "ArtistModels.kt", "NewPipeDownloader.kt", "YtMusicApi.kt",
    "Lyrics.kt", "LyricsProviders.kt", "BetterLyrics.kt"
)
val syncShared by tasks.registering(Sync::class) {
    from("../app/src/main/java/com/lumodsound/app/data") { include(shared) }
    into(layout.buildDirectory.dir("shared/com/lumodsound/app/data"))
}

kotlin {
    jvmToolchain(17)
    sourceSets["main"].kotlin.srcDir(layout.buildDirectory.dir("shared"))
}
tasks.named("compileKotlin") { dependsOn(syncShared) }

sourceSets["main"].resources.srcDir("../app/src/main/res/drawable-nodpi")

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.5")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")
    implementation("uk.co.caprica:vlcj:4.8.3")
}

compose.desktop {
    application {
        mainClass = "com.lumodsound.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "LumodSound"
            packageVersion = "1.0.0"
            description = "LumodSound for Windows (beta)"
            includeAllModules = true
            // VLC is copied here by the workflow and shipped inside the app
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            windows {
                iconFile.set(project.file("icons/lumodsound.ico"))
                menu = true
                shortcut = true
                perUserInstall = true
                upgradeUuid = "6f1c2b7e-3a0d-4d6b-9a55-1d0c8e6f4a21"
            }
        }
    }
}
