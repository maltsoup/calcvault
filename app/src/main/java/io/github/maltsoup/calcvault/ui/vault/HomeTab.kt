package io.github.maltsoup.calcvault.ui.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
 * Launcher-style home shown right after the vault unlocks.
 *
 * An original Material You home screen: a soft wallpaper tinted from the dynamic color scheme,
 * a large clock and date widget, a grid with the Cloned Apps manager and cloned app icons, and
 * a dock holding the Images, Videos, Files and Settings apps. The vault apps open like apps on
 * a phone home screen; Back returns here from any app screen and locks the vault from here.
 */
@Composable
fun HomeTab(
    repository: VaultRepository,
    controller: VirtualSpaceController,
    onOpenTab: (VaultTab) -> Unit,
) {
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

    val wallpaper = remember(
        scheme.primaryContainer,
        scheme.surface,
        scheme.tertiaryContainer,
    ) {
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

    Box(modifier = Modifier.fillMaxSize()) {
        // Original wallpaper: dynamic-color gradient with a soft diagonal glow.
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

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 136.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "clock") {
                ClockWidget(
                    timeText = timeText,
                    dateText = dateText,
                    onLock = { repository.lock() },
                )
            }

            item(key = "cloned-manager") {
                LauncherAppTile(
                    label = "Cloned Apps",
                    icon = Icons.Rounded.Apps,
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                    badgeCount = controller.virtualApps.size,
                    onClick = { onOpenTab(VaultTab.APPS) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            gridItems(controller.virtualApps, key = { "app:${it.packageName}" }) { app ->
                ClonedAppTile(
                    app = app,
                    launching = controller.launchingPackage == app.packageName,
                    onClick = { controller.launch(app) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (controller.virtualApps.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "cloned-hint") {
                    ClonedAppsHint(
                        loading = controller.loading,
                        engineAvailable = VirtualSpace.engineStarted,
                        onOpenClonedApps = { onOpenTab(VaultTab.APPS) },
                    )
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }, key = "privacy-note") {
                Text(
                    text = "Images, Videos and Files are encrypted by your vault PIN. " +
                        "Cloned apps run in Calculator's private storage and are not encrypted " +
                        "by the vault PIN.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                )
            }
        }

        LauncherDock(
            onOpenTab = onOpenTab,
            imageCount = imageCount,
            videoCount = videoCount,
            fileCount = fileCount,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun ClockWidget(
    timeText: String,
    dateText: String,
    onLock: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .padding(top = 10.dp, bottom = 12.dp),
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
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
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
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
                Text(
                    text = "Vault unlocked · on this device only",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LauncherAppTile(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 58.dp,
    badgeCount: Int = 0,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(iconSize)
                    .clip(RoundedCornerShape(iconSize * 0.28f))
                    .background(containerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(iconSize * 0.48f),
                )
            }
            if (badgeCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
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
        Text(
            text = label,
            style = launcherLabelStyle(),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ClonedAppTile(
    app: VaultApp,
    launching: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            AppIcon(packageName = app.packageName, virtualApp = true, size = 58.dp)
            if (launching) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                }
            }
        }
        Text(
            text = app.label,
            style = launcherLabelStyle(),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ClonedAppsHint(
    loading: Boolean,
    engineAvailable: Boolean,
    onOpenClonedApps: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (loading) {
        Row(
            modifier = Modifier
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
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
                        "Tap Cloned Apps above to add apps from your phone."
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
private fun LauncherDock(
    onOpenTab: (VaultTab) -> Unit,
    imageCount: Int,
    videoCount: Int,
    fileCount: Int,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = scheme.surface.copy(alpha = 0.78f),
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LauncherAppTile(
                label = "Images",
                icon = Icons.Rounded.PhotoLibrary,
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
                badgeCount = imageCount,
                onClick = { onOpenTab(VaultTab.PHOTOS) },
                modifier = Modifier.width(68.dp),
                iconSize = 52.dp,
            )
            LauncherAppTile(
                label = "Videos",
                icon = Icons.Rounded.VideoLibrary,
                containerColor = scheme.tertiaryContainer,
                contentColor = scheme.onTertiaryContainer,
                badgeCount = videoCount,
                onClick = { onOpenTab(VaultTab.VIDEOS) },
                modifier = Modifier.width(68.dp),
                iconSize = 52.dp,
            )
            LauncherAppTile(
                label = "Files",
                icon = Icons.Rounded.Folder,
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
                badgeCount = fileCount,
                onClick = { onOpenTab(VaultTab.FILES) },
                modifier = Modifier.width(68.dp),
                iconSize = 52.dp,
            )
            LauncherAppTile(
                label = "Settings",
                icon = Icons.Rounded.Settings,
                containerColor = scheme.surfaceContainerHighest,
                contentColor = scheme.onSurface,
                onClick = { onOpenTab(VaultTab.SETTINGS) },
                modifier = Modifier.width(68.dp),
                iconSize = 52.dp,
            )
        }
    }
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
