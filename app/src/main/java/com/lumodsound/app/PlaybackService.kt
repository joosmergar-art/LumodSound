package com.lumodsound.app

import android.content.Intent
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** La sesión de reproducción la crea el ViewModel (dueño del reproductor); el servicio solo la publica. */
object PlaybackBridge {
    @Volatile var session: MediaSession? = null
}

/**
 * Servicio en primer plano de la reproducción: mantiene viva la app con la pantalla apagada o en segundo plano y
 * muestra la notificación multimedia (portada, título, controles) y los controles de la pantalla de bloqueo.
 */
class PlaybackService : MediaSessionService() {

    override fun onCreate() {
        super.onCreate()
        PlaybackBridge.session?.let { addSession(it) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = PlaybackBridge.session

    /** Si se cierra la app desde recientes y no está sonando nada, el servicio se apaga. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = PlaybackBridge.session?.player
        if (p == null || !p.playWhenReady) stopSelf()
    }
}

/**
 * La cola es del ViewModel (no del reproductor): los botones Siguiente y Anterior de la notificación, la pantalla de
 * bloqueo y los auriculares se redirigen a sus funciones.
 */
class QueueForwardingPlayer(
    player: Player,
    private val onNext: () -> Unit,
    private val onPrevious: () -> Unit
) : ForwardingPlayer(player) {

    override fun getAvailableCommands(): Player.Commands =
        super.getAvailableCommands().buildUpon()
            .addAll(
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
            )
            .build()

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)
    override fun hasNextMediaItem(): Boolean = true
    override fun hasPreviousMediaItem(): Boolean = true
    override fun seekToNext() = onNext()
    override fun seekToNextMediaItem() = onNext()
    override fun seekToPrevious() = onPrevious()
    override fun seekToPreviousMediaItem() = onPrevious()
}
