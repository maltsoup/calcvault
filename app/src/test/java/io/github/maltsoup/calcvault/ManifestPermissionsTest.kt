package io.github.maltsoup.calcvault

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Guards the host manifest permissions that the virtual-space engine relies on.
 *
 * Guest apps execute inside CalcVault's process and call system services with CalcVault's UID.
 * Services such as VibratorManagerService enforce their permission against that UID, so a
 * missing install-time permission in the host manifest becomes a SecurityException inside a
 * cloned app (for example Clock's "Vibrate" switch crashed without VIBRATE).
 */
class ManifestPermissionsTest {

    private val manifest: Element by lazy {
        val file = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        ).first { it.isFile }
        DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(file)
            .documentElement
    }

    private fun declaredPermissions(includeSdkScoped: Boolean = true): Set<String> {
        val nodes = manifest.getElementsByTagName("uses-permission")
        val result = HashSet<String>()
        for (i in 0 until nodes.length) {
            val node = nodes.item(i) as? Element ?: continue
            if (!includeSdkScoped && node.hasAttribute("android:maxSdkVersion")) continue
            val name = node.getAttribute("android:name").trim()
            if (name.isNotEmpty()) result += name
        }
        return result
    }

    @Test
    fun installTimePermissionsNeededByClonedAppsAreDeclared() {
        val required = setOf(
            // Connectivity and engine.
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.WAKE_LOCK",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.REORDER_TASKS",
            // v1.1.9: normal permissions system services check against CalcVault's UID.
            "android.permission.VIBRATE",
            "android.permission.MODIFY_AUDIO_SETTINGS",
            "android.permission.CHANGE_NETWORK_STATE",
            "android.permission.CHANGE_WIFI_STATE",
            "android.permission.CHANGE_WIFI_MULTICAST_STATE",
            "android.permission.ACCESS_LOCATION_EXTRA_COMMANDS",
            "android.permission.ACCESS_NOTIFICATION_POLICY",
            "android.permission.DISABLE_KEYGUARD",
            "android.permission.BROADCAST_STICKY",
            "android.permission.EXPAND_STATUS_BAR",
            "android.permission.GET_PACKAGE_SIZE",
            "android.permission.GET_TASKS",
            "android.permission.KILL_BACKGROUND_PROCESSES",
            "android.permission.READ_BASIC_PHONE_STATE",
            "android.permission.MANAGE_OWN_CALLS",
            "android.permission.READ_INSTALL_SESSIONS",
            "android.permission.REQUEST_DELETE_PACKAGES",
            "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
            "android.permission.RUN_USER_INITIATED_JOBS",
            "android.permission.REQUEST_PASSWORD_COMPLEXITY",
            "android.permission.SET_WALLPAPER",
            "android.permission.SET_WALLPAPER_HINTS",
            "android.permission.READ_SYNC_SETTINGS",
            "android.permission.WRITE_SYNC_SETTINGS",
            "android.permission.READ_SYNC_STATS",
            "com.android.alarm.permission.SET_ALARM",
            "android.permission.USE_FINGERPRINT",
            "android.permission.USE_BIOMETRIC",
        )
        val declared = declaredPermissions()
        val missing = required.filterNot { it in declared }
        assertTrue("Missing manifest permissions: $missing", missing.isEmpty())
    }

    @Test
    fun legacyBluetoothPermissionsAreCappedAtAndroid11() {
        val nodes = manifest.getElementsByTagName("uses-permission")
        val scoped = HashMap<String, String>()
        for (i in 0 until nodes.length) {
            val node = nodes.item(i) as? Element ?: continue
            val name = node.getAttribute("android:name")
            if (node.hasAttribute("android:maxSdkVersion")) {
                scoped[name] = node.getAttribute("android:maxSdkVersion")
            }
        }
        // Android 12+ requires runtime BLUETOOTH_CONNECT/SCAN/ADVERTISE, which CalcVault does
        // not request, so the install-time Bluetooth permissions must not leak past API 30.
        assertTrue(scoped["android.permission.BLUETOOTH"] == "30")
        assertTrue(scoped["android.permission.BLUETOOTH_ADMIN"] == "30")
    }

    @Test
    fun dangerousRuntimeAndSpecialAccessPermissionsStayUndeclared() {
        val dangerousOrSpecial = setOf(
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.READ_CONTACTS",
            "android.permission.WRITE_CONTACTS",
            "android.permission.READ_CALENDAR",
            "android.permission.WRITE_CALENDAR",
            "android.permission.READ_PHONE_STATE",
            "android.permission.READ_PHONE_NUMBERS",
            "android.permission.CALL_PHONE",
            "android.permission.ANSWER_PHONE_CALLS",
            "android.permission.READ_CALL_LOG",
            "android.permission.WRITE_CALL_LOG",
            "android.permission.READ_SMS",
            "android.permission.RECEIVE_SMS",
            "android.permission.SEND_SMS",
            "android.permission.RECEIVE_MMS",
            "android.permission.ADD_VOICEMAIL",
            "android.permission.USE_SIP",
            "android.permission.BODY_SENSORS",
            "android.permission.ACTIVITY_RECOGNITION",
            "android.permission.PACKAGE_USAGE_STATS",
            "android.permission.MANAGE_USERS",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_MEDIA_AUDIO",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.BLUETOOTH_SCAN",
            "android.permission.BLUETOOTH_ADVERTISE",
            "android.permission.NEARBY_WIFI_DEVICES",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.GET_ACCOUNTS",
            "android.permission.QUERY_ALL_PACKAGES",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.WRITE_SETTINGS",
            "android.permission.SCHEDULE_EXACT_ALARM",
        )
        val declared = declaredPermissions()
        for (permission in dangerousOrSpecial) {
            assertFalse("$permission must stay out of the host manifest", permission in declared)
        }
    }
}
