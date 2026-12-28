package io.github.maltsoup.calcvault.ui.vault

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.maltsoup.calcvault.virtual.BundledHomeResult
import io.github.maltsoup.calcvault.virtual.BundledHomeStatus
import io.github.maltsoup.calcvault.virtual.ClonedAppDiagnostics
import io.github.maltsoup.calcvault.virtual.PhoneApp
import io.github.maltsoup.calcvault.virtual.VaultApp
import io.github.maltsoup.calcvault.virtual.VirtualInstallResult
import io.github.maltsoup.calcvault.virtual.VirtualSpace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Holds virtual-space list state and runs install / remove / launch operations on the
 * vault screen's coroutine scope so they keep running if the user switches tabs while an
 * operation is in flight.
 */
@Stable
class VirtualSpaceController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val notify: (String) -> Unit,
) {
    var loading by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        private set
    var busyText by mutableStateOf<String?>(null)
        private set
    var launchingPackage by mutableStateOf<String?>(null)
        private set
    var virtualApps by mutableStateOf<List<VaultApp>>(emptyList())
        private set
    var phoneApps by mutableStateOf<List<PhoneApp>>(emptyList())
        private set
    var homeStatus by mutableStateOf<BundledHomeStatus?>(null)
        private set
    var homeBusyText by mutableStateOf<String?>(null)
        private set
    var homeError by mutableStateOf<String?>(null)
        private set

    private val mutex = Mutex()

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        loading = true
        scope.launch {
            try {
                mutex.withLock { reload() }
            } finally {
                loading = false
            }
        }
    }

    private suspend fun reload() {
        val virtual = VirtualSpace.listInstalledApps(context)
        val phone = VirtualSpace.listPhoneApps(context)
        virtualApps = virtual
        phoneApps = phone
    }

    fun refreshBundledHomeStatus() {
        scope.launch {
            homeStatus = VirtualSpace.bundledHomeStatus()
        }
    }

    /**
     * Installs (or reuses) the bundled official Lawnchair in the virtual space and launches it
     * as the guest Home. The host activity is intentionally not marked as an external flow, so
     * CalcVault locks while the guest launcher is in front.
     */
    fun openBundledHome() {
        if (homeBusyText != null) return
        homeError = null
        homeBusyText = "Preparing Lawnchair…"
        scope.launch {
            try {
                val result = try {
                    VirtualSpace.ensureBundledHome(context)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    BundledHomeResult.Failure(t.message ?: "Could not prepare bundled Lawnchair")
                }
                if (result is BundledHomeResult.Failure) {
                    homeError = result.message
                    return@launch
                }
                homeStatus = VirtualSpace.bundledHomeStatus()
                homeBusyText = "Opening Lawnchair…"
                withContext(Dispatchers.IO) {
                    ClonedAppDiagnostics.recordLaunch(
                        context,
                        VirtualSpace.BUNDLED_HOME_PACKAGE,
                        VirtualSpace.BUNDLED_HOME_LABEL,
                    )
                }
                val error = VirtualSpace.launchBundledHome { lateError ->
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            ClonedAppDiagnostics.recordLaunchFailure(
                                context,
                                VirtualSpace.BUNDLED_HOME_PACKAGE,
                                VirtualSpace.BUNDLED_HOME_LABEL,
                                lateError,
                            )
                        }
                        homeError = lateError
                        notify(lateError)
                    }
                }
                if (error != null) {
                    withContext(Dispatchers.IO) {
                        ClonedAppDiagnostics.recordLaunchFailure(
                            context,
                            VirtualSpace.BUNDLED_HOME_PACKAGE,
                            VirtualSpace.BUNDLED_HOME_LABEL,
                            error,
                        )
                    }
                    homeError = error
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                homeError = t.message?.takeIf { it.isNotBlank() } ?: "Could not open Lawnchair"
            } finally {
                homeBusyText = null
            }
        }
    }

    private fun isInstalled(packageName: String): Boolean =
        virtualApps.any { it.packageName == packageName }

    fun installFromPhone(app: PhoneApp) {
        scope.launch {
            mutex.withLock {
                val updating = isInstalled(app.packageName)
                busyText = if (updating) "Updating ${app.label}…" else "Cloning ${app.label}…"
                val result = try {
                    VirtualSpace.installFromPhoneApp(context, app.packageName)
                } catch (e: CancellationException) {
                    busyText = null
                    throw e
                } catch (t: Throwable) {
                    VirtualInstallResult.Failure(t.message ?: "Could not read this app")
                }
                finishInstall(result, installedVerb = if (updating) "Updated" else "Cloned")
            }
        }
    }

    fun installFromUri(uri: Uri) {
        scope.launch {
            mutex.withLock {
                busyText = "Installing APK…"
                val result = try {
                    VirtualSpace.installFromApkUri(context, uri)
                } catch (e: CancellationException) {
                    busyText = null
                    throw e
                } catch (t: Throwable) {
                    VirtualInstallResult.Failure(t.message ?: "Could not read the selected file")
                }
                finishInstall(result, installedVerb = "Installed")
            }
        }
    }

    private suspend fun finishInstall(result: VirtualInstallResult, installedVerb: String) {
        when (result) {
            is VirtualInstallResult.Success -> {
                try {
                    reload()
                } catch (e: CancellationException) {
                    busyText = null
                    throw e
                } catch (_: Throwable) {
                }
                busyText = null
                notify(
                    if (result.updated) "Updated ${result.label}"
                    else "$installedVerb ${result.label}"
                )
            }
            is VirtualInstallResult.Failure -> {
                busyText = null
                notify("Install failed: ${result.message}")
            }
        }
    }

    fun uninstall(app: VaultApp) {
        scope.launch {
            mutex.withLock {
                busyText = "Removing ${app.label}…"
                val ok = try {
                    VirtualSpace.uninstall(app.packageName)
                } catch (e: CancellationException) {
                    busyText = null
                    throw e
                } catch (_: Throwable) {
                    false
                }
                if (ok) {
                    try {
                        reload()
                    } catch (e: CancellationException) {
                        busyText = null
                        throw e
                    } catch (_: Throwable) {
                    }
                    busyText = null
                    notify("Removed ${app.label} from virtual space")
                } else {
                    busyText = null
                    notify("Could not remove ${app.label}")
                }
            }
        }
    }

    fun launch(app: VaultApp) {
        if (busyText != null || launchingPackage != null) return
        launchingPackage = app.packageName
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ClonedAppDiagnostics.recordLaunch(context, app.packageName, app.label)
                }
                val error = VirtualSpace.launchApp(app.packageName) { lateError ->
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            ClonedAppDiagnostics.recordLaunchFailure(
                                context,
                                app.packageName,
                                app.label,
                                lateError,
                            )
                        }
                        notify(lateError)
                    }
                }
                if (error != null) {
                    withContext(Dispatchers.IO) {
                        ClonedAppDiagnostics.recordLaunchFailure(
                            context,
                            app.packageName,
                            app.label,
                            error,
                        )
                    }
                    notify(error)
                }
            } finally {
                launchingPackage = null
            }
        }
    }
}

