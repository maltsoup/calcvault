package io.github.maltsoup.calcvault.ui.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.maltsoup.calcvault.virtual.ClonedAppDiagnostics
import io.github.maltsoup.calcvault.virtual.ClonedAppFailure
import io.github.maltsoup.calcvault.virtual.buildFailureReport
import io.github.maltsoup.calcvault.virtual.formatFailureTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Dialog showing one cloned-app failure with a scrollable stack trace or system trace. */
@Composable
fun ClonedCrashDialog(
    failure: ClonedAppFailure,
    title: String = "Cloned app stopped",
    dismissLabel: String = "Dismiss",
    onDismiss: () -> Unit,
    onCopy: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null)
        },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = failure.appLabel(),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${failure.kind.label} · ${formatFailureTime(failure.timeMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val details = failure.details.trim()
                val body = if (
                    failure.headline.isBlank() || details.startsWith(failure.headline.trim())
                ) {
                    details
                } else {
                    failure.headline + "\n\n" + details
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                ) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                }
                Text(
                    text = "This report is stored only on this device. Copy it to share with the " +
                        "developer when reporting a problem.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            if (onCopy != null) {
                Button(onClick = onCopy) { Text("Copy details") }
            } else {
                Button(onClick = onDismiss) { Text("Close") }
            }
        },
        dismissButton = if (onCopy != null) {
            { TextButton(onClick = onDismiss) { Text(dismissLabel) } }
        } else {
            null
        },
    )
}

/**
 * Settings section listing recent cloned-app failures kept on this device, with Copy/Clear and
 * a details dialog.
 */
@Composable
fun ClonedAppDiagnosticsSection(onNotify: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failures by remember { mutableStateOf<List<ClonedAppFailure>?>(null) }
    var viewing by remember { mutableStateOf<ClonedAppFailure?>(null) }
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(refresh) {
        while (true) {
            failures = withContext(Dispatchers.IO) {
                ClonedAppDiagnostics.collect(context, sinceMs = 0L, maxEntries = 8)
            }
            delay(3_000L)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Cloned-app diagnostics",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    text = "When a cloned app crashes, exits abnormally, fails to launch or is " +
                        "stopped by Android, CalcVault keeps a short report on this device so " +
                        "you can see what happened. Reports are never uploaded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                val list = failures
                when {
                    list == null -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Reading diagnostics…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    list.isEmpty() -> {
                        Text(
                            text = "No cloned-app crashes have been recorded on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    else -> {
                        list.forEach { failure ->
                            DiagnosticsRow(failure = failure, onClick = { viewing = failure })
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                        ) {
                            TextButton(
                                onClick = {
                                    val report = buildFailureReport(list)
                                    if (ClonedAppDiagnostics.copyText(
                                            context,
                                            "CalcVault cloned-app diagnostics",
                                            report,
                                        )
                                    ) {
                                        onNotify("Diagnostics copied")
                                    } else {
                                        onNotify("Could not copy diagnostics")
                                    }
                                },
                            ) {
                                Text("Copy reports")
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            ClonedAppDiagnostics.clearReports(context)
                                        }
                                        viewing = null
                                        failures = emptyList()
                                        refresh++
                                        onNotify("Diagnostics cleared")
                                    }
                                },
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }
                Text(
                    text = "Android also stops cloned apps for native crashes, ANRs and system " +
                        "reasons. Those are listed when the system records them; a Java stack " +
                        "trace is only available for uncaught Java exceptions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }

    viewing?.let { failure ->
        ClonedCrashDialog(
            failure = failure,
            title = "Cloned app failure",
            dismissLabel = "Close",
            onDismiss = {
                ClonedAppDiagnostics.markSeen(context, failure.timeMs)
                viewing = null
            },
            onCopy = {
                val report = buildFailureReport(listOf(failure))
                if (ClonedAppDiagnostics.copyText(
                        context,
                        "CalcVault cloned-app crash",
                        report,
                    )
                ) {
                    ClonedAppDiagnostics.markSeen(context, failure.timeMs)
                    viewing = null
                    onNotify("Crash details copied")
                } else {
                    onNotify("Could not copy crash details")
                }
            },
        )
    }
}

@Composable
private fun DiagnosticsRow(failure: ClonedAppFailure, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.errorContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = failure.appLabel(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${failure.kind.label} · ${formatFailureTime(failure.timeMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = failure.headline,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
