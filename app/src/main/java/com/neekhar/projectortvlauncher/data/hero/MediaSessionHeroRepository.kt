package com.neekhar.projectortvlauncher.data.hero

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MediaSessionHeroRepository(private val context: Context, private val scope: CoroutineScope) {
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val file = File(context.noBackupFilesDir, "playback.json")
    private val controllers = mutableMapOf<String, MediaController>()
    val state = MutableStateFlow(HeroState())

    init {
        scope.launch(io) {
            runCatching {
                val history = Json.decodeFromString<Map<String, MediaHero>>(file.readText())
                state.value = HeroState(history.mapValues { it.value.copy(isPlaying = false) })
            }
        }
    }

    fun toggle(pkg: String) {
        val controller = controllers[pkg] ?: return
        runCatching {
            if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) {
                controller.transportControls.pause()
            } else controller.transportControls.play()
        }
    }

    fun retain(packages: Set<String>) {
        controllers.keys.retainAll(packages)
        scope.launch(io) {
            val old = state.value
            val removed = old.active - packages
            if (removed.isNotEmpty()) {
                val now = System.currentTimeMillis()
                publish(old.history.mapValues { (pkg, item) ->
                    if (pkg in removed) item.inactive(now) else item
                }, old.active - removed)
            }
        }
    }

    fun capture(controller: MediaController, refreshArt: Boolean) {
        val pkg = controller.packageName
        val metadata = controller.metadata ?: return
        val description = metadata.description
        val title = description.title?.toString()?.takeIf { it.isNotBlank() } ?: return
        val playback = controller.playbackState ?: return
        val playing = playback.state == PlaybackState.STATE_PLAYING
        if (!playing && playback.state != PlaybackState.STATE_PAUSED) return
        controllers[pkg] = controller
        val now = System.currentTimeMillis()
        val elapsed = if (playing && playback.lastPositionUpdateTime > 0) {
            SystemClock.elapsedRealtime() - playback.lastPositionUpdateTime
        } else 0L
        scope.launch(io) {
            val old = state.value
            val previous = old.history[pkg]
            val art = if (!refreshArt && previous?.title == title) previous.albumArt else {
                description.iconBitmap?.let { saveCover(pkg, it) }
                    ?: description.iconUri?.takeIf { it.scheme in listOf("https", "content", "android.resource") }?.toString()
            }
            val item = MediaHero(
                pkg, title, description.subtitle?.toString().orEmpty(), art, playing,
                (playback.position + (elapsed * playback.playbackSpeed).toLong()).coerceAtLeast(0),
                metadata.getLong(MediaMetadata.METADATA_KEY_DURATION), now, playback.playbackSpeed,
            )
            val stable = if (!playing && previous?.title == title && !previous.isPlaying &&
                previous.positionMs == item.positionMs
            ) item.copy(updatedAtMs = previous.updatedAtMs) else item
            publish(old.history + (pkg to stable), old.active + pkg)
        }
    }

    private fun publish(history: Map<String, MediaHero>, active: Set<String>) {
        state.value = HeroState(history, active)
        runCatching {
            File(file.parentFile, "playback.tmp").apply {
                writeText(Json.encodeToString(history))
            }.renameTo(file)
        }
    }

    private fun saveCover(pkg: String, bitmap: Bitmap): String? = runCatching {
        val scale = minOf(1f, 512f / maxOf(bitmap.width, bitmap.height))
        val cover = Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1), true)
        val dir = File(context.cacheDir, "covers/$pkg").apply { mkdirs() }
        val target = File.createTempFile("art", ".jpg", dir)
        target.outputStream().use { check(cover.compress(Bitmap.CompressFormat.JPEG, 86, it)) }
        dir.listFiles()?.filter { it != target }?.forEach { it.delete() }
        target.toURI().toString()
    }.getOrNull()
}
