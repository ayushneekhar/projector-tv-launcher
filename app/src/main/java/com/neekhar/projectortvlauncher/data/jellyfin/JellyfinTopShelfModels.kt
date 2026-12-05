package com.neekhar.projectortvlauncher.data.jellyfin

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

sealed interface TopShelfResult<out T> {
    data class Ok<T>(val data: T, val statusCode: Int = 200) : TopShelfResult<T>
    data class Err(val statusCode: Int, val message: String) : TopShelfResult<Nothing>
}

enum class TopShelfBadgeKind(val label: String) {
    CONTINUE_WATCHING("Continue Watching"),
    UP_NEXT("Up Next"),
}

@Immutable
@Serializable
data class TopShelfMediaItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val itemType: String,
    val badge: TopShelfBadgeKind,
    val backdropUrl: String?,
    val thumbUrl: String?,
    val playbackPositionTicks: Long = 0L,
    val runtimeTicks: Long? = null,
    val progressFraction: Float = 0f,
    val remainingLabel: String = "",
    val productionYear: Int? = null,
    val officialRating: String? = null,
    val overview: String? = null,
)

// ------------------------------------------------------------------ Jellyfin Wire DTOs

@Serializable
data class JfPublicInfoDto(
    @SerialName("ServerName") val serverName: String = "Jellyfin",
    @SerialName("Version") val version: String = "",
    @SerialName("Id") val id: String = "",
)

@Serializable
data class JfQuickConnectDto(
    @SerialName("Secret") val secret: String = "",
    @SerialName("Code") val code: String = "",
    @SerialName("Authenticated") val authenticated: Boolean = false,
)

@Serializable
data class JfAuthByNameBody(
    @SerialName("Username") val username: String,
    @SerialName("Pw") val pw: String,
)

@Serializable
data class JfAuthByQuickConnectBody(
    @SerialName("Secret") val secret: String,
)

@Serializable
data class JfUserDto(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
)

@Serializable
data class JfAuthResultDto(
    @SerialName("AccessToken") val accessToken: String = "",
    @SerialName("User") val user: JfUserDto = JfUserDto(),
)

@Serializable
data class JfUserDataDto(
    @SerialName("PlaybackPositionTicks") val playbackPositionTicks: Long = 0L,
    @SerialName("Played") val played: Boolean = false,
    @SerialName("PlayedPercentage") val playedPercentage: Double? = null,
)

@Serializable
data class JfTopShelfItemDto(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
    @SerialName("Type") val type: String = "",
    @SerialName("Overview") val overview: String? = null,
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("OfficialRating") val officialRating: String? = null,
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("SeriesId") val seriesId: String? = null,
    @SerialName("SeriesName") val seriesName: String? = null,
    @SerialName("ParentIndexNumber") val parentIndexNumber: Int? = null,
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    @SerialName("ImageTags") val imageTags: Map<String, String> = emptyMap(),
    @SerialName("BackdropImageTags") val backdropImageTags: List<String> = emptyList(),
    @SerialName("ParentBackdropItemId") val parentBackdropItemId: String? = null,
    @SerialName("ParentBackdropImageTags") val parentBackdropImageTags: List<String> = emptyList(),
    @SerialName("ParentThumbItemId") val parentThumbItemId: String? = null,
    @SerialName("ParentThumbImageTag") val parentThumbImageTag: String? = null,
    @SerialName("SeriesPrimaryImageTag") val seriesPrimaryImageTag: String? = null,
    @SerialName("UserData") val userData: JfUserDataDto? = null,
)

@Serializable
data class JfItemsEnvelope(
    @SerialName("Items") val items: List<JfTopShelfItemDto> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0,
)

@Serializable
data class JfSessionDto(
    @SerialName("Id") val id: String = "",
    @SerialName("Client") val client: String = "",
    @SerialName("DeviceName") val deviceName: String = "",
    @SerialName("DeviceId") val deviceId: String = "",
    @SerialName("UserId") val userId: String = "",
    @SerialName("SupportsRemoteControl") val supportsRemoteControl: Boolean = false,
)
