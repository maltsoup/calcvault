package io.github.maltsoup.calcvault.ui.vault

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.maltsoup.calcvault.vault.VaultItemType
import io.github.maltsoup.calcvault.vault.VaultRepository
import io.github.maltsoup.calcvault.virtual.VaultApp
import io.github.maltsoup.calcvault.virtual.VirtualSpace

/**
 * Launcher-style vault home shown right after unlocking.
 *
 * Original Compose implementation modeled on the open-source Lawnchair/Launcher3 home screen:
 * a wallpaper behind a full 4×4 workspace, a transparent five-icon dock with a home-style page
 * indicator, an All Apps drawer opened by swiping up (translucent scrim, pill search field and
 * 4-column app grid), long-press Home options (Wallpapers, Home settings, Lock vault) and compact
 * long-press icon menus. Built-in vault destinations live in the dock; cloned guest apps live on
 * the workspace and in All Apps. No Launcher3/Lawnchair code or assets are bundled.
 */
@Composable
fun HomeTab(
    repository: VaultRepository,
    controller: VirtualSpaceController,
    onOpenTab: (VaultTab) -> Unit,
) {
    val context = LocalContext.current

    var hiddenPackages by remember { mutableStateOf(LauncherPrefs.hiddenPackages(context)) }
    var allAppsOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var actionMenuFor by remember { mutableStateOf<LauncherEntry?>(null) }
    var infoFor by remember { mutableStateOf<LauncherEntry?>(null) }
    var wallpaper by remember { mutableStateOf(LauncherPrefs.wallpaper(context)) }
    var addNewToHome by remember { mutableStateOf(LauncherPrefs.addNewToHome(context)) }
    var homeOptionsOpen by remember { mutableStateOf(false) }
    var wallpaperPickerOpen by remember { mutableStateOf(false) }
    var homeSettingsOpen by remember { mutableStateOf(false) }

    val clonedOnHome = remember(controller.virtualApps, hiddenPackages) {
        visibleHomeClonedApps(controller.virtualApps, hiddenPackages)
    }
    val pages = remember(clonedOnHome) { buildLauncherPages(clonedOnHome) }
    val pagerState = rememberPagerState(pageCount = { pages.size })

    // If an app is removed from Home (or uninstalled) while viewing a later page, fall back to
    // the last page that still exists instead of showing an empty pager position.
    LaunchedEffect(pages.size) {
        if (pagerState.currentPage >= pages.size) {
            pagerState.scrollToPage((pages.size - 1).coerceAtLeast(0))
        }
    }

    // Back closes overlays/drawers first; otherwise VaultScreen's BackHandler returns to Home
    // from a detail screen or locks the vault.
    val overlayOpen = allAppsOpen || homeOptionsOpen || wallpaperPickerOpen || homeSettingsOpen
    BackHandler(enabled = overlayOpen) {
        when {
            homeSettingsOpen -> homeSettingsOpen = false
            wallpaperPickerOpen -> wallpaperPickerOpen = false
            homeOptionsOpen -> homeOptionsOpen = false
            allAppsOpen -> allAppsOpen = false
        }
    }

    fun openEntry(entry: LauncherEntry) {
        if (actionMenuFor?.key == entry.key) actionMenuFor = null
        when (entry) {
            is LauncherEntry.VaultAppEntry -> {
                allAppsOpen = false
                onOpenTab(entry.app.tab())
            }
            is LauncherEntry.ClonedAppEntry -> {
                allAppsOpen = false
                controller.launch(entry.app)
            }
        }
    }

    fun toggleHome(app: VaultApp) {
        val updated = if (app.packageName in hiddenPackages) {
            hiddenPackages - app.packageName
        } else {
            hiddenPackages + app.packageName
        }
        hiddenPackages = updated
        LauncherPrefs.saveHiddenPackages(context, updated)
        actionMenuFor = null
    }

    val actions = LauncherActions(
        open = { entry -> openEntry(entry) },
        setMenu = { entry -> actionMenuFor = entry },
        closeMenu = { actionMenuFor = null },
        toggleHome = { app -> toggleHome(app) },
        showInfo = { entry ->
            actionMenuFor = null
            infoFor = entry
        },
    )
    val ui = LauncherUiContext(
        controller = controller,
        hiddenPackages = hiddenPackages,
        menuKey = actionMenuFor?.key,
        actions = actions,
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LauncherWallpaper(wallpaper = wallpaper, modifier = Modifier.fillMaxSize())

        Column(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { pageIndex ->
                WorkspacePage(
                    entries = pages.getOrNull(pageIndex).orEmpty(),
                    showEmptyHint = pageIndex == 0 && clonedOnHome.isEmpty(),
                    loading = controller.loading,
                    engineAvailable = VirtualSpace.engineStarted,
                    ui = ui,
                    onOpenAllApps = {
                        query = ""
                        allAppsOpen = true
                    },
                    onWorkspaceLongPress = { homeOptionsOpen = true },
                )
            }

            LauncherDockBar(
                pagerState = pagerState,
                pageCount = pages.size,
                ui = ui,
                onOpenAllApps = {
                    query = ""
                    allAppsOpen = true
                },
            )
        }

        AnimatedVisibility(
            visible = allAppsOpen,
            enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            AllAppsDrawer(
                entries = filterLauncherEntries(query, controller.virtualApps),
                query = query,
                onQueryChange = { query = it },
                ui = ui,
                onClose = { allAppsOpen = false },
            )
        }

        if (homeOptionsOpen) {
            HomeOptionsOverlay(
                onDismiss = { homeOptionsOpen = false },
                onWallpapers = {
                    homeOptionsOpen = false
                    wallpaperPickerOpen = true
                },
                onHomeSettings = {
                    homeOptionsOpen = false
                    homeSettingsOpen = true
                },
                onLock = {
                    homeOptionsOpen = false
                    repository.lock()
                },
            )
        }

        if (wallpaperPickerOpen) {
            WallpaperPickerOverlay(
                selected = wallpaper,
                onSelect = { chosen ->
                    wallpaper = chosen
                    LauncherPrefs.saveWallpaper(context, chosen)
                },
                onDismiss = { wallpaperPickerOpen = false },
            )
        }

        if (homeSettingsOpen) {
            HomeSettingsOverlay(
                addNewToHome = addNewToHome,
                onAddNewToHomeChange = { enabled ->
                    addNewToHome = enabled
                    LauncherPrefs.saveAddNewToHome(context, enabled)
                },
                hiddenCount = hiddenPackages.size,
                onRestoreHidden = {
                    hiddenPackages = emptySet()
                    actionMenuFor = null
                    LauncherPrefs.saveHiddenPackages(context, emptySet())
                },
                onOpenLauncherSettings = {
                    homeSettingsOpen = false
                    allAppsOpen = false
                    onOpenTab(VaultTab.SETTINGS)
                },
                onDismiss = { homeSettingsOpen = false },
            )
        }
    }

    infoFor?.let { entry ->
        LauncherEntryInfoDialog(
            entry = entry,
            onDismiss = { infoFor = null },
            onOpen = {
                infoFor = null
                openEntry(entry)
            },
            onOpenClonedApps = {
                infoFor = null
                allAppsOpen = false
                onOpenTab(VaultTab.APPS)
            },
        )
    }
}

