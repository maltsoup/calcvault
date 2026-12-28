package io.github.maltsoup.calcvault.ui.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.maltsoup.calcvault.vault.VaultRepository
import io.github.maltsoup.calcvault.virtual.VirtualSpace

/**
 * Host-side vault Home.
 *
 * The real launcher experience is the official Lawnchair launcher bundled inside CalcVault and
 * run as a guest app in the virtual space. Entering this screen verifies/installs that bundled
 * Lawnchair and launches it automatically as the guest Home. Launching it leaves Calculator, so
 * the host vault locks; Lawnchair's synthetic vault shortcuts (Images, Videos, Files, Manage
 * Apps, Settings, Calculator) bring CalcVault back and ask for the PIN before routing.
 *
 * If installation or launch fails, this screen stays visible with a retry button and direct
 * fallback buttons for every vault tab.
 */
@Composable
fun HomeTab(
    repository: VaultRepository,
    controller: VirtualSpaceController,
    onOpenTab: (VaultTab) -> Unit,
) {
    LaunchedEffect(Unit) {
        controller.openBundledHome()
    }
    LaunchedEffect(controller) {
        controller.refreshBundledHomeStatus()
    }

    val busy = controller.homeBusyText
    val error = controller.homeError
    val status = controller.homeStatus

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(36.dp),
                    )
                }
                Text(text = "Vault Home", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Official Lawnchair ${VirtualSpace.BUNDLED_HOME_VERSION_NAME} is bundled " +
                        "inside CalcVault and runs as a guest app in the virtual space.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (status != null) {
                    Text(
                        text = if (status.isCurrent) {
                            "Installed in virtual space · ${status.installedVersionName ?: status.bundledVersionName}"
                        } else if (status.installed) {
                            "Installed ${status.installedVersionName ?: "older version"} · update available"
                        } else {
                            "Not installed yet · ${status.bundledVersionName}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (busy != null) {
                    Spacer(Modifier.height(2.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = busy,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (error != null && busy == null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Couldn't open Lawnchair: $error",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
                Button(
                    onClick = { controller.openBundledHome() },
                    enabled = busy == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            busy != null -> "Opening Lawnchair…"
                            error != null -> "Retry Lawnchair"
                            else -> "Open Lawnchair"
                        }
                    )
                }
                Text(
                    text = "Lawnchair opens while CalcVault stays locked. Its vault shortcuts " +
                        "(Images, Videos, Files, Manage Apps, Settings, Calculator) return to " +
                        "CalcVault and ask for your PIN first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Text(
            text = "Open the vault directly",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
        FallbackTab(
            icon = Icons.Rounded.PhotoLibrary,
            label = "Images",
            enabled = busy == null,
            onClick = { onOpenTab(VaultTab.PHOTOS) },
        )
        FallbackTab(
            icon = Icons.Rounded.VideoLibrary,
            label = "Videos",
            enabled = busy == null,
            onClick = { onOpenTab(VaultTab.VIDEOS) },
        )
        FallbackTab(
            icon = Icons.Rounded.Folder,
            label = "Files",
            enabled = busy == null,
            onClick = { onOpenTab(VaultTab.FILES) },
        )
        FallbackTab(
            icon = Icons.Rounded.Apps,
            label = "Manage Apps",
            enabled = busy == null,
            onClick = { onOpenTab(VaultTab.APPS) },
        )
        FallbackTab(
            icon = Icons.Rounded.Settings,
            label = "Settings",
            enabled = busy == null,
            onClick = { onOpenTab(VaultTab.SETTINGS) },
        )
        TextButton(
            onClick = { repository.lock() },
            enabled = busy == null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                modifier = Modifier.padding(end = 6.dp),
            )
            Text("Lock vault")
        }
    }
}

@Composable
private fun FallbackTab(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null)
            Text(text = label)
        }
    }
}
