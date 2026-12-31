package com.lumodsound.app.ui.settings

import com.lumodsound.app.tr
import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.lumodsound.app.ui.components.GlassCircleButton

// El destino ("continue") va codificado entero; así Google termina en music.youtube.com y no en YouTube normal.
private const val GOOGLE_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true" +
        "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue" +
        "%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"

private const val MUSIC_URL = "https://music.youtube.com/"

// User-Agent de Chrome móvil normal (sin la marca "; wv" que delata a un WebView y que Google rechaza a veces).
private const val GOOGLE_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

/**
 * Inicio de sesión de Google en un WebView (el mismo de LumodSound). Al terminar de cargar music.youtube.com con
 * la sesión abierta, se leen sus cookies y se entregan a la app. No hace falta registrar la app en Google Cloud.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleLoginScreen(onCookie: (String) -> Unit, onClose: () -> Unit) {
    val currentOnCookie by rememberUpdatedState(onCookie)
    var active by remember { mutableStateOf<WebView?>(null) }
    BackHandler {
        val w = active
        if (w != null && w.canGoBack()) w.goBack() else onClose()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Black,
        contentColor = Color.White
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { } } // que los toques no pasen a la pantalla de abajo
                .statusBarsPadding()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassCircleButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = tr("Cerrar", "Close"),
                    size = 42.dp,
                    onClick = onClose
                )
                Text(
                    tr("Iniciar sesión con Google", "Sign in with Google"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 14.dp)
                )
            }
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = GOOGLE_USER_AGENT
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        var delivered = false
                        var sentToMusic = false
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String?) {
                                if (delivered || url == null) return
                                val cm = CookieManager.getInstance()
                                when {
                                    url.startsWith("https://music.youtube.com") -> {
                                        val cookie = cm.getCookie(url)
                                        if (cookie != null && cookie.contains("SAPISID")) {
                                            delivered = true
                                            cm.flush()
                                            currentOnCookie(cookie)
                                        }
                                    }
                                    // Si la sesión ya quedó abierta pero Google nos dejó en YouTube normal, ir a YouTube Music
                                    !sentToMusic && (url.startsWith("https://www.youtube.com") ||
                                        url.startsWith("https://m.youtube.com")) -> {
                                        val cookie = cm.getCookie(url)
                                        if (cookie != null && cookie.contains("SAPISID")) {
                                            sentToMusic = true
                                            view.loadUrl(MUSIC_URL)
                                        }
                                    }
                                }
                            }
                        }
                        active = this
                        loadUrl(GOOGLE_LOGIN_URL)
                    }
                },
                onRelease = {
                    active = null
                    it.destroy()
                }
            )
        }
    }
}