// -------------------------------------------------------------------------------------------------
// Wallpapers
// -------------------------------------------------------------------------------------------------

private data class WallpaperBlob(
    val color: Color,
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
)

private data class WallpaperSpec(
    val base: List<Color>,
    val blobs: List<WallpaperBlob>,
)

private fun wallpaperSpec(wallpaper: LauncherWallpaper): WallpaperSpec = when (wallpaper) {
    LauncherWallpaper.MATERIAL_YOU -> WallpaperSpec(
        base = listOf(Color(0xFF080D24), Color(0xFF1B2464), Color(0xFF513582)),
        blobs = listOf(
            WallpaperBlob(Color(0xFF4F7CFF), 0.15f, 0.22f, 0.90f, 0.62f),
            WallpaperBlob(Color(0xFFB85CFF), 0.88f, 0.35f, 0.80f, 0.55f),
            WallpaperBlob(Color(0xFF2ED3C6), 0.62f, 0.82f, 0.85f, 0.38f),
            WallpaperBlob(Color(0xFFFF8A65), 0.05f, 0.78f, 0.60f, 0.30f),
        ),
    )
    LauncherWallpaper.DAWN -> WallpaperSpec(
        base = listOf(Color(0xFF24122F), Color(0xFF6D284A), Color(0xFFD1645A)),
        blobs = listOf(
            WallpaperBlob(Color(0xFFFFB56B), 0.20f, 0.18f, 0.82f, 0.68f),
            WallpaperBlob(Color(0xFFFF5E8A), 0.85f, 0.30f, 0.85f, 0.55f),
            WallpaperBlob(Color(0xFF7A5CFF), 0.70f, 0.85f, 0.90f, 0.42f),
            WallpaperBlob(Color(0xFFFFD9A0), 0.05f, 0.75f, 0.55f, 0.28f),
        ),
    )
    LauncherWallpaper.MIST -> WallpaperSpec(
        base = listOf(Color(0xFF0A1B24), Color(0xFF193C47), Color(0xFF416873)),
        blobs = listOf(
            WallpaperBlob(Color(0xFF7FE7E1), 0.18f, 0.22f, 0.85f, 0.50f),
            WallpaperBlob(Color(0xFF5B8DEF), 0.86f, 0.30f, 0.85f, 0.55f),
            WallpaperBlob(Color(0xFFB9F3D6), 0.72f, 0.85f, 0.75f, 0.36f),
            WallpaperBlob(Color(0xFFB7B3FF), 0.05f, 0.80f, 0.60f, 0.30f),
        ),
    )
    LauncherWallpaper.TERRA -> WallpaperSpec(
        base = listOf(Color(0xFF1E120D), Color(0xFF5B3220), Color(0xFFA36042)),
        blobs = listOf(
            WallpaperBlob(Color(0xFFF4C06B), 0.20f, 0.20f, 0.85f, 0.55f),
            WallpaperBlob(Color(0xFF7FA574), 0.85f, 0.28f, 0.85f, 0.45f),
            WallpaperBlob(Color(0xFFE8916A), 0.65f, 0.85f, 0.90f, 0.42f),
            WallpaperBlob(Color(0xFFC96B57), 0.05f, 0.80f, 0.60f, 0.34f),
        ),
    )
}

