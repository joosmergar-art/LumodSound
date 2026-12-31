package com.lumodsound.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.compose.runtime.DisposableEffect
import com.lumodsound.app.data.DataSaver
import com.lumodsound.app.data.Updater
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.lumodsound.app.ui.components.blurBehindSheet
import com.lumodsound.app.ui.settings.UpdateSheet
import com.lumodsound.app.ui.AppRoot
import com.lumodsound.app.ui.theme.LumodSoundTheme
import com.lumodsound.app.ui.theme.ThemeState
import com.lumodsound.app.ui.theme.isAppDark

class MainActivity : ComponentActivity() {

    private val vm: MusicViewModel by lazy {
        ViewModelProvider(
            application as LumodApp,
            ViewModelProvider.AndroidViewModelFactory.getInstance(application)
        )[MusicViewModel::class.java]
    }

    // Sin este permiso (Android 13+) la notificación de reproducción no aparece
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeState.init(applicationContext)
        DataSaver.init(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        Updater.check(this)
        setContent {
            // Los iconos de las barras del sistema siguen el modo de la app (no solo el del teléfono)
            val dark = isAppDark()
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.argb(0xE6, 0xFF, 0xFF, 0xFF),
                        Color.argb(0x80, 0x1B, 0x1B, 0x1B)
                    ) { dark }
                )
                onDispose { }
            }
            LumodSoundTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().blurBehindSheet(Updater.visible)) { AppRoot(vm) }
                    UpdateSheet()
                }
            }
        }
    }
}
