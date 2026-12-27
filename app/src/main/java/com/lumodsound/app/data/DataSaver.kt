package com.lumodsound.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Modo ahorro de datos: audio de menor calidad (también en las descargas), sin precargar la siguiente canción, sin
 * Canvas de Spotify y vídeos a 360p como mucho. Es estado de Compose: la pantalla se actualiza al cambiarlo.
 */
object DataSaver {
    /** Calidad de audio buscada con el ahorro activado, en kbps. */
    const val TARGET_KBPS = 70

    var enabled by mutableStateOf(false)
        private set

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("data_saver", Context.MODE_PRIVATE)

    fun init(context: Context) {
        enabled = prefs(context).getBoolean("enabled", false)
    }

    fun set(context: Context, on: Boolean) {
        enabled = on
        prefs(context).edit().putBoolean("enabled", on).apply()
        // Las direcciones ya resueltas apuntan a la calidad anterior
        MusicRepository.forgetResolvedAudio()
    }
}
