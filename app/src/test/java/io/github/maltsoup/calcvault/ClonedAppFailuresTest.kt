package io.github.maltsoup.calcvault

import io.github.maltsoup.calcvault.virtual.ClonedAppFailure
import io.github.maltsoup.calcvault.virtual.ClonedFailureKind
import io.github.maltsoup.calcvault.virtual.ClonedLaunch
import io.github.maltsoup.calcvault.virtual.MAX_FAILURE_REPORT_CHARS
import io.github.maltsoup.calcvault.virtual.buildFailureReport
import io.github.maltsoup.calcvault.virtual.decodeClonedLaunch
import io.github.maltsoup.calcvault.virtual.describeExit
import io.github.maltsoup.calcvault.virtual.encodeClonedLaunch
import io.github.maltsoup.calcvault.virtual.exitReasonLabel
import io.github.maltsoup.calcvault.virtual.failureKindForExit
import io.github.maltsoup.calcvault.virtual.formatFailureTime
import io.github.maltsoup.calcvault.virtual.formatReportTime
import io.github.maltsoup.calcvault.virtual.isFailureExitReason
import io.github.maltsoup.calcvault.virtual.latestUnseenFailure
import io.github.maltsoup.calcvault.virtual.matchesClonedLaunch
import io.github.maltsoup.calcvault.virtual.mergeClonedFailures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

/** JVM tests for cloned-app failure classification, merging and report formatting. */
class ClonedAppFailuresTest {

    private val sampleTime = Instant.parse("2026-12-27T19:15:03Z").toEpochMilli()

    private fun failure(
        timeMs: Long = sampleTime,
        kind: ClonedFailureKind = ClonedFailureKind.JAVA_CRASH,
        processName: String = "io.github.maltsoup.calcvault:p0",
        guestPackage: String? = "com.discord",
        guestLabel: String? = "Discord",
        headline: String = "java.lang.RuntimeException: boom",
        details: String = "java.lang.RuntimeException: boom\n\tat com.discord.Main.run(Main.java:1)",
    ) = ClonedAppFailure(timeMs, kind, processName, guestPackage, guestLabel, headline, details)

    @Test
    fun exitReasonsAreClassified() {
        assertEquals("Unknown", exitReasonLabel(0))
        assertEquals("Exited itself", exitReasonLabel(1))
        assertEquals("Java crash", exitReasonLabel(4))
        assertEquals("Native crash", exitReasonLabel(5))
        assertEquals("Not responding (ANR)", exitReasonLabel(6))
        assertEquals("Initialization failure", exitReasonLabel(7))
        assertEquals("Package updated", exitReasonLabel(16))
        assertEquals("Unknown (99)", exitReasonLabel(99))

        for (reason in listOf(0, 4, 5, 6, 7, 9, 12, 13)) {
            assertTrue("reason $reason should be a failure", isFailureExitReason(reason))
        }
        // Fatal signals (for example SIGSEGV/SIGABRT) are failures; SIGKILL and SIGTERM are
        // ordinary external/cached-process cleanup and must not raise notices.
        assertTrue(isFailureExitReason(2, 6))
        assertTrue(isFailureExitReason(2, 11))
        assertFalse(isFailureExitReason(2, 0))
        assertFalse(isFailureExitReason(2, 9))
        assertFalse(isFailureExitReason(2, 15))
        // Low-memory kills and normal system/user stops are not shown as crashes.
        for (reason in listOf(3, 8, 10, 11, 14, 15, 16, 99)) {
            assertFalse("reason $reason should not be a failure", isFailureExitReason(reason))
        }
        // EXIT_SELF with status 0 is a normal shutdown; non-zero exit codes are failures.
        assertFalse(isFailureExitReason(1, 0))
        assertTrue(isFailureExitReason(1, 1))
        assertTrue(isFailureExitReason(1, 137))

        assertEquals(ClonedFailureKind.JAVA_CRASH, failureKindForExit(4))
        assertEquals(ClonedFailureKind.NATIVE_CRASH, failureKindForExit(5))
        assertEquals(ClonedFailureKind.ANR, failureKindForExit(6))
        assertEquals(ClonedFailureKind.EXIT, failureKindForExit(7))
        assertEquals(ClonedFailureKind.EXIT, failureKindForExit(13))

        assertEquals("Java crash (signal 6)", describeExit(4, 6))
        assertEquals("Java crash", describeExit(4, 0))
        assertEquals("Native crash (signal 11)", describeExit(5, 11))
        assertEquals("Native crash", describeExit(5, 0))
        assertEquals("Application not responding (ANR)", describeExit(6, 0))
        assertEquals("Process could not initialize", describeExit(7, 0))
        assertEquals("Killed by signal 9", describeExit(2, 9))
        assertEquals("Stopped by low memory", describeExit(3, 0))
        assertEquals("Exited with code 1", describeExit(1, 1))
        assertEquals("Exited itself", describeExit(1, 0))
        assertEquals("Stopped by the system (other reason)", describeExit(13, 0))
        assertEquals("Stopped by the system (unknown reason)", describeExit(0, 0))
        assertEquals("Launch failed", ClonedFailureKind.LAUNCH.label)
    }

