package io.github.maltsoup.calcvault.virtual

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** How a cloned app stopped. */
enum class ClonedFailureKind(val label: String) {
    JAVA_CRASH("Java crash"),
    NATIVE_CRASH("Native crash"),
    ANR("Not responding (ANR)"),
    EXIT("Process stopped"),
    LAUNCH("Launch failed"),
}

/**
 * One recorded failure of a cloned app, from the engine's uncaught-exception store or from
 * Android's process exit reasons. Pure data so formatting and matching can be tested on the JVM.
 */
data class ClonedAppFailure(
    val timeMs: Long,
    val kind: ClonedFailureKind,
    val processName: String,
    val guestPackage: String?,
    val guestLabel: String?,
    val headline: String,
    val details: String,
) {
    /** Human-readable app identifier for headings and notifications. */
    fun appLabel(): String = when {
        !guestLabel.isNullOrBlank() && !guestPackage.isNullOrBlank() -> "$guestLabel ($guestPackage)"
        !guestLabel.isNullOrBlank() -> guestLabel
        !guestPackage.isNullOrBlank() -> guestPackage
        processName.isNotBlank() -> processName
        else -> "Cloned app"
    }
}

/** The last cloned app the user opened, persisted so failures can be matched after unlocking. */
data class ClonedLaunch(
    val packageName: String,
    val label: String,
    val launchedAtMs: Long,
)

// Mirror android.app.ApplicationExitInfo constants (API 30+) without importing Android types,
// so the classification and formatting helpers stay testable on the JVM.
const val EXIT_REASON_UNKNOWN = 0
const val EXIT_REASON_EXIT_SELF = 1
const val EXIT_REASON_SIGNALED = 2
const val EXIT_REASON_LOW_MEMORY = 3
const val EXIT_REASON_CRASH = 4
const val EXIT_REASON_CRASH_NATIVE = 5
const val EXIT_REASON_ANR = 6
const val EXIT_REASON_INITIALIZATION_FAILURE = 7
const val EXIT_REASON_PERMISSION_CHANGE = 8
const val EXIT_REASON_EXCESSIVE_RESOURCE_USAGE = 9
const val EXIT_REASON_USER_REQUESTED = 10
const val EXIT_REASON_USER_STOPPED = 11
const val EXIT_REASON_DEPENDENCY_DIED = 12
const val EXIT_REASON_OTHER = 13
const val EXIT_REASON_FREEZER = 14
const val EXIT_REASON_PACKAGE_STATE_CHANGE = 15
const val EXIT_REASON_PACKAGE_UPDATED = 16

const val MAX_FAILURE_REPORT_CHARS = 64 * 1024
private const val DEDUPE_WINDOW_MS = 15_000L
private const val LAUNCH_MATCH_TOLERANCE_MS = 5_000L
private const val LAUNCH_MATCH_MAX_AGE_MS = 24 * 60 * 60 * 1000L

fun exitReasonLabel(reason: Int): String = when (reason) {
    EXIT_REASON_UNKNOWN -> "Unknown"
    EXIT_REASON_EXIT_SELF -> "Exited itself"
    EXIT_REASON_SIGNALED -> "Killed by signal"
    EXIT_REASON_LOW_MEMORY -> "Low memory"
    EXIT_REASON_CRASH -> "Java crash"
    EXIT_REASON_CRASH_NATIVE -> "Native crash"
    EXIT_REASON_ANR -> "Not responding (ANR)"
    EXIT_REASON_INITIALIZATION_FAILURE -> "Initialization failure"
    EXIT_REASON_PERMISSION_CHANGE -> "Permission change"
    EXIT_REASON_EXCESSIVE_RESOURCE_USAGE -> "Excessive resource usage"
    EXIT_REASON_USER_REQUESTED -> "Requested by user"
    EXIT_REASON_USER_STOPPED -> "Stopped by user"
    EXIT_REASON_DEPENDENCY_DIED -> "Dependency died"
    EXIT_REASON_OTHER -> "Other"
    EXIT_REASON_FREEZER -> "Frozen by system"
    EXIT_REASON_PACKAGE_STATE_CHANGE -> "Package state change"
    EXIT_REASON_PACKAGE_UPDATED -> "Package updated"
    else -> "Unknown ($reason)"
}

