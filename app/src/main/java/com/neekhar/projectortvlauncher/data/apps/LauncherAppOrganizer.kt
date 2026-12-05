package com.neekhar.projectortvlauncher.data.apps

import androidx.compose.runtime.Immutable
import com.neekhar.projectortvlauncher.core.storage.LauncherConfig

@Immutable
data class OrganizedApps(
    val dockApps: List<InstalledApp> = emptyList(),
    val gridApps: List<InstalledApp> = emptyList(),
    val hiddenApps: List<InstalledApp> = emptyList(),
    val effectivePinnedPackages: List<String> = emptyList(),
    val effectiveGridOrderPackages: List<String> = emptyList(),
)

/**
 * Pure deterministic organizer for the tvOS-style 6-slot Floating Top Row Dock,
 * 6-column App Grid, smart first-run Dock seeding, Pin/Unpin, Reorder, and Hide/Unhide.
 */
object LauncherAppOrganizer {
    const val MAX_DOCK_SLOTS = 6

    /**
     * Curated priority list used ONLY to seed the Top Row Dock on first launch before the user
     * customizes their own pinned apps. Matches Ayush's Lumio Arc 7 projector stack.
     */
    private val SMART_DOCK_PRIORITY: List<String> = listOf(
        InstalledApp.JELLYFIN_PROJECTOR_PKG,
        InstalledApp.JELLYFIN_OFFICIAL_PKG,
        "com.liskovsoft.smarttubetv.beta",
        "com.teamsmart.videomanager.tv",
        "com.google.android.youtube.tv",
        "com.spotify.tv.android",
        "in.startv.hotstar",
        "in.startv.hotstar.dplus",
        "com.formulaone.production",
        "com.crunchyroll.crunchyroid",
        "tv.twitch.android.app",
        "org.videolan.vlc",
        "se.hedekonsult.sparkle",
        "com.nuvio.app",
        "com.netflix.ninja",
        "com.amazon.amazonvideo.livingroom",
        "com.apple.atve.androidtv.appletv",
    )

    fun organize(
        installedApps: List<InstalledApp>,
        config: LauncherConfig,
        maxDockSlots: Int = MAX_DOCK_SLOTS,
    ): OrganizedApps {
        val uniqueByPkg = LinkedHashMap<String, InstalledApp>(installedApps.size)
        for (app in installedApps) {
            val existing = uniqueByPkg[app.packageName]
            if (existing == null || (!existing.isLeanback && app.isLeanback)) {
                uniqueByPkg[app.packageName] = app
            }
        }

        val hiddenSet = config.hiddenPackages
        val visibleByPkg = LinkedHashMap<String, InstalledApp>()
        val hiddenList = ArrayList<InstalledApp>()

        for ((pkg, app) in uniqueByPkg) {
            if (pkg in hiddenSet) {
                hiddenList.add(app)
            } else {
                visibleByPkg[pkg] = app
            }
        }
        hiddenList.sortBy { it.label.lowercase() }

        val effectivePinned = if (!config.dockInitialized && config.pinnedPackages.isEmpty()) {
            seedDefaultDock(visibleByPkg.values.toList(), maxDockSlots)
        } else {
            config.pinnedPackages
                .asSequence()
                .filter { it in visibleByPkg }
                .distinct()
                .take(maxDockSlots)
                .toList()
        }

        val dockApps = effectivePinned.mapNotNull { visibleByPkg[it] }
        val pinnedSet = effectivePinned.toHashSet()

        // Remaining visible apps go into the 6-column App Grid
        val remaining = visibleByPkg.values.filter { it.packageName !in pinnedSet }
        val remainingByPkg = remaining.associateBy { it.packageName }

        val orderedGrid = ArrayList<InstalledApp>(remaining.size)
        val placed = HashSet<String>(remaining.size)

        // First honor saved custom grid order
        for (pkg in config.gridOrderPackages) {
            val app = remainingByPkg[pkg]
            if (app != null && placed.add(pkg)) {
                orderedGrid.add(app)
            }
        }

        // Then append any newly installed apps: Leanback TV apps first, then sideloaded, alphabetically
        val unplaced = remaining
            .filter { it.packageName !in placed }
            .sortedWith(
                compareBy<InstalledApp>(
                    { if (it.isLeanback) 0 else 1 },
                    { it.label.lowercase() },
                    { it.packageName },
                ),
            )
        orderedGrid.addAll(unplaced)

        return OrganizedApps(
            dockApps = dockApps,
            gridApps = orderedGrid,
            hiddenApps = hiddenList,
            effectivePinnedPackages = effectivePinned,
            effectiveGridOrderPackages = orderedGrid.map { it.packageName },
        )
    }

