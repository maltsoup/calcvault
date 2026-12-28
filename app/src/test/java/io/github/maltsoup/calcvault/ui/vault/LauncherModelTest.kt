package io.github.maltsoup.calcvault.ui.vault

import io.github.maltsoup.calcvault.virtual.VaultApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the vault launcher's page, drawer and home-pinning logic. */
class LauncherModelTest {

    private fun apps(count: Int): List<VaultApp> =
        (1..count).map { VaultApp("com.example.app$it", "App $it") }

    @Test
    fun hiddenPackagesOnlyHideShortcutsFromHome() {
        val all = apps(3)
        val hidden = setOf("com.example.app2")
        assertEquals(
            listOf("com.example.app1", "com.example.app3"),
            visibleHomeClonedApps(all, hidden).map { it.packageName },
        )
        assertEquals(all, visibleHomeClonedApps(all, emptySet()))
        assertTrue(visibleHomeClonedApps(all, all.map { it.packageName }.toSet()).isEmpty())
    }

    @Test
    fun emptyHomeGetsOneBlankPageAndManageAppsStaysInDock() {
        val pages = buildLauncherPages(emptyList())
        assertEquals(1, pages.size)
        assertTrue(pages[0].isEmpty())
        assertEquals(VaultLauncherApp.CLONED_APPS, LAUNCHER_DOCK_SLOTS[2])
        assertEquals(LAUNCHER_DOCK_SLOTS, LAUNCHER_DOCK_APPS)
    }

    @Test
    fun firstPageCapacityAndOverflowPagesPreserveOrder() {
        val fifteen = apps(15)
        val single = buildLauncherPages(fifteen)
        assertEquals(1, single.size)
        assertEquals(15, single[0].size)
        assertEquals(LauncherEntry.ClonedAppEntry(fifteen.last()), single[0].last())

        val sixteen = apps(16)
        val full = buildLauncherPages(sixteen)
        assertEquals(1, full.size)
        assertEquals(LAUNCHER_FIRST_PAGE_CAPACITY, full[0].size)
        assertEquals(LauncherEntry.ClonedAppEntry(sixteen.last()), full[0].last())

        val seventeen = apps(17)
        val overflow = buildLauncherPages(seventeen)
        assertEquals(2, overflow.size)
        assertEquals(LAUNCHER_FIRST_PAGE_CAPACITY, overflow[0].size)
        assertEquals(1, overflow[1].size)
        assertEquals(LauncherEntry.ClonedAppEntry(seventeen.last()), overflow[1][0])

        val many = buildLauncherPages(apps(40))
        assertEquals(listOf(16, 16, 8), many.map { it.size })
        val flattened = many.flatten()
        assertEquals(40, flattened.size)
        assertEquals(40, flattened.map { it.key }.toSet().size)
        assertEquals(
            apps(40).map { "cloned:${it.packageName}" },
            flattened.map { it.key },
        )
    }

    @Test
    fun rowsUseFourColumns() {
        val entries = buildLauncherPages(apps(5)).first()
        val rows = splitLauncherRows(entries)
        assertEquals(listOf(4, 1), rows.map { it.size })
        assertEquals(entries, rows.flatten())
        assertEquals(
            listOf(3, 2),
            splitLauncherRows(entries, columns = 3).map { it.size },
        )
        assertEquals(entries, splitLauncherRows(entries, columns = 3).flatten())
    }

    @Test
    fun allAppsDrawerListsVaultAppsThenClonedAndFiltersBySearch() {
        val cloned = listOf(
            VaultApp("com.discord", "Discord"),
            VaultApp("org.telegram.messenger", "Telegram"),
        )
        val all = filterLauncherEntries("", cloned)
        assertEquals(
            VaultLauncherApp.entries.map { LauncherEntry.VaultAppEntry(it) },
            all.take(VaultLauncherApp.entries.size),
        )
        assertEquals(
            listOf("cloned:com.discord", "cloned:org.telegram.messenger"),
            all.drop(VaultLauncherApp.entries.size).map { it.key },
        )
        assertEquals(
            listOf("cloned:com.discord"),
            filterLauncherEntries("DISC", cloned).map { it.key },
        )
        assertEquals(
            listOf("cloned:com.discord"),
            filterLauncherEntries("com.disc", cloned).map { it.key },
        )
        assertEquals(
            listOf("vault:settings"),
            filterLauncherEntries("sett", cloned).map { it.key },
        )
        // Searching for a vault app never returns cloned apps.
        assertTrue(filterLauncherEntries("cloned", cloned).all { it is LauncherEntry.VaultAppEntry })
        assertTrue(filterLauncherEntries("  ", cloned, includeVaultApps = false).all {
            it is LauncherEntry.ClonedAppEntry
        })
        assertTrue(filterLauncherEntries("no-such-app", cloned).isEmpty())
    }

