package android.util

/** Desktop replacement for android.util.Base64. */
object Base64 {
    const val DEFAULT = 0
    fun decode(text: String, flags: Int): ByteArray = java.util.Base64.getMimeDecoder().decode(text)
}
