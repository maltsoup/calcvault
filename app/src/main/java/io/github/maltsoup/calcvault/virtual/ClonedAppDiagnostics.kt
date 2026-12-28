package io.github.maltsoup.calcvault.virtual

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import com.lody.virtual.helper.crash.GuestCrashStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * On-device diagnostics for cloned apps.
 *
 * Two sources are combined:
 *  - uncaught Java exceptions recorded by the engine in [GuestCrashStore] (host files dir), and
 *  - Android's process exit reasons (API 30+) for the vault's own stub processes (`:p0`, `:p1`, …),
 *    which also cover native crashes (with a tombstone when the system kept one) and ANRs.
 *
 * Everything stays in the app's private storage and is only shared when the user taps Copy.
 */
object ClonedAppDiagnostics {
    private const val LAUNCH_FILE = "cloned-app-last-launch.txt"
    private const val PREFS = "cloned_app_diagnostics"
    private const val KEY_SEEN_UNTIL = "seen_until_ms"
    private const val MAX_EXIT_REASONS = 32
    private const val MAX_TRACE_BYTES = 24 * 1024
    private const val MAX_TRACE_CHARS = 24 * 1024

    /** Remembers which cloned app was launched, so failures can be attributed after unlocking. */
    fun recordLaunch(context: Context, packageName: String, label: String) {
        try {
            val launch = ClonedLaunch(
                packageName = packageName,
                label = label.ifBlank { packageName },
                launchedAtMs = System.currentTimeMillis(),
            )
            val encoded = encodeClonedLaunch(launch)
            val file = File(context.applicationContext.filesDir, LAUNCH_FILE)
            val tmp = File(file.parentFile, "$LAUNCH_FILE.tmp")
            tmp.writeText(encoded, StandardCharsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(encoded, StandardCharsets.UTF_8)
                //noinspection ResultOfMethodCallIgnored
                tmp.delete()
            }
        } catch (_: Throwable) {
            // Best effort only.
        }
    }

    fun lastLaunch(context: Context): ClonedLaunch? = try {
        val file = File(context.applicationContext.filesDir, LAUNCH_FILE)
        if (file.isFile) decodeClonedLaunch(file.readText(StandardCharsets.UTF_8)) else null
    } catch (_: Throwable) {
        null
    }

    /** Timestamp up to which crash notices have already been dismissed by the user. */
    fun seenUntilMs(context: Context): Long = try {
        prefs(context).getLong(KEY_SEEN_UNTIL, 0L)
    } catch (_: Throwable) {
        0L
    }

