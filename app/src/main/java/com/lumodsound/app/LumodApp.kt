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
}