@Composable
fun VirtualSpaceTab(
    controller: VirtualSpaceController,
    installRequest: Uri?,
    onInstallRequestHandled: () -> Unit,
) {
    var pendingUninstall by remember { mutableStateOf<VaultApp?>(null) }
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { controller.ensureLoaded() }

    // Each APK picked from the system file picker arrives as a new Uri; hand it to the
    // controller (which serialises installs through a mutex) and then clear the request.
    LaunchedEffect(installRequest) {
        val uri = installRequest ?: return@LaunchedEffect
        controller.installFromUri(uri)
        onInstallRequestHandled()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            !VirtualSpace.engineStarted -> EngineUnavailableState()
            controller.loading && controller.virtualApps.isEmpty() && controller.phoneApps.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            else -> VirtualSpaceContent(
                controller = controller,
                query = query,
                onQueryChange = { query = it },
                onRemove = { pendingUninstall = it },
            )
        }

        controller.busyText?.let { text -> BusyOverlay(text) }
    }

    pendingUninstall?.let { app ->
        RemoveVirtualAppDialog(
            app = app,
            onDismiss = { pendingUninstall = null },
            onConfirm = {
                pendingUninstall = null
                controller.uninstall(app)
            },
        )
    }
}

@Composable
private fun VirtualSpaceContent(
    controller: VirtualSpaceController,
    query: String,
    onQueryChange: (String) -> Unit,
    onRemove: (VaultApp) -> Unit,
) {
    val virtualSet = remember(controller.virtualApps) {
        controller.virtualApps.map { it.packageName }.toSet()
    }
    val filteredPhoneApps = remember(controller.phoneApps, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            controller.phoneApps
        } else {
            controller.phoneApps.filter {
                it.label.contains(trimmed, ignoreCase = true) ||
                    it.packageName.contains(trimmed, ignoreCase = true)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "intro") {
            InfoNote(
                "Apps added here run in an isolated virtual space inside Calculator. Their data " +
                    "stays in this app's private storage, but it is not encrypted by your vault " +
                    "PIN. Cloned apps also appear as icons on your home screen. Opening one " +
                    "leaves Calculator, so the vault locks automatically when you come back.",
            )
        }

        item(key = "virtual-header") {
            SectionTitle(
                text = if (controller.virtualApps.isEmpty()) "In your virtual space"
                else "In your virtual space · ${controller.virtualApps.size}",
            )
        }

        if (controller.virtualApps.isEmpty()) {
            item(key = "virtual-empty") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No cloned apps yet. Pick an app from your phone below to clone it, " +
                            "or use “Install APK” to add an installer file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(controller.virtualApps, key = { "v:${it.packageName}" }) { app ->
                VirtualAppRow(
                    app = app,
                    launching = controller.launchingPackage == app.packageName,
                    onClick = { controller.launch(app) },
                    onRemove = { onRemove(app) },
                )
            }
        }

        item(key = "phone-header") {
            Spacer(Modifier.height(10.dp))
            SectionTitle("Clone from phone")
        }

        if (controller.phoneApps.size > 8) {
            item(key = "phone-search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search apps") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (filteredPhoneApps.isEmpty()) {
            item(key = "phone-empty") {
                Text(
                    text = if (controller.phoneApps.isEmpty()) {
                        "No launchable apps found on this phone."
                    } else {
                        "No apps match “${query.trim()}”."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        } else {
            items(filteredPhoneApps, key = { "p:${it.packageName}" }) { app ->
                val inVirtual = app.packageName in virtualSet
                PhoneAppRow(
                    app = app,
                    inVirtual = inVirtual,
                    onClick = { controller.installFromPhone(app) },
                )
            }
        }
    }
}

@Composable
private fun VirtualAppRow(
    app: VaultApp,
    launching: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(packageName = app.packageName, virtualApp = true)
            Column(Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (launching) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            } else {
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Remove ${app.label} from virtual space",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneAppRow(
    app: PhoneApp,
    inVirtual: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(packageName = app.packageName, virtualApp = false)
            Column(Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (inVirtual) {
                        "${app.packageName} · in virtual space, tap to update"
                    } else {
                        app.packageName
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (inVirtual) Icons.Rounded.Refresh else Icons.Rounded.Add,
                contentDescription = if (inVirtual) {
                    "Update ${app.label} in virtual space from phone"
                } else {
                    "Clone ${app.label} into virtual space"
                },
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
internal fun AppIcon(packageName: String, virtualApp: Boolean, size: Dp = 44.dp) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(
        initialValue = VirtualSpace.cachedIcon(packageName, virtualApp),
        key1 = packageName,
        key2 = virtualApp,
    ) {
        value = VirtualSpace.loadIcon(context, packageName, virtualApp)
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Android,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun InfoNote(text: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun BusyOverlay(text: String) {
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
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun EngineUnavailableState() {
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
                .background(MaterialTheme.colorScheme.errorContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(text = "Virtual space unavailable", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "The virtual app engine could not start on this device, so cloning and running " +
                "apps is disabled. The calculator and encrypted vault keep working normally.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RemoveVirtualAppDialog(
    app: VaultApp,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
        title = { Text("Remove ${app.label}?") },
        text = {
            Text(
                "This deletes the copy inside the virtual space, including its app data there. " +
                    "The app on your phone and its data are not affected.",
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text("Remove")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
