package com.lumodsound.app.data

import com.lumodsound.app.AppLanguage
import com.lumodsound.app.tr
import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale
import kotlinx.coroutines.tasks.await

/** Traducción en el propio teléfono con ML Kit. Cada idioma se descarga una sola vez (unos 30 MB). */
object LyricsTranslator {
    private val cache = HashMap<String, List<String>>()

    val languages: List<Pair<String, String>>
        get() {
            val ui = AppLanguage.locale
            return TranslateLanguage.getAllLanguages()
                .map { code -> code to Locale(code).getDisplayLanguage(ui).replaceFirstChar { it.uppercase() } }
                .sortedBy { it.second }
        }

    private fun prefs(c: Context) = c.getSharedPreferences("lyrics_translation", Context.MODE_PRIVATE)
    fun savedLanguage(c: Context): String? = prefs(c).getString("lang", null)
    fun saveLanguage(c: Context, code: String?) = prefs(c).edit().putString("lang", code).apply()

    private var above: MutableState<Boolean>? = null

    /** Opción "traducción sobre el título"; activada por defecto. Es estado de Compose para que se aplique al momento. */
    fun aboveTitle(c: Context): MutableState<Boolean> =
        above ?: mutableStateOf(prefs(c).getBoolean("above_title", true)).also { above = it }

    fun setAboveTitle(c: Context, on: Boolean) {
        aboveTitle(c).value = on
        prefs(c).edit().putBoolean("above_title", on).apply()
    }

    /** Devuelve una traducción por cada línea; null si la letra ya está en ese idioma. */
    suspend fun translate(lines: List<String>, target: String): List<String>? {
        val key = target + "\n" + lines.joinToString("\n")
        cache[key]?.let { return it }
        val identifier = LanguageIdentification.getClient()
        val tag = try {
            identifier.identifyLanguage(lines.joinToString("\n")).await()
        } finally {
            identifier.close()
        }
        val source = TranslateLanguage.fromLanguageTag(tag) ?: error(tr("No se reconoce el idioma de la letra", "Can't identify the language of the lyrics"))
        if (source == target) return null
        val translator = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build()
        )
        return try {
            translator.downloadModelIfNeeded().await()
            lines.map { if (it.isBlank()) "" else translator.translate(it).await() }.also { cache[key] = it }
        } finally {
            translator.close()
        }
    }
}
