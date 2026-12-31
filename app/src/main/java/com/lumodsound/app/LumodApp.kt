package com.lumodsound.app

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * Guarda el MusicViewModel (dueño del reproductor) a nivel de proceso. Antes pertenecía a la pantalla y al quitar
 * la app de recientes se destruía junto con la música.
 */
class LumodApp : Application(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()

    // Antes que cualquier pantalla o servicio, para que todo salga ya en el idioma elegido
    override fun onCreate() {
        super.onCreate()
        AppLanguage.init(this)
    }
}
