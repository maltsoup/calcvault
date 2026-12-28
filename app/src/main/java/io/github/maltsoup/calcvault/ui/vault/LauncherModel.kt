package io.github.maltsoup.calcvault.ui.vault

import io.github.maltsoup.calcvault.virtual.VaultApp

/** Built-in vault destinations that behave like first-class launcher apps. */
enum class VaultLauncherApp(val id: String, val label: String) {
    IMAGES("images", "Images"),
    VIDEOS("videos", "Videos"),
    FILES("files", "Files"),
    CLONED_APPS("cloned_apps", "Manage Apps"),
    SETTINGS("settings", "Settings"),
}

/** One icon in the vault launcher: either a built-in vault app or a cloned guest app. */
sealed interface LauncherEntry {
    val key: String

    data class VaultAppEntry(val app: VaultLauncherApp) : LauncherEntry {
        override val key: String = "vault:${app.id}"
    }

    data class ClonedAppEntry(val app: VaultApp) : LauncherEntry {
        override val key: String = "cloned:${app.packageName}"
    }
}

const val LAUNCHER_COLUMNS = 4
const val LAUNCHER_ROWS = 4
const val LAUNCHER_FIRST_PAGE_CAPACITY = LAUNCHER_COLUMNS * LAUNCHER_ROWS
const val LAUNCHER_PAGE_CAPACITY = LAUNCHER_COLUMNS * LAUNCHER_ROWS

/**
 * Five-icon bottom dock in the style of Lawnchair/Launcher3's transparent hotseat. Images and
 * Settings sit on the left like the reference launcher's Gallery/Settings slots, Manage Apps
 * fills the middle slot, and Videos/Files sit on the right. All built-in vault destinations are
 * one tap away from every workspace page.
 */
val LAUNCHER_DOCK_SLOTS: List<VaultLauncherApp> = listOf(
    VaultLauncherApp.IMAGES,
    VaultLauncherApp.SETTINGS,
    VaultLauncherApp.CLONED_APPS,
    VaultLauncherApp.VIDEOS,
    VaultLauncherApp.FILES,
)

/** Apps kept in the fixed bottom dock, available on every workspace page. */
val LAUNCHER_DOCK_APPS: List<VaultLauncherApp> = LAUNCHER_DOCK_SLOTS

/** Wallpapers offered by the launcher's long-press "Wallpapers" option. */
enum class LauncherWallpaper(val id: String, val label: String) {
    MATERIAL_YOU("material_you", "Material You"),
    DAWN("dawn", "Dawn"),
    MIST("mist", "Mist"),
    TERRA("terra", "Terra");

    companion object {
        fun fromKey(key: String?): LauncherWallpaper =
            entries.firstOrNull { it.id == key } ?: MATERIAL_YOU
    }
}

/** Cloned apps that should appear on the workspace (everything not hidden from Home). */
fun visibleHomeClonedApps(all: List<VaultApp>, hiddenPackages: Set<String>): List<VaultApp> =
    all.filter { it.packageName !in hiddenPackages }

/**
 * Applies the "Add new cloned apps to Home" home setting after an install. Updates never move
 * an existing icon, and turning the setting off only affects apps installed from then on.
 */
fun hiddenPackagesAfterInstall(
    hidden: Set<String>,
    packageName: String,
    addToHome: Boolean,
    isNewInstall: Boolean,
): Set<String> = when {
    !isNewInstall -> hidden
    addToHome -> hidden - packageName
    else -> hidden + packageName
}

/**
 * Splits the cloned-app Home shortcuts across pages in a 4-column, 4-row workspace grid.
 * Built-in vault destinations live in the dock; an empty workspace still has one blank page so
 * the pager and page indicator behave like a real launcher.
 */
fun buildLauncherPages(
    clonedOnHome: List<VaultApp>,
    firstPageCapacity: Int = LAUNCHER_FIRST_PAGE_CAPACITY,
    pageCapacity: Int = LAUNCHER_PAGE_CAPACITY,
): List<List<LauncherEntry>> {
    require(firstPageCapacity >= 1) { "firstPageCapacity must be positive" }
    require(pageCapacity >= 1) { "pageCapacity must be positive" }
    val items = clonedOnHome.map { LauncherEntry.ClonedAppEntry(it) }
    if (items.isEmpty()) return listOf(emptyList())

    val pages = ArrayList<List<LauncherEntry>>()
    pages += items.subList(0, minOf(firstPageCapacity, items.size)).toList()
    var index = firstPageCapacity
    while (index < items.size) {
        val end = minOf(index + pageCapacity, items.size)
        pages += items.subList(index, end).toList()
        index = end
    }
    return pages
}

/** Splits one page into rows for the fixed four-column workspace grid. */
fun splitLauncherRows(
    entries: List<LauncherEntry>,
    columns: Int = LAUNCHER_COLUMNS,
): List<List<LauncherEntry>> {
    require(columns >= 1) { "columns must be positive" }
    return entries.chunked(columns)
}

/**
 * All apps drawer contents, optionally filtered by a search query. Built-in vault apps come
 * first, followed by cloned apps (which are already sorted by label). Matching is
 * case-insensitive over labels, app ids and package names.
 */
fun filterLauncherEntries(
    query: String,
    clonedApps: List<VaultApp>,
    includeVaultApps: Boolean = true,
): List<LauncherEntry> {
    val needle = query.trim()
    val vaultEntries = if (includeVaultApps) {
        VaultLauncherApp.entries
            .filter { needle.isEmpty() || it.matches(needle) }
            .map { LauncherEntry.VaultAppEntry(it) }
    } else {
        emptyList()
    }
    val clonedEntries = clonedApps
        .filter { app ->
            needle.isEmpty() ||
                app.label.contains(needle, ignoreCase = true) ||
                app.packageName.contains(needle, ignoreCase = true)
        }
        .map { LauncherEntry.ClonedAppEntry(it) }
    return vaultEntries + clonedEntries
}

private fun VaultLauncherApp.matches(needle: String): Boolean =
    label.contains(needle, ignoreCase = true) || id.contains(needle, ignoreCase = true)

/** Serialises the set of cloned-app packages hidden from the Home workspace. */
fun encodeHiddenHomePackages(packages: Set<String>): String = packages
    .asSequence()
    .map { sanitizeLauncherLine(it) }
    .filter { it.isNotEmpty() }
    .distinct()
    .sorted()
    .joinToString("\n")

/** Parses the hidden-package preference; blank or malformed lines are ignored. */
fun decodeHiddenHomePackages(text: String?): Set<String> {
    if (text.isNullOrBlank()) return emptySet()
    return text.lineSequence()
        .map { sanitizeLauncherLine(it) }
        .filter { it.isNotEmpty() }
        .toSet()
}

private fun sanitizeLauncherLine(value: String): String =
    value.replace('\n', ' ').replace('\r', ' ').trim()
