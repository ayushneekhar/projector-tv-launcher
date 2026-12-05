package com.neekhar.projectortvlauncher.core.storage

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.launcherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "arc_tv_launcher_prefs",
)

@Immutable
data class JellyfinConnection(
    val serverUrl: String = LauncherPreferences.DEFAULT_JELLYFIN_URL,
    val accessToken: String = "",
    val userId: String = "",
    val username: String = "",
    val serverName: String = "",
    val deviceId: String = "",
) {
    val isConnected: Boolean
        get() = serverUrl.isNotBlank() && accessToken.isNotBlank() && userId.isNotBlank()
}

@Immutable
data class LauncherConfig(
    val dockInitialized: Boolean = false,
    val pinnedPackages: List<String> = emptyList(),
    val gridOrderPackages: List<String> = emptyList(),
    val hiddenPackages: Set<String> = emptySet(),
    val ambientScreensaverEnabled: Boolean = true,
    val jellyfin: JellyfinConnection = JellyfinConnection(),
    val cachedJellyfinTopShelfJson: String = "",
)

class LauncherPreferences internal constructor(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.launcherDataStore)

    val configFlow: Flow<LauncherConfig> = dataStore.data.map { prefs ->
        LauncherConfig(
            dockInitialized = prefs[KEY_DOCK_INITIALIZED] ?: false,
            pinnedPackages = decodePackageList(prefs[KEY_PINNED_PACKAGES]),
            gridOrderPackages = decodePackageList(prefs[KEY_GRID_ORDER]),
            hiddenPackages = decodePackageList(prefs[KEY_HIDDEN_PACKAGES]).toSet(),
            ambientScreensaverEnabled = prefs[KEY_AMBIENT_ENABLED] ?: true,
            jellyfin = JellyfinConnection(
                serverUrl = prefs[KEY_JF_SERVER_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_JELLYFIN_URL,
                accessToken = prefs[KEY_JF_ACCESS_TOKEN].orEmpty(),
                userId = prefs[KEY_JF_USER_ID].orEmpty(),
                username = prefs[KEY_JF_USERNAME].orEmpty(),
                serverName = prefs[KEY_JF_SERVER_NAME].orEmpty(),
                deviceId = prefs[KEY_JF_DEVICE_ID].orEmpty(),
            ),
            cachedJellyfinTopShelfJson = prefs[KEY_JF_CACHED_JSON].orEmpty(),
        )
    }

    suspend fun loadConfig(): LauncherConfig {
        val deviceId = getOrCreateDeviceId()
        val cfg = configFlow.first()
        return cfg.copy(jellyfin = cfg.jellyfin.copy(deviceId = deviceId))
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = dataStore.data.first()[KEY_JF_DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = "arc-launcher-${UUID.randomUUID()}"
        dataStore.edit { it[KEY_JF_DEVICE_ID] = generated }
        return generated
    }

    suspend fun saveLayout(
        pinnedPackages: List<String>,
        gridOrderPackages: List<String>,
        hiddenPackages: Set<String>,
        dockInitialized: Boolean = true,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_DOCK_INITIALIZED] = dockInitialized
            prefs[KEY_PINNED_PACKAGES] = encodePackageList(pinnedPackages)
            prefs[KEY_GRID_ORDER] = encodePackageList(gridOrderPackages)
            prefs[KEY_HIDDEN_PACKAGES] = encodePackageList(hiddenPackages.toList())
        }
    }

    suspend fun setAmbientScreensaverEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_AMBIENT_ENABLED] = enabled
        }
    }

    suspend fun saveJellyfinConnection(
        serverUrl: String,
        accessToken: String,
        userId: String,
        username: String,
        serverName: String,
    ): JellyfinConnection {
        val cleanUrl = normalizeServerUrl(serverUrl)
        val deviceId = getOrCreateDeviceId()
        dataStore.edit { prefs ->
            prefs[KEY_JF_SERVER_URL] = cleanUrl
            prefs[KEY_JF_ACCESS_TOKEN] = accessToken.trim()
            prefs[KEY_JF_USER_ID] = userId.trim()
            prefs[KEY_JF_USERNAME] = username.trim()
            prefs[KEY_JF_SERVER_NAME] = serverName.trim()
            prefs[KEY_JF_DEVICE_ID] = deviceId
        }
        return JellyfinConnection(
            serverUrl = cleanUrl,
            accessToken = accessToken.trim(),
            userId = userId.trim(),
            username = username.trim(),
            serverName = serverName.trim(),
            deviceId = deviceId,
        )
    }

    suspend fun saveJellyfinServerUrl(serverUrl: String) {
        dataStore.edit { prefs ->
            prefs[KEY_JF_SERVER_URL] = normalizeServerUrl(serverUrl)
        }
    }

    suspend fun saveCachedJellyfinTopShelfJson(rawJson: String) {
        dataStore.edit { prefs ->
            prefs[KEY_JF_CACHED_JSON] = rawJson
        }
    }

    suspend fun clearJellyfinConnection() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_JF_ACCESS_TOKEN)
            prefs.remove(KEY_JF_USER_ID)
            prefs.remove(KEY_JF_USERNAME)
            prefs.remove(KEY_JF_SERVER_NAME)
            prefs.remove(KEY_JF_CACHED_JSON)
        }
    }

    companion object {
        const val DEFAULT_JELLYFIN_URL = "http://192.168.0.7:8096"

        private val KEY_DOCK_INITIALIZED = booleanPreferencesKey("dock_initialized")
        private val KEY_PINNED_PACKAGES = stringPreferencesKey("pinned_packages")
        private val KEY_GRID_ORDER = stringPreferencesKey("grid_order_packages")
        private val KEY_HIDDEN_PACKAGES = stringPreferencesKey("hidden_packages")
        private val KEY_AMBIENT_ENABLED = booleanPreferencesKey("ambient_screensaver_enabled")

        private val KEY_JF_SERVER_URL = stringPreferencesKey("jf_server_url")
        private val KEY_JF_ACCESS_TOKEN = stringPreferencesKey("jf_access_token")
        private val KEY_JF_USER_ID = stringPreferencesKey("jf_user_id")
        private val KEY_JF_USERNAME = stringPreferencesKey("jf_username")
        private val KEY_JF_SERVER_NAME = stringPreferencesKey("jf_server_name")
        private val KEY_JF_DEVICE_ID = stringPreferencesKey("jf_device_id")
        private val KEY_JF_CACHED_JSON = stringPreferencesKey("jf_cached_top_shelf_json")

        internal fun encodePackageList(packages: List<String>): String =
            packages.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")

        internal fun decodePackageList(raw: String?): List<String> =
            raw.orEmpty()
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .toList()

        fun normalizeServerUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return DEFAULT_JELLYFIN_URL
            return if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "http://$trimmed"
            }
        }

        fun deviceName(): String {
            val model = runCatching { Build.MODEL?.trim() }.getOrNull().orEmpty()
            return if (model.isNotBlank()) model else "Lumio Arc 7"
        }
    }
}
