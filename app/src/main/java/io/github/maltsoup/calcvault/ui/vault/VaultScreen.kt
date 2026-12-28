package io.github.maltsoup.calcvault.ui.vault

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items as lazyListItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.maltsoup.calcvault.vault.ThemeMode
import io.github.maltsoup.calcvault.vault.VaultItem
import io.github.maltsoup.calcvault.vault.VaultItemType
import io.github.maltsoup.calcvault.vault.VaultRepository
import io.github.maltsoup.calcvault.virtual.ClonedAppDiagnostics
import io.github.maltsoup.calcvault.virtual.ClonedAppFailure
import io.github.maltsoup.calcvault.virtual.ClonedFailureKind
import io.github.maltsoup.calcvault.virtual.buildFailureReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

enum class VaultTab(val label: String, val icon: ImageVector) {
    PHOTOS("Images", Icons.Rounded.PhotoLibrary),
    VIDEOS("Videos", Icons.Rounded.VideoLibrary),
    FILES("Files", Icons.Rounded.Folder),
    APPS("Manage Apps", Icons.Rounded.Apps),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    repository: VaultRepository,
    onRequestExternal: () -> Unit,
    onCancelExternal: () -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selected by rememberSaveable { mutableStateOf(VaultTab.PHOTOS) }
    var onHome by rememberSaveable { mutableStateOf(true) }

