package com.lumodsound.desktop

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    Catalog.init()
    if (args.firstOrNull() == "--selftest") selfTest(File(args.getOrElse(1) { "selftest.log" }))

    application {
        val scope = rememberCoroutineScope()
        val player = remember { Player(scope) }
        Window(
            onCloseRequest = {
                player.release()
                exitApplication()
            },
            title = "LumodSound (beta)",
            icon = painterResource("ic_launcher_foreground.png"),
            state = rememberWindowState(size = DpSize(1100.dp, 720.dp))
        ) {
            App(player)
        }
    }
}

/** Used by the build to check the packaged app: VLC must load; network steps are only reported. */
private fun selfTest(log: File): Nothing {
    log.writeText("")
    fun say(text: String) = log.appendText(text + "\n")
    var code = 0
    try {
        val factory = createVlc()
        say("OK   VLC ${factory.application().version()}")
        try {
            runBlocking {
                val results = Catalog.search("Daft Punk Get Lucky")
                say("OK   search: ${results.songs.size} songs, ${results.albums.size} albums")
                val track = results.songs.first()
                val file = Catalog.audioFile(track)
                say("OK   download: ${file.length()} bytes")
                val player = factory.mediaPlayers().newMediaPlayer()
                player.media().play(file.absolutePath, ":aout=dummy")
                Thread.sleep(3000)
                say("${if (player.status().time() > 0) "OK  " else "WARN"} playback position: ${player.status().time()} ms")
                player.release()
                say("OK   lyrics: ${Catalog.lyrics(track)::class.simpleName}")
            }
        } catch (e: Throwable) {
            say("WARN network step: $e")
        }
        factory.release()
    } catch (e: Throwable) {
        say("FAIL $e")
        code = 1
    }
    exitProcess(code)
}