/** Original abstract gradient wallpapers drawn directly on a Compose canvas. */
@Composable
private fun LauncherWallpaper(
    wallpaper: LauncherWallpaper,
    modifier: Modifier = Modifier,
) {
    val spec = remember(wallpaper) { wallpaperSpec(wallpaper) }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawRect(brush = Brush.verticalGradient(colors = spec.base))
        val reach = maxOf(w, h)
        spec.blobs.forEach { blob ->
            val center = Offset(w * blob.x, h * blob.y)
            val radius = reach * blob.radius
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to blob.color.copy(alpha = blob.alpha),
                        0.55f to blob.color.copy(alpha = blob.alpha * 0.45f),
                        1.0f to blob.color.copy(alpha = 0f),
                    ),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
        // Subtle top/bottom vignette keeps white launcher labels and status icons legible.
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to Color.Black.copy(alpha = 0.22f),
                0.16f to Color.Transparent,
                0.70f to Color.Transparent,
                1.0f to Color.Black.copy(alpha = 0.36f),
            ),
        )
    }
}

// -------------------------------------------------------------------------------------------------
// Workspace and dock
// -------------------------------------------------------------------------------------------------

private class LauncherActions(
    val open: (LauncherEntry) -> Unit,
    val setMenu: (LauncherEntry?) -> Unit,
    val closeMenu: () -> Unit,
    val toggleHome: (VaultApp) -> Unit,
    val showInfo: (LauncherEntry) -> Unit,
)

