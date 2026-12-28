package io.github.maltsoup.calcvault.ui.vault

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Launcher-style vault home shown right after unlocking.
 *
 * Original Material You implementation: a dynamic wallpaper, a swipeable workspace with
 * page indicator, a clock/search widget, a fixed dock of vault apps, and a full All Apps
 * drawer with search. Built-in vault options (Images, Videos, Files, Cloned Apps, Settings)
 * and cloned guest apps are ordinary launcher icons: tap to open, long-press for app options
 * (open, add/remove cloned apps from Home, app info). The vault's own apps and cloned apps
 * never leave Calculator; opening another launcher is handled separately in Settings.
 */
@Composable
fun HomeTab(
    repository: VaultRepository,
    controller: VirtualSpaceController,
    onOpenTab: (VaultTab) -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme

    val now by produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(15_000L)
        }
    }
    val locale = Locale.getDefault()
    val timeText = now.format(DateTimeFormatter.ofPattern("HH:mm", locale))
    val dateText = now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", locale))

    val imageCount = repository.items.count { it.type == VaultItemType.IMAGE }
    val videoCount = repository.items.count { it.type == VaultItemType.VIDEO }
    val fileCount = repository.items.count { it.type == VaultItemType.FILE }
    val counts = VaultCounts(imageCount, videoCount, fileCount)

    var hiddenPackages by remember { mutableStateOf(LauncherPrefs.hiddenPackages(context)) }
    var allAppsOpen by rememberSaveable { mutableStateOf(false) }
    var focusSearchOnOpen by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var actionMenuFor by remember { mutableStateOf<LauncherEntry?>(null) }
    var infoFor by remember { mutableStateOf<LauncherEntry?>(null) }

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

    // Back closes the All Apps drawer first; otherwise VaultScreen's BackHandler returns to Home
    // from a detail screen or locks the vault.
    BackHandler(enabled = allAppsOpen) {
        allAppsOpen = false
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
        counts = counts,
        clonedCount = controller.virtualApps.size,
        hiddenPackages = hiddenPackages,
        menuKey = actionMenuFor?.key,
        actions = actions,
    )

    val wallpaper = remember(scheme.primaryContainer, scheme.surface, scheme.tertiaryContainer) {
        Brush.verticalGradient(
            0.0f to scheme.primaryContainer,
            0.44f to scheme.surface,
            1.0f to scheme.tertiaryContainer.copy(alpha = 0.82f),
        )
    }
    val glow = remember(scheme.primary, scheme.tertiary) {
        Brush.linearGradient(
            0.0f to scheme.primary.copy(alpha = 0.16f),
            0.5f to Color.Transparent,
            1.0f to scheme.tertiary.copy(alpha = 0.18f),
        )
    }
    val glowA = remember(scheme.secondary, scheme.primary) {
        Brush.radialGradient(
            0.0f to scheme.secondary.copy(alpha = 0.26f),
            1.0f to Color.Transparent,
        )
    }
    val glowB = remember(scheme.tertiary, scheme.secondary) {
        Brush.radialGradient(
            0.0f to scheme.tertiary.copy(alpha = 0.24f),
            1.0f to Color.Transparent,
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Original wallpaper: dynamic-color gradient with soft diagonal and radial glows.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(wallpaper),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(glow),
        )
        Box(
            modifier = Modifier
                .size(320.dp)
                .offset(x = (-96).dp, y = 72.dp)
                .background(glowA, CircleShape),
        )
        Box(
            modifier = Modifier
                .size(360.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 120.dp, y = 40.dp)
                .background(glowB, CircleShape),
        )

        Column(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { pageIndex ->
                WorkspacePage(
                    pageIndex = pageIndex,
                    entries = pages.getOrNull(pageIndex) ?: pages.last(),
                    isFirstPage = pageIndex == 0,
                    timeText = timeText,
                    dateText = dateText,
                    ui = ui,
                    loading = controller.loading,
                    engineAvailable = VirtualSpace.engineStarted,
                    onLock = { repository.lock() },
                    onOpenAllApps = {
                        query = ""
                        focusSearchOnOpen = true
                        allAppsOpen = true
                    },
                )
            }

            LauncherBottomBar(
                pagerState = pagerState,
                pageCount = pages.size,
                ui = ui,
                onOpenAllApps = {
                    query = ""
                    focusSearchOnOpen = false
                    allAppsOpen = true
                },
            )
        }

        AnimatedVisibility(
            visible = allAppsOpen,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            AllAppsDrawer(
                entries = filterLauncherEntries(query, controller.virtualApps),
                query = query,
                onQueryChange = { query = it },
                ui = ui,
                focusSearch = focusSearchOnOpen,
                onFocusHandled = { focusSearchOnOpen = false },
                onClose = { allAppsOpen = false },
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

private data class VaultCounts(
    val images: Int,
    val videos: Int,
    val files: Int,
)

private class LauncherActions(
    val open: (LauncherEntry) -> Unit,
    val setMenu: (LauncherEntry?) -> Unit,
    val closeMenu: () -> Unit,
    val toggleHome: (VaultApp) -> Unit,
    val showInfo: (LauncherEntry) -> Unit,
)

private data class LauncherUiContext(
    val controller: VirtualSpaceController,
    val counts: VaultCounts,
    val clonedCount: Int,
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

private fun LauncherEntry.clonedPackage(): String? = clonedApp()?.packageName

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
    pageIndex: Int,
    entries: List<LauncherEntry>,
    isFirstPage: Boolean,
    timeText: String,
    dateText: String,
    ui: LauncherUiContext,
    loading: Boolean,
    engineAvailable: Boolean,
    onLock: () -> Unit,
    onOpenAllApps: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp),
    ) {
        if (isFirstPage) {
            ClockWidget(
                timeText = timeText,
                dateText = dateText,
                onLock = onLock,
                onSearch = onOpenAllApps,
            )
        } else {
            Spacer(Modifier.height(20.dp))
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            splitLauncherRows(entries).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { entry ->
                        LauncherIconSlot(
                            entry = entry,
                            ui = ui,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(LAUNCHER_COLUMNS - row.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        if (isFirstPage && entries.size <= 1) {
            ClonedAppsHint(
                loading = loading,
                engineAvailable = engineAvailable,
                onOpenClonedApps = {
                    ui.actions.open(
                        LauncherEntry.VaultAppEntry(VaultLauncherApp.CLONED_APPS)
                    )
                },
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ClockWidget(
    timeText: String,
    dateText: String,
    onLock: () -> Unit,
    onSearch: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .padding(top = 10.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = timeText,
                    style = TextStyle(
                        fontSize = 64.sp,
                        lineHeight = 66.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-1).sp,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.16f),
                            offset = Offset(0f, 2f),
                            blurRadius = 8f,
                        ),
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.84f),
                )
            }
            Surface(
                onClick = onLock,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Lock vault",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Launcher-style search pill: opens All Apps with the search field focused.
        Surface(
            onClick = onSearch,
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.64f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Search apps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = "Open all apps",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LauncherBottomBar(
    pagerState: PagerState,
    pageCount: Int,
    ui: LauncherUiContext,
    onOpenAllApps: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (pageCount > 1) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 4.dp),
            ) {
                repeat(pageCount) { index ->
                    val selected = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .size(if (selected) 7.dp else 5.dp)
                            .background(
                                color = if (selected) {
                                    scheme.primary
                                } else {
                                    scheme.onSurface.copy(alpha = 0.35f)
                                },
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }

        Surface(
            onClick = onOpenAllApps,
            shape = RoundedCornerShape(50),
            color = scheme.surface.copy(alpha = 0.62f),
            contentColor = scheme.onSurface,
            modifier = Modifier.padding(bottom = 6.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "All apps",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(30.dp),
            color = scheme.surface.copy(alpha = 0.78f),
            tonalElevation = 2.dp,
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LAUNCHER_DOCK_APPS.forEach { app ->
                    LauncherIconSlot(
                        entry = LauncherEntry.VaultAppEntry(app),
                        ui = ui,
                        iconSize = 50.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun LauncherIconSlot(
    entry: LauncherEntry,
    ui: LauncherUiContext,
    modifier: Modifier = Modifier,
    iconSize: Dp = 56.dp,
) {
    val app = entry.clonedApp()
    val launching = app != null && ui.controller.launchingPackage == app.packageName
    val onHome = app != null && app.packageName !in ui.hiddenPackages
    val badgeCount = when (entry) {
        is LauncherEntry.VaultAppEntry -> when (entry.app) {
            VaultLauncherApp.IMAGES -> ui.counts.images
            VaultLauncherApp.VIDEOS -> ui.counts.videos
            VaultLauncherApp.FILES -> ui.counts.files
            VaultLauncherApp.CLONED_APPS -> ui.clonedCount
            VaultLauncherApp.SETTINGS -> 0
        }
        is LauncherEntry.ClonedAppEntry -> 0
    }
    LauncherEntryCell(
        entry = entry,
        launching = launching,
        onHome = onHome,
        badgeCount = badgeCount,
        menuOpen = ui.menuKey == entry.key,
        iconSize = iconSize,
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
    badgeCount: Int,
    menuOpen: Boolean,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onDismissMenu: () -> Unit,
    onToggleHome: () -> Unit,
    onAppInfo: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = onLongPress,
                    onLongClickLabel = "App options",
                    role = Role.Button,
                )
                .padding(vertical = 5.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                when (entry) {
                    is LauncherEntry.VaultAppEntry -> VaultAppIcon(
                        app = entry.app,
                        size = iconSize,
                        badgeCount = badgeCount,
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
            Text(
                text = entry.label(),
                style = launcherLabelStyle(),
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }

        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = onDismissMenu,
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
    badgeCount: Int = 0,
) {
    val scheme = MaterialTheme.colorScheme
    val container = when (app) {
        VaultLauncherApp.IMAGES -> scheme.primaryContainer
        VaultLauncherApp.VIDEOS -> scheme.tertiaryContainer
        VaultLauncherApp.FILES -> scheme.secondaryContainer
        VaultLauncherApp.CLONED_APPS -> scheme.primary
        VaultLauncherApp.SETTINGS -> scheme.surfaceContainerHighest
    }
    val content = when (app) {
        VaultLauncherApp.IMAGES -> scheme.onPrimaryContainer
        VaultLauncherApp.VIDEOS -> scheme.onTertiaryContainer
        VaultLauncherApp.FILES -> scheme.onSecondaryContainer
        VaultLauncherApp.CLONED_APPS -> scheme.onPrimary
        VaultLauncherApp.SETTINGS -> scheme.onSurface
    }
    Box {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.28f))
                .background(container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = app.icon(),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(size * 0.48f),
            )
        }
        if (badgeCount > 0) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = scheme.error,
                contentColor = scheme.onError,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 5.dp, y = (-5).dp),
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
private fun ClonedAppsHint(
    loading: Boolean,
    engineAvailable: Boolean,
    onOpenClonedApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    if (loading) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
                text = "Loading cloned apps…",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        return
    }
    Surface(
        onClick = onOpenClonedApps,
        enabled = engineAvailable,
        shape = RoundedCornerShape(22.dp),
        color = scheme.surface.copy(alpha = 0.68f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = null,
                tint = scheme.primary,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (engineAvailable) "No cloned apps yet" else "Virtual space unavailable",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = if (engineAvailable) {
                        "Tap Cloned Apps above to add apps from your phone, then long-press any " +
                            "cloned app on Home or in All Apps to manage it."
                    } else {
                        "The virtual app engine could not start on this device."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AllAppsDrawer(
    entries: List<LauncherEntry>,
    query: String,
    onQueryChange: (String) -> Unit,
    ui: LauncherUiContext,
    focusSearch: Boolean,
    onFocusHandled: () -> Unit,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val blocker = remember { MutableInteractionSource() }

    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            // Wait one frame so the drawer and its text field are attached before focusing.
            delay(180L)
            try {
                focusRequester.requestFocus()
            } catch (_: Throwable) {
                // Focus is best effort only.
            }
            onFocusHandled()
        }
    }

    val drawerBackground = remember(scheme.surface, scheme.surfaceContainer) {
        Brush.verticalGradient(
            0.0f to scheme.surface.copy(alpha = 0.97f),
            1.0f to scheme.surfaceContainer.copy(alpha = 0.97f),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(drawerBackground)
            .clickable(interactionSource = blocker, indication = null, onClick = {})
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                placeholder = { Text("Search apps") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            )
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Close all apps",
                )
            }
        }

        if (entries.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp),
                )
                Text(
                    text = "No apps found",
                    style = MaterialTheme.typography.titleMedium,
                )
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
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                gridItems(entries, key = { it.key }) { entry ->
                    LauncherIconSlot(
                        entry = entry,
                        ui = ui,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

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
                        Text("Manage in Cloned Apps")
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

@Composable
private fun launcherLabelStyle() = MaterialTheme.typography.labelMedium.copy(
    fontWeight = FontWeight.Medium,
    shadow = Shadow(
        color = Color.Black.copy(alpha = 0.28f),
        offset = Offset(0f, 1f),
        blurRadius = 3f,
    ),
)