    fun markSeen(context: Context, timeMs: Long) {
        try {
            val prefs = prefs(context)
            if (timeMs > prefs.getLong(KEY_SEEN_UNTIL, 0L)) {
                prefs.edit().putLong(KEY_SEEN_UNTIL, timeMs).apply()
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * Collects recent cloned-app failures, newest first. [sinceMs] filters out failures older
     * than the given timestamp (0 returns everything retained on disk).
     */
    suspend fun collect(
        context: Context,
        sinceMs: Long = 0L,
        maxEntries: Int = 5,
    ): List<ClonedAppFailure> = withContext(Dispatchers.IO) {
        try {
            collectBlocking(context.applicationContext, sinceMs, maxEntries.coerceAtLeast(1))
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** Returns the newest crash from the last launch that the user has not dismissed yet. */
    suspend fun latestUnseen(context: Context): ClonedAppFailure? {
        val launch = lastLaunch(context) ?: return null
        val seen = seenUntilMs(context)
        val since = (launch.launchedAtMs - 5_000L).coerceAtLeast(0L)
        val failures = collect(context, sinceMs = since, maxEntries = 8)
        return latestUnseenFailure(failures, since, seen)
    }

    /**
     * Records an engine-side launch failure in the same local report store used for guest
     * crashes. This makes errors such as "could not open" copyable even when no guest stack
     * trace exists. Best effort only.
     */
    fun recordLaunchFailure(
        context: Context,
        packageName: String,
        label: String,
        message: String,
    ) {
        try {
            val ctx = context.applicationContext
            val launch = lastLaunch(ctx)
            val extra = ArrayList<String>()
            extra += "Host process: " + ctx.packageName
            extra += "Host version: " + hostVersion(ctx)
            extra += "Android: API " + Build.VERSION.SDK_INT + " (" + Build.VERSION.RELEASE + ")"
            extra += "Device: " + Build.MANUFACTURER + " " + Build.MODEL
            extra += "Guest label: " + label.ifBlank { packageName }
            if (launch != null && launch.packageName == packageName) {
                extra += "Recorded launch: " + launch.launchedAtMs
            }
            GuestCrashStore.writeLaunchFailure(
                ctx.filesDir,
                ctx.packageName + ":launcher",
                packageName,
                extra.toTypedArray(),
                "The cloned app could not be started",
                message.trim().ifEmpty { "No further details were reported by the engine." },
            )
        } catch (_: Throwable) {
            // Best effort only.
        }
    }

    private fun hostVersion(context: Context): String = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        "${info.versionName} (${info.versionCode})"
    } catch (_: Throwable) {
        "unknown"
    }

    /** Deletes locally stored cloned-app crash reports and resets the dismissed marker. */
    fun clearReports(context: Context) {
        try {
            val ctx = context.applicationContext
            GuestCrashStore.clear(ctx.filesDir)
            prefs(ctx).edit().remove(KEY_SEEN_UNTIL).apply()
        } catch (_: Throwable) {
        }
    }

    fun copyText(context: Context, label: String, text: String): Boolean = try {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (manager == null) {
            false
        } else {
            manager.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }
    } catch (_: Throwable) {
        false
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun collectBlocking(
        context: Context,
        sinceMs: Long,
        maxEntries: Int,
    ): List<ClonedAppFailure> {
        val filesDir = context.filesDir
        val launch = lastLaunch(context)

        val javaFailures = ArrayList<ClonedAppFailure>()
        for (entry in GuestCrashStore.list(filesDir)) {
            if (entry.timeMs < sinceMs) continue
            val recordedPackage = entry.packageName.takeIf { it.isNotBlank() }
            val launchMatches = launch != null && matchesClonedLaunch(entry.timeMs, launch)
            val guestPackage = recordedPackage ?: if (launchMatches) launch?.packageName else null
            val guestLabel = if (launchMatches && launch.packageName == guestPackage) {
                launch.label
            } else {
                null
            }
            // Prefer the host stub process name (`:p0`, ...) so Android's REASON_CRASH exit
            // record for the same process can be matched and folded into this richer report.
            val processName = crashReportHeader(entry.text, "Host process")
                ?: entry.processName.orEmpty()
            javaFailures += ClonedAppFailure(
                timeMs = entry.timeMs,
                kind = if (entry.isLaunchFailure) ClonedFailureKind.LAUNCH
                else ClonedFailureKind.JAVA_CRASH,
                processName = processName,
                guestPackage = guestPackage,
                guestLabel = guestLabel,
                headline = entry.headline(),
                details = entry.text,
            )
        }

        val exitFailures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            collectExitReasons(context, launch, sinceMs)
        } else {
            emptyList()
        }
        return mergeClonedFailures(javaFailures, exitFailures).take(maxEntries)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun collectExitReasons(
        context: Context,
        launch: ClonedLaunch?,
        sinceMs: Long,
    ): List<ClonedAppFailure> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return emptyList()
        val reasons: List<ApplicationExitInfo> = try {
            activityManager.getHistoricalProcessExitReasons(
                context.packageName,
                0,
                MAX_EXIT_REASONS,
            )
        } catch (_: Throwable) {
            return emptyList()
        }

        val stubPrefix = context.packageName + ":"
        val result = ArrayList<ClonedAppFailure>()
        for (info in reasons) {
            val processName = info.processName ?: continue
            // Include the `:x` engine process as well as guest stub processes (:p0...): an
            // engine crash can take a cloned app down and must not disappear from diagnostics.
            if (!processName.startsWith(stubPrefix)) continue
            val status = info.status
            if (!isFailureExitReason(info.reason, status)) continue
            val timeMs = info.timestamp
            if (timeMs < sinceMs) continue

            val kind = failureKindForExit(info.reason)
            val description = info.description?.trim().orEmpty().replace('\n', ' ')
            val headline = buildString {
                append(describeExit(info.reason, status))
                if (description.isNotEmpty()) {
                    append(" · ").append(description.take(160))
                }
            }
            val launchMatches = launch != null && matchesClonedLaunch(timeMs, launch)
            val trace = readTrace(info)
            val isEngineProcess = processName == context.packageName + ":x"
            val details = buildString {
                append("Process: ").append(processName)
                if (isEngineProcess) append(" (engine process)")
                append('\n')
                append("Exit reason: ").append(exitReasonLabel(info.reason))
                    .append(" (").append(info.reason).append(")\n")
                append("Status: ").append(status).append('\n')
                if (description.isNotEmpty()) append("Description: ").append(description).append('\n')
                append("Timestamp: ").append(timeMs).append('\n')
                if (trace.isNotEmpty()) {
                    append('\n').append(trace)
                } else {
                    append("\nAndroid did not provide a native tombstone or ANR trace for this process.\n")
                }
            }
            result += ClonedAppFailure(
                timeMs = timeMs,
                kind = kind,
                processName = processName,
                guestPackage = if (launchMatches) launch?.packageName else null,
                guestLabel = if (launchMatches) launch?.label else null,
                headline = headline,
                details = details,
            )
        }
        return result
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun readTrace(info: ApplicationExitInfo): String = try {
        info.traceInputStream?.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(4096)
            var remaining = MAX_TRACE_BYTES
            while (remaining > 0) {
                val read = input.read(chunk, 0, minOf(chunk.size, remaining))
                if (read <= 0) break
                buffer.write(chunk, 0, read)
                remaining -= read
            }
            val text = String(buffer.toByteArray(), StandardCharsets.UTF_8)
                .replace("\u0000", "")
                .trim()
            if (text.length > MAX_TRACE_CHARS) {
                text.take(MAX_TRACE_CHARS) + "\n… [trace truncated]"
            } else {
                text
            }
        }.orEmpty()
    } catch (_: Throwable) {
        ""
    }
}
