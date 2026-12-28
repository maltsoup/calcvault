package io.github.maltsoup.calcvault.ui.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.maltsoup.calcvault.virtual.HomeLauncher
import io.github.maltsoup.calcvault.virtual.Launchers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lists home launchers installed on the phone (such as Lawnchair) so the user can pick one,
 * open it, or jump to the system screen for changing the default home app.
 *
 * Shown in Settings. Launchers are external apps: CalcVault never bundles or modifies them, and
 * opening one leaves Calculator so the vault locks. The vault's own launcher-style Home page is
 * separate and does not require a launcher app to be installed.
 */
@Composable
fun LauncherSection(
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Home launcher",
) {
    val context = LocalContext.current
    var launchers by remember { mutableStateOf<List<HomeLauncher>>(emptyList()) }
    var defaultHome by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val snapshot = withContext(Dispatchers.IO) { Launchers.snapshot(context) }
        launchers = snapshot.launchers
        defaultHome = snapshot.defaultPackage
        selected = snapshot.preferredPackage
            ?.takeIf { pkg -> snapshot.launchers.any { it.packageName == pkg } }
            ?: snapshot.defaultPackage
                ?.takeIf { pkg -> snapshot.launchers.any { it.packageName == pkg } }
            ?: snapshot.launchers.firstOrNull()?.packageName
        loaded = true
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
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
            Column(
                modifier = Modifier.padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Choose a launcher installed on this phone to open from here. " +
                        "Lawnchair and other launchers are separate apps; CalcVault does not include them. " +
                        "The built-in Home (Lawnchair/Launcher3-style pages, transparent dock, All Apps " +
                        "and search) stays inside Calculator.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )

                when {
                    !loaded -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.padding(2.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Looking for installed launchers…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    launchers.isEmpty() -> {
                        Text(
                            text = "No other home launcher is installed. Install Lawnchair or another " +
                                "launcher, then come back to open it from here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    else -> {
                        launchers.forEach { launcher ->
                            LauncherRow(
                                launcher = launcher,
                                selected = selected == launcher.packageName,
                                onSelect = {
                                    selected = launcher.packageName
                                    Launchers.setPreferred(context, launcher.packageName)
                                },
                                onLaunch = {
                                    selected = launcher.packageName
                                    Launchers.setPreferred(context, launcher.packageName)
                                    if (!Launchers.launch(context, launcher.packageName)) {
                                        onNotify("Could not open ${launcher.label}")
                                    }
                                },
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                ) {
                    TextButton(
                        onClick = {
                            if (!Launchers.openHomeSettings(context)) {
                                onNotify("Could not open Home settings on this device")
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                        Text("Default home settings")
                    }
                    val hasLawnchair = launchers.any {
                        it.packageName.contains("lawnchair", ignoreCase = true)
                    }
                    if (loaded && !hasLawnchair) {
                        TextButton(
                            onClick = {
                                if (!Launchers.openUrl(context, Launchers.LAWNCHAIR_RELEASES_URL)) {
                                    onNotify("Could not open a browser for the Lawnchair link")
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 6.dp),
                            )
                            Text("Get Lawnchair")
                        }
                    }
                }

                Text(
                    text = "Opening another launcher leaves Calculator, so the vault locks " +
                        "automatically. The default home app is chosen in Android's Home settings" +
                        (defaultHome?.let { pkg ->
                            val label = launchers.firstOrNull { it.packageName == pkg }?.label
                            " (currently ${label ?: pkg})."
                        } ?: "."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun LauncherRow(
    launcher: HomeLauncher,
    selected: Boolean,
    onSelect: () -> Unit,
    onLaunch: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIcon(packageName = launcher.packageName, virtualApp = false, size = 40.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = launcher.label,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (launcher.isDefault) "Default home · ${launcher.packageName}" else launcher.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            RadioButton(selected = selected, onClick = null)
            TextButton(onClick = onLaunch) {
                Text("Open")
            }
        }
    }
}