private data class LauncherUiContext(
    val controller: VirtualSpaceController,
    val hiddenPackages: Set<String>,
    val menuKey: String?,
    val actions: LauncherActions,
)

private fun LauncherEntry.label(): String = when (this) {
    is LauncherEntry.VaultAppEntry -> app.label
    is LauncherEntry.ClonedAppEntry -> app.label
}

private fun LauncherEntry.clonedApp(): VaultApp? =
    (this as? LauncherEntry.ClonedAppEntry)?.app

private fun VaultLauncherApp.tab(): VaultTab = when (this) {
    VaultLauncherApp.IMAGES -> VaultTab.PHOTOS
    VaultLauncherApp.VIDEOS -> VaultTab.VIDEOS
    VaultLauncherApp.FILES -> VaultTab.FILES
    VaultLauncherApp.CLONED_APPS -> VaultTab.APPS
    VaultLauncherApp.SETTINGS -> VaultTab.SETTINGS
}

private fun VaultLauncherApp.icon(): ImageVector = when (this) {
    VaultLauncherApp.IMAGES -> Icons.Rounded.PhotoLibrary
    VaultLauncherApp.VIDEOS -> Icons.Rounded.VideoLibrary
    VaultLauncherApp.FILES -> Icons.Rounded.Folder
    VaultLauncherApp.CLONED_APPS -> Icons.Rounded.Apps
    VaultLauncherApp.SETTINGS -> Icons.Rounded.Settings
}

private fun VaultLauncherApp.iconBrush(): Brush = when (this) {
    VaultLauncherApp.IMAGES -> Brush.linearGradient(
        listOf(Color(0xFFFFB74D), Color(0xFFFF7043), Color(0xFFE91E63)),
    )
    VaultLauncherApp.VIDEOS -> Brush.linearGradient(
        listOf(Color(0xFFFF6B6B), Color(0xFFD81B60), Color(0xFF8E24AA)),
    )
    VaultLauncherApp.FILES -> Brush.linearGradient(
        listOf(Color(0xFF4FC3F7), Color(0xFF1E88E5), Color(0xFF3949AB)),
    )
    VaultLauncherApp.CLONED_APPS -> Brush.linearGradient(
        listOf(Color(0xFF26C6DA), Color(0xFF00897B)),
    )
    VaultLauncherApp.SETTINGS -> Brush.linearGradient(
        listOf(Color(0xFF90A4AE), Color(0xFF546E7A)),
    )
}

private fun VaultLauncherApp.description(): String = when (this) {
    VaultLauncherApp.IMAGES ->
        "Encrypted photos stored in your vault. Images added here are encrypted with your vault PIN."
    VaultLauncherApp.VIDEOS ->
        "Encrypted videos stored in your vault. Videos added here are encrypted with your vault PIN."
    VaultLauncherApp.FILES ->
        "Encrypted documents and other files stored in your vault. Files are encrypted at rest."
    VaultLauncherApp.CLONED_APPS ->
        "Install, update and remove apps inside CalcVault's virtual space and view their diagnostics."
    VaultLauncherApp.SETTINGS ->
        "Vault security, appearance, launcher, diagnostics and about information."
}

