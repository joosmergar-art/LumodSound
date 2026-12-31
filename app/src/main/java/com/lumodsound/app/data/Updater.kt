package com.lumodsound.app.data

import com.lumodsound.app.tr
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.lumodsound.app.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class Update(val version: String, val notes: String, val apkUrl: String, val size: Long)

/** Busca el último Release de GitHub, descarga su APK y abre el instalador. */
object Updater {
    private val scope = MainScope()
    var update by mutableStateOf<Update?>(null)
        private set
    var visible by mutableStateOf(false)
    /** null = sin descargar; 0..1 = descargando. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var apk by mutableStateOf<File?>(null)
        private set
    private var checked = false
    private var checking = false

    /** [manual] = pulsado en Configuración: avisa del resultado. Al abrir la app solo aparece si hay algo nuevo. */
    fun check(context: Context, manual: Boolean = false) {
        if ((!manual && checked) || checking) return
        checked = true
        checking = true
        val app = context.applicationContext
        scope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { latest() } }
            checking = false
            val found = result.getOrNull()
            if (found != null && isNewer(found.version, BuildConfig.VERSION_NAME)) {
                if (found.version != update?.version) { apk = null }
                update = found
                visible = true
            } else if (manual) {
                val message = if (result.isFailure) tr("No se pudo comprobar", "Couldn't check for updates") else tr("Ya tienes la última versión", "You're on the latest version")
                Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "LumodSound")
    }

    private fun latest(): Update? {
        check(BuildConfig.GITHUB_REPO.isNotBlank())
        val c = open("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest")
        val json = try {
            JSONObject(c.inputStream.bufferedReader().readText())
        } finally {
            c.disconnect()
        }
        val assets = json.getJSONArray("assets")
        val asset = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
        val notes = (if (json.isNull("body")) "" else json.getString("body"))
            .lines().filterNot { it.contains("Full Changelog") || it.startsWith("<!--") }
            .joinToString("\n") { it.replace(Regex("^#+\\s*"), "").replace("**", "").replace(Regex("^[*-] "), "• ") }
            .trim()
        return Update(
            json.getString("tag_name").removePrefix("v"), notes,
            asset.getString("browser_download_url"), asset.getLong("size")
        )
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val a = remote.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val b = local.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (d != 0) return d > 0
        }
        return false
    }

    fun download(context: Context) {
        val target = update ?: return
        if (progress != null) return
        val app = context.applicationContext
        progress = 0f
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(app.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
                    val file = File(dir, "LumodSound-${target.version}.apk")
                    val c = open(target.apkUrl)
                    try {
                        c.inputStream.use { input ->
                            file.outputStream().use { out ->
                                val buffer = ByteArray(64 * 1024)
                                var done = 0L
                                var shown = 0
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    out.write(buffer, 0, n)
                                    done += n
                                    val percent = (done * 100 / target.size.coerceAtLeast(1)).toInt()
                                    if (percent != shown) {
                                        shown = percent
                                        withContext(Dispatchers.Main) { progress = percent / 100f }
                                    }
                                }
                            }
                        }
                    } finally {
                        c.disconnect()
                    }
                    check(file.length() == target.size) { tr("Descarga incompleta", "Incomplete download") }
                    file
                }
            }
            progress = null
            result.onSuccess { apk = it; install(app) }
                .onFailure { Toast.makeText(app, tr("No se pudo descargar la actualización", "Couldn't download the update"), Toast.LENGTH_SHORT).show() }
        }
    }

    /** Si falta el permiso de instalar, abre su ajuste; al volver basta con tocar "Instalar". */
    fun install(context: Context) {
        val file = apk ?: return
        val intent = if (!context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(context, tr("Activa el permiso y vuelve para instalar", "Enable the permission and come back to install"), Toast.LENGTH_LONG).show()
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        } else {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
