package com.lumodsound.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import java.util.prefs.Preferences

enum class LanguageMode { System, Spanish, English }

/** Desktop version of the Android language setting, with the same tr() used by the shared files. */
object AppLanguage {
    private val prefs = Preferences.userRoot().node("lumodsound")
    private val deviceLocale: Locale = Locale.getDefault()

    var mode by mutableStateOf(
        LanguageMode.values().firstOrNull { it.name == prefs.get("language", null) } ?: LanguageMode.System
    )
        private set

    fun set(value: LanguageMode) {
        mode = value
        prefs.put("language", value.name)
    }

    val isEnglish: Boolean
        get() = when (mode) {
            LanguageMode.System -> deviceLocale.language != "es"
            LanguageMode.Spanish -> false
            LanguageMode.English -> true
        }

    val locale: Locale get() = Locale(if (isEnglish) "en" else "es", deviceLocale.country)
}

fun tr(es: String, en: String): String = if (AppLanguage.isEnglish) en else es
