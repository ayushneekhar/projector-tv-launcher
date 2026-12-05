package com.neekhar.projectortvlauncher.data.jellyfin

import com.neekhar.projectortvlauncher.BuildConfig
import com.neekhar.projectortvlauncher.core.storage.JellyfinConnection
import com.neekhar.projectortvlauncher.core.storage.LauncherPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Lightweight OkHttp client powering Arc's Jellyfin Top Shelf integration:
 * - Quick Connect (6-digit code) & Username/Password sign-in
 * - Parallel Continue Watching (`/Items/Resume`) + Up Next (`/Shows/NextUp`) sync
 * - Targeted 1-click Remote Play handoff to `com.neekhar.jellyfinprojectortv`
 */
class JellyfinTopShelfClient(
    baseOkHttpClient: OkHttpClient,
) {
    private val json = JellyfinTopShelfParser.json
    private val httpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun buildAuthHeader(
        deviceId: String,
        token: String? = null,
        deviceName: String = LauncherPreferences.deviceName(),
    ): String {
        val safeDevice = deviceName.replace("\"", " ").trim().ifBlank { "Lumio Arc 7" }
        val safeId = deviceId.replace("\"", " ").trim().ifBlank { "arc-tv-launcher" }
        val ver = BuildConfig.VERSION_NAME.ifBlank { "1.0.0" }
        return buildString {
            append("MediaBrowser Client=\"Arc TV Launcher\"")
            append(", Device=\"").append(safeDevice).append("\"")
            append(", DeviceId=\"").append(safeId).append("\"")
            append(", Version=\"").append(ver).append("\"")
            if (!token.isNullOrBlank()) {
                append(", Token=\"").append(token.trim()).append("\"")
            }
        }
    }

    suspend fun getPublicInfo(serverUrl: String, deviceId: String): TopShelfResult<JfPublicInfoDto> =
        executeJson(
            baseUrl = LauncherPreferences.normalizeServerUrl(serverUrl),
            method = "GET",
            path = "/System/Info/Public",
            deviceId = deviceId,
            token = null,
            bodyJson = null,
            serializer = JfPublicInfoDto.serializer(),
        )

    suspend fun initiateQuickConnect(
        serverUrl: String,
        deviceId: String,
    ): TopShelfResult<JfQuickConnectDto> =
        executeJson(
            baseUrl = LauncherPreferences.normalizeServerUrl(serverUrl),
            method = "POST",
            path = "/QuickConnect/Initiate",
            deviceId = deviceId,
            token = null,
            bodyJson = "",
            serializer = JfQuickConnectDto.serializer(),
        )

    suspend fun pollQuickConnect(
        serverUrl: String,
        deviceId: String,
        secret: String,
    ): TopShelfResult<JfQuickConnectDto> =
        executeJson(
            baseUrl = LauncherPreferences.normalizeServerUrl(serverUrl),
            method = "GET",
            path = "/QuickConnect/Connect?secret=${enc(secret)}",
            deviceId = deviceId,
            token = null,
            bodyJson = null,
            serializer = JfQuickConnectDto.serializer(),
        )

    suspend fun authenticateWithQuickConnect(
        serverUrl: String,
        deviceId: String,
        secret: String,
    ): TopShelfResult<JfAuthResultDto> =
        executeJson(
            baseUrl = LauncherPreferences.normalizeServerUrl(serverUrl),
            method = "POST",
            path = "/Users/AuthenticateWithQuickConnect",
            deviceId = deviceId,
            token = null,
            bodyJson = json.encodeToString(
                JfAuthByQuickConnectBody.serializer(),
                JfAuthByQuickConnectBody(secret = secret),
            ),
            serializer = JfAuthResultDto.serializer(),
        )

    suspend fun authenticateByName(
        serverUrl: String,
        deviceId: String,
        username: String,
        password: String,
    ): TopShelfResult<JfAuthResultDto> =
        executeJson(
            baseUrl = LauncherPreferences.normalizeServerUrl(serverUrl),
            method = "POST",
            path = "/Users/AuthenticateByName",
            deviceId = deviceId,
            token = null,
            bodyJson = json.encodeToString(
                JfAuthByNameBody.serializer(),
                JfAuthByNameBody(username = username.trim(), pw = password),
            ),
            serializer = JfAuthResultDto.serializer(),
        )

    suspend fun fetchTopShelfItems(connection: JellyfinConnection): TopShelfResult<List<TopShelfMediaItem>> =
        coroutineScope {
            if (!connection.isConnected) {
                return@coroutineScope TopShelfResult.Err(401, "Jellyfin not linked")
            }
            val uid = enc(connection.userId)
            val baseUrl = LauncherPreferences.normalizeServerUrl(connection.serverUrl)

            val resumeDef = async {
                executeRaw(
                    baseUrl = baseUrl,
                    method = "GET",
                    path = "/Users/$uid/Items/Resume?Limit=10&Recursive=true&MediaTypes=Video&Fields=$TOP_SHELF_FIELDS",
                    deviceId = connection.deviceId,
                    token = connection.accessToken,
                    bodyJson = null,
                )
            }
            val nextUpDef = async {
                executeRaw(
                    baseUrl = baseUrl,
                    method = "GET",
                    path = "/Shows/NextUp?UserId=$uid&Limit=10&Fields=$TOP_SHELF_FIELDS",
                    deviceId = connection.deviceId,
                    token = connection.accessToken,
                    bodyJson = null,
                )
            }

            val resumeRes = resumeDef.await()
            val nextUpRes = nextUpDef.await()

            if (resumeRes is TopShelfResult.Err && nextUpRes is TopShelfResult.Err) {
                return@coroutineScope resumeRes
            }

            val resumeJson = (resumeRes as? TopShelfResult.Ok)?.data.orEmpty()
            val nextUpJson = (nextUpRes as? TopShelfResult.Ok)?.data.orEmpty()

            val merged = JellyfinTopShelfParser.parseAndMerge(
                serverUrl = baseUrl,
                resumeJson = resumeJson,
                nextUpJson = nextUpJson,
                maxItems = 12,
            )
            TopShelfResult.Ok(merged)
        }

    /**
     * Best-effort 1-click playback handoff to `com.neekhar.jellyfinprojectortv`:
     * after the launcher opens Jellyfin Projector TV, polls `/Sessions` for a few seconds until
     * its WebSocket session reports `SupportsRemoteControl == true`, then dispatches `PlayNow`
     * with the exact `itemId` and resume `startPositionTicks`.
     */
    suspend fun dispatchRemotePlayToLocalApp(
        connection: JellyfinConnection,
        item: TopShelfMediaItem,
    ): Boolean {
        if (!connection.isConnected || item.id.isBlank()) return false
        val baseUrl = LauncherPreferences.normalizeServerUrl(connection.serverUrl)
        val deviceName = LauncherPreferences.deviceName()

        // Give Jellyfin Projector TV a brief moment to wake & connect its WebSocket
        delay(450L)

        repeat(10) { attempt ->
            val sessionsRes = executeJson(
                baseUrl = baseUrl,
                method = "GET",
                path = "/Sessions",
                deviceId = connection.deviceId,
                token = connection.accessToken,
                bodyJson = null,
                serializer = ListSerializer(JfSessionDto.serializer()),
            )
            val sessions = (sessionsRes as? TopShelfResult.Ok)?.data.orEmpty()
            val target = JellyfinTopShelfParser.findLocalProjectorSession(
                sessions = sessions,
                userId = connection.userId,
                localDeviceName = deviceName,
            )
            if (target != null) {
                val startPart = if (item.playbackPositionTicks > 0L) {
                    "&startPositionTicks=${item.playbackPositionTicks}"
                } else {
                    ""
                }
                val playRes = executeRaw(
                    baseUrl = baseUrl,
                    method = "POST",
                    path = "/Sessions/${enc(target.id)}/Playing?playCommand=PlayNow&itemIds=${enc(item.id)}$startPart",
                    deviceId = connection.deviceId,
                    token = connection.accessToken,
                    bodyJson = "",
                )
                if (playRes is TopShelfResult.Ok) {
                    return true
                }
            }
            if (attempt < 9) {
                delay(400L)
            }
        }
        return false
    }

    private suspend fun <T> executeJson(
        baseUrl: String,
        method: String,
        path: String,
        deviceId: String,
        token: String?,
        bodyJson: String?,
        serializer: KSerializer<T>,
    ): TopShelfResult<T> {
        return when (val raw = executeRaw(baseUrl, method, path, deviceId, token, bodyJson)) {
            is TopShelfResult.Err -> raw
            is TopShelfResult.Ok -> {
                runCatching {
                    json.decodeFromString(serializer, raw.data)
                }.fold(
                    onSuccess = { TopShelfResult.Ok(it, raw.statusCode) },
                    onFailure = { TopShelfResult.Err(raw.statusCode, "Invalid server response") },
                )
            }
        }
    }

    private suspend fun executeRaw(
        baseUrl: String,
        method: String,
        path: String,
        deviceId: String,
        token: String?,
        bodyJson: String?,
    ): TopShelfResult<String> = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}$path"
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", buildAuthHeader(deviceId = deviceId, token = token))
            .header("Accept", "application/json")

        when (method.uppercase()) {
            "POST" -> reqBuilder.post((bodyJson ?: "").toRequestBody(JSON_MEDIA_TYPE))
            "DELETE" -> reqBuilder.delete()
            else -> reqBuilder.get()
        }

        try {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    TopShelfResult.Ok(text, resp.code)
                } else {
                    val hint = when (resp.code) {
                        401 -> "Invalid credentials or expired token"
                        403 -> "Access denied"
                        404 -> "Endpoint not found on server"
                        else -> "Server returned HTTP ${resp.code}"
                    }
                    TopShelfResult.Err(resp.code, hint)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TopShelfResult.Err(0, e.message ?: "Unable to reach Jellyfin server")
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value.trim(), "UTF-8")

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val TOP_SHELF_FIELDS = "Overview,OfficialRating,ProductionYear"
    }
}
