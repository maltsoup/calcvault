package io.github.maltsoup.calcvault

import com.lody.virtual.helper.utils.LaunchDiagnostics
import com.lody.virtual.helper.utils.SharedLibraries
import com.lody.virtual.server.pm.parser.SplitApkMetadata
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for launch diagnostics, task-id fallbacks and split metadata normalization. */
class LaunchDiagnosticsTest {

    @Test
    fun prepareFailureNamesStepAndExceptionType() {
        val failure = LaunchDiagnostics.formatPrepareFailure(
            "register activity",
            NullPointerException("token was null")
        )
        assertEquals(
            "The cloned app could not be prepared at step 'register activity': " +
                "NullPointerException: token was null",
            failure
        )
    }

    @Test
    fun prepareFailureFallsBackToNestedCauseMessage() {
        val wrapped = IllegalStateException(IllegalArgumentException("split metadata is missing"))
        val failure = LaunchDiagnostics.formatPrepareFailure("bind guest application", wrapped)
        assertTrue(failure.contains("step 'bind guest application'"))
        assertTrue(failure.contains("IllegalStateException"))
        assertTrue(failure.contains("split metadata is missing"))
    }

    @Test
    fun failureStringsAreSingleLineAndBounded() {
        val longMessage = "line one\nline two\t" + "x".repeat(1000)
        val failure = LaunchDiagnostics.formatPrepareFailure("apply launch record", RuntimeException(longMessage))
        assertFalse(failure.contains("\n"))
        assertFalse(failure.contains("\t"))
        assertTrue(failure.length <= 260)
        assertTrue(failure.endsWith("..."))
    }

    @Test
    fun unknownStepAndNullThrowableAreSafe() {
        assertEquals(
            "The cloned app could not be prepared at step 'unknown step': Unknown error",
            LaunchDiagnostics.formatPrepareFailure("  ", null)
        )
        assertEquals("The cloned app crashed while opening: Unknown error", LaunchDiagnostics.formatOpenFailure(null))
    }

    @Test
    fun taskIdFallbackMatchesFrameworkWhenTokenIsUnknown() {
        assertEquals(-1, LaunchDiagnostics.resolveTaskId(null))
        assertEquals(42, LaunchDiagnostics.resolveTaskId(42))
    }

    @Test
    fun taskAffinityNeverDereferencesMissingApplicationInfo() {
        assertEquals("activity", LaunchDiagnostics.resolveTaskAffinity("activity", "app", "pkg"))
        assertEquals("app", LaunchDiagnostics.resolveTaskAffinity(null, "app", "pkg"))
        assertEquals("pkg", LaunchDiagnostics.resolveTaskAffinity(null, null, "pkg"))
        assertEquals("", LaunchDiagnostics.resolveTaskAffinity(null, null, null))
    }

    @Test
    fun sharedLibrariesAreAppendedOnce() {
        assertArrayEquals(arrayOf("a.jar"), SharedLibraries.appendIfMissing(null, "a.jar"))
        val existing = arrayOf("a.jar")
        assertArrayEquals(existing, SharedLibraries.appendIfMissing(existing, "a.jar"))
        assertArrayEquals(
            arrayOf("a.jar", "b.jar"),
            SharedLibraries.appendIfMissing(existing, "b.jar")
        )
        assertArrayEquals(existing, SharedLibraries.appendIfMissing(existing, ""))
    }

    @Test
    fun monolithicPackagesPassSplitValidation() {
        assertNull(SplitApkMetadata.validateForInstall(null, null))
        assertNull(SplitApkMetadata.validateForInstall(emptyArray(), emptyArray()))
    }

    @Test
    fun inconsistentSplitMetadataIsRejectedBeforeInstall() {
        assertNotNull(SplitApkMetadata.validateForInstall(arrayOf("config.arm64"), null))
        assertNotNull(SplitApkMetadata.validateForInstall(null, arrayOf("/tmp/a.apk")))
        assertNotNull(SplitApkMetadata.validateForInstall(arrayOf("a", "b"), arrayOf("/tmp/a.apk")))
        assertNotNull(SplitApkMetadata.validateForInstall(arrayOf(""), arrayOf("/tmp/a.apk")))
        assertNotNull(SplitApkMetadata.validateForInstall(arrayOf("base"), arrayOf("/tmp/a.apk")))
        assertNotNull(SplitApkMetadata.validateForInstall(arrayOf("../evil"), arrayOf("/tmp/a.apk")))
        assertNotNull(SplitApkMetadata.validateForInstall(arrayOf("a/b"), arrayOf("/tmp/a.apk")))
        assertNotNull(SplitApkMetadata.validateForInstall(arrayOf("a", "a"), arrayOf("/tmp/a.apk", "/tmp/b.apk")))
        assertNotNull(SplitApkMetadata.validateForInstall(arrayOf("a"), arrayOf("")))
        assertNull(
            SplitApkMetadata.validateForInstall(
                arrayOf("config.arm64_v8a", "config.en"),
                arrayOf("/tmp/split_config.arm64_v8a.apk", "/tmp/split_config.en.apk")
            )
        )
    }

    @Test
    fun normalizeDropsPartialSplitMetadataToBaseOnly() {
        val normalized = SplitApkMetadata.normalize(
            arrayOf("config.arm64_v8a"),
            null,
            null,
            true,
            false
        )
        assertFalse(normalized.hasSplits())
        assertNull(normalized.splitNames)
        assertNull(normalized.splitSourceDirs)
        assertNull(normalized.splitClassLoaderNames)
        assertFalse(normalized.isolatedSplitLoadingAllowed)
        assertNotNull(normalized.problem)
    }

    @Test
    fun normalizeKeepsConsistentSplitsWithoutIsolatedLoading() {
        val names = arrayOf("config.arm64_v8a", "config.en")
        val paths = arrayOf("/data/app/base.apk!split_config.arm64_v8a.apk", "/data/app/split_config.en.apk")
        val normalized = SplitApkMetadata.normalize(
            names,
            paths,
            arrayOf("", null),
            true,
            true
        )
        assertTrue(normalized.hasSplits())
        assertArrayEquals(names, normalized.splitNames)
        assertArrayEquals(paths, normalized.splitSourceDirs)
        assertNull(normalized.splitClassLoaderNames)
        assertFalse(normalized.isolatedSplitLoadingAllowed)
        assertNull(normalized.problem)
    }

    @Test
    fun normalizeEnablesIsolatedLoadingOnlyWithCompleteMetadata() {
        val names = arrayOf("config.arm64_v8a", "config.en")
        val paths = arrayOf("/p/arm64.apk", "/p/en.apk")
        val loaders = arrayOf("split_0", "split_1")
        val normalized = SplitApkMetadata.normalize(
            names, paths, loaders, true, true
        )
        assertTrue(normalized.isolatedSplitLoadingAllowed)
        assertArrayEquals(loaders, normalized.splitClassLoaderNames)
        // Arrays must be copies so callers cannot mutate package cache state afterwards.
        names[0] = "mutated"
        assertEquals("config.arm64_v8a", normalized.splitNames!![0])
    }

    @Test
    fun normalizeDisablesIsolatedLoadingForUnsortedSplits() {
        val normalized = SplitApkMetadata.normalize(
            arrayOf("config.xxhdpi", "config.arm64_v8a"),
            arrayOf("/p/dpi.apk", "/p/abi.apk"),
            arrayOf("split_0", "split_1"),
            true,
            true
        )
        assertTrue(normalized.hasSplits())
        assertFalse(normalized.isolatedSplitLoadingAllowed)
        assertNull(normalized.problem)
    }
}
