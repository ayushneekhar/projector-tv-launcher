package com.neekhar.projectortvlauncher.service

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import com.neekhar.projectortvlauncher.ArcLauncherApp

class MediaSessionHeroListenerService : NotificationListenerService() {
    private val repository get() = (application as ArcLauncherApp).container.mediaHeroes
    private val manager by lazy { getSystemService(MediaSessionManager::class.java)!! }
    private val callbacks = mutableMapOf<MediaController, MediaController.Callback>()
    private val listener = MediaSessionManager.OnActiveSessionsChangedListener { bindSessions(it.orEmpty()) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val component = ComponentName(this, javaClass)
        runCatching {
            manager.addOnActiveSessionsChangedListener(listener, component)
            bindSessions(manager.getActiveSessions(component))
        }.onFailure { disconnect() }
    }

    private fun bindSessions(sessions: List<MediaController>) {
        val tokens = sessions.map { it.sessionToken }
        callbacks.keys.toList().filter { it.sessionToken !in tokens }.forEach { remove(it) }
        sessions.forEach { controller ->
            if (callbacks.keys.any { it.sessionToken == controller.sessionToken }) return@forEach
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) = update(controller, true)
                override fun onPlaybackStateChanged(state: PlaybackState?) = update(controller, false)
                override fun onSessionDestroyed() = remove(controller)
            }
            callbacks[controller] = callback
            controller.registerCallback(callback)
            update(controller, true)
        }
    }

    private fun update(controller: MediaController, art: Boolean) {
        if (controller !in callbacks) return
        runCatching {
            if (controller.playbackState?.state in listOf(PlaybackState.STATE_STOPPED,
                    PlaybackState.STATE_ERROR, PlaybackState.STATE_NONE)) {
                retainOthers(controller)
            } else repository.capture(controller, art)
        }
    }

    private fun retainOthers(controller: MediaController) {
        repository.retain(callbacks.keys.filter { it != controller }.map { it.packageName }.toSet())
    }

    private fun remove(controller: MediaController) {
        callbacks.remove(controller)?.let { controller.unregisterCallback(it) }
        retainOthers(controller)
    }

    private fun disconnect() {
        runCatching { manager.removeOnActiveSessionsChangedListener(listener) }
        callbacks.keys.toList().forEach { remove(it) }
    }

    override fun onListenerDisconnected() {
        disconnect()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }
}
