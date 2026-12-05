package com.neekhar.projectortvlauncher.data.apps

import androidx.compose.runtime.Immutable

@Immutable
data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val isLeanback: Boolean,
    val hasBanner: Boolean,
    val isSystemApp: Boolean,
    val versionCode: Long = 0L,
    val lastUpdateTime: Long = 0L,
    val categoryLabel: String = "App",
) {
    val isJellyfin: Boolean
        get() = packageName == JELLYFIN_PROJECTOR_PKG || packageName == JELLYFIN_OFFICIAL_PKG

    fun toTileRequest(cacheEpoch: Int = 0): AppTileRequest = AppTileRequest(
        packageName = packageName,
        activityName = activityName,
        lastUpdateTime = lastUpdateTime,
        versionCode = versionCode,
        hasBanner = hasBanner,
        cacheEpoch = cacheEpoch,
    )

    fun toHeroRequest(cacheEpoch: Int = 0): AppHeroBackdropRequest = AppHeroBackdropRequest(
        packageName = packageName,
        activityName = activityName,
        lastUpdateTime = lastUpdateTime,
        versionCode = versionCode,
        hasBanner = hasBanner,
        cacheEpoch = cacheEpoch,
    )

    companion object {
        const val JELLYFIN_PROJECTOR_PKG = "com.neekhar.jellyfinprojectortv"
        const val JELLYFIN_OFFICIAL_PKG = "org.jellyfin.androidtv"
    }
}

@Immutable
data class AppTileRequest(
    val packageName: String,
    val activityName: String,
    val lastUpdateTime: Long,
    val versionCode: Long,
    val hasBanner: Boolean,
    val cacheEpoch: Int = 0,
) {
    val stableKey: String
        get() = "tile:${packageName}:${versionCode}:${lastUpdateTime}:${hasBanner}:${cacheEpoch}"
}

@Immutable
data class AppHeroBackdropRequest(
    val packageName: String,
    val activityName: String,
    val lastUpdateTime: Long,
    val versionCode: Long,
    val hasBanner: Boolean,
    val cacheEpoch: Int = 0,
) {
    val stableKey: String
        get() = "hero:${packageName}:${versionCode}:${lastUpdateTime}:${hasBanner}:${cacheEpoch}"
}
