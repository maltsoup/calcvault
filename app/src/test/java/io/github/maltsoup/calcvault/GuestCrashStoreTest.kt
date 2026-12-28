package io.github.maltsoup.calcvault

import com.lody.virtual.helper.crash.GuestCrashStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** JVM tests for the engine-side cloned-app crash report store. */
class GuestCrashStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val filesDir get() = temp.root

    @Test
    fun writeAndListRoundTrip() {
        val file = GuestCrashStore.writeAt(
            filesDir,
            1_700_000_000_000L,
            "io.github.maltsoup.calcvault:p0",
            "com.example.app",
            "main",
            arrayOf("Device: Test", "Android: API 35 (15)"),
            IllegalStateException("boom"),
        )
        assertNotNull(file)
        assertTrue(file!!.isFile)
        assertEquals(GuestCrashStore.DIRECTORY_NAME, file.parentFile!!.name)

        val entries = GuestCrashStore.list(filesDir)
        assertEquals(1, entries.size)
        val entry = entries[0]
        assertEquals(1_700_000_000_000L, entry.timeMs)
        assertEquals("io.github.maltsoup.calcvault:p0", entry.processName)
        assertEquals("com.example.app", entry.packageName)
        assertEquals("main", entry.threadName)
        assertEquals("com.example.app", entry.guestLabel())
        assertTrue(entry.headline(), entry.headline().startsWith("java.lang.IllegalStateException: boom"))
        assertTrue(entry.tracePart().contains("IllegalStateException"))
        assertTrue(entry.tracePart().contains("\tat "))
        assertTrue(entry.text.contains("Device: Test"))
        assertTrue(entry.text.contains("Android: API 35 (15)"))
        assertTrue(entry.text.contains("Guest package: com.example.app"))
    }

    @Test
    fun newestFirstAndOldReportsArePruned() {
        val base = 1_700_000_000_000L
        for (i in 0 until GuestCrashStore.MAX_STORED_FILES + 3) {
            GuestCrashStore.writeAt(
                filesDir,
                base + i * 1_000L,
                "proc",
                "pkg$i",
                "main",
                null,
                RuntimeException("crash $i"),
            )
        }
        val entries = GuestCrashStore.list(filesDir)
        assertEquals(GuestCrashStore.MAX_STORED_FILES, entries.size)
        // Newest first, oldest pruned.
        assertEquals(base + 10_000L, entries.first().timeMs)
        assertEquals("pkg10", entries.first().packageName)
        assertEquals(base + 3_000L, entries.last().timeMs)
        assertEquals("pkg3", entries.last().packageName)
    }

    @Test
    fun latestFiltersBySinceAndPackage() {
        GuestCrashStore.writeAt(filesDir, 1_000L, "proc", "com.a", "main", null, RuntimeException("a1"))
        GuestCrashStore.writeAt(filesDir, 2_000L, "proc", "com.b", "main", null, RuntimeException("b1"))
        GuestCrashStore.writeAt(filesDir, 3_000L, "proc", "com.a", "main", null, RuntimeException("a2"))

        assertEquals(3_000L, GuestCrashStore.latest(filesDir, 0L, "com.a")!!.timeMs)
        assertEquals(2_000L, GuestCrashStore.latest(filesDir, 0L, "com.b")!!.timeMs)
        assertNull(GuestCrashStore.latest(filesDir, 3_001L, "com.a"))
        assertNull(GuestCrashStore.latest(filesDir, 0L, "com.none"))
        assertEquals(3_000L, GuestCrashStore.latest(filesDir, 0L, "")!!.timeMs)
        assertEquals(3_000L, GuestCrashStore.latest(filesDir, 0L, null)!!.timeMs)
        assertEquals(2_000L, GuestCrashStore.latest(filesDir, 2_000L, "com.b")!!.timeMs)
    }

    @Test
    fun clearRemovesReportsOnly() {
        GuestCrashStore.writeAt(filesDir, 1_000L, "proc", "com.a", "main", null, RuntimeException("a"))
        GuestCrashStore.writeAt(filesDir, 2_000L, "proc", "com.a", "main", null, RuntimeException("b"))
        val other = java.io.File(GuestCrashStore.directory(filesDir), "notes.txt")
        other.writeText("keep me")
        assertEquals(2, GuestCrashStore.clear(filesDir))
        assertTrue(GuestCrashStore.list(filesDir).isEmpty())
        assertTrue(other.isFile)
        assertEquals(0, GuestCrashStore.clear(filesDir))
    }

    @Test
    fun listIgnoresForeignAndMalformedNames() {
        val dir = GuestCrashStore.directory(filesDir)!!
        dir.mkdirs()
        java.io.File(dir, "other.txt").writeText("Time: 5\n---\nboom\n")
        java.io.File(dir, "crash-notanumber.txt").writeText("RuntimeException: x\n")
        val entries = GuestCrashStore.list(filesDir)
        // Files with the crash prefix and suffix are still parsed; timestamp falls back to mtime.
        assertEquals(1, entries.size)
        assertTrue(entries[0].headline().contains("RuntimeException: x"))
        assertFalse(entries[0].file.name == "other.txt")
    }

    @Test
    fun formatSanitizesHeaderValuesAndBoundsOutput() {
        val error = RuntimeException("x".repeat(200_000))
        val text = GuestCrashStore.format(
            123_456L,
            "proc\nname",
            "pkg\r\nvalue",
            "thread\nname",
            arrayOf("Device: A\nInjected: B", ""),
            error,
        )
        assertTrue(text.length <= GuestCrashStore.MAX_REPORT_CHARS)
        assertTrue(text.endsWith("… [truncated]"))
        assertTrue(text.contains("Process: proc name\n"))
        assertTrue(text.contains("Guest package: pkg  value\n"))
        assertTrue(text.contains("Thread: thread name\n"))
        assertTrue(text.contains("Device: A Injected: B\n"))
        assertTrue(text.contains("When: 1970-01-01T00:02:03.456Z"))
        assertTrue(text.contains("Time: 123456\n"))
    }

    @Test
    fun missingInputsAreHandledSafely() {
        assertNull(GuestCrashStore.writeAt(null, 1L, "p", "pkg", "t", null, RuntimeException()))
        assertNull(GuestCrashStore.writeAt(filesDir, 1L, "p", "pkg", "t", null, null))
        assertTrue(GuestCrashStore.list(temp.root.resolve("missing")).isEmpty())
        assertEquals(0, GuestCrashStore.clear(null))
    }
}
