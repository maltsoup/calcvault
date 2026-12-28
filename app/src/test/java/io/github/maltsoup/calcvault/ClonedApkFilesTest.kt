package io.github.maltsoup.calcvault

import com.lody.virtual.helper.utils.ClonedApkFiles
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** JVM tests for read-only cloned-APK storage (Android 14+ writable-dex restriction). */
class ClonedApkFilesTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun ensureReadOnlyStripsWriteAccessAndIsIdempotent() {
        val apk = temp.newFile("base.apk")
        val bytes = "fake-apk-payload".toByteArray()
        apk.writeBytes(bytes)
        assertTrue(apk.canWrite())
        assertTrue(ClonedApkFiles.ensureReadOnly(apk))
        assertFalse(apk.canWrite())
        assertArrayEquals(bytes, apk.readBytes())
        assertTrue(ClonedApkFiles.ensureReadOnly(apk))
        assertFalse(apk.canWrite())
    }

    @Test
    fun ensureReadOnlyRejectsMissingFilesAndDirectories() {
        assertFalse(ClonedApkFiles.ensureReadOnly(File(temp.root, "missing.apk")))
        assertFalse(ClonedApkFiles.ensureReadOnly(temp.newFolder("dir.apk")))
        assertFalse(ClonedApkFiles.ensureReadOnly(null))
    }

    @Test
    fun copyToReadOnlyTempCopiesBytesAndLeavesReadOnlyFile() {
        val source = temp.newFile("source.apk").apply { writeBytes(ByteArray(200_000) { it.toByte() }) }
        val appDir = temp.newFolder("app")
        val dest = File(appDir, "base.apk")
        val staged = ClonedApkFiles.copyToReadOnlyTemp(source, dest)
        assertTrue(staged.isFile)
        assertEquals(appDir, staged.parentFile)
        assertTrue(staged.name.startsWith(ClonedApkFiles.TEMP_PREFIX))
        assertTrue(staged.name.endsWith(ClonedApkFiles.TEMP_SUFFIX))
        assertFalse(staged.canWrite())
        assertArrayEquals(source.readBytes(), staged.readBytes())
        assertFalse(dest.exists())
    }

    @Test
    fun replaceOverwritesExistingReadOnlyApkAndKeepsNewContentReadOnly() {
        val appDir = temp.newFolder("app")
        val dest = File(appDir, "base.apk")
        val first = temp.newFile("first.apk").apply { writeBytes("old-version".toByteArray()) }
        val firstStage = ClonedApkFiles.copyToReadOnlyTemp(first, dest)
        ClonedApkFiles.replace(firstStage, dest)
        assertTrue(dest.isFile)
        assertFalse(dest.canWrite())
        assertEquals("old-version", dest.readText())

        val second = temp.newFile("second.apk").apply { writeBytes("new-version".toByteArray()) }
        val secondStage = ClonedApkFiles.copyToReadOnlyTemp(second, dest)
        ClonedApkFiles.replace(secondStage, dest)

        assertTrue(dest.isFile)
        assertFalse(dest.canWrite())
        assertEquals("new-version", dest.readText())
        assertFalse(secondStage.exists())
        val leftovers = appDir.listFiles()!!.filter {
            it.name.startsWith(ClonedApkFiles.TEMP_PREFIX) && it.name.endsWith(ClonedApkFiles.TEMP_SUFFIX)
        }
        assertTrue("staging files left behind: $leftovers", leftovers.isEmpty())
    }

    @Test
    fun hardenCodePathsSecuresBaseAndAllSplits() {
        val base = temp.newFile("base.apk").apply { writeText("base") }
        val split1 = temp.newFile("config.arm64_v8a.apk").apply { writeText("split1") }
        val split2 = temp.newFile("config.xxhdpi.apk").apply { writeText("split2") }
        assertTrue(ClonedApkFiles.hardenCodePaths(
            base.absolutePath,
            arrayOf(split1.absolutePath, null, "", split2.absolutePath)
        ))
        assertFalse(base.canWrite())
        assertFalse(split1.canWrite())
        assertFalse(split2.canWrite())
        assertEquals("base", base.readText())
        assertEquals("split1", split1.readText())
        assertEquals("split2", split2.readText())
    }

    @Test
    fun hardenCodePathsReportsMissingFiles() {
        val base = temp.newFile("base.apk").apply { writeText("base") }
        assertFalse(ClonedApkFiles.hardenCodePaths(
            base.absolutePath,
            arrayOf(File(temp.root, "missing-split.apk").absolutePath)
        ))
        assertFalse(base.canWrite())
        assertFalse(ClonedApkFiles.hardenCodePaths(null, null))
        assertFalse(ClonedApkFiles.hardenCodePaths(File(temp.root, "missing.apk").absolutePath, null))
        val single = temp.newFile("single.apk")
        assertTrue(ClonedApkFiles.hardenCodePaths(single.absolutePath, null))
        assertFalse(single.canWrite())
    }

    @Test
    fun copyToReadOnlyTempRejectsMissingSourceWithoutLeftovers() {
        val appDir = temp.newFolder("app")
        val dest = File(appDir, "base.apk")
        try {
            ClonedApkFiles.copyToReadOnlyTemp(File(appDir, "missing.apk"), dest)
            fail("expected IOException for missing source")
        } catch (expected: IOException) {
            assertNotNull(expected.message)
        }
        assertTrue(appDir.listFiles()!!.isEmpty())
    }

    @Test
    fun replaceRejectsMissingStagedFile() {
        val dest = temp.newFile("base.apk")
        try {
            ClonedApkFiles.replace(File(temp.root, "missing.tmp"), dest)
            fail("expected IOException for missing staged file")
        } catch (expected: IOException) {
            assertNotNull(expected.message)
        }
    }
}
