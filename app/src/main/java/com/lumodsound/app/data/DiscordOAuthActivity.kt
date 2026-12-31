package com.lumodsound.app.data

import com.lumodsound.app.tr
import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/** Recibe la redirección de Discord (ytmusicdiscord://oauth2/callback), termina el login y se cierra. */
class DiscordOAuthActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = applicationContext
        val uri = intent?.data
        val code = uri?.getQueryParameter("code")
        val state = uri?.getQueryParameter("state")
        val error = uri?.getQueryParameter("error")
        val description = uri?.getQueryParameter("error_description")

        if (uri == null || code == null || error != null) {
            DiscordStore.get(app).takePending()
            toast(
                when {
                    uri == null -> tr("Discord no devolvió ninguna respuesta", "Discord didn't return a response")
                    error != null -> "Discord: $error" + (description?.let { " ($it)" } ?: "")
                    else -> tr("Discord no devolvió el código: ${uri.toString().take(120)}", "Discord didn't return the code: ${uri.toString().take(120)}")
                }
            )
        } else {
            Thread {
                val failure = DiscordAuth.complete(app, code, state)
                toast(failure ?: tr("Discord conectado", "Discord connected"))
            }.start()
        }
        finish()
    }

    private fun toast(msg: String) {
        val app = applicationContext
        Handler(Looper.getMainLooper()).post { Toast.makeText(app, msg, Toast.LENGTH_LONG).show() }
    }
}