    @Test
    fun mergeDropsDuplicateJavaCrashExitReasons() {
        val javaCrash = failure(timeMs = 10_000L, kind = ClonedFailureKind.JAVA_CRASH)
        val duplicateExit = failure(timeMs = 12_000L, kind = ClonedFailureKind.JAVA_CRASH)
        val nativeCrash = failure(timeMs = 9_000L, kind = ClonedFailureKind.NATIVE_CRASH)
        val anr = failure(timeMs = 11_000L, kind = ClonedFailureKind.ANR)
        val lateExit = failure(timeMs = 40_000L, kind = ClonedFailureKind.JAVA_CRASH)
        val otherProcess = failure(
            timeMs = 11_500L,
            kind = ClonedFailureKind.JAVA_CRASH,
            processName = "io.github.maltsoup.calcvault:p1",
        )

        val merged = mergeClonedFailures(
            javaFailures = listOf(javaCrash),
            exitFailures = listOf(duplicateExit, nativeCrash, anr, lateExit, otherProcess),
        )

        // duplicateExit matches javaCrash by kind, process and time and is dropped.
        assertFalse(merged.contains(duplicateExit))
        assertTrue(merged.contains(javaCrash))
        assertTrue(merged.contains(nativeCrash))
        assertTrue(merged.contains(anr))
        assertTrue(merged.contains(lateExit))
        assertTrue(merged.contains(otherProcess))
        assertEquals(listOf(40_000L, 11_500L, 11_000L, 10_000L, 9_000L), merged.map { it.timeMs })
    }

    @Test
    fun latestUnseenRespectsSinceAndSeenTimestamps() {
        val failures = listOf(failure(timeMs = 5_000L), failure(timeMs = 3_000L))
        assertEquals(5_000L, latestUnseenFailure(failures, sinceMs = 2_000L, seenUntilMs = 3_000L)!!.timeMs)
        assertNull(latestUnseenFailure(failures, sinceMs = 2_000L, seenUntilMs = 5_000L))
        assertNull(latestUnseenFailure(failures, sinceMs = 6_000L, seenUntilMs = 0L))
        assertNull(latestUnseenFailure(emptyList(), sinceMs = 0L, seenUntilMs = 0L))
    }

    @Test
    fun launchMatchingWindow() {
        val launch = ClonedLaunch("com.discord", "Discord", 1_000_000L)
        assertTrue(matchesClonedLaunch(999_000L, launch))
        assertFalse(matchesClonedLaunch(900_000L, launch))
        assertTrue(matchesClonedLaunch(1_000_000L, launch))
        assertTrue(matchesClonedLaunch(1_000_000L + 60 * 60 * 1000L, launch))
        assertFalse(matchesClonedLaunch(1_000_000L + 25 * 60 * 60 * 1000L, launch))
    }

    @Test
    fun launchRecordRoundTripsAndSanitizes() {
        val encoded = encodeClonedLaunch(ClonedLaunch("com.discord", "Discord\nBeta", 123456L))
        assertEquals("123456\ncom.discord\nDiscord Beta\n", encoded)
        val decoded = decodeClonedLaunch(encoded)
        assertNotNull(decoded)
        assertEquals("com.discord", decoded!!.packageName)
        assertEquals("Discord Beta", decoded.label)
        assertEquals(123456L, decoded.launchedAtMs)

        val noLabel = decodeClonedLaunch("42\ncom.example\n\n")
        assertEquals("com.example", noLabel!!.label)
        assertNull(decodeClonedLaunch(null))
        assertNull(decodeClonedLaunch(""))
        assertNull(decodeClonedLaunch("42"))
        assertNull(decodeClonedLaunch("not-a-time\ncom.example\nApp\n"))
        assertNull(decodeClonedLaunch("0\ncom.example\nApp\n"))
        assertNull(decodeClonedLaunch("42\n\nApp\n"))
    }