    internal fun seedDefaultDock(
        visibleApps: List<InstalledApp>,
        maxDockSlots: Int = MAX_DOCK_SLOTS,
    ): List<String> {
        if (visibleApps.isEmpty() || maxDockSlots <= 0) return emptyList()
        val byPkg = visibleApps.associateBy { it.packageName }
        val seeded = ArrayList<String>(maxDockSlots)
        val used = HashSet<String>()

        for (pkg in SMART_DOCK_PRIORITY) {
            if (seeded.size >= maxDockSlots) break
            if (pkg in byPkg && used.add(pkg)) {
                seeded.add(pkg)
            }
        }

        if (seeded.size < maxDockSlots) {
            val fallback = visibleApps
                .filter { it.packageName !in used }
                .sortedWith(
                    compareBy<InstalledApp>(
                        { if (it.isLeanback) 0 else 1 },
                        { if (it.hasBanner) 0 else 1 },
                        { it.label.lowercase() },
                    ),
                )
            for (app in fallback) {
                if (seeded.size >= maxDockSlots) break
                if (used.add(app.packageName)) {
                    seeded.add(app.packageName)
                }
            }
        }
        return seeded
    }

    /**
     * Pins [packageName] into the Top Row Dock.
     * If the Dock is already full (6 slots), evicts the last Dock slot to the front of the App Grid
     * so no app disappears and the newly pinned app takes its place cleanly.
     */
    fun pinToDock(
        packageName: String,
        currentPinned: List<String>,
        currentGridOrder: List<String>,
        maxDockSlots: Int = MAX_DOCK_SLOTS,
    ): Pair<List<String>, List<String>> {
        if (packageName in currentPinned) return currentPinned to currentGridOrder

        val nextPinned = currentPinned.toMutableList()
        val nextGrid = currentGridOrder.filterNot { it == packageName }.toMutableList()

        if (nextPinned.size >= maxDockSlots) {
            val evicted = nextPinned.removeAt(nextPinned.lastIndex)
            nextGrid.add(0, evicted)
        }
        nextPinned.add(packageName)
        return nextPinned.distinct() to nextGrid.distinct()
    }

    /**
     * Unpins [packageName] from the Top Row Dock and places it at the top of the App Grid.
     */
    fun unpinFromDock(
        packageName: String,
        currentPinned: List<String>,
        currentGridOrder: List<String>,
    ): Pair<List<String>, List<String>> {
        if (packageName !in currentPinned) return currentPinned to currentGridOrder
        val nextPinned = currentPinned.filterNot { it == packageName }
        val nextGrid = buildList {
            add(packageName)
            addAll(currentGridOrder.filterNot { it == packageName })
        }
        return nextPinned to nextGrid
    }

    /**
     * Swaps two positions inside a list (used by live D-pad Reorder Mode in Dock or Grid).
     */
    fun moveItem(
        packages: List<String>,
        fromIndex: Int,
        toIndex: Int,
    ): List<String> {
        if (fromIndex == toIndex) return packages
        if (fromIndex !in packages.indices || toIndex !in packages.indices) return packages
        val mutable = packages.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }

    /**
     * Hides [packageName], removing it from both Dock and Grid lists while adding it to hiddenSet.
     */
    fun hideApp(
        packageName: String,
        currentPinned: List<String>,
        currentGridOrder: List<String>,
        currentHidden: Set<String>,
    ): Triple<List<String>, List<String>, Set<String>> {
        return Triple(
            currentPinned.filterNot { it == packageName },
            currentGridOrder.filterNot { it == packageName },
            currentHidden + packageName,
        )
    }

    /**
     * Restores a hidden app back into the App Grid.
     */
    fun unhideApp(
        packageName: String,
        currentHidden: Set<String>,
    ): Set<String> = currentHidden - packageName
}
