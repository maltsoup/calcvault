package io.github.maltsoup.calcvault.ui.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.maltsoup.calcvault.virtual.Launchers
import io.github.maltsoup.calcvault.virtual.VirtualSpace

/**
 * Settings card for the bundled official Lawnchair guest Home.
 *
 * CalcVault ships the unmodified Lawnchair v15 APK in its assets (Apache-2.0, license and NOTICE
 * alongside it) and installs it into the virtual space automatically when Home is opened. This
 * card shows the bundled version, hash and virtual-space install state, opens the guest
 * launcher, and links to the phone's system Home settings screen.
 */
@Composable
fun LauncherSection(
    controller: VirtualSpaceController,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Home launcher",
) {
    val context = LocalContext.current
    val busy = controller.homeBusyText
    val error = controller.homeError
    val status = controller.homeStatus

    LaunchedEffect(busy) {
        if (busy == null) controller.refreshBundledHomeStatus()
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
                modifier = Modifier.padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "CalcVault bundles the official Lawnchair launcher and runs it as a " +
                        "guest app inside the virtual space as the vault Home. It is not " +
                        "installed on your phone and does not replace your phone's system Home.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                StatLine(
                    "Bundled version",
                    "${VirtualSpace.BUNDLED_HOME_VERSION_NAME} · ${VirtualSpace.BUNDLED_HOME_VERSION_CODE}",
                )
                StatLine("Package", VirtualSpace.BUNDLED_HOME_PACKAGE)
                StatLine("License", "Apache-2.0 · official unmodified APK")
                val statusText = when {
                    !VirtualSpace.engineStarted -> "Virtual space engine unavailable"
                    status == null -> "Checking…"
                    !status.installed -> "Not installed yet · installed when Home opens"
                    status.isCurrent -> "Installed · ${status.installedVersionName ?: status.bundledVersionName}"
                    else -> "Installed ${status.installedVersionName ?: "older version"} · update pending"
                }
                StatLine("Virtual space copy", statusText)
                Text(
                    text = "SHA-256 ${VirtualSpace.BUNDLED_HOME_SHA256}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )

                if (busy != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = busy,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (error != null && busy == null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "Last attempt failed: $error",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                Button(
                    onClick = { controller.openBundledHome() },
                    enabled = busy == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        when {
                            busy != null -> "Opening Lawnchair…"
                            error != null -> "Retry opening Lawnchair"
                            else -> "Open Lawnchair"
                        }
                    )
                }
                TextButton(
                    onClick = {
                        if (!Launchers.openHomeSettings(context)) {
                            onNotify("Could not open Home settings on this device")
                        }
                    },
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    Text("System Home settings")
                }

                Text(
                    text = "Opening Lawnchair leaves Calculator, so the vault locks first. The " +
                        "vault shortcuts on Lawnchair's Home (Images, Videos, Files, Manage Apps, " +
                        "Settings, Calculator) bring CalcVault back and ask for your PIN before " +
                        "opening the selected screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Text(
                    text = "Lawnchair is an independent project and is not affiliated with " +
                        "CalcVault. The official v15.0.0-beta3.0 APK is bundled unmodified with " +
                        "its Apache-2.0 license and NOTICE in the app assets. Lawnchair runs " +
                        "inside the virtual space with CalcVault's permissions: features that " +
                        "need permissions CalcVault does not request (contacts, usage access, " +
                        "widgets, notification badges, media) may not work.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
}
