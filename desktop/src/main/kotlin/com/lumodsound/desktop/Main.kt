package com.lumodsound.desktop

import androidx.compose.runtime.LaunchedEffect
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
import javax.swing.JOptionPane
import kotlin.system.exitProcess

private val startupLog = File(
    File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "LumodSound"), "startup.log"
)

private fun note(text: String) {
    runCatching { startupLog.appendText(text + "\n") }
}

/** The installed app has no console: without this a failure closes it with no message at all. */
private fun crash(error: Throwable) {
    note("CRASH " + error.stackTraceToString())
    runCatching {
        JOptionPane.showMessageDialog(
            null,
            "LumodSound: $error\n\n${startupLog.absolutePath}",
            "LumodSound",
            JOptionPane.ERROR_MESSAGE
        )
    }
    exitProcess(1)
}

fun main(args: Array<String>) {
    runCatching {
        startupLog.parentFile.mkdirs()
        startupLog.writeText("")
    }
    note("start: Java ${System.getProperty("java.version")}, ${System.getProperty("os.name")} ${System.getProperty("os.arch")}")
    Thread.setDefaultUncaughtExceptionHandler { _, error -> crash(error) }
    // Some graphics drivers close the app without any error; drawing in software avoids them
    if (System.getProperty("skiko.renderApi") == null) System.setProperty("skiko.renderApi", "SOFTWARE")
    try {
        start(args)
    } catch (e: Throwable) {
        crash(e)
    }
}

private fun start(args: Array<String>) {
    Catalog.init()
    note("catalog ready")
    if (args.firstOrNull() == "--selftest") selfTest(File(args.getOrElse(1) { "selftest.log" }))

    application {
        val scope = rememberCoroutineScope()
        val player = remember { Player(scope).also { note("player ready") } }
        Window(
            onCloseRequest = {
                player.release()
                exitApplication()
            },
            title = "LumodSound (beta)",
            icon = painterResource("ic_launcher_foreground.png"),
            state = rememberWindowState(size = DpSize(1100.dp, 720.dp))
        ) {
            LaunchedEffect(Unit) { note("window shown") }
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