@Composable
private fun WorkspacePage(
    entries: List<LauncherEntry>,
    showEmptyHint: Boolean,
    loading: Boolean,
    engineAvailable: Boolean,
    ui: LauncherUiContext,
    onOpenAllApps: () -> Unit,
    onWorkspaceLongPress: () -> Unit,
) {
    val swipeUpThreshold = with(LocalDensity.current) { 64.dp.toPx() }
    val openAllApps by rememberUpdatedState(onOpenAllApps)
    val longPressHome by rememberUpdatedState(onWorkspaceLongPress)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .pointerInput(swipeUpThreshold) {
                var totalY = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalY = 0f },
                    onVerticalDrag = { _, dragAmount -> totalY += dragAmount },
                    onDragEnd = {
                        if (totalY < -swipeUpThreshold) openAllApps()
                        totalY = 0f
                    },
                    onDragCancel = { totalY = 0f },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { longPressHome() })
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp)
                .padding(top = 10.dp, bottom = 4.dp),
        ) {
            val rows = splitLauncherRows(entries)
            repeat(LAUNCHER_ROWS) { rowIndex ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(LAUNCHER_COLUMNS) { columnIndex ->
                        val entry = rows.getOrNull(rowIndex)?.getOrNull(columnIndex)
                        if (entry != null) {
                            LauncherIconSlot(
                                entry = entry,
                                ui = ui,
                                iconSize = 52.dp,
                                labelColor = Color.White,
                                labelShadow = true,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (showEmptyHint) {
            ClonedAppsHint(
                loading = loading,
                engineAvailable = engineAvailable,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 44.dp),
            )
        }
    }
}

@Composable
private fun LauncherDockBar(
    pagerState: PagerState,
    pageCount: Int,
    ui: LauncherUiContext,
    onOpenAllApps: () -> Unit,
) {
    val swipeUpThreshold = with(LocalDensity.current) { 64.dp.toPx() }
    val openAllApps by rememberUpdatedState(onOpenAllApps)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(swipeUpThreshold) {
                var totalY = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalY = 0f },
                    onVerticalDrag = { _, dragAmount -> totalY += dragAmount },
                    onDragEnd = {
                        if (totalY < -swipeUpThreshold) openAllApps()
                        totalY = 0f
                    },
                    onDragCancel = { totalY = 0f },
                )
            }
            .navigationBarsPadding()
            .padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (pageCount > 1) {
            LauncherPageIndicator(
                currentPage = pagerState.currentPage,
                pageCount = pageCount,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LAUNCHER_DOCK_SLOTS.forEach { app ->
                LauncherIconSlot(
                    entry = LauncherEntry.VaultAppEntry(app),
                    ui = ui,
                    iconSize = 54.dp,
                    labelColor = Color.White,
                    labelShadow = true,
                    showLabel = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun LauncherPageIndicator(
    currentPage: Int,
    pageCount: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        repeat(pageCount) { index ->
            Box(
                modifier = Modifier
                    .size(
                        width = if (index == currentPage) 16.dp else 5.dp,
                        height = 5.dp,
                    )
                    .background(
                        color = if (index == currentPage) {
                            Color.White
                        } else {
                            Color.White.copy(alpha = 0.55f)
                        },
                        shape = CircleShape,
                    ),
            )
        }
    }
}

@Composable
private fun ClonedAppsHint(
    loading: Boolean,
    engineAvailable: Boolean,
    modifier: Modifier = Modifier,
) {
    val labelColor = Color.White
    // Keep the blank Home looking like a real launcher: a quiet caption over the wallpaper
    // instead of a card or widget, so the first cloned app appears where the hint was.
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = labelColor,
            )
            Text(
                text = "Loading apps…",
                color = labelColor.copy(alpha = 0.9f),
                fontSize = 13.sp,
                style = launcherLabelStyle(labelColor.copy(alpha = 0.9f), true),
            )
        } else {
            Text(
                text = if (engineAvailable) "No cloned apps yet" else "Virtual space unavailable",
                color = labelColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                style = launcherLabelStyle(labelColor, true).copy(fontSize = 15.sp),
            )
            Text(
                text = if (engineAvailable) {
                    "Tap Manage Apps in the dock to clone apps from your phone."
                } else {
                    "The virtual app engine could not start on this device."
                },
                color = labelColor.copy(alpha = 0.8f),
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center,
                style = launcherLabelStyle(labelColor.copy(alpha = 0.8f), true).copy(fontSize = 12.5.sp),
            )
        }
    }
}

@Composable
private fun LauncherIconSlot(
    entry: LauncherEntry,
    ui: LauncherUiContext,
    modifier: Modifier = Modifier,
    iconSize: Dp = 52.dp,
    labelColor: Color = Color.White,
    labelShadow: Boolean = true,
    showLabel: Boolean = true,
) {
    val app = entry.clonedApp()
    val launching = app != null && ui.controller.launchingPackage == app.packageName
    val onHome = app != null && app.packageName !in ui.hiddenPackages
    LauncherEntryCell(
        entry = entry,
        launching = launching,
        onHome = onHome,
        menuOpen = ui.menuKey == entry.key,
        iconSize = iconSize,
        labelColor = labelColor,
        labelShadow = labelShadow,
        showLabel = showLabel,
        modifier = modifier,
        onOpen = { ui.actions.open(entry) },
        onLongPress = { ui.actions.setMenu(entry) },
        onDismissMenu = ui.actions.closeMenu,
        onToggleHome = { app?.let { ui.actions.toggleHome(it) } },
        onAppInfo = { ui.actions.showInfo(entry) },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LauncherEntryCell(
    entry: LauncherEntry,
    launching: Boolean,
    onHome: Boolean,
    menuOpen: Boolean,
    iconSize: Dp,
    labelColor: Color,
    labelShadow: Boolean,
    showLabel: Boolean = true,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onDismissMenu: () -> Unit,
    onToggleHome: () -> Unit,
    onAppInfo: () -> Unit,
) {
    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = onLongPress,
                    onLongClickLabel = "App options",
                    role = Role.Button,
                )
                .padding(vertical = 2.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                when (entry) {
                    is LauncherEntry.VaultAppEntry -> VaultAppIcon(
                        app = entry.app,
                        size = iconSize,
                    )
                    is LauncherEntry.ClonedAppEntry -> AppIcon(
                        packageName = entry.app.packageName,
                        virtualApp = true,
                        size = iconSize,
                    )
                }
                if (launching) {
                    Box(
                        modifier = Modifier
                            .size(iconSize)
                            .clip(RoundedCornerShape(iconSize * 0.28f))
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(iconSize * 0.4f),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    }
                }
            }
            if (showLabel) {
                Text(
                    text = entry.label(),
                    style = launcherLabelStyle(labelColor, labelShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = onDismissMenu,
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
        ) {
            DropdownMenuItem(
                text = { Text("Open") },
                leadingIcon = {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                },
                onClick = {
                    onDismissMenu()
                    onOpen()
                },
            )
            if (entry is LauncherEntry.ClonedAppEntry) {
                DropdownMenuItem(
                    text = { Text(if (onHome) "Remove from Home" else "Add to Home") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (onHome) Icons.Rounded.Remove else Icons.Rounded.Home,
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onToggleHome()
                        onDismissMenu()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("App info") },
                leadingIcon = {
                    Icon(Icons.Rounded.Info, contentDescription = null)
                },
                onClick = {
                    onDismissMenu()
                    onAppInfo()
                },
            )
        }
    }
}

@Composable
private fun VaultAppIcon(
    app: VaultLauncherApp,
    size: Dp,
) {
    val shape = RoundedCornerShape(size * 0.29f)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(app.iconBrush()),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.22f),
                        0.45f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.12f),
                    ),
                ),
        )
        Icon(
            imageVector = app.icon(),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .align(Alignment.Center)
                .size(size * 0.48f),
        )
    }
}

