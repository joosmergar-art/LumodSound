package android.util

/** Desktop replacement for Android's Log, used by the files shared with the Android app. */
object Log {
    fun d(tag: String, msg: String): Int = 0
    fun i(tag: String, msg: String): Int = print(tag, msg)
    fun w(tag: String, msg: String): Int = print(tag, msg)
    fun e(tag: String, msg: String): Int = print(tag, msg)

    private fun print(tag: String, msg: String): Int {
        System.err.println("$tag: $msg")
        return 0
    }
}
