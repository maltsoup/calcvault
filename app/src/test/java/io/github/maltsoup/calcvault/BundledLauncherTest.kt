package io.github.maltsoup.calcvault

import io.github.maltsoup.calcvault.vault.VaultTarget
import io.github.maltsoup.calcvault.virtual.VirtualSpace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Guards the v1.1.9 bundled-launcher integration:
 *  - the official Lawnchair APK asset is unmodified and pinned by SHA-256,
 *  - every synthetic vault shortcut trampoline is private/invisible and matches a [VaultTarget],
 *  - the bundled version metadata and manifest stay in sync with the runtime code.
 */
class BundledLauncherTest {

    private val appDir: File by lazy {
        listOf(File("."), File("app")).first { File(it, "src/main/AndroidManifest.xml").isFile }
    }

    private val manifest: Element by lazy {
        DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(File(appDir, "src/main/AndroidManifest.xml"))
            .documentElement
    }

    private fun application(): Element {
        val nodes = manifest.getElementsByTagName("application")
        assertEquals(1, nodes.length)
        return nodes.item(0) as Element
    }

    private fun activities(): List<Element> {
        val result = ArrayList<Element>()
        val children = application().childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            if (node.tagName == "activity") result += node
        }
        return result
    }

    private fun metaDataValue(activity: Element, name: String): String? {
        val children = activity.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            if (node.tagName == "meta-data" &&
                node.getAttribute("android:name") == name
            ) {
                return node.getAttribute("android:value")
            }
        }
        return null
    }

    private fun hasIntentFilter(activity: Element): Boolean {
        val children = activity.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            if (node.tagName == "intent-filter") return true
        }
        return false
    }

    @Test
    fun officialLawnchairAssetIsPinnedAndValid() {
        val assets = File(appDir, "src/main/assets")
        val apk = File(assets, "lawnchair-v15.apk")
        assertTrue("Missing bundled Lawnchair APK asset", apk.isFile)
        assertEquals(17_314_003L, apk.length())
        assertEquals(
            "d4200d0985169fd79ba1bd225d653f2a2fe7b50aa07cb0d05ca64c7623f86059",
            VirtualSpace.BUNDLED_HOME_SHA256,
        )
        assertEquals(VirtualSpace.BUNDLED_HOME_SHA256, sha256(apk))
        assertEquals("app.lawnchair", VirtualSpace.BUNDLED_HOME_PACKAGE)
        assertEquals("app.lawnchair.LawnchairLauncher", VirtualSpace.BUNDLED_HOME_ACTIVITY)
        assertEquals("15.Beta 3", VirtualSpace.BUNDLED_HOME_VERSION_NAME)
        assertEquals(1500020300L, VirtualSpace.BUNDLED_HOME_VERSION_CODE)

        val sums = File(assets, "SHA256SUMS.txt").readText()
        assertTrue(
            "SHA256SUMS.txt must pin the bundled APK",
            sums.contains("${VirtualSpace.BUNDLED_HOME_SHA256}  lawnchair-v15.apk"),
        )

        val license = File(assets, "LICENSE.txt").readText()
        assertTrue(license.contains("Apache License"))
        assertTrue(license.contains("Version 2.0"))
        assertTrue(license.contains("Lawnchair"))

        val notice = File(assets, "NOTICE.txt").readText()
        assertTrue(notice.contains("v15.0.0-beta3.0"))
        assertTrue(notice.contains("505dbc40e6154c05158b5d0271c45f6a885a411b"))
        assertTrue(notice.contains(VirtualSpace.BUNDLED_HOME_SHA256))
        assertTrue(notice.indexOf("not affiliated", ignoreCase = true) >= 0)

        // The asset must be a real, complete APK archive.
        ZipFile(apk).use { zip ->
            assertNotNull(zip.getEntry("AndroidManifest.xml"))
            assertNotNull(zip.getEntry("classes.dex"))
            assertTrue(zip.entries().asSequence().any { it.name.startsWith("res/") })
        }
    }

    @Test
    fun manifestDeclaresPrivateVaultShortcutTrampolines() {
        val main = activities().firstOrNull {
            it.getAttribute("android:name") == ".MainActivity"
        }
        assertNotNull("MainActivity missing from manifest", main)
        assertEquals("singleTop", main!!.getAttribute("android:launchMode"))

        val expected = mapOf(
            VaultTarget.IMAGES to Triple(
                ".shortcuts.ImagesActivity",
                "@string/shortcut_images",
                "@mipmap/ic_shortcut_images",
            ),
            VaultTarget.VIDEOS to Triple(
                ".shortcuts.VideosActivity",
                "@string/shortcut_videos",
                "@mipmap/ic_shortcut_videos",
            ),
            VaultTarget.FILES to Triple(
                ".shortcuts.FilesActivity",
                "@string/shortcut_files",
                "@mipmap/ic_shortcut_files",
            ),
            VaultTarget.APPS to Triple(
                ".shortcuts.AppsActivity",
                "@string/shortcut_apps",
                "@mipmap/ic_shortcut_apps",
            ),
            VaultTarget.SETTINGS to Triple(
                ".shortcuts.SettingsActivity",
                "@string/shortcut_settings",
                "@mipmap/ic_shortcut_settings",
            ),
            VaultTarget.LOCK to Triple(
                ".shortcuts.CalculatorActivity",
                "@string/shortcut_calculator",
                "@mipmap/ic_launcher",
            ),
        )

        val declaredByWire = HashMap<String, Element>()
        for (activity in activities()) {
            val value = metaDataValue(activity, VaultTarget.META_VAULT_TARGET) ?: continue
            declaredByWire[value] = activity
        }
        assertEquals(
            expected.keys.map { it.wire }.toSet(),
            declaredByWire.keys,
        )

        for ((target, triple) in expected) {
            val (name, label, icon) = triple
            val activity = declaredByWire[target.wire] ?: error("Missing ${target.wire}")
            assertEquals(name, activity.getAttribute("android:name"))
            assertEquals(label, activity.getAttribute("android:label"))
            assertEquals(icon, activity.getAttribute("android:icon"))
            assertEquals("false", activity.getAttribute("android:exported"))
            assertEquals("true", activity.getAttribute("android:noHistory"))
            assertEquals("true", activity.getAttribute("android:excludeFromRecents"))
            assertEquals("@style/Theme.CalcVault.Shortcut", activity.getAttribute("android:theme"))
            assertFalse(
                "Vault shortcut trampolines must not be exported or matched by OS intent filters",
                hasIntentFilter(activity),
            )
            assertEquals(target.wire, metaDataValue(activity, VaultTarget.META_VAULT_TARGET))
        }

        // Every trampoline activity class and icon/drawable resource must exist in the project.
        val javaRoot = File(appDir, "src/main/java/io/github/maltsoup/calcvault/shortcuts")
        val shortcutSource = File(javaRoot, "ShortcutActivity.kt")
        assertTrue("Missing ShortcutActivity.kt", shortcutSource.isFile)
        val sourceText = shortcutSource.readText()
        for (target in expected.keys) {
            val className = expected.getValue(target).first.substringAfterLast('.')
            assertTrue("Missing class $className", sourceText.contains("class $className"))
            assertTrue("$className must not be exported", !sourceText.contains("exported"))
        }
        val res = File(appDir, "src/main/res")
        for (name in listOf("images", "videos", "files", "apps", "settings")) {
            assertTrue(File(res, "mipmap-anydpi-v26/ic_shortcut_$name.xml").isFile)
            assertTrue(File(res, "drawable/ic_shortcut_${name}_foreground.xml").isFile)
        }
        val themes = File(res, "values/themes.xml").readText()
        assertTrue(themes.contains("Theme.CalcVault.Shortcut"))
        assertTrue(themes.contains("windowIsTranslucent"))
    }

    @Test
    fun vaultTargetWireNamesAreStableAndUnique() {
        assertEquals(
            mapOf(
                "images" to VaultTarget.IMAGES,
                "videos" to VaultTarget.VIDEOS,
                "files" to VaultTarget.FILES,
                "apps" to VaultTarget.APPS,
                "settings" to VaultTarget.SETTINGS,
                "lock" to VaultTarget.LOCK,
            ),
            VaultTarget.entries.associate { it.wire to it },
        )
        for (target in VaultTarget.entries) {
            assertEquals(target, VaultTarget.fromWire(target.wire))
            assertEquals(target.wire, target.wire)
        }
        assertNull(VaultTarget.fromWire(null))
        assertNull(VaultTarget.fromWire(""))
        assertNull(VaultTarget.fromWire("unknown"))
        assertEquals(VaultTarget.EXTRA_VAULT_TARGET, "io.github.maltsoup.calcvault.extra.VAULT_TARGET")
        assertEquals(VaultTarget.META_VAULT_TARGET, "io.github.maltsoup.calcvault.VAULT_TARGET")
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