/**
 * True for exit reasons that mean the cloned app failed rather than being closed normally.
 *
 * Besides managed/native crashes, ANRs and initialization failures, modern Android can report an
 * abnormal native/React-Native style shutdown as SIGNALED, OTHER, UNKNOWN, DEPENDENCY_DIED or
 * EXCESSIVE_RESOURCE_USAGE. Apps that use their own crash handler sometimes call exit(1), so a
 * non-zero EXIT_SELF is also treated as a failure.
 *
 * Normal user/package/freezer stops are excluded, as are SIGKILL/SIGTERM signals and low-memory
 * kills: Android uses those for ordinary cached-process cleanup and task swipes, which would
 * otherwise raise false "cloned app stopped" notices long after the user closed a working app.
 */
fun isFailureExitReason(reason: Int, status: Int = 0): Boolean = when (reason) {
    EXIT_REASON_CRASH,
    EXIT_REASON_CRASH_NATIVE,
    EXIT_REASON_ANR,
    EXIT_REASON_INITIALIZATION_FAILURE,
    EXIT_REASON_EXCESSIVE_RESOURCE_USAGE,
    EXIT_REASON_DEPENDENCY_DIED,
    EXIT_REASON_UNKNOWN,
    EXIT_REASON_OTHER -> true
    EXIT_REASON_SIGNALED -> status != 0 && status != 9 && status != 15
    EXIT_REASON_EXIT_SELF -> status != 0
    else -> false
}

fun failureKindForExit(reason: Int): ClonedFailureKind = when (reason) {
    EXIT_REASON_CRASH -> ClonedFailureKind.JAVA_CRASH
    EXIT_REASON_CRASH_NATIVE -> ClonedFailureKind.NATIVE_CRASH
    EXIT_REASON_ANR -> ClonedFailureKind.ANR
    else -> ClonedFailureKind.EXIT
}

/** Short human-readable description of an Android process exit, including its signal if known. */
fun describeExit(reason: Int, status: Int): String = when (reason) {
    EXIT_REASON_CRASH -> if (status != 0) "Java crash (signal $status)" else "Java crash"
    EXIT_REASON_CRASH_NATIVE -> if (status != 0) "Native crash (signal $status)" else "Native crash"
    EXIT_REASON_ANR -> "Application not responding (ANR)"
    EXIT_REASON_INITIALIZATION_FAILURE -> "Process could not initialize"
    EXIT_REASON_SIGNALED -> if (status != 0) "Killed by signal $status" else "Killed by signal"
    EXIT_REASON_LOW_MEMORY -> "Stopped by low memory"
    EXIT_REASON_EXIT_SELF -> if (status != 0) "Exited with code $status" else "Exited itself"
    EXIT_REASON_DEPENDENCY_DIED -> "A dependency process died"
    EXIT_REASON_EXCESSIVE_RESOURCE_USAGE -> "Stopped for excessive resource usage"
    EXIT_REASON_OTHER -> "Stopped by the system (other reason)"
    EXIT_REASON_UNKNOWN -> "Stopped by the system (unknown reason)"
    else -> exitReasonLabel(reason)
}

/**
 * Combines Java crash reports from the engine with Android's process exit reasons. Android also
 * records a managed crash as REASON_CRASH, which duplicates the richer Java stack trace written
 * by the engine just before the process died, so those duplicates are dropped.
 */
fun mergeClonedFailures(
    javaFailures: List<ClonedAppFailure>,
    exitFailures: List<ClonedAppFailure>,
): List<ClonedAppFailure> {
    val keptExits = exitFailures.filter { exit ->
        val duplicate = exit.kind == ClonedFailureKind.JAVA_CRASH &&
            javaFailures.any { java ->
                java.kind == ClonedFailureKind.JAVA_CRASH &&
                    abs(java.timeMs - exit.timeMs) <= DEDUPE_WINDOW_MS &&
                    (java.processName.isBlank() || exit.processName.isBlank() ||
                        java.processName == exit.processName)
            }
        !duplicate
    }
    return (javaFailures + keptExits).sortedByDescending { it.timeMs }
}

/** Newest failure at or after [sinceMs] that the user has not already dismissed. */
fun latestUnseenFailure(
    failures: List<ClonedAppFailure>,
    sinceMs: Long,
    seenUntilMs: Long,
): ClonedAppFailure? = failures.firstOrNull { it.timeMs >= sinceMs && it.timeMs > seenUntilMs }

