package io.github.maltsoup.calcvault.ui.vault

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.maltsoup.calcvault.BuildConfig
import io.github.maltsoup.calcvault.vault.ThemeMode
import io.github.maltsoup.calcvault.vault.VaultCrypto
import io.github.maltsoup.calcvault.vault.VaultItemType
import io.github.maltsoup.calcvault.vault.VaultRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsTab(
    repo: VaultRepository,
    controller: VirtualSpaceController,
    onNotify: (String) -> Unit = {},
) {
    var showChangePin by remember { mutableStateOf(false) }

    val photos = repo.items.count { it.type == VaultItemType.IMAGE }
    val videos = repo.items.count { it.type == VaultItemType.VIDEO }
    val files = repo.items.count { it.type == VaultItemType.FILE }
    val totalBytes = repo.items.sumOf { it.sizeBytes }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        SettingsSection(title = "Security") {
            SettingsRow(
                icon = Icons.Rounded.Key,
                title = "Change PIN",
                subtitle = "Re-wraps the vault key. Existing files stay readable.",
                onClick = { showChangePin = true },
            )
            SettingsRow(
                icon = Icons.Rounded.Lock,
                title = "Lock now",
                subtitle = "Wipe the key from memory and return to the calculator.",
                onClick = { repo.lock() },
            )
            NoteText(
                "The vault locks automatically whenever the app goes to the background " +
                    "(except while a system picker or an external viewer is open), including " +
                    "when you open the bundled Lawnchair guest Home or an app in the virtual " +
                    "space. Screenshots and the recents preview are blocked while unlocked; " +
                    "cloned apps and the guest launcher run in their own tasks and may leave " +
                    "entries in Android's recent apps.",
            )
        }

        SettingsSection(title = "Appearance") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = repo.themeMode == mode,
                        onClick = { repo.updateThemeMode(mode) },
                        label = {
                            Text(
                                text = when (mode) {
                                    ThemeMode.SYSTEM -> "System"
                                    ThemeMode.LIGHT -> "Light"
                                    ThemeMode.DARK -> "Dark"
                                },
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            NoteText(
                "On Android 12 and newer, colors follow your wallpaper through Material You " +
                    "dynamic color. Older versions use the built-in palette.",
            )
        }

        LauncherSection(controller = controller, onNotify = onNotify)

        SettingsSection(title = "Storage") {
            SettingsRow(
                icon = Icons.Rounded.Storage,
                title = "Encrypted on this device",
                subtitle = "${repo.items.size} item${if (repo.items.size == 1) "" else "s"} · ${formatBytes(totalBytes)}",
            )
            StatLine("Images", photos.toString())
            StatLine("Videos", videos.toString())
            StatLine("Files", files.toString())
            NoteText(
                "Every file is encrypted separately with AES-256-GCM. Names, sizes, thumbnails " +
                    "and the index live in an encrypted index as well.",
            )
            NoteText(
                "These counts cover encrypted vault items only. Apps cloned into the virtual " +
                    "space (Manage Apps) and the bundled Lawnchair guest Home are stored " +
                    "separately in this app's private storage and are not encrypted by the " +
                    "vault PIN.",
            )
        }

        ClonedAppDiagnosticsSection(onNotify = onNotify)

        SettingsSection(title = "About") {
            SettingsRow(
                icon = Icons.Rounded.Palette,
                title = "CalcVault ${BuildConfig.VERSION_NAME}",
                subtitle = "Open source · Apache-2.0",
            )
            NoteText(
                "A working calculator with an encrypted vault, the official Lawnchair " +
                    "launcher bundled as the vault Home, and an experimental virtual space for " +
                    "cloned apps. No ads, no analytics, no accounts. The calculator and vault " +
                    "make no network calls; INTERNET, cleartext HTTP and the large heap exist " +
                    "only so apps cloned into the virtual space (and the guest Lawnchair Home) " +
                    "can run. Cloned apps execute with CalcVault's UID and the expanded set of " +
                    "install-time normal permissions in the manifest; dangerous runtime " +
                    "permissions (camera, microphone, location, contacts, storage, " +
                    "notifications, phone, SMS…) are not requested and are reported as denied.",
            )
            NoteText(
                "Not affiliated with Google, Lawnchair or with any “Calculator Vault” app. " +
                    "The bundled Home is the official, unmodified Lawnchair v15.0.0-beta3.0 " +
                    "release (version 15.Beta 3, package app.lawnchair, Apache-2.0) running as a " +
                    "guest app in the virtual space; its license and NOTICE are included in the " +
                    "app assets. The virtual space uses the open-source VirtualApp engine " +
                    "(Apache-2.0). Cloned apps and guest Lawnchair remain experimental: task and " +
                    "recents behavior, widgets, notifications, permission-dependent features and " +
                    "some apps may not work on every Android version. Cloned-app diagnostics stay " +
                    "on-device and are only shared when you tap Copy.",
            )
        }
    }

    if (showChangePin) {
        ChangePinDialog(repo = repo, onDismiss = { showChangePin = false })
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun StatLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun NoteText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun ChangePinDialog(repo: VaultRepository, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun sanitize(value: String) = value.filter { it.isDigit() }.take(VaultCrypto.MAX_PIN_LENGTH)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Rounded.Key, contentDescription = null) },
        title = { Text("Change vault PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PinField("Current PIN", current) { current = sanitize(it); error = null }
                PinField("New PIN (4–8 digits, not starting with 0)", next) { next = sanitize(it); error = null }
                PinField("Confirm new PIN", confirm) { confirm = sanitize(it); error = null }
                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Text(
                    text = "Files are not re-encrypted: the same random master key is re-wrapped under your new PIN.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    when {
                        !VaultCrypto.isValidPin(current) -> error = "Enter your current 4–8 digit PIN"
                        !VaultCrypto.isValidPin(next) -> error = "New PIN must be 4–8 digits and can't start with 0"
                        next != confirm -> error = "New PINs do not match"
                        next == current -> error = "Choose a PIN different from the current one"
                        else -> {
                            busy = true
                            error = null
                            scope.launch {
                                val ok = repo.changePin(current, next)
                                busy = false
                                if (ok) {
                                    onDismiss()
                                } else {
                                    error = "Current PIN is incorrect"
                                }
                            }
                        }
                    }
                },
            ) {
                Text(if (busy) "Updating…" else "Change PIN")
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun PinField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble() / 1024.0
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    return if (value >= 100.0) {
        String.format(Locale.US, "%.0f %s", value, units[index])
    } else {
        String.format(Locale.US, "%.1f %s", value, units[index])
    }
}

internal fun formatDate(millis: Long): String =
    SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(millis))
