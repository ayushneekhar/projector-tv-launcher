package com.neekhar.projectortvlauncher.data.hero

import kotlinx.serialization.Serializable

const val F1_PACKAGE = "com.formulaone.production"

@Serializable
data class MediaHero(
    val packageName: String,
    val title: String,
    val subtitle: String,
    val albumArt: String?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long,
    val speed: Float = 1f,
) {
    fun position(now: Long): Long {
        val elapsed = if (isPlaying) ((now - updatedAtMs).coerceAtLeast(0) * speed).toLong() else 0L
        return (positionMs + elapsed).coerceIn(0, durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE)
    }

    fun inactive(now: Long) = if (isPlaying) copy(
        isPlaying = false, positionMs = position(now), updatedAtMs = now,
    ) else this
}

data class HeroState(
    val history: Map<String, MediaHero> = emptyMap(),
    val active: Set<String> = emptySet(),
    val schedule: List<RaceSession> = emptyList(),
)

enum class HeroKind { MEDIA, GRAND_PRIX, OFF_SEASON, APP }

fun HeroState.select(pkg: String, now: Long): HeroKind = when {
    pkg in active && pkg in history -> HeroKind.MEDIA
    pkg == F1_PACKAGE && schedule.any { it.end > now } -> HeroKind.GRAND_PRIX
    pkg in history -> HeroKind.MEDIA
    pkg == F1_PACKAGE && schedule.isNotEmpty() -> HeroKind.OFF_SEASON
    else -> HeroKind.APP
}