    val darkTheme = when (repository.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    // CalcVaultTheme sets system-bar icon appearance from the app theme. Home shows dark
    // wallpapers with white labels, so override it there and restore it on detail screens.
    // This SideEffect runs after the theme's own SideEffect (child effects run later).
    SideEffect {
        val window = context.findActivity()?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !darkTheme && !onHome
        controller.isAppearanceLightNavigationBars = !darkTheme && !onHome
    }
    // The vault is about to leave composition (lock/auto-lock): put the theme-based system-bar
    // icon appearance back so the calculator facade is not left with white icons on a light UI.
    DisposableEffect(darkTheme) {
        onDispose {
            val window = context.findActivity()?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    var viewerPhoto by remember { mutableStateOf<VaultItem?>(null) }
    var viewerVideo by remember { mutableStateOf<VaultItem?>(null) }
    var pendingDelete by remember { mutableStateOf<VaultItem?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importDone by remember { mutableStateOf(0) }
    var importTotal by remember { mutableStateOf(0) }
    var pendingApkUri by remember { mutableStateOf<Uri?>(null) }
    var crashNotice by remember { mutableStateOf<ClonedAppFailure?>(null) }

    // Back from an app screen returns to the launcher home; Back on the home screen locks the vault.
    BackHandler(enabled = true) {
        if (onHome) repository.lock() else onHome = true
    }

    // A cloned app that crashed while the vault was locked is reported when the vault unlocks.
    // Poll while unlocked too: when a cloned app dies before leaving Calculator (or while the
    // user stays on Home) no unlock happens, and the old one-shot check missed the report.
    // The notice is dismissed once the user has seen or copied it.
    LaunchedEffect(Unit) {
        while (true) {
            val notice = withContext(Dispatchers.IO) {
                ClonedAppDiagnostics.latestUnseen(context)
            }
            if (crashNotice == null && notice != null) {
                crashNotice = notice
            }
            delay(2_000L)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && crashNotice == null) {
                scope.launch {
                    val notice = withContext(Dispatchers.IO) {
                        ClonedAppDiagnostics.latestUnseen(context)
                    }
                    if (crashNotice == null && notice != null) {
                        crashNotice = notice
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun notify(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text, duration = SnackbarDuration.Short)
        }
    }

    val virtualController = remember(repository) {
        VirtualSpaceController(
            context = context.applicationContext,
            scope = scope,
            notify = { message -> notify(message) },
        )
    }

    // The home page shows cloned apps immediately; the Apps tab shares this controller.
    LaunchedEffect(virtualController) { virtualController.ensureLoaded() }

    fun importAll(uris: List<Uri>, type: VaultItemType) {
        if (uris.isEmpty()) return
        scope.launch {
            importing = true
            importDone = 0
            importTotal = uris.size
            var ok = 0
            var failed = 0
            for (uri in uris) {
                if (!repository.unlocked) break
                if (repository.importUri(uri, type)) ok++ else failed++
                importDone++
            }
            importing = false
            when {
                ok == 0 && failed == 0 -> Unit
                failed == 0 -> notify("Added $ok item${if (ok == 1) "" else "s"} · encrypted")
                ok == 0 -> notify("Could not add ${if (failed == 1) "the item" else "$failed items"}")
                else -> notify("Added $ok · failed $failed")
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 60)
    ) { uris -> importAll(uris, VaultItemType.IMAGE) }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris -> importAll(uris, VaultItemType.VIDEO) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> importAll(uris, VaultItemType.FILE) }

    val apkPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingApkUri = uri
        } else {
            onCancelExternal()
        }
    }

    fun launchPicker(tab: VaultTab) {
        onRequestExternal()
        when (tab) {
            VaultTab.PHOTOS -> imagePicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
            VaultTab.VIDEOS -> videoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
            )
            VaultTab.FILES -> filePicker.launch(arrayOf("*/*"))
            VaultTab.APPS -> apkPicker.launch(arrayOf("*/*"))
            VaultTab.SETTINGS -> Unit
        }
    }

    fun openExternally(item: VaultItem) {
        scope.launch {
            val file = repository.decryptToTemp(item)
            if (file == null) {
                notify("Could not decrypt this file")
                return@launch
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, item.mimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            onRequestExternal()
            try {
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                onCancelExternal()
                notify("No app on this device can open this file")
            }
        }
    }

    Scaffold(
        containerColor = if (onHome) Color.Transparent else MaterialTheme.colorScheme.background,
        contentWindowInsets = if (onHome) {
            WindowInsets(0, 0, 0, 0)
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
        topBar = {
            if (!onHome) {
                TopAppBar(
                    title = {
                        Column {
                            Text(selected.label, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = when (selected) {
                                    VaultTab.APPS -> "Virtual space · cloned apps"
                                    VaultTab.SETTINGS -> "Vault & app settings"
                                    else -> "Encrypted vault"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { onHome = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to home",
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { repository.lock() }) {
                            Icon(Icons.Rounded.Lock, contentDescription = "Lock vault")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            }
        },
        floatingActionButton = {
            if (!onHome && selected != VaultTab.SETTINGS) {
                ExtendedFloatingActionButton(
                    onClick = { launchPicker(selected) },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = {
                        Text(
                            when (selected) {
                                VaultTab.PHOTOS -> "Add images"
                                VaultTab.VIDEOS -> "Add videos"
                                VaultTab.APPS -> "Install APK"
                                else -> "Add files"
                            }
                        )
                    },
                    expanded = true,
                )
            }
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (onHome) {
                HomeTab(
                    repository = repository,
                    controller = virtualController,
                    onOpenTab = { tab ->
                        selected = tab
                        onHome = false
                    },
                )
            } else {
                when (selected) {
                    VaultTab.PHOTOS -> MediaGridTab(
                        repository = repository,
                        type = VaultItemType.IMAGE,
                        onOpen = { viewerPhoto = it },
                        onDelete = { pendingDelete = it },
                    )
                    VaultTab.VIDEOS -> MediaGridTab(
                        repository = repository,
                        type = VaultItemType.VIDEO,
                        onOpen = { viewerVideo = it },
                        onDelete = { pendingDelete = it },
                    )
                    VaultTab.FILES -> FilesTab(
                        repository = repository,
                        onOpen = { openExternally(it) },
                        onDelete = { pendingDelete = it },
                    )
                    VaultTab.APPS -> VirtualSpaceTab(
                        controller = virtualController,
                        installRequest = pendingApkUri,
                        onInstallRequestHandled = { pendingApkUri = null },
                    )
                    VaultTab.SETTINGS -> SettingsTab(
                        repo = repository,
                        onNotify = { message -> notify(message) },
                    )
                }
            }

            if (importing) {
                val blocker = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(interactionSource = blocker, indication = null, onClick = {}),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 4.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = if (importTotal > 0) {
                                    "Encrypting ${minOf(importDone + 1, importTotal)} of $importTotal"
                                } else {
                                    "Encrypting…"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Files are encrypted before they are stored.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    viewerPhoto?.let { item ->
        ImageViewerDialog(repo = repository, item = item, onDismiss = { viewerPhoto = null })
    }
    viewerVideo?.let { item ->
        VideoPlayerDialog(repo = repository, item = item, onDismiss = { viewerVideo = null })
    }

    pendingDelete?.let { item ->
        DeleteConfirmDialog(
            title = when (item.type) {
                VaultItemType.IMAGE -> "Delete image?"
                VaultItemType.VIDEO -> "Delete video?"
                VaultItemType.FILE -> "Delete file?"
            },
            message = "“${item.displayName}” will be permanently removed from the vault. This cannot be undone.",
            deleting = deleting,
            onDismiss = { if (!deleting) pendingDelete = null },
            onConfirm = {
                deleting = true
                scope.launch {
                    val ok = repository.deleteItem(item)
                    deleting = false
                    pendingDelete = null
                    notify(if (ok) "Deleted" else "Could not delete item")
                }
            },
        )
    }

    crashNotice?.let { failure ->
        ClonedCrashDialog(
            failure = failure,
            title = if (failure.kind == ClonedFailureKind.LAUNCH) {
                "Cloned app didn't open"
            } else {
                "Cloned app stopped"
            },
            onDismiss = {
                ClonedAppDiagnostics.markSeen(context, failure.timeMs)
                crashNotice = null
            },
            onCopy = {
                val report = buildFailureReport(listOf(failure))
                if (ClonedAppDiagnostics.copyText(context, "CalcVault cloned-app crash", report)) {
                    ClonedAppDiagnostics.markSeen(context, failure.timeMs)
                    crashNotice = null
                    notify("Crash details copied")
                } else {
                    notify("Could not copy crash details")
                }
            },
        )
    }
}

// -------------------------------------------------------------------------------------------------
// Photos / Videos
// -------------------------------------------------------------------------------------------------

@Composable
private fun MediaGridTab(
    repository: VaultRepository,
    type: VaultItemType,
    onOpen: (VaultItem) -> Unit,
    onDelete: (VaultItem) -> Unit,
) {
    val items = repository.items.filter { it.type == type }
    if (items.isEmpty()) {
        EmptyState(
            icon = if (type == VaultItemType.IMAGE) Icons.Rounded.PhotoLibrary else Icons.Rounded.VideoLibrary,
            title = if (type == VaultItemType.IMAGE) "No images yet" else "No videos yet",
            body = if (type == VaultItemType.IMAGE) {
                "Tap “Add images” to import from your gallery. Each image is encrypted before it is stored in the vault."
            } else {
                "Tap “Add videos” to import from your gallery. Videos play inside the vault and are encrypted at rest."
            },
        )
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 108.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        gridItems(items, key = { it.id }) { item ->
            MediaTile(
                repository = repository,
                item = item,
                onClick = { onOpen(item) },
                onDelete = { onDelete(item) },
            )
        }
    }
}

@Composable
private fun MediaTile(
    repository: VaultRepository,
    item: VaultItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.aspectRatio(1f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape),
        ) {
            Thumbnail(repository, item)
            if (item.type == VaultItemType.VIDEO) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(40.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${item.displayName}",
                        tint = Color.White,
                    )
                }
                if (item.durationMs > 0) {
                    Text(
                        text = formatDuration(item.durationMs),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Surface(
                onClick = onDelete,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(30.dp),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete ${item.displayName}",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Thumbnail(repository: VaultRepository, item: VaultItem) {
    val thumb by produceState<ImageBitmap?>(initialValue = null, key1 = item.id) {
        value = withContext(Dispatchers.IO) {
            val bytes = repository.thumbnail(item) ?: return@withContext null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }
    val bitmap = thumb
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (item.type == VaultItemType.IMAGE) Icons.Rounded.Image else Icons.Rounded.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Files
// -------------------------------------------------------------------------------------------------

@Composable
private fun FilesTab(
    repository: VaultRepository,
    onOpen: (VaultItem) -> Unit,
    onDelete: (VaultItem) -> Unit,
) {
    val items = repository.items.filter { it.type == VaultItemType.FILE }
    if (items.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.Folder,
            title = "No files yet",
            body = "Tap “Add files” to import documents, archives and more. Files open in a compatible app from a temporary decrypted copy.",
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        lazyListItems(items, key = { it.id }) { item ->
            Surface(
                onClick = { onOpen(item) },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${formatBytes(item.sizeBytes)} · ${formatDate(item.addedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onDelete(item) }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete ${item.displayName}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(icon: ImageVector, title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 36.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private fun formatDuration(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