/** True when a failure timestamp falls inside the window of the given launch record. */
fun matchesClonedLaunch(timeMs: Long, launch: ClonedLaunch): Boolean =
    timeMs >= launch.launchedAtMs - LAUNCH_MATCH_TOLERANCE_MS &&
        timeMs <= launch.launchedAtMs + LAUNCH_MATCH_MAX_AGE_MS

fun formatFailureTime(
    timeMs: Long,
    locale: Locale = Locale.getDefault(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    if (timeMs <= 0L) return "unknown time"
    return DateTimeFormatter.ofPattern("MMM d, HH:mm:ss", locale)
        .format(Instant.ofEpochMilli(timeMs).atZone(zone))
}

fun formatReportTime(
    timeMs: Long,
    locale: Locale = Locale.getDefault(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    if (timeMs <= 0L) return "unknown time"
    return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", locale)
        .format(Instant.ofEpochMilli(timeMs).atZone(zone))
}

/** Formats failures into a plain-text report suitable for copying to the clipboard. */
fun buildFailureReport(
    failures: List<ClonedAppFailure>,
    generatedAtMs: Long = System.currentTimeMillis(),
    locale: Locale = Locale.getDefault(),
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val sb = StringBuilder()
    sb.append("CalcVault cloned-app diagnostics\n")
    sb.append("Generated: ").append(formatReportTime(generatedAtMs, locale, zone)).append('\n')
    sb.append("Entries: ").append(failures.size).append('\n')
    for ((index, failure) in failures.withIndex()) {
        val section = StringBuilder()
        section.append("\n=== #").append(index + 1).append(" · ").append(failure.kind.label)
            .append(" · ").append(failure.appLabel()).append(" ===\n")
        section.append("When: ").append(formatReportTime(failure.timeMs, locale, zone)).append('\n')
        if (failure.processName.isNotBlank()) {
            section.append("Process: ").append(failure.processName).append('\n')
        }
        if (!failure.guestPackage.isNullOrBlank()) {
            section.append("Guest package: ").append(failure.guestPackage).append('\n')
        }
        section.append("Summary: ").append(failure.headline).append('\n')
        val details = failure.details.trim()
        if (details.isNotEmpty()) {
            section.append("Details:\n").append(details).append('\n')
        }
        if (sb.length + section.length > MAX_FAILURE_REPORT_CHARS) {
            val remaining = MAX_FAILURE_REPORT_CHARS - sb.length
            if (remaining > 64) {
                sb.append(truncateReport(section.toString(), remaining))
            }
            break
        }
        sb.append(section)
    }
    return sb.toString()
}

private fun truncateReport(text: String, maxChars: Int): String {
    val marker = "\n… [report truncated]"
    if (text.length <= maxChars) return text
    if (maxChars <= marker.length) return text.take(maxChars.coerceAtLeast(0))
    return text.take(maxChars - marker.length) + marker
}

/**
 * Reads a single-line value from the header of a stored crash report (`Key: value` lines before
 * the `---` separator). Returns null when the header or key is absent or blank.
 */
fun crashReportHeader(text: String, key: String): String? {
    val header = text.substringBefore("\n---\n")
    for (line in header.lineSequence()) {
        val colon = line.indexOf(':')
        if (colon <= 0) continue
        if (line.substring(0, colon).trim() == key) {
            return line.substring(colon + 1).trim().ifEmpty { null }
        }
    }
    return null
}

/** Serialises the last-launch record to a tiny three-line text file. */
fun encodeClonedLaunch(launch: ClonedLaunch): String =
    "${launch.launchedAtMs}\n${sanitizeLine(launch.packageName)}\n${sanitizeLine(launch.label)}\n"

fun decodeClonedLaunch(text: String?): ClonedLaunch? {
    if (text.isNullOrBlank()) return null
    val lines = text.split('\n')
    if (lines.size < 2) return null
    val time = lines[0].trim().toLongOrNull() ?: return null
    if (time <= 0L) return null
    val packageName = sanitizeLine(lines[1])
    if (packageName.isEmpty()) return null
    val label = sanitizeLine(lines.getOrNull(2).orEmpty()).ifEmpty { packageName }
    return ClonedLaunch(packageName, label, time)
}

private fun sanitizeLine(value: String): String =
    value.replace('\n', ' ').replace('\r', ' ').trim()