private fun launcherLabelStyle(color: Color, withShadow: Boolean): TextStyle = TextStyle(
    fontSize = 12.sp,
    lineHeight = 15.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = 0.1.sp,
    color = color,
    textAlign = TextAlign.Center,
    shadow = if (withShadow) {
        Shadow(
            color = Color.Black.copy(alpha = 0.65f),
            offset = Offset(0f, 1f),
            blurRadius = 4f,
        )
    } else {
        null
    },
)

// -------------------------------------------------------------------------------------------------
// All Apps drawer
// -------------------------------------------------------------------------------------------------

@Composable
private fun AllAppsDrawer(
    entries: List<LauncherEntry>,
    query: String,
    onQueryChange: (String) -> Unit,
    ui: LauncherUiContext,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val blocker = remember { MutableInteractionSource() }
    val closeThreshold = with(LocalDensity.current) { 88.dp.toPx() }
    // Swiping down past the top of the app grid closes All Apps, like pulling the drawer down.
    val dragTotal = remember { floatArrayOf(0f) }
    val closeOnPullDown = remember(onClose, closeThreshold) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y < 0f) {
                    dragTotal[0] = 0f
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0f) {
                    dragTotal[0] += available.y
                    if (dragTotal[0] > closeThreshold) {
                        dragTotal[0] = 0f
                        onClose()
                    }
                } else if (available.y < 0f) {
                    dragTotal[0] = 0f
                }
                return Offset.Zero
            }
        }
    }

    // Translucent scrim like Lawnchair's All Apps: the wallpaper stays faintly visible behind
    // the grid and search pill instead of switching to a flat opaque page.
    val drawerBackground = Brush.verticalGradient(
        0.0f to scheme.surface.copy(alpha = 0.86f),
        1.0f to scheme.surface.copy(alpha = 0.94f),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(drawerBackground)
            .clickable(interactionSource = blocker, indication = null, onClick = {})
            .nestedScroll(closeOnPullDown)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        LauncherSearchField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
        )

        if (entries.isEmpty()) {
            val emptyDrag = remember { floatArrayOf(0f) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(onClose, closeThreshold) {
                        detectVerticalDragGestures(
                            onDragStart = { emptyDrag[0] = 0f },
                            onVerticalDrag = { _, dragAmount -> emptyDrag[0] += dragAmount },
                            onDragEnd = {
                                if (emptyDrag[0] > closeThreshold) onClose()
                                emptyDrag[0] = 0f
                            },
                            onDragCancel = { emptyDrag[0] = 0f },
                        )
                    }
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(38.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (query.isBlank()) {
                        "No apps found"
                    } else {
                        "No apps found matching \"${query.trim()}\""
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Try a different app name or package.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(LAUNCHER_COLUMNS),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = 8.dp,
                    end = 8.dp,
                    top = 8.dp,
                    bottom = 28.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                gridItems(entries, key = { it.key }) { entry ->
                    LauncherIconSlot(
                        entry = entry,
                        ui = ui,
                        iconSize = 52.dp,
                        labelColor = scheme.onSurface,
                        labelShadow = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun LauncherSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    Row(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.92f))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = "Search apps",
                    color = scheme.onSurfaceVariant,
                    fontSize = 15.sp,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    color = scheme.onSurface,
                    fontWeight = FontWeight.Normal,
                ),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            )
        }
        if (value.isNotEmpty()) {
            IconButton(
                onClick = { onValueChange("") },
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Home options, wallpaper picker, Home settings
// -------------------------------------------------------------------------------------------------

@Composable
private fun HomeOptionsOverlay(
    onDismiss: () -> Unit,
    onWallpapers: () -> Unit,
    onHomeSettings: () -> Unit,
    onLock: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val blocker = remember { MutableInteractionSource() }
    val cardBlocker = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.30f))
            .clickable(interactionSource = blocker, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerHigh.copy(alpha = 0.97f),
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 104.dp)
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = cardBlocker,
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                LauncherMenuRow(
                    icon = Icons.Rounded.Wallpaper,
                    label = "Wallpapers",
                    onClick = onWallpapers,
                )
                LauncherMenuRow(
                    icon = Icons.Rounded.Tune,
                    label = "Home settings",
                    onClick = onHomeSettings,
                )
                LauncherMenuRow(
                    icon = Icons.Rounded.Lock,
                    label = "Lock vault",
                    onClick = onLock,
                )
            }
        }
    }
}