    @Test
    fun appLabelFallsBackFromLabelToPackageToProcess() {
        assertEquals(
            "Discord (com.discord)",
            failure(guestLabel = "Discord", guestPackage = "com.discord").appLabel(),
        )
        assertEquals("com.discord", failure(guestLabel = null, guestPackage = "com.discord").appLabel())
        assertEquals(
            "io.github.maltsoup.calcvault:p0",
            failure(guestLabel = "", guestPackage = null).appLabel(),
        )
        assertEquals("Cloned app", failure(guestLabel = null, guestPackage = null, processName = "").appLabel())
    }

    @Test
    fun timestampsFormatWithLocaleAndZone() {
        assertEquals("Dec 27, 19:15:03", formatFailureTime(sampleTime, Locale.US, ZoneOffset.UTC))
        assertEquals("2026-12-27 19:15:03", formatReportTime(sampleTime, Locale.US, ZoneOffset.UTC))
        assertEquals("unknown time", formatFailureTime(0L, Locale.US, ZoneOffset.UTC))
        assertEquals("unknown time", formatReportTime(-5L, Locale.US, ZoneOffset.UTC))
    }

    @Test
    fun reportIncludesHeaderSectionsAndDetails() {
        val first = failure(kind = ClonedFailureKind.JAVA_CRASH, headline = "java.lang.IllegalStateException: boom")
        val second = failure(
            timeMs = sampleTime - 60_000L,
            kind = ClonedFailureKind.NATIVE_CRASH,
            guestPackage = null,
            guestLabel = null,
            headline = "Native crash (signal 11)",
            details = "backtrace:\n  #00 pc 0001 libapp.so",
        )
        val report = buildFailureReport(
            failures = listOf(first, second),
            generatedAtMs = sampleTime,
            locale = Locale.US,
            zone = ZoneOffset.UTC,
        )
        assertTrue(report.startsWith("CalcVault cloned-app diagnostics\n"))
        assertTrue(report.contains("Generated: 2026-12-27 19:15:03\n"))
        assertTrue(report.contains("Entries: 2\n"))
        assertTrue(report.contains("=== #1 · Java crash · Discord (com.discord) ===\n"))
        assertTrue(report.contains("When: 2026-12-27 19:15:03\n"))
        assertTrue(report.contains("Process: io.github.maltsoup.calcvault:p0\n"))
        assertTrue(report.contains("Guest package: com.discord\n"))
        assertTrue(report.contains("Summary: java.lang.IllegalStateException: boom\n"))
        assertTrue(report.contains("Details:\n"))
        assertTrue(report.contains("=== #2 · Native crash · io.github.maltsoup.calcvault:p0 ===\n"))
        assertTrue(report.contains("When: 2026-12-27 19:14:03\n"))
        assertTrue(report.contains("backtrace:\n  #00 pc 0001 libapp.so"))
    }

    @Test
    fun reportIsBoundedForHugeDetails() {
        val huge = failure(details = "d".repeat(200_000))
        val report = buildFailureReport(
            failures = listOf(huge, failure(timeMs = sampleTime - 1_000L)),
            generatedAtMs = sampleTime,
            locale = Locale.US,
            zone = ZoneOffset.UTC,
        )
        assertTrue(report.length <= MAX_FAILURE_REPORT_CHARS)
        assertTrue(report.contains("… [report truncated]"))
        assertTrue(report.contains("=== #1 · Java crash · Discord (com.discord) ==="))

        val emptyReport = buildFailureReport(
            failures = emptyList(),
            generatedAtMs = sampleTime,
            locale = Locale.US,
            zone = ZoneOffset.UTC,
        )
        assertTrue(emptyReport.contains("Entries: 0\n"))
        assertFalse(emptyReport.contains("=== #1"))
    }
}
