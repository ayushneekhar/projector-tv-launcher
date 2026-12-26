package com.neekhar.projectortvlauncher.ui

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import com.neekhar.projectortvlauncher.LauncherContainer
import com.neekhar.projectortvlauncher.core.storage.JellyfinConnection
import com.neekhar.projectortvlauncher.core.storage.LauncherConfig
import com.neekhar.projectortvlauncher.core.storage.LauncherPreferences
import com.neekhar.projectortvlauncher.core.ui.FocusNavigationMath
import com.neekhar.projectortvlauncher.core.ui.GridDirection
import com.neekhar.projectortvlauncher.data.apps.InstalledApp
import com.neekhar.projectortvlauncher.data.apps.LauncherAppOrganizer
import com.neekhar.projectortvlauncher.data.jellyfin.JellyfinTopShelfParser
import com.neekhar.projectortvlauncher.data.jellyfin.TopShelfMediaItem
import com.neekhar.projectortvlauncher.data.jellyfin.TopShelfResult
import com.neekhar.projectortvlauncher.data.system.ProjectorCalibration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LauncherOverlay {
    NONE,
    CONTROL_CENTER,
    JELLYFIN_SETUP,
    HIDDEN_APPS,
}

@Immutable
data class LauncherUiState(
    val isLoadingApps: Boolean = true,
    val dockApps: List<InstalledApp> = emptyList(),
    val gridApps: List<InstalledApp> = emptyList(),
    val hiddenApps: List<InstalledApp> = emptyList(),
    val focusedDockPackage: String? = null,
    val focusedAppPackage: String? = null,
    val jellyfinConnection: JellyfinConnection = JellyfinConnection(),
    val jellyfinItems: List<TopShelfMediaItem> = emptyList(),
    val isLoadingJellyfin: Boolean = false,
    val jellyfinError: String? = null,
    val activeTopShelfIndex: Int = 0,
    val ambientScreensaverEnabled: Boolean = true,
    val cacheEpoch: Int = 0,
    val reorderingPackage: String? = null,
    val contextMenuApp: InstalledApp? = null,
    val activeOverlay: LauncherOverlay = LauncherOverlay.NONE,
    val toastMessage: String? = null,
    val quickConnectCode: String? = null,
    val quickConnectStatus: String? = null,
    val isAuthenticatingJellyfin: Boolean = false,
    val jellyfinAuthError: String? = null,
) {
    val focusedDockApp: InstalledApp?
        get() = dockApps.firstOrNull { it.packageName == focusedDockPackage }
            ?: dockApps.firstOrNull()

    val isJellyfinFocusedInDock: Boolean
        get() = focusedDockApp?.isJellyfin == true

    val isReordering: Boolean
        get() = reorderingPackage != null

    val hasAnyModalOpen: Boolean
        get() = activeOverlay != LauncherOverlay.NONE || contextMenuApp != null
}