@Composable
private fun LauncherMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
        )
    }
}

@Composable
private fun WallpaperPickerOverlay(
    selected: LauncherWallpaper,
    onSelect: (LauncherWallpaper) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val blocker = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface.copy(alpha = 0.98f))
            .clickable(interactionSource = blocker, indication = null, onClick = {})
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                )
            }
            Text(
                text = "Wallpapers",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) { Text("Done") }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LauncherWallpaper.entries.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowItems.forEach { option ->
                        WallpaperCard(
                            option = option,
                            active = option == selected,
                            onClick = { onSelect(option) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowItems.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun WallpaperCard(
    option: LauncherWallpaper,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerLow,
        border = if (active) BorderStroke(2.dp, scheme.primary) else null,
        modifier = modifier,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f),
            ) {
                LauncherWallpaper(
                    wallpaper = option,
                    modifier = Modifier.fillMaxSize(),
                )
                if (active) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(28.dp)
                            .background(scheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
            Text(
                text = option.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = scheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun HomeSettingsOverlay(
    addNewToHome: Boolean,
    onAddNewToHomeChange: (Boolean) -> Unit,
    hiddenCount: Int,
    onRestoreHidden: () -> Unit,
    onOpenLauncherSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val blocker = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surface.copy(alpha = 0.98f))
            .clickable(interactionSource = blocker, indication = null, onClick = {})
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                )
            }
            Text(
                text = "Home settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) { Text("Done") }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Home screen",
                style = MaterialTheme.typography.titleSmall,
                color = scheme.primary,
                modifier = Modifier.padding(start = 4.dp),
            )
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Add new cloned apps to Home",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "New cloned apps appear on the workspace. Updates never " +
                                    "move icons; turn off to keep new clones in All Apps only.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = addNewToHome,
                            onCheckedChange = onAddNewToHomeChange,
                        )
                    }
                    TextButton(
                        onClick = onRestoreHidden,
                        enabled = hiddenCount > 0,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (hiddenCount > 0) {
                                "Restore $hiddenCount hidden icon${if (hiddenCount == 1) "" else "s"} to Home"
                            } else {
                                "No hidden icons to restore"
                            }
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(text = "Layout", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "4 × 4 workspace · 5-icon dock · swipe up for All Apps",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = "Launcher",
                style = MaterialTheme.typography.titleSmall,
                color = scheme.primary,
                modifier = Modifier.padding(start = 4.dp),
            )
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "CalcVault's built-in Home is a Lawnchair/Launcher3-style launcher " +
                            "drawn in Compose. Choose an installed phone launcher from Settings " +
                            "if you need the full system launcher.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    TextButton(
                        onClick = onOpenLauncherSettings,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Open launcher settings")
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// App info
// -------------------------------------------------------------------------------------------------

@Composable
private fun LauncherEntryInfoDialog(
    entry: LauncherEntry,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onOpenClonedApps: () -> Unit,
) {
    val cloned = entry.clonedApp()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            when (entry) {
                is LauncherEntry.VaultAppEntry -> VaultAppIcon(app = entry.app, size = 48.dp)
                is LauncherEntry.ClonedAppEntry -> AppIcon(
                    packageName = entry.app.packageName,
                    virtualApp = true,
                    size = 48.dp,
                )
            }
        },
        title = { Text(entry.label()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = when (entry) {
                        is LauncherEntry.VaultAppEntry -> entry.app.description()
                        is LauncherEntry.ClonedAppEntry ->
                            "Cloned app running inside CalcVault's virtual space."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (cloned != null) {
                    Text(
                        text = cloned.packageName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Cloned apps run under Calculator's identity. Their data is stored " +
                            "in Calculator's private storage and is not encrypted by the vault PIN.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onOpenClonedApps) {
                        Text("Manage Apps")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onOpen) { Text("Open") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