    @Test
    fun entryKeysAreStableAndDistinct() {
        val keys = filterLauncherEntries(
            "",
            listOf(VaultApp("com.example", "Example")),
        ).map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue("vault:images" in keys)
        assertTrue("cloned:com.example" in keys)
        assertFalse(LauncherEntry.VaultAppEntry(VaultLauncherApp.IMAGES).key ==
            LauncherEntry.VaultAppEntry(VaultLauncherApp.VIDEOS).key)
    }

    @Test
    fun dockMatchesLawnchairStyleFiveSlotLayout() {
        assertEquals(
            listOf(
                VaultLauncherApp.IMAGES,
                VaultLauncherApp.SETTINGS,
                VaultLauncherApp.CLONED_APPS,
                VaultLauncherApp.VIDEOS,
                VaultLauncherApp.FILES,
            ),
            LAUNCHER_DOCK_SLOTS,
        )
        assertEquals(LAUNCHER_DOCK_SLOTS, LAUNCHER_DOCK_APPS)
        assertEquals(5, LAUNCHER_DOCK_SLOTS.size)
        assertEquals(LAUNCHER_DOCK_SLOTS.size, LAUNCHER_DOCK_SLOTS.toSet().size)
        assertEquals(VaultLauncherApp.entries.toSet(), LAUNCHER_DOCK_SLOTS.toSet())
    }

    @Test
    fun firstPageIsFullFourByFourGrid() {
        assertEquals(4, LAUNCHER_ROWS)
        assertEquals(16, LAUNCHER_COLUMNS * LAUNCHER_ROWS)
        assertEquals(LAUNCHER_COLUMNS * LAUNCHER_ROWS, LAUNCHER_FIRST_PAGE_CAPACITY)
        assertEquals(LAUNCHER_FIRST_PAGE_CAPACITY, LAUNCHER_PAGE_CAPACITY)
    }

    @Test
    fun addNewToHomeSettingOnlyAffectsNewInstalls() {
        assertEquals(
            emptySet<String>(),
            hiddenPackagesAfterInstall(
                hidden = emptySet(),
                packageName = "com.example.a",
                addToHome = true,
                isNewInstall = true,
            ),
        )
        assertEquals(
            emptySet<String>(),
            hiddenPackagesAfterInstall(
                hidden = setOf("com.example.a"),
                packageName = "com.example.a",
                addToHome = true,
                isNewInstall = true,
            ),
        )
        assertEquals(
            setOf("com.example.b", "com.example.a"),
            hiddenPackagesAfterInstall(
                hidden = setOf("com.example.b"),
                packageName = "com.example.a",
                addToHome = false,
                isNewInstall = true,
            ),
        )
        // Updates never change whether an existing app is on Home.
        assertEquals(
            setOf("com.example.b"),
            hiddenPackagesAfterInstall(
                hidden = setOf("com.example.b"),
                packageName = "com.example.a",
                addToHome = false,
                isNewInstall = false,
            ),
        )
        assertEquals(
            setOf("com.example.a"),
            hiddenPackagesAfterInstall(
                hidden = setOf("com.example.a"),
                packageName = "com.example.a",
                addToHome = true,
                isNewInstall = false,
            ),
        )
    }

    @Test
    fun wallpaperKeysRoundTripWithSafeFallback() {
        LauncherWallpaper.entries.forEach { wallpaper ->
            assertEquals(wallpaper, LauncherWallpaper.fromKey(wallpaper.id))
        }
        assertEquals(LauncherWallpaper.MATERIAL_YOU, LauncherWallpaper.fromKey(null))
        assertEquals(LauncherWallpaper.MATERIAL_YOU, LauncherWallpaper.fromKey(""))
        assertEquals(LauncherWallpaper.MATERIAL_YOU, LauncherWallpaper.fromKey("unknown"))
        assertEquals(
            LauncherWallpaper.entries.size,
            LauncherWallpaper.entries.map { it.id }.toSet().size,
        )
    }

    @Test
    fun hiddenHomePreferenceRoundTripsAndSanitizes() {
        val encoded = encodeHiddenHomePackages(
            setOf("com.b", "com.a", "com.a", "", " com.c\nInjected "),
        )
        assertEquals("com.a\ncom.b\ncom.c Injected", encoded)
        assertEquals(
            setOf("com.a", "com.b", "com.c Injected"),
            decodeHiddenHomePackages(encoded),
        )
        assertEquals(emptySet<String>(), decodeHiddenHomePackages(null))
        assertEquals(emptySet<String>(), decodeHiddenHomePackages(""))
        assertEquals(emptySet<String>(), decodeHiddenHomePackages("\n  \n"))
        assertEquals(setOf("a", "b"), decodeHiddenHomePackages(" a \r\n\n b \n"))
    }
}