class LauncherViewModel(
    private val container: LauncherContainer,
) : ViewModel() {
    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    private var allInstalledApps: List<InstalledApp> = emptyList()
    private var currentConfig: LauncherConfig = LauncherConfig()
    private var homeResumed = false
    private var nextShelfRefreshMs = 0L
    private var remotePlayJob: Job? = null
    private var quickConnectJob: Job? = null
    private var toastJob: Job? = null
    private var jellyfinFetchJob: Job? = null

    init {
        bootstrap()
        observePackageChanges()
        viewModelScope.launch {
            container.systemStatus.status.map { it.isNetworkConnected }.distinctUntilChanged().collect { online ->
                if (online) {
                    refreshJellyfinTopShelf()
                } else {
                    cancelShelfFetch()
                    nextShelfRefreshMs = 0L
                }
            }
        }
    }

    private fun bootstrap() {
        viewModelScope.launch {
            val (loadedConfig, loadedApps) = coroutineScope {
                val configDeferred = async(Dispatchers.IO) { container.preferences.loadConfig() }
                val appsDeferred = async { container.appRepository.loadInstalledApps() }
                configDeferred.await() to appsDeferred.await()
            }

            currentConfig = loadedConfig
            allInstalledApps = loadedApps
            container.idleTracker.autoAmbientEnabled = loadedConfig.ambientScreensaverEnabled

            val (cachedItems, organized) = withContext(Dispatchers.Default) {
                JellyfinTopShelfParser.decodeCachedItems(loadedConfig.cachedJellyfinTopShelfJson) to
                    LauncherAppOrganizer.organize(loadedApps, loadedConfig)
            }

            _uiState.update { state ->
                val currentDockFocus = state.focusedDockPackage
                    ?.takeIf { pkg -> organized.dockApps.any { it.packageName == pkg } }
                    ?: organized.dockApps.firstOrNull()?.packageName

                state.copy(
                    isLoadingApps = false,
                    dockApps = organized.dockApps,
                    gridApps = organized.gridApps,
                    hiddenApps = organized.hiddenApps,
                    focusedDockPackage = currentDockFocus,
                    jellyfinConnection = loadedConfig.jellyfin,
                    jellyfinItems = cachedItems,
                    ambientScreensaverEnabled = loadedConfig.ambientScreensaverEnabled,
                )
            }

            if (!loadedConfig.dockInitialized && organized.effectivePinnedPackages.isNotEmpty()) {
                currentConfig = loadedConfig.copy(
                    dockInitialized = true,
                    pinnedPackages = organized.effectivePinnedPackages,
                    gridOrderPackages = organized.effectiveGridOrderPackages,
                )
                container.preferences.saveLayout(
                    pinnedPackages = organized.effectivePinnedPackages,
                    gridOrderPackages = organized.effectiveGridOrderPackages,
                    hiddenPackages = loadedConfig.hiddenPackages,
                    dockInitialized = true,
                )
            }

            refreshJellyfinTopShelf()
        }
    }

    private fun observePackageChanges() {
        viewModelScope.launch {
            container.appRepository.observePackageChanges().collectLatest {
                delay(300L)
                reloadAppsInternal()
            }
        }
    }

    private suspend fun reloadAppsInternal() {
        allInstalledApps = container.appRepository.loadInstalledApps()
        applyOrganization(allInstalledApps, currentConfig)
    }

    private fun applyOrganization(
        installed: List<InstalledApp>,
        config: LauncherConfig,
    ) = LauncherAppOrganizer.organize(installed, config).also { organized ->
        _uiState.update { state ->
            val currentDockFocus = state.focusedDockPackage
                ?.takeIf { pkg -> organized.dockApps.any { it.packageName == pkg } }
                ?: organized.dockApps.firstOrNull()?.packageName

            state.copy(
                isLoadingApps = false,
                dockApps = organized.dockApps,
                gridApps = organized.gridApps,
                hiddenApps = organized.hiddenApps,
                focusedDockPackage = currentDockFocus,
            )
        }
    }

    // ------------------------------------------------------------------ Focus & App Launch

    fun onDockAppFocused(app: InstalledApp) {
        _uiState.update {
            it.copy(
                focusedDockPackage = app.packageName,
                focusedAppPackage = app.packageName,
            )
        }
        if (app.isJellyfin && _uiState.value.jellyfinConnection.isConnected) {
            refreshJellyfinTopShelf(force = false)
        }
    }

    fun onGridAppFocused(app: InstalledApp) {
        _uiState.update {
            it.copy(focusedAppPackage = app.packageName)
        }
    }

    fun onTopShelfItemFocused(index: Int) {
        _uiState.update { state ->
            val maxIdx = (state.jellyfinItems.size - 1).coerceAtLeast(0)
            state.copy(activeTopShelfIndex = index.coerceIn(0, maxIdx))
        }
    }

    fun launchApp(app: InstalledApp) {
        if (_uiState.value.isReordering) {
            finishReorder()
            return
        }
        viewModelScope.launch {
            if (!container.appRepository.launchApp(app)) showToast("Unable to open ${app.label}")
        }
    }

    fun launchTopShelfItem(item: TopShelfMediaItem) {
        remotePlayJob?.cancel()
        remotePlayJob = viewModelScope.launch { launchAndResume(item) }
    }

    private suspend fun launchAndResume(item: TopShelfMediaItem) {
        val jellyfinApp = allInstalledApps.firstOrNull {
            it.packageName == InstalledApp.JELLYFIN_PROJECTOR_PKG
        } ?: allInstalledApps.firstOrNull {
            it.packageName == InstalledApp.JELLYFIN_OFFICIAL_PKG
        }

        val extras = mapOf<String, Any>(
            "arc_jellyfin_item_id" to item.id,
            "arc_jellyfin_position_ticks" to item.playbackPositionTicks,
            "arc_jellyfin_action" to "play",
        )

        val launched = if (jellyfinApp != null) {
            container.appRepository.launchApp(jellyfinApp, extras = extras)
        } else {
            container.appRepository.launchPackage(InstalledApp.JELLYFIN_PROJECTOR_PKG, extras = extras)
        }

        if (!launched) {
            showToast("Jellyfin TV app is not installed")
            return
        }

        // Dispatch targeted Jellyfin Remote Play command to Jellyfin Projector TV for 1-click resume
        val conn = _uiState.value.jellyfinConnection
        if (conn.isConnected) {
            withTimeoutOrNull(8_000L) {
                container.jellyfinClient.dispatchRemotePlayToLocalApp(conn, item)
            }
        }
    }

    // ------------------------------------------------------------------ Context Menu, Pin, Reorder, Hide

    fun openContextMenu(app: InstalledApp) {
        if (_uiState.value.isReordering) {
            finishReorder()
            return
        }
        _uiState.update { it.copy(contextMenuApp = app) }
    }

    fun dismissContextMenu() {
        _uiState.update { it.copy(contextMenuApp = null) }
    }

    fun isPinnedInDock(packageName: String): Boolean =
        _uiState.value.dockApps.any { it.packageName == packageName }

    fun togglePinApp(app: InstalledApp) {
        val state = _uiState.value
        val curPinned = state.dockApps.map { it.packageName }
        val curGrid = state.gridApps.map { it.packageName }

        val (nextPinned, nextGrid, toast) = if (app.packageName in curPinned) {
            val (p, g) = LauncherAppOrganizer.unpinFromDock(app.packageName, curPinned, curGrid)
            Triple(p, g, "Removed ${app.label} from Top Row")
        } else {
            val (p, g) = LauncherAppOrganizer.pinToDock(app.packageName, curPinned, curGrid)
            Triple(p, g, "Pinned ${app.label} to Top Row")
        }

        _uiState.update { it.copy(contextMenuApp = null) }
        persistLayout(nextPinned, nextGrid, currentConfig.hiddenPackages)
        showToast(toast)
    }

    fun startReorder(app: InstalledApp) {
        _uiState.update {
            it.copy(
                contextMenuApp = null,
                reorderingPackage = app.packageName,
            )
        }
        showToast("Move ${app.label} with D-pad · Press OK when done")
    }

    /**
     * Moves the currently active reordering app along [direction].
     * Supports Left/Right in Dock, full 2D movement in the 6-column Grid,
     * and seamless promotion/demotion between Dock and Grid Row 0.
     */
    fun moveReorderingApp(direction: GridDirection): Boolean {
        val pkg = _uiState.value.reorderingPackage ?: return false
        val curPinned = _uiState.value.dockApps.map { it.packageName }
        val curGrid = _uiState.value.gridApps.map { it.packageName }

        val dockIdx = curPinned.indexOf(pkg)
        if (dockIdx >= 0) {
            return when (direction) {
                GridDirection.LEFT, GridDirection.RIGHT -> {
                    val target = FocusNavigationMath.nextDockIndex(dockIdx, curPinned.size, direction)
                        ?: return false
                    val nextPinned = LauncherAppOrganizer.moveItem(curPinned, dockIdx, target)
                    persistLayout(nextPinned, curGrid, currentConfig.hiddenPackages)
                    true
                }
                GridDirection.DOWN -> {
                    if (curPinned.size <= 1) return false
                    val (nextPinned, nextGrid) = LauncherAppOrganizer.unpinFromDock(pkg, curPinned, curGrid)
                    persistLayout(nextPinned, nextGrid, currentConfig.hiddenPackages)
                    true
                }
                GridDirection.UP -> false
            }
        }

        val gridIdx = curGrid.indexOf(pkg)
        if (gridIdx >= 0) {
            if (direction == GridDirection.UP && FocusNavigationMath.isTopGridRow(gridIdx)) {
                val (nextPinned, nextGrid) = LauncherAppOrganizer.pinToDock(pkg, curPinned, curGrid)
                persistLayout(nextPinned, nextGrid, currentConfig.hiddenPackages)
                return true
            }
            val target = FocusNavigationMath.nextGridIndex(gridIdx, curGrid.size, direction)
                ?: return false
            val nextGrid = LauncherAppOrganizer.moveItem(curGrid, gridIdx, target)
            persistLayout(curPinned, nextGrid, currentConfig.hiddenPackages)
            return true
        }
        return false
    }

    fun finishReorder() {
        if (_uiState.value.reorderingPackage != null) {
            saveLayout(currentConfig)
            _uiState.update { it.copy(reorderingPackage = null) }
            showToast("App order saved")
        }
    }

    fun hideApp(app: InstalledApp) {
        val curPinned = _uiState.value.dockApps.map { it.packageName }
        val curGrid = _uiState.value.gridApps.map { it.packageName }
        val (nextPinned, nextGrid, nextHidden) = LauncherAppOrganizer.hideApp(
            packageName = app.packageName,
            currentPinned = curPinned,
            currentGridOrder = curGrid,
            currentHidden = currentConfig.hiddenPackages,
        )
        _uiState.update { it.copy(contextMenuApp = null) }
        persistLayout(nextPinned, nextGrid, nextHidden)
        showToast("Hidden ${app.label} · Restore anytime in Control Center")
    }

    fun unhideApp(app: InstalledApp) {
        val nextHidden = LauncherAppOrganizer.unhideApp(app.packageName, currentConfig.hiddenPackages)
        val curPinned = _uiState.value.dockApps.map { it.packageName }
        val curGrid = _uiState.value.gridApps.map { it.packageName }
        persistLayout(curPinned, curGrid, nextHidden)
        showToast("Restored ${app.label}")
    }

    fun openAppInfo(app: InstalledApp) {
        _uiState.update { it.copy(contextMenuApp = null) }
        if (!container.appRepository.openAppInfo(app.packageName)) {
            showToast("Could not open App Info")
        }
    }

    fun requestUninstall(app: InstalledApp) {
        _uiState.update { it.copy(contextMenuApp = null) }
        if (app.isSystemApp) {
            showToast("${app.label} is a system app · Use Hide instead")
            return
        }
        if (!container.appRepository.requestUninstall(app.packageName)) {
            showToast("Unable to launch uninstall dialog")
        }
    }

    private fun persistLayout(
        pinned: List<String>,
        gridOrder: List<String>,
        hidden: Set<String>,
    ) {
        val updated = currentConfig.copy(
            dockInitialized = true,
            pinnedPackages = pinned,
            gridOrderPackages = gridOrder,
            hiddenPackages = hidden,
        )
        currentConfig = updated
        applyOrganization(allInstalledApps, updated)
        // A held D-pad updates the UI immediately. Commit the final order once.
        if (!_uiState.value.isReordering) saveLayout(updated)
    }

    private fun saveLayout(config: LauncherConfig) {
        viewModelScope.launch {
            container.preferences.saveLayout(config.pinnedPackages, config.gridOrderPackages, config.hiddenPackages)
        }
    }

    // ------------------------------------------------------------------ Overlays & System Controls

    fun openControlCenter() {
        finishReorder()
        container.systemStatus.refreshNow()
        _uiState.update {
            it.copy(
                contextMenuApp = null,
                activeOverlay = LauncherOverlay.CONTROL_CENTER,
            )
        }
    }

    fun openJellyfinSetup() {
        cancelQuickConnect()
        _uiState.update {
            it.copy(
                contextMenuApp = null,
                activeOverlay = LauncherOverlay.JELLYFIN_SETUP,
                jellyfinAuthError = null,
            )
        }
    }

    fun openHiddenApps() {
        _uiState.update {
            it.copy(
                contextMenuApp = null,
                activeOverlay = LauncherOverlay.HIDDEN_APPS,
            )
        }
    }

    fun closeOverlay() {
        cancelQuickConnect()
        _uiState.update {
            it.copy(
                activeOverlay = LauncherOverlay.NONE,
                contextMenuApp = null,
                jellyfinAuthError = null,
            )
        }
    }

    fun handleHomeReset() {
        if (_uiState.value.isReordering) saveLayout(currentConfig)
        cancelQuickConnect()
        _uiState.update { state ->
            state.copy(
                activeOverlay = LauncherOverlay.NONE,
                contextMenuApp = null,
                reorderingPackage = null,
                focusedDockPackage = state.dockApps.firstOrNull()?.packageName,
                focusedAppPackage = state.dockApps.firstOrNull()?.packageName ?: state.gridApps.firstOrNull()?.packageName,
                activeTopShelfIndex = 0,
            )
        }
    }

    fun enterAmbientScreensaver() {
        closeOverlay()
        container.idleTracker.enterAmbientNow()
    }

    fun toggleAmbientScreensaver() {
        val next = !_uiState.value.ambientScreensaverEnabled
        container.idleTracker.autoAmbientEnabled = next
        _uiState.update { it.copy(ambientScreensaverEnabled = next) }
        viewModelScope.launch {
            container.preferences.setAmbientScreensaverEnabled(next)
        }
        showToast(if (next) "Ambient screensaver enabled (5 min)" else "Ambient screensaver disabled")
    }

    fun launchAutoKeystone() {
        closeOverlay()
        val launched = container.appRepository.launchProjectorCalibration(
            target = ProjectorCalibration.autoKeystoneTarget,
            fallback = ProjectorCalibration.autoKeystoneFallbackTarget,
        )
        if (!launched) {
            showToast("Auto Keystone is unavailable on this device")
        }
    }

    fun openWifiSettings() {
        container.appRepository.openSystemSettings(Settings.ACTION_WIFI_SETTINGS)
    }

    fun openBluetoothSettings() {
        container.appRepository.openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
    }

    fun openSystemSettings() {
        container.appRepository.openSystemSettings(Settings.ACTION_SETTINGS)
    }

    fun reloadAppsAndClearCache(context: Context) {
        viewModelScope.launch {
            container.appRepository.clearTileCache()
            withContext(Dispatchers.IO) {
                runCatching {
                    val loader = SingletonImageLoader.get(context.applicationContext)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
            }
            _uiState.update { it.copy(cacheEpoch = it.cacheEpoch + 1) }
            reloadAppsInternal()
            if (_uiState.value.jellyfinConnection.isConnected) {
                refreshJellyfinTopShelf(force = true)
            }
            showToast("Apps reloaded & artwork cache cleared")
        }
    }

    // ------------------------------------------------------------------ Jellyfin Top Shelf Auth & Sync

    fun onHomeResumed() {
        homeResumed = true
        refreshJellyfinTopShelf()
    }

    fun onHomePaused() {
        homeResumed = false
        cancelShelfFetch()
        cancelQuickConnect()
        if (_uiState.value.isReordering) saveLayout(currentConfig)
    }

    private fun cancelShelfFetch() {
        jellyfinFetchJob?.cancel()
        jellyfinFetchJob = null
        _uiState.update { it.copy(isLoadingJellyfin = false) }
    }

    fun refreshJellyfinTopShelf(force: Boolean = false) {
        val conn = _uiState.value.jellyfinConnection
        if (!homeResumed || !conn.isConnected) return
        if (!force && (!container.systemStatus.status.value.isNetworkConnected ||
                jellyfinFetchJob?.isActive == true || SystemClock.elapsedRealtime() < nextShelfRefreshMs)
        ) return

        cancelShelfFetch()
        jellyfinFetchJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingJellyfin = true, jellyfinError = null) }
            val client = container.jellyfinClient
            // Wi-Fi can reconnect before the LAN server has finished waking.
            var result = client.fetchTopShelfItems(conn)
            for (backoff in listOf(4_000L, 12_000L, 30_000L)) {
                if (result !is TopShelfResult.Err || result.statusCode != 0) break
                delay(backoff)
                result = client.fetchTopShelfItems(conn)
            }
            nextShelfRefreshMs = SystemClock.elapsedRealtime() + 30_000L
            when (val res = result) {
                is TopShelfResult.Ok -> {
                    val items = res.data
                    val changed = _uiState.value.jellyfinItems != items
                    _uiState.update { state ->
                        val safeIdx = state.activeTopShelfIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
                        state.copy(
                            jellyfinItems = items,
                            activeTopShelfIndex = safeIdx,
                            isLoadingJellyfin = false,
                            jellyfinError = null,
                        )
                    }
                    if (changed) {
                        val encoded = withContext(Dispatchers.Default) { JellyfinTopShelfParser.encodeCachedItems(items) }
                        container.preferences.saveCachedJellyfinTopShelfJson(encoded)
                    }
                }
                is TopShelfResult.Err -> {
                    _uiState.update {
                        it.copy(
                            isLoadingJellyfin = false,
                            jellyfinError = res.message,
                        )
                    }
                }
            }
        }
    }

    fun startQuickConnect(rawServerUrl: String) {
        cancelQuickConnect()
        val serverUrl = LauncherPreferences.normalizeServerUrl(rawServerUrl)
        quickConnectJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAuthenticatingJellyfin = true,
                    jellyfinAuthError = null,
                    quickConnectCode = null,
                    quickConnectStatus = "Contacting Jellyfin server…",
                )
            }
            val deviceId = container.preferences.getOrCreateDeviceId()

            val infoRes = container.jellyfinClient.getPublicInfo(serverUrl, deviceId)
            val serverName = (infoRes as? TopShelfResult.Ok)?.data?.serverName?.ifBlank { "Jellyfin" }
                ?: "Jellyfin"

            val initRes = container.jellyfinClient.initiateQuickConnect(serverUrl, deviceId)
            if (initRes is TopShelfResult.Err) {
                _uiState.update {
                    it.copy(
                        isAuthenticatingJellyfin = false,
                        quickConnectStatus = null,
                        jellyfinAuthError = "Quick Connect unavailable: ${initRes.message}",
                    )
                }
                return@launch
            }
            val qc = (initRes as TopShelfResult.Ok).data
            if (qc.secret.isBlank() || qc.code.isBlank()) {
                _uiState.update {
                    it.copy(
                        isAuthenticatingJellyfin = false,
                        quickConnectStatus = null,
                        jellyfinAuthError = "Server did not return a Quick Connect code",
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    quickConnectCode = qc.code,
                    quickConnectStatus = "Approve this code in Jellyfin → Quick Connect",
                )
            }

            // Include slow requests in the three-minute deadline.
            val approved = withTimeoutOrNull(180_000L) {
                var approved = false
                while (!approved) {
                    delay(2_000L)
                    val poll = container.jellyfinClient.pollQuickConnect(serverUrl, deviceId, qc.secret)
                    approved = poll is TopShelfResult.Ok && poll.data.authenticated
                }
                true
            }
            if (approved == true) {
                val authRes = container.jellyfinClient.authenticateWithQuickConnect(
                    serverUrl = serverUrl,
                    deviceId = deviceId,
                    secret = qc.secret,
                )
                when (authRes) {
                    is TopShelfResult.Ok -> {
                        cancelShelfFetch()
                        val saved = container.preferences.saveJellyfinConnection(
                            serverUrl = serverUrl,
                            accessToken = authRes.data.accessToken,
                            userId = authRes.data.user.id,
                            username = authRes.data.user.name,
                            serverName = serverName,
                        )
                        _uiState.update {
                            it.copy(
                                jellyfinConnection = saved,
                            jellyfinItems = emptyList(),
                            activeTopShelfIndex = 0,
                                isAuthenticatingJellyfin = false,
                                quickConnectCode = null,
                                quickConnectStatus = null,
                                jellyfinAuthError = null,
                                activeOverlay = LauncherOverlay.NONE,
                            )
                        }
                        showToast("Linked Jellyfin (${saved.username.ifBlank { serverName }})")
                        refreshJellyfinTopShelf(force = true)
                        return@launch
                    }
                    is TopShelfResult.Err -> {
                        _uiState.update {
                            it.copy(
                                isAuthenticatingJellyfin = false,
                                quickConnectCode = null,
                                quickConnectStatus = null,
                                jellyfinAuthError = authRes.message,
                            )
                        }
                        return@launch
                    }
                }
            }

            _uiState.update {
                it.copy(
                    isAuthenticatingJellyfin = false,
                    quickConnectCode = null,
                    quickConnectStatus = null,
                    jellyfinAuthError = "Quick Connect timed out. Try again.",
                )
            }
        }
    }

    fun cancelQuickConnect() {
        quickConnectJob?.cancel()
        quickConnectJob = null
        _uiState.update {
            it.copy(
                quickConnectCode = null,
                quickConnectStatus = null,
                isAuthenticatingJellyfin = false,
            )
        }
    }

    fun signInJellyfinWithPassword(
        rawServerUrl: String,
        username: String,
        password: String,
    ) {
        if (username.isBlank()) {
            _uiState.update { it.copy(jellyfinAuthError = "Enter a username") }
            return
        }
        cancelQuickConnect()
        val serverUrl = LauncherPreferences.normalizeServerUrl(rawServerUrl)
        quickConnectJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAuthenticatingJellyfin = true,
                    jellyfinAuthError = null,
                )
            }
            val deviceId = container.preferences.getOrCreateDeviceId()
            val infoRes = container.jellyfinClient.getPublicInfo(serverUrl, deviceId)
            val serverName = (infoRes as? TopShelfResult.Ok)?.data?.serverName?.ifBlank { "Jellyfin" }
                ?: "Jellyfin"

            when (
                val authRes = container.jellyfinClient.authenticateByName(
                    serverUrl = serverUrl,
                    deviceId = deviceId,
                    username = username,
                    password = password,
                )
            ) {
                is TopShelfResult.Ok -> {
                    cancelShelfFetch()
                    val saved = container.preferences.saveJellyfinConnection(
                        serverUrl = serverUrl,
                        accessToken = authRes.data.accessToken,
                        userId = authRes.data.user.id,
                        username = authRes.data.user.name.ifBlank { username.trim() },
                        serverName = serverName,
                    )
                    _uiState.update {
                        it.copy(
                            jellyfinConnection = saved,
                            jellyfinItems = emptyList(),
                            activeTopShelfIndex = 0,
                            isAuthenticatingJellyfin = false,
                            jellyfinAuthError = null,
                            activeOverlay = LauncherOverlay.NONE,
                        )
                    }
                    showToast("Linked Jellyfin (${saved.username})")
                    refreshJellyfinTopShelf(force = true)
                }
                is TopShelfResult.Err -> {
                    _uiState.update {
                        it.copy(
                            isAuthenticatingJellyfin = false,
                            jellyfinAuthError = authRes.message,
                        )
                    }
                }
            }
        }
    }

    fun disconnectJellyfin() {
        cancelQuickConnect()
        cancelShelfFetch()
        remotePlayJob?.cancel()
        viewModelScope.launch {
            container.preferences.clearJellyfinConnection()
            _uiState.update {
                it.copy(
                    jellyfinConnection = JellyfinConnection(
                        serverUrl = it.jellyfinConnection.serverUrl,
                        deviceId = it.jellyfinConnection.deviceId,
                    ),
                    jellyfinItems = emptyList(),
                    jellyfinError = null,
                    activeTopShelfIndex = 0,
                )
            }
            showToast("Disconnected Jellyfin Top Shelf")
        }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            _uiState.update { it.copy(toastMessage = message) }
            delay(2_600L)
            _uiState.update { state ->
                if (state.toastMessage == message) state.copy(toastMessage = null) else state
            }
        }
    }
}
