package com.neekhar.projectortvlauncher.apps

import com.neekhar.projectortvlauncher.core.storage.LauncherConfig
import com.neekhar.projectortvlauncher.data.apps.InstalledApp
import com.neekhar.projectortvlauncher.data.apps.LauncherAppOrganizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherAppOrganizerTest {

    private fun app(
        pkg: String,
        label: String,
        leanback: Boolean = true,
        banner: Boolean = true,
    ) = InstalledApp(
        packageName = pkg,
        activityName = "$pkg.MainActivity",
        label = label,
        isLeanback = leanback,
        hasBanner = banner,
        isSystemApp = false,
    )

    @Test
    fun firstRunSeedsTopRowDockWithPriorityMediaApps() {
        val installed = listOf(
            app("com.example.zeta", "Zeta"),
            app("org.videolan.vlc", "VLC"),
            app("com.spotify.tv.android", "Spotify"),
            app("com.google.android.youtube.tv", "YouTube"),
            app("com.neekhar.jellyfinprojectortv", "Jellyfin"),
            app("in.startv.hotstar", "Hotstar"),
            app("com.formulaone.production", "F1 TV"),
            app("com.crunchyroll.crunchyroid", "Crunchyroll"),
            app("tv.twitch.android.app", "Twitch"),
        )

        val organized = LauncherAppOrganizer.organize(installed, LauncherConfig())

        assertEquals(6, organized.dockApps.size)
        assertEquals(
            listOf(
                "com.neekhar.jellyfinprojectortv",
                "com.google.android.youtube.tv",
                "com.spotify.tv.android",
                "in.startv.hotstar",
                "com.formulaone.production",
                "com.crunchyroll.crunchyroid",
            ),
            organized.dockApps.map { it.packageName },
        )
        assertEquals(3, organized.gridApps.size)
        assertTrue(organized.gridApps.none { it.packageName in organized.effectivePinnedPackages })
    }

    @Test
    fun deduplicatesPackagesPreferringLeanbackActivity() {
        val installed = listOf(
            app("org.videolan.vlc", "VLC Mobile", leanback = false, banner = false),
            app("org.videolan.vlc", "VLC TV", leanback = true, banner = true),
        )

        val organized = LauncherAppOrganizer.organize(installed, LauncherConfig())

        assertEquals(1, organized.dockApps.size)
        assertTrue(organized.dockApps.first().isLeanback)
        assertEquals("VLC TV", organized.dockApps.first().label)
    }

    @Test
    fun pinToFullDockEvictsLastSlotToFrontOfGrid() {
        val pinned = listOf("a", "b", "c", "d", "e", "f")
        val grid = listOf("g", "h", "i")

        val (nextPinned, nextGrid) = LauncherAppOrganizer.pinToDock("h", pinned, grid)

        assertEquals(listOf("a", "b", "c", "d", "e", "h"), nextPinned)
        assertEquals(listOf("f", "g", "i"), nextGrid)
    }

    @Test
    fun unpinMovesAppToFrontOfGrid() {
        val pinned = listOf("a", "b", "c")
        val grid = listOf("d", "e")

        val (nextPinned, nextGrid) = LauncherAppOrganizer.unpinFromDock("b", pinned, grid)

        assertEquals(listOf("a", "c"), nextPinned)
        assertEquals(listOf("b", "d", "e"), nextGrid)
    }

    @Test
    fun hideAndUnhideRoundTripFiltersVisibleLists() {
        val installed = listOf(
            app("a", "Alpha"),
            app("b", "Beta"),
            app("c", "Gamma"),
        )
        val initialCfg = LauncherConfig(
            dockInitialized = true,
            pinnedPackages = listOf("a", "b"),
            gridOrderPackages = listOf("c"),
        )

        val (nextPinned, nextGrid, nextHidden) = LauncherAppOrganizer.hideApp(
            packageName = "b",
            currentPinned = initialCfg.pinnedPackages,
            currentGridOrder = initialCfg.gridOrderPackages,
            currentHidden = initialCfg.hiddenPackages,
        )
        val hiddenOrg = LauncherAppOrganizer.organize(
            installed,
            initialCfg.copy(
                pinnedPackages = nextPinned,
                gridOrderPackages = nextGrid,
                hiddenPackages = nextHidden,
            ),
        )

        assertEquals(listOf("a"), hiddenOrg.dockApps.map { it.packageName })
        assertEquals(listOf("c"), hiddenOrg.gridApps.map { it.packageName })
        assertEquals(listOf("b"), hiddenOrg.hiddenApps.map { it.packageName })

        val restoredHidden = LauncherAppOrganizer.unhideApp("b", nextHidden)
        val restoredOrg = LauncherAppOrganizer.organize(
            installed,
            initialCfg.copy(
                pinnedPackages = nextPinned,
                gridOrderPackages = nextGrid,
                hiddenPackages = restoredHidden,
            ),
        )
        assertTrue(restoredOrg.hiddenApps.isEmpty())
        assertTrue(restoredOrg.gridApps.any { it.packageName == "b" })
    }

    @Test
    fun moveItemReordersAndIgnoresOutOfBounds() {
        val list = listOf("p1", "p2", "p3", "p4")
        assertEquals(listOf("p2", "p3", "p1", "p4"), LauncherAppOrganizer.moveItem(list, 0, 2))
        assertEquals(list, LauncherAppOrganizer.moveItem(list, -1, 2))
        assertEquals(list, LauncherAppOrganizer.moveItem(list, 1, 9))
        assertEquals(list, LauncherAppOrganizer.moveItem(list, 2, 2))
    }

    @Test
    fun customGridOrderPreservedWhileNewAppsAppendAlphabeticallyLeanbackFirst() {
        val installed = listOf(
            app("dock.one", "Dock One"),
            app("grid.custom2", "Zulu"),
            app("grid.custom1", "Alpha"),
            app("grid.new_sideload", "Aardvark Sideload", leanback = false),
            app("grid.new_tv_b", "Bravo TV", leanback = true),
            app("grid.new_tv_a", "Apex TV", leanback = true),
        )
        val cfg = LauncherConfig(
            dockInitialized = true,
            pinnedPackages = listOf("dock.one"),
            gridOrderPackages = listOf("grid.custom2", "grid.custom1"),
        )

        val org = LauncherAppOrganizer.organize(installed, cfg)

        assertEquals(
            listOf("grid.custom2", "grid.custom1", "grid.new_tv_a", "grid.new_tv_b", "grid.new_sideload"),
            org.gridApps.map { it.packageName },
        )
        assertFalse(org.gridApps.any { it.packageName == "dock.one" })
    }
}
