package com.lumodsound.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Estilo del reproductor grande. true = portada completa (la carátula ocupa todo el ancho arriba y se funde con
 * el fondo); false = el reproductor por defecto (carátula cuadrada con esquinas redondeadas).
 */
class PlayerStyleStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("player_style", Context.MODE_PRIVATE)

    private val _fullCover = MutableStateFlow(prefs.getBoolean("full_cover", true))
    val fullCover: StateFlow<Boolean> = _fullCover.asStateFlow()

    fun setFullCover(v: Boolean) {
        prefs.edit().putBoolean("full_cover", v).apply()
        _fullCover.value = v
    }

    /** Desenfoque progresivo (shader AGSL) del vídeo bajo los controles; solo se aplica en Android 13+. */
    private val _videoBlur = MutableStateFlow(prefs.getBoolean("video_blur", true))
    val videoBlur: StateFlow<Boolean> = _videoBlur.asStateFlow()

    fun setVideoBlur(v: Boolean) {
        prefs.edit().putBoolean("video_blur", v).apply()
        _videoBlur.value = v
    }

    companion object {
        @Volatile private var instance: PlayerStyleStore? = null
        fun get(context: Context): PlayerStyleStore =
            instance ?: synchronized(this) { instance ?: PlayerStyleStore(context).also { instance = it } }
    }
}
