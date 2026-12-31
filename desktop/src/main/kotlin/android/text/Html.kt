package android.text

/** Desktop replacement for android.text.Html: strips tags and decodes the usual entities. */
object Html {
    const val FROM_HTML_MODE_LEGACY = 0

    private val named = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

    fun fromHtml(source: String, flags: Int): CharSequence =
        source.replace(Regex("<[^>]*>"), "").replace(Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")) { m ->
            val e = m.groupValues[1]
            val code = when {
                e.startsWith("#x") || e.startsWith("#X") -> e.drop(2).toIntOrNull(16)
                e.startsWith("#") -> e.drop(1).toIntOrNull()
                else -> null
            }
            if (code != null) String(Character.toChars(code)) else named[e] ?: m.value
        }
}
