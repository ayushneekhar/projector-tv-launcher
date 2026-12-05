package com.neekhar.projectortvlauncher.data.jellyfin

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.ceil

/**
 * Pure JSON parser & formatting engine for Jellyfin Continue Watching / Up Next Top Shelf feeds.
 */
object JellyfinTopShelfParser {
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parseItemsEnvelope(rawJson: String): List<JfTopShelfItemDto> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(JfItemsEnvelope.serializer(), rawJson).items
        }.getOrDefault(emptyList())
    }

    fun parseAndMerge(
        serverUrl: String,
        resumeJson: String,
        nextUpJson: String,
        maxItems: Int = 12,
    ): List<TopShelfMediaItem> {
        val resumeDtos = parseItemsEnvelope(resumeJson)
        val nextUpDtos = parseItemsEnvelope(nextUpJson)
        return mergeResumeAndNextUp(serverUrl, resumeDtos, nextUpDtos, maxItems)
    }

    fun mergeResumeAndNextUp(
        serverUrl: String,
        resumeItems: List<JfTopShelfItemDto>,
        nextUpItems: List<JfTopShelfItemDto>,
        maxItems: Int = 12,
    ): List<TopShelfMediaItem> {
        val cleanBase = serverUrl.trim().trimEnd('/')
        val seenIds = HashSet<String>()
        val result = ArrayList<TopShelfMediaItem>(maxItems)

        for (dto in resumeItems) {
            if (result.size >= maxItems) break
            val id = dto.id.trim()
            if (id.isEmpty() || !seenIds.add(id)) continue
            result.add(mapDto(cleanBase, dto, TopShelfBadgeKind.CONTINUE_WATCHING))
        }
        for (dto in nextUpItems) {
            if (result.size >= maxItems) break
            val id = dto.id.trim()
            if (id.isEmpty() || !seenIds.add(id)) continue
            result.add(mapDto(cleanBase, dto, TopShelfBadgeKind.UP_NEXT))
        }
        return result
    }

    fun encodeCachedItems(items: List<TopShelfMediaItem>): String =
        runCatching {
            json.encodeToString(ListSerializer(TopShelfMediaItem.serializer()), items)
        }.getOrDefault("")

    fun decodeCachedItems(raw: String): List<TopShelfMediaItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(TopShelfMediaItem.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    internal fun mapDto(
        baseUrl: String,
        dto: JfTopShelfItemDto,
        badge: TopShelfBadgeKind,
    ): TopShelfMediaItem {
        val isEpisode = dto.type.equals("Episode", ignoreCase = true)
        val epCode = formatEpisodeCode(dto.parentIndexNumber, dto.indexNumber)
        val seriesName = dto.seriesName?.trim().orEmpty()
        val itemName = dto.name.trim().ifBlank { "Untitled" }

        val title = if (isEpisode && seriesName.isNotEmpty()) seriesName else itemName
        val subtitle = when {
            isEpisode && epCode.isNotEmpty() -> "$epCode · $itemName"
            isEpisode -> itemName
            else -> listOfNotNull(
                dto.productionYear?.toString(),
                dto.officialRating?.trim()?.takeIf { it.isNotEmpty() },
                formatRuntime(dto.runTimeTicks).takeIf { it.isNotEmpty() },
            ).joinToString(" · ")
        }

        val posTicks = dto.userData?.playbackPositionTicks?.coerceAtLeast(0L) ?: 0L
        val runtimeTicks = dto.runTimeTicks?.takeIf { it > 0L }
        val progress = computeProgressFraction(
            positionTicks = posTicks,
            runtimeTicks = runtimeTicks,
            reportedPercent = dto.userData?.playedPercentage,
        )
        val remaining = formatRemainingLabel(posTicks, runtimeTicks, badge)

        val backdropUrl = resolveBackdropUrl(baseUrl, dto)
        val thumbUrl = resolveThumbUrl(baseUrl, dto) ?: backdropUrl

        return TopShelfMediaItem(
            id = dto.id.trim(),
            title = title,
            subtitle = subtitle,
            itemType = dto.type.ifBlank { "Video" },
            badge = badge,
            backdropUrl = backdropUrl,
            thumbUrl = thumbUrl,
            playbackPositionTicks = posTicks,
            runtimeTicks = runtimeTicks,
            progressFraction = progress,
            remainingLabel = remaining,
            productionYear = dto.productionYear,
            officialRating = dto.officialRating?.trim()?.takeIf { it.isNotEmpty() },
            overview = dto.overview?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    fun formatEpisodeCode(season: Int?, episode: Int?): String {
        if (episode == null || episode <= 0) return ""
        return if (season != null && season >= 0) {
            String.format(Locale.US, "S%02d · E%02d", season, episode)
        } else {
            String.format(Locale.US, "E%02d", episode)
        }
    }

    fun computeProgressFraction(
        positionTicks: Long,
        runtimeTicks: Long?,
        reportedPercent: Double? = null,
    ): Float {
        if (runtimeTicks != null && runtimeTicks > 0L && positionTicks > 0L) {
            return (positionTicks.toDouble() / runtimeTicks.toDouble()).toFloat().coerceIn(0f, 1f)
        }
        if (reportedPercent != null && reportedPercent > 0.0) {
            return (reportedPercent / 100.0).toFloat().coerceIn(0f, 1f)
        }
        return 0f
    }

    fun formatRemainingLabel(
        positionTicks: Long,
        runtimeTicks: Long?,
        badge: TopShelfBadgeKind,
    ): String {
        if (runtimeTicks == null || runtimeTicks <= 0L) return ""
        if (badge == TopShelfBadgeKind.CONTINUE_WATCHING && positionTicks > 0L && positionTicks < runtimeTicks) {
            val remainingTicks = runtimeTicks - positionTicks
            val mins = ceil(remainingTicks / 600_000_000.0).toInt().coerceAtLeast(1)
            return if (mins >= 60) {
                "${mins / 60}h ${mins % 60}m left"
            } else {
                "${mins}m left"
            }
        }
        return formatRuntime(runtimeTicks)
    }

    fun formatRuntime(runtimeTicks: Long?): String {
        if (runtimeTicks == null || runtimeTicks <= 0L) return ""
        val totalMinutes = (runtimeTicks / 600_000_000L).toInt().coerceAtLeast(1)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }

    internal fun resolveBackdropUrl(baseUrl: String, dto: JfTopShelfItemDto): String? {
        if (baseUrl.isBlank()) return null
        return when {
            dto.backdropImageTags.isNotEmpty() ->
                imageUrl(baseUrl, dto.id, "Backdrop", dto.backdropImageTags.first(), 1280)
            !dto.parentBackdropItemId.isNullOrBlank() && dto.parentBackdropImageTags.isNotEmpty() ->
                imageUrl(baseUrl, dto.parentBackdropItemId, "Backdrop", dto.parentBackdropImageTags.first(), 1280)
            dto.imageTags["Thumb"] != null ->
                imageUrl(baseUrl, dto.id, "Thumb", dto.imageTags["Thumb"], 960)
            !dto.parentThumbItemId.isNullOrBlank() && !dto.parentThumbImageTag.isNullOrBlank() ->
                imageUrl(baseUrl, dto.parentThumbItemId, "Thumb", dto.parentThumbImageTag, 960)
            dto.imageTags["Primary"] != null ->
                imageUrl(baseUrl, dto.id, "Primary", dto.imageTags["Primary"], 960)
            else -> null
        }
    }

    internal fun resolveThumbUrl(baseUrl: String, dto: JfTopShelfItemDto): String? {
        if (baseUrl.isBlank()) return null
        val isEpisode = dto.type.equals("Episode", ignoreCase = true)
        return when {
            isEpisode && dto.imageTags["Primary"] != null ->
                imageUrl(baseUrl, dto.id, "Primary", dto.imageTags["Primary"], 520)
            dto.imageTags["Thumb"] != null ->
                imageUrl(baseUrl, dto.id, "Thumb", dto.imageTags["Thumb"], 520)
            dto.backdropImageTags.isNotEmpty() ->
                imageUrl(baseUrl, dto.id, "Backdrop", dto.backdropImageTags.first(), 520)
            !dto.parentBackdropItemId.isNullOrBlank() && dto.parentBackdropImageTags.isNotEmpty() ->
                imageUrl(baseUrl, dto.parentBackdropItemId, "Backdrop", dto.parentBackdropImageTags.first(), 520)
            !dto.parentThumbItemId.isNullOrBlank() && !dto.parentThumbImageTag.isNullOrBlank() ->
                imageUrl(baseUrl, dto.parentThumbItemId, "Thumb", dto.parentThumbImageTag, 520)
            dto.imageTags["Primary"] != null ->
                imageUrl(baseUrl, dto.id, "Primary", dto.imageTags["Primary"], 520)
            else -> null
        }
    }

    internal fun imageUrl(
        baseUrl: String,
        itemId: String,
        type: String,
        tag: String?,
        maxWidth: Int,
    ): String {
        val encodedId = URLEncoder.encode(itemId.trim(), "UTF-8")
        val tagPart = tag?.takeIf { it.isNotBlank() }
            ?.let { "&tag=${URLEncoder.encode(it, "UTF-8")}" }
            .orEmpty()
        return "$baseUrl/Items/$encodedId/Images/$type?maxWidth=$maxWidth&quality=86$tagPart"
    }

    /**
     * Selects the best matching Jellyfin Projector TV session on this device for 1-click remote resume.
     */
    fun findLocalProjectorSession(
        sessions: List<JfSessionDto>,
        userId: String,
        localDeviceName: String,
    ): JfSessionDto? {
        val controllable = sessions.filter { it.id.isNotBlank() && it.supportsRemoteControl }
        if (controllable.isEmpty()) return null

        val matchingClient = controllable.filter {
            it.client.equals(JELLYFIN_PROJECTOR_CLIENT_NAME, ignoreCase = true)
        }
        val pool = matchingClient.ifEmpty { controllable }

        return pool.firstOrNull {
            it.deviceName.equals(localDeviceName, ignoreCase = true) &&
                (userId.isBlank() || it.userId.equals(userId, ignoreCase = true))
        } ?: pool.firstOrNull {
            it.deviceId.startsWith("jptv-", ignoreCase = true)
        } ?: matchingClient.firstOrNull()
    }

    const val JELLYFIN_PROJECTOR_CLIENT_NAME = "Jellyfin Projector TV"
}
