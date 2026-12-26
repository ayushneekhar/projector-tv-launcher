package com.neekhar.projectortvlauncher.ui

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import com.neekhar.projectortvlauncher.data.hero.*
import com.neekhar.projectortvlauncher.ui.topshelf.AppHero
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.neekhar.projectortvlauncher.LauncherContainer
import com.neekhar.projectortvlauncher.core.theme.ArcColors
import com.neekhar.projectortvlauncher.core.theme.ArcMetrics
import com.neekhar.projectortvlauncher.core.ui.AmbientScreensaverOverlay
import com.neekhar.projectortvlauncher.core.ui.FocusNavigationMath
import com.neekhar.projectortvlauncher.core.ui.IdleStage
import com.neekhar.projectortvlauncher.core.ui.LauncherBringIntoViewSpec
import com.neekhar.projectortvlauncher.core.ui.requestFocusWithRetry
import com.neekhar.projectortvlauncher.core.update.ApkRelease
import com.neekhar.projectortvlauncher.core.update.ApkUpdateState
import com.neekhar.projectortvlauncher.core.update.InstallLaunchResult
import com.neekhar.projectortvlauncher.data.apps.InstalledApp
import com.neekhar.projectortvlauncher.service.RemoteKeyHookPolicy
import com.neekhar.projectortvlauncher.ui.controlcenter.ControlCenterDrawer
import com.neekhar.projectortvlauncher.ui.controlcenter.StatusClockPill
import com.neekhar.projectortvlauncher.ui.grid.AppCardTile
import com.neekhar.projectortvlauncher.ui.grid.FloatingDockRow
import com.neekhar.projectortvlauncher.ui.modals.AppContextMenuModal
import com.neekhar.projectortvlauncher.ui.modals.HiddenAppsModal
import com.neekhar.projectortvlauncher.ui.modals.JellyfinSetupModal
import com.neekhar.projectortvlauncher.ui.topshelf.TopShelfBackdropLayer
import com.neekhar.projectortvlauncher.ui.topshelf.TopShelfForegroundStage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherRoot(container: LauncherContainer) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val viewModel: LauncherViewModel = viewModel(
        key = "arc_launcher_vm",
        factory = remember(container) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LauncherViewModel(container) as T
            }
        },
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val systemStatus by container.systemStatus.status.collectAsStateWithLifecycle()
    val updateState by container.apkUpdater.state.collectAsStateWithLifecycle()
    val idleStage by container.idleTracker.stage.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    // Measured Top Shelf height so the scroll spec can glide back to the top even when the
    // Top Shelf item itself has scrolled out of the viewport.
    var topShelfHeightPx by remember { mutableIntStateOf(0) }
    val homeBringIntoViewSpec = remember(listState) {
        LauncherBringIntoViewSpec(
            listState = listState,
            topSectionKeys = setOf(TOP_SHELF_ITEM_KEY, DOCK_ITEM_KEY),
            firstItemHeightPx = { topShelfHeightPx },
            pivotFraction = HOME_SCROLL_PIVOT_FRACTION,
        )
    }
    val statusPillRequester = remember { FocusRequester() }
    val topShelfFirstRequester = remember { FocusRequester() }
    val jellyfinLinkButtonRequester = remember { FocusRequester() }
    val packageRequesters = remember { HashMap<String, FocusRequester>() }
    val requesterFor: (String) -> FocusRequester = remember {
        { pkg -> packageRequesters.getOrPut(pkg) { FocusRequester() } }
    }

    var lastFocusedDockCol by remember { mutableIntStateOf(0) }
    var wasModalOpen by remember { mutableStateOf(false) }
    var focusRestoreNonce by remember { mutableIntStateOf(0) }
    var hasAppliedInitialDockFocus by remember { mutableStateOf(false) }

    val connected = systemStatus.isNetworkConnected
    LifecycleResumeEffect(viewModel) {
        viewModel.onHomeResumed()
        onPauseOrDispose { viewModel.onHomePaused() }
    }

    var checkedUpdates by remember { mutableStateOf(false) }
    LaunchedEffect(lifecycleOwner, connected) {
        if (!connected || checkedUpdates) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!checkedUpdates) {
                delay(3_500L)
                container.apkUpdater.checkForUpdate(silent = true)
                checkedUpdates = true
            }
        }
    }

    LaunchedEffect(lifecycleOwner, idleStage, uiState.ambientScreensaverEnabled) {
        if (idleStage != IdleStage.ACTIVE ||
            !uiState.ambientScreensaverEnabled
        ) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val tracker = container.idleTracker
            while (tracker.evaluateNow() == IdleStage.ACTIVE) {
                delay(tracker.remainingMs().coerceAtLeast(1L))
            }
        }
    }

    // Hardware HOME key reset: close modals, scroll cleanly to top, focus Dock slot 0
    LaunchedEffect(container.homeResetSignals) {
        container.homeResetSignals.collect {
            viewModel.handleHomeReset()
            listState.scrollToItem(0)
            lastFocusedDockCol = 0
            focusRestoreNonce++
        }
    }

    // Restore focus cleanly when closing Control Center / Context Menu / Modals
    LaunchedEffect(uiState.hasAnyModalOpen) {
        if (wasModalOpen && !uiState.hasAnyModalOpen) {
            focusRestoreNonce++
        }
        wasModalOpen = uiState.hasAnyModalOpen
    }

    // Initial launch focus onto Dock Slot 0 (or Grid Slot 0 if Dock empty) as soon as apps load
    val initialFocusPkg = uiState.dockApps.firstOrNull()?.packageName
        ?: uiState.gridApps.firstOrNull()?.packageName
    LaunchedEffect(initialFocusPkg, uiState.isLoadingApps) {
        if (!uiState.isLoadingApps && !initialFocusPkg.isNullOrBlank() && !hasAppliedInitialDockFocus) {
            hasAppliedInitialDockFocus = true
            requesterFor(initialFocusPkg).requestFocusWithRetry()
        }
    }

    // Focus restoration after modal dismissal or HOME key reset
    LaunchedEffect(focusRestoreNonce) {
        if (focusRestoreNonce == 0 || uiState.hasAnyModalOpen) return@LaunchedEffect
        val targetPkg = uiState.focusedAppPackage
            ?.takeIf { pkg ->
                uiState.dockApps.any { it.packageName == pkg } ||
                    uiState.gridApps.any { it.packageName == pkg }
            }
            ?: uiState.dockApps.firstOrNull()?.packageName
            ?: uiState.gridApps.firstOrNull()?.packageName
        if (!targetPkg.isNullOrBlank()) {
            requesterFor(targetPkg).requestFocusWithRetry()
        }
    }

    // Keep focus locked onto the actively reordering tile across Dock <-> Grid swaps
    LaunchedEffect(uiState.reorderingPackage, uiState.dockApps, uiState.gridApps) {
        val movingPkg = uiState.reorderingPackage ?: return@LaunchedEffect
        requesterFor(movingPkg).requestFocusWithRetry()
    }

    // Only the graphics layer observes the pixel offset during a focus glide.
    val scrollDimFraction: () -> Float = remember(listState) {
        {
            when (listState.firstVisibleItemIndex) {
                0 -> (listState.firstVisibleItemScrollOffset / 240f).coerceIn(0f, 0.65f)
                1 -> 0.65f
                else -> 1f
            }
        }
    }

    val isScrolledDown by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 60
        }
    }

    val dockRequesters = remember(uiState.dockApps) { uiState.dockApps.map { requesterFor(it.packageName) } }
    val gridFirstRowRequesters = remember(uiState.gridApps) {
        uiState.gridApps.take(ArcMetrics.GridColumns).map { requesterFor(it.packageName) }
    }
    val gridRows = remember(uiState.gridApps) { uiState.gridApps.chunked(ArcMetrics.GridColumns) }

    val gridHeroApp = uiState.gridApps.firstOrNull {
        it.packageName == uiState.focusedAppPackage && !it.isJellyfin && !uiState.isReordering
    }
    val heroApp = gridHeroApp ?: uiState.focusedDockApp
    val gridHeroRequester = remember { FocusRequester() }
    val playback by container.mediaHeroes.state.collectAsStateWithLifecycle()
    val showSchedule = heroApp?.packageName == F1_PACKAGE && idleStage == IdleStage.ACTIVE
    val schedule by androidx.compose.runtime.produceState(
        emptyList<RaceSession>(), lifecycleOwner, showSchedule, connected,
    ) {
        if (!showSchedule) return@produceState
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            value = container.f1.cached()
            if (connected) {
                delay(250L)
                while (true) {
                    value = container.f1.refreshIfNeeded()
                    delay(30 * 60_000L)
                }
            }
        }
    }
    val heroes = remember(playback, schedule) { playback.copy(schedule = schedule) }
    val heroPackage = heroApp?.packageName.orEmpty()
    val heroArt = heroes.history[heroPackage]?.albumArt?.takeIf {
        heroApp?.isJellyfin == false && heroes.select(heroPackage, System.currentTimeMillis()) == HeroKind.MEDIA
    }

    val activeDockReturnRequester = uiState.focusedDockPackage
        ?.let { requesterFor(it) }
        ?: dockRequesters.firstOrNull()

    val hasJellyfinTopShelfCards = uiState.isJellyfinFocusedInDock &&
        uiState.jellyfinConnection.isConnected &&
        uiState.jellyfinItems.isNotEmpty()
    val hasJellyfinUnlinkedButton = uiState.isJellyfinFocusedInDock &&
        !uiState.jellyfinConnection.isConnected

    val dockUpRequester: FocusRequester = when {
        uiState.focusedDockApp?.isJellyfin == false -> topShelfFirstRequester
        hasJellyfinTopShelfCards -> topShelfFirstRequester
        hasJellyfinUnlinkedButton -> jellyfinLinkButtonRequester
        else -> statusPillRequester
    }

    val statusPillDownRequester: FocusRequester? = when {
        gridHeroApp != null -> gridHeroRequester
        uiState.focusedDockApp?.isJellyfin == false -> topShelfFirstRequester
        hasJellyfinTopShelfCards -> topShelfFirstRequester
        hasJellyfinUnlinkedButton -> jellyfinLinkButtonRequester
        else -> activeDockReturnRequester
    }

    val hasPendingUpdate = updateState is ApkUpdateState.UpdateAvailable ||
        updateState is ApkUpdateState.ReadyToInstall

    val ambientBackdrops = remember(uiState.jellyfinItems) {
        uiState.jellyfinItems.mapNotNull { it.backdropUrl ?: it.thumbUrl }.distinct().take(12)
    }

    val startUpdateDownload: (ApkRelease) -> Unit = { release ->
        scope.launch {
            val res = container.apkUpdater.downloadAndPrepare(release)
            res.onSuccess { apkFile ->
                when (val launched = container.apkUpdater.launchInstall(apkFile)) {
                    is InstallLaunchResult.Launched -> Unit
                    is InstallLaunchResult.PermissionRequired -> {
                        viewModel.showToast("Allow \"Install unknown apps\" for Arc, then tap Install")
                        runCatching { context.startActivity(launched.settingsIntent) }
                    }
                    is InstallLaunchResult.Failed -> viewModel.showToast(launched.message)
                }
            }.onFailure { err ->
                viewModel.showToast(err.message ?: "Update download failed")
            }
        }
    }

    val launchReadyInstall: () -> Unit = {
        val ready = container.apkUpdater.state.value as? ApkUpdateState.ReadyToInstall
        if (ready != null) {
            when (val launched = container.apkUpdater.launchInstall(ready.apkFile)) {
                is InstallLaunchResult.Launched -> Unit
                is InstallLaunchResult.PermissionRequired -> {
                    viewModel.showToast("Allow \"Install unknown apps\" for Arc")
                    runCatching { context.startActivity(launched.settingsIntent) }
                }
                is InstallLaunchResult.Failed -> viewModel.showToast(launched.message)
            }
        }
    }

    val handleBack: () -> Unit = {
        when {
            uiState.contextMenuApp != null -> viewModel.dismissContextMenu()
            uiState.activeOverlay == LauncherOverlay.HIDDEN_APPS -> viewModel.openControlCenter()
            uiState.activeOverlay == LauncherOverlay.JELLYFIN_SETUP ||
                uiState.activeOverlay == LauncherOverlay.CONTROL_CENTER -> viewModel.closeOverlay()
            uiState.isReordering -> viewModel.finishReorder()
            isScrolledDown -> {
                scope.launch {
                    listState.animateScrollToItem(0)
                    dockRequesters.getOrNull(lastFocusedDockCol)?.requestFocusWithRetry()
                        ?: dockRequesters.firstOrNull()?.requestFocusWithRetry()
                }
            }
            // Home launcher never finishes on Back; return focus cleanly to Dock slot 0
            else -> {
                scope.launch {
                    dockRequesters.firstOrNull()?.requestFocusWithRetry()
                }
            }
        }
    }

    BackHandler(enabled = true, onBack = handleBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ArcColors.canvas)
            .onPreviewKeyEvent { keyEvent ->
                val code = keyEvent.nativeKeyEvent.keyCode
                if (code == AndroidKeyEvent.KEYCODE_ESCAPE &&
                    keyEvent.type == KeyEventType.KeyDown &&
                    keyEvent.nativeKeyEvent.repeatCount == 0
                ) {
                    handleBack()
                    return@onPreviewKeyEvent true
                }
                if (RemoteKeyHookPolicy.isSettingsKey(code, keyEvent.nativeKeyEvent.scanCode) &&
                    keyEvent.type == KeyEventType.KeyDown &&
                    keyEvent.nativeKeyEvent.repeatCount == 0
                ) {
                    if (uiState.activeOverlay == LauncherOverlay.CONTROL_CENTER) {
                        viewModel.closeOverlay()
                    } else {
                        viewModel.openControlCenter()
                    }
                    return@onPreviewKeyEvent true
                }
                false
            },
    ) {
        // Main Home Canvas (focus-isolated whenever Control Center or any modal is open)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusProperties {
                    onEnter = {
                        if (uiState.hasAnyModalOpen) {
                            cancelFocusChange()
                        }
                    }
                }
                .focusGroup(),
        ) {
            // Full-bleed Top Shelf ambient/cinema backdrop melting behind the Floating Dock
            if (gridHeroApp == null) {
                TopShelfBackdropLayer(
                    heroArt = heroArt,
                    focusedDockApp = heroApp,
                    jellyfinConnection = uiState.jellyfinConnection,
                    jellyfinItems = uiState.jellyfinItems,
                    activeTopShelfIndex = uiState.activeTopShelfIndex,
                    cacheEpoch = uiState.cacheEpoch,
                    scrollDimFraction = scrollDimFraction,
                    modifier = Modifier.height(410.dp),
                )
            }

            if (uiState.isLoadingApps && uiState.dockApps.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = ArcColors.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp),
                    )
                }
            } else {
                // Default spec is kept for nested scrollers (Top Shelf LazyRow) inside the list
                val defaultBringIntoViewSpec = LocalBringIntoViewSpec.current
                CompositionLocalProvider(LocalBringIntoViewSpec provides homeBringIntoViewSpec) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 52.dp),
                    ) {
                        // 1. Dynamic Top Shelf Stage (~52-54% viewport height)
                        item(key = TOP_SHELF_ITEM_KEY, contentType = TOP_SHELF_ITEM_KEY) {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultBringIntoViewSpec) {
                                TopShelfForegroundStage(
                                    heroes = heroes,
                                    cacheEpoch = uiState.cacheEpoch,
                                    onLaunch = viewModel::launchApp,
                                    onToggle = container.mediaHeroes::toggle,
                                    focusedDockApp = uiState.focusedDockApp,
                                    jellyfinConnection = uiState.jellyfinConnection,
                                    jellyfinItems = uiState.jellyfinItems,
                                    isLoadingJellyfin = uiState.isLoadingJellyfin,
                                    activeTopShelfIndex = uiState.activeTopShelfIndex,
                                    topShelfFirstRequester = topShelfFirstRequester,
                                    linkButtonRequester = jellyfinLinkButtonRequester,
                                    statusPillRequester = statusPillRequester,
                                    dockReturnRequester = activeDockReturnRequester,
                                    onTopShelfItemFocused = viewModel::onTopShelfItemFocused,
                                    onTopShelfItemClick = viewModel::launchTopShelfItem,
                                    onOpenJellyfinSetup = viewModel::openJellyfinSetup,
                                    modifier = Modifier.onSizeChanged { topShelfHeightPx = it.height },
                                )
                            }
                        }

                        // 2. Floating Frosted 6-Slot Top Row Dock
                        if (uiState.dockApps.isNotEmpty()) {
                            item(key = DOCK_ITEM_KEY, contentType = DOCK_ITEM_KEY) {
                                FloatingDockRow(
                                    dockApps = uiState.dockApps,
                                    gridCount = uiState.gridApps.size,
                                    cacheEpoch = uiState.cacheEpoch,
                                    reorderingPackage = uiState.reorderingPackage,
                                    dockRequesters = dockRequesters,
                                    gridFirstRowRequesters = gridFirstRowRequesters,
                                    upFocusRequester = dockUpRequester,
                                    onAppFocused = { app, col ->
                                        lastFocusedDockCol = col
                                        viewModel.onDockAppFocused(app)
                                        // Glide back to the top is handled by homeBringIntoViewSpec
                                    },
                                    onAppClick = viewModel::launchApp,
                                    onAppLongClick = viewModel::openContextMenu,
                                    onReorderMove = { dir -> viewModel.moveReorderingApp(dir) },
                                    onFinishReorder = viewModel::finishReorder,
                                )
                            }
                        }

                        // 3. Clean Spatial Separator & All Apps Header
                        if (uiState.gridApps.isNotEmpty()) {
                            item(key = "apps_grid_header", contentType = "header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = ArcMetrics.SafeHorizontal,
                                            end = ArcMetrics.SafeHorizontal,
                                            top = 24.dp,
                                            bottom = 12.dp,
                                        ),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "APPS",
                                        color = ArcColors.textFaint,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 1.6.sp,
                                    )
                                    Text(
                                        text = "${uiState.gridApps.size + uiState.dockApps.size} installed",
                                        color = ArcColors.textFaint.copy(alpha = 0.7f),
                                        fontSize = 11.5.sp,
                                    )
                                }
                            }

                            // 4. 6-Column All Apps Grid (aligned cleanly with Floating Dock columns)
                            itemsIndexed(
                                items = gridRows,
                                key = { rowIndex, _ -> "grid_row_$rowIndex" },
                                contentType = { _, _ -> "apps" },
                            ) { rowIndex, rowApps ->
                                AppGridRow(
                                    apps = rowApps,
                                    firstRow = rowIndex == 0,
                                    dockRequesters = dockRequesters,
                                    requesterFor = requesterFor,
                                    gridHeroRequester = gridHeroRequester,
                                    cacheEpoch = uiState.cacheEpoch,
                                    reorderingPackage = uiState.reorderingPackage,
                                    viewModel = viewModel,
                                )
                            }
                        }
                    }
                }
            }

            // The main shelf scrolls away. Keep its actions above the grid pivot.
            if (gridHeroApp != null) {
                Box(Modifier.fillMaxWidth().height(144.dp).background(ArcColors.canvas)) {
                    TopShelfBackdropLayer(
                        gridHeroApp, uiState.jellyfinConnection, emptyList(), 0, uiState.cacheEpoch,
                        { 0f }, heroArt, Modifier.fillMaxSize(),
                    )
                    AppHero(
                        gridHeroApp, heroes, uiState.cacheEpoch, gridHeroRequester,
                        if (gridRows.firstOrNull()?.contains(gridHeroApp) == true)
                            activeDockReturnRequester ?: statusPillRequester else statusPillRequester,
                        requesterFor(gridHeroApp.packageName), viewModel::launchApp,
                        container.mediaHeroes::toggle, compact = true,
                    )
                }
            }

            // Top-Right Minimal Clock + Wi-Fi/BT Control Center Pill
            StatusClockPill(
                status = systemStatus,
                hasUpdateAvailable = hasPendingUpdate,
                focusRequester = statusPillRequester,
                downFocusRequester = statusPillDownRequester,
                onClick = viewModel::openControlCenter,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = ArcMetrics.SafeVertical - 2.dp, end = ArcMetrics.SafeHorizontal),
            )

            // Live Reorder Mode status indicator pill (top center)
            AnimatedVisibility(
                visible = uiState.isReordering,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = ArcMetrics.SafeVertical),
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(ArcColors.glassModal)
                        .border(1.dp, ArcColors.accent.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(ArcColors.accent),
                    )
                    Text(
                        text = "Reorder Mode · Use D-pad to move · Press OK to save",
                        color = ArcColors.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        // Right-side tvOS Control Center Drawer
        AnimatedVisibility(
            visible = uiState.activeOverlay == LauncherOverlay.CONTROL_CENTER,
            enter = fadeIn() + slideInHorizontally(initialOffsetX = { it / 3 }),
            exit = fadeOut() + slideOutHorizontally(targetOffsetX = { it / 3 }),
        ) {
            ControlCenterDrawer(
                systemStatus = systemStatus,
                jellyfinConnection = uiState.jellyfinConnection,
                hiddenAppsCount = uiState.hiddenApps.size,
                ambientScreensaverEnabled = uiState.ambientScreensaverEnabled,
                updateState = updateState,
                onAutoKeystone = viewModel::launchAutoKeystone,
                onSleepAmbient = viewModel::enterAmbientScreensaver,
                onOpenWifi = viewModel::openWifiSettings,
                onOpenBluetooth = viewModel::openBluetoothSettings,
                onOpenSystemSettings = viewModel::openSystemSettings,
                onOpenJellyfinSetup = viewModel::openJellyfinSetup,
                onOpenHiddenApps = viewModel::openHiddenApps,
                onToggleAmbient = viewModel::toggleAmbientScreensaver,
                onReloadAndClearCache = { viewModel.reloadAppsAndClearCache(context) },
                onCheckUpdate = {
                    scope.launch { container.apkUpdater.checkForUpdate(silent = false) }
                },
                onDownloadUpdate = startUpdateDownload,
                onInstallReadyUpdate = launchReadyInstall,
            )
        }

        // App Context Menu (Long-Press OK / Menu)
        val menuApp = uiState.contextMenuApp
        if (menuApp != null) {
            AppContextMenuModal(
                app = menuApp,
                isPinnedInDock = viewModel.isPinnedInDock(menuApp.packageName),
                cacheEpoch = uiState.cacheEpoch,
                onTogglePin = { viewModel.togglePinApp(menuApp) },
                onStartReorder = { viewModel.startReorder(menuApp) },
                onHideApp = { viewModel.hideApp(menuApp) },
                onOpenAppInfo = { viewModel.openAppInfo(menuApp) },
                onUninstallApp = { viewModel.requestUninstall(menuApp) },
            )
        }

        // Jellyfin Top Shelf Quick Connect / Sign-In Modal
        if (uiState.activeOverlay == LauncherOverlay.JELLYFIN_SETUP) {
            JellyfinSetupModal(
                connection = uiState.jellyfinConnection,
                quickConnectCode = uiState.quickConnectCode,
                quickConnectStatus = uiState.quickConnectStatus,
                isAuthenticating = uiState.isAuthenticatingJellyfin,
                errorMessage = uiState.jellyfinAuthError,
                onStartQuickConnect = viewModel::startQuickConnect,
                onCancelQuickConnect = viewModel::cancelQuickConnect,
                onSignInWithPassword = viewModel::signInJellyfinWithPassword,
                onRefreshNow = { viewModel.refreshJellyfinTopShelf(force = true) },
                onDisconnect = viewModel::disconnectJellyfin,
                onClose = viewModel::closeOverlay,
            )
        }

        // Hidden Apps Manager Modal
        if (uiState.activeOverlay == LauncherOverlay.HIDDEN_APPS) {
            HiddenAppsModal(
                hiddenApps = uiState.hiddenApps,
                onUnhide = viewModel::unhideApp,
                onClose = viewModel::openControlCenter,
            )
        }

        // Minimalist bottom toast pill
        AnimatedVisibility(
            visible = !uiState.toastMessage.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(ArcColors.glassModal)
                    .border(1.dp, ArcColors.specularSubtleTop, RoundedCornerShape(999.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Text(
                    text = uiState.toastMessage.orEmpty(),
                    color = ArcColors.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Projector-safe Ambient Screensaver Overlay
        AmbientScreensaverOverlay(
            stage = idleStage,
            backdropUrls = ambientBackdrops,
        )
    }
}

// Focus changes only update the hero and the old/new tiles. The row has no dependency
// on the selected package, clock, download progress or playback metadata.
@Composable
private fun AppGridRow(
    apps: List<InstalledApp>,
    firstRow: Boolean,
    dockRequesters: List<FocusRequester>,
    requesterFor: (String) -> FocusRequester,
    gridHeroRequester: FocusRequester,
    cacheEpoch: Int,
    reorderingPackage: String?,
    viewModel: LauncherViewModel,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .padding(start = ArcMetrics.SafeHorizontal, end = ArcMetrics.SafeHorizontal, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(ArcMetrics.ColumnGap),
        verticalAlignment = Alignment.Top,
    ) {
        for (col in 0 until ArcMetrics.GridColumns) {
            val app = apps.getOrNull(col)
            if (app == null) {
                Spacer(Modifier.weight(1f))
                continue
            }
            val dock = FocusNavigationMath.gridFirstRowIndexToDockColumn(col, dockRequesters.size)
                ?.let { dockRequesters[it] }
            AppCardTile(
                app = app,
                cacheEpoch = cacheEpoch,
                focusRequester = requesterFor(app.packageName),
                isReordering = reorderingPackage == app.packageName,
                onFocused = { viewModel.onGridAppFocused(app) },
                onClick = { viewModel.launchApp(app) },
                onLongClick = { viewModel.openContextMenu(app) },
                onReorderMove = { viewModel.moveReorderingApp(it) },
                onFinishReorder = viewModel::finishReorder,
                modifier = Modifier.weight(1f).focusProperties {
                    if (reorderingPackage == null) {
                        if (col == 0 && !app.isJellyfin) left = gridHeroRequester
                        if (firstRow) {
                            if (!app.isJellyfin) up = gridHeroRequester
                            else if (dock != null) up = dock
                        }
                    }
                },
            )
        }
    }
}

private const val TOP_SHELF_ITEM_KEY = "top_shelf_stage"
private const val DOCK_ITEM_KEY = "floating_dock_row"

/** Grid rows settle ~30% from the top, like tvOS, instead of hugging the bottom edge. */
private const val HOME_SCROLL_PIVOT_FRACTION = 0.3f
