package com.lumodsound.app

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

enum class LanguageMode { System, Spanish, English }

/**
 * Idioma de la app, elegido en Configuración. Es estado de Compose: al cambiarlo se vuelven a dibujar
 * los textos sin reiniciar la app. En "Sistema" es español si el teléfono está en español y, si no, inglés.
 */
object AppLanguage {
    private const val PREFS = "app_language"
    private const val KEY = "mode"

    var mode by mutableStateOf(LanguageMode.System)
        private set

    fun init(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        mode = LanguageMode.values().firstOrNull { it.name == saved } ?: LanguageMode.System
    }

    fun set(context: Context, value: LanguageMode) {
        mode = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, value.name).apply()
    }

    private val deviceLocale: Locale get() = Resources.getSystem().configuration.locales[0]

    val isEnglish: Boolean
        get() = when (mode) {
            LanguageMode.System -> deviceLocale.language != "es"
            LanguageMode.Spanish -> false
            LanguageMode.English -> true
        }

    /** Idioma de la app con el país del teléfono: se usa para fechas, números y el contenido de YouTube Music. */
    val locale: Locale get() = Locale(if (isEnglish) "en" else "es", deviceLocale.country)
}

/** Devuelve el texto en el idioma elegido. */
fun tr(es: String, en: String): String = if (AppLanguage.isEnglish) en else es
