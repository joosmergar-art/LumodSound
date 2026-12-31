package com.lumodsound.app.data

import com.lumodsound.app.tr
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Proveedores de letras. El orden de declaración es el orden por defecto (el primero tiene más prioridad), igual que
 * en BitChord: LRC.red va arriba porque casi siempre trae la letra por palabras.
 */
enum class LyricsSource(val label: String, private val es: String, private val en: String) {
    LRC_RED("LRC.red", "Letra por palabras (TTML) por ISRC", "Word-synced lyrics (TTML) by ISRC"),
    LRCLIB("LRCLIB", "Letra sincronizada por líneas, base abierta", "Line-synced lyrics, open database"),
    LASTWAVE("LastWave Lyrics", "Letra sincronizada por líneas o palabras", "Line- or word-synced lyrics"),
    BINI_LYRICS("BiniLyrics", "Letra por palabras o líneas por ISRC", "Word- or line-synced lyrics by ISRC"),
    BETTER_LYRICS("BetterLyrics", "Letra por sílabas", "Syllable-synced lyrics"),
    SPOTIFY("Spotify", "Solo con la sesión de Spotify iniciada", "Only while signed in to Spotify"),
    UNISON("Unison", "Letras enviadas por la comunidad", "Community-submitted lyrics"),
    KUGOU("KuGou", "Letra sincronizada por líneas", "Line-synced lyrics"),
    YOUTUBE_MUSIC("YouTube Music", "La letra que trae YouTube Music, sin tiempos", "YouTube Music's own lyrics, not synced"),
    GENIUS("Genius", "Letra sin tiempos", "Unsynced lyrics");

    val detail: String get() = tr(es, en)


    companion object {
        /** Orden guardado + los proveedores nuevos que no estaban: cada uno entra justo tras el que lo precede por defecto. */
        fun ordered(saved: List<LyricsSource>): List<LyricsSource> {
            val out = saved.distinct().toMutableList()
            for (s in entries) {
                if (s in out) continue
                val prev = entries.getOrNull(s.ordinal - 1)
                val at = prev?.let { out.indexOf(it) }?.takeIf { it >= 0 }?.plus(1) ?: 0
                out.add(at, s)
            }
            return out
        }
    }
}

data class LyricsSourceSettings(
    val enabled: Set<LyricsSource> = LyricsSource.entries.toSet(),
    val order: List<LyricsSource> = LyricsSource.entries.toList(),
    /**
     * Apagado: gana la letra del proveedor con más prioridad que conteste, tenga o no palabras sincronizadas.
     * Encendido: una letra solo por líneas se guarda de reserva y se sigue buscando una por palabras en los demás.
     */
    val prioritizeSyllable: Boolean = false
) {
    /** Cambia cuando cambia algo que decide qué letra sale: sirve para no mezclar cachés de configuraciones distintas. */
    val fingerprint: String
        get() = order.filter { it in enabled }.joinToString(",") { it.name } + if (prioritizeSyllable) "|syl" else ""
}

/** Proveedores activos, su orden y "priorizar sílabas". Un solo almacén para los ajustes y el buscador de letras. */
class LyricsSourceStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("lyrics_sources", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<LyricsSourceSettings> = _settings.asStateFlow()

    private fun names(key: String): List<LyricsSource>? =
        prefs.getString(key, null)?.split(",")?.mapNotNull { n -> LyricsSource.entries.firstOrNull { it.name == n } }

    private fun load(): LyricsSourceSettings {
        val seen = names("seen")
        val stored = names("enabled")
        // Un proveedor que llegó con una versión nueva de la app nace activado (el usuario nunca lo vio)
        val enabled = if (stored == null) LyricsSource.entries.toSet()
        else (stored + LyricsSource.entries.filter { seen != null && it !in seen }).toSet()
        val order = names("order")?.let { LyricsSource.ordered(it) } ?: LyricsSource.entries.toList()
        return LyricsSourceSettings(enabled, order, prefs.getBoolean("prioritizeSyllable", false))
    }

    private fun save() {
        val s = _settings.value
        prefs.edit()
            .putString("enabled", s.enabled.joinToString(",") { it.name })
            .putString("seen", LyricsSource.entries.joinToString(",") { it.name })
            .putString("order", s.order.joinToString(",") { it.name })
            .putBoolean("prioritizeSyllable", s.prioritizeSyllable)
            .apply()
    }

    fun setEnabled(source: LyricsSource, on: Boolean) {
        _settings.update { it.copy(enabled = if (on) it.enabled + source else it.enabled - source) }
        save()
    }

    /** Sube (-1) o baja (+1) un proveedor en la lista. */
    fun move(source: LyricsSource, delta: Int) {
        _settings.update {
            val list = it.order.toMutableList()
            val from = list.indexOf(source)
            val to = (from + delta).coerceIn(0, list.lastIndex)
            if (from < 0 || from == to) return@update it
            list.add(to, list.removeAt(from))
            it.copy(order = list)
        }
        save()
    }

    fun setPrioritizeSyllable(on: Boolean) {
        _settings.update { it.copy(prioritizeSyllable = on) }
        save()
    }

    fun reset() {
        _settings.value = LyricsSourceSettings()
        save()
    }

    companion object {
        @Volatile private var instance: LyricsSourceStore? = null
        fun get(context: Context): LyricsSourceStore =
            instance ?: synchronized(this) { instance ?: LyricsSourceStore(context).also { instance = it } }
    }
}
