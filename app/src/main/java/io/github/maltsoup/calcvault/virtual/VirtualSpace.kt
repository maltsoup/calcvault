package io.github.maltsoup.calcvault.virtual

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.lody.virtual.client.core.InstallStrategy
import com.lody.virtual.client.core.VirtualCore
import com.lody.virtual.client.ipc.VActivityManager
import com.lody.virtual.remote.InstalledAppInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** One app installed inside CalcVault's virtual space. */
data class VaultApp(
    val packageName: String,
    val label: String,
)

/** One launchable app currently installed on the phone. */
data class PhoneApp(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
)

sealed interface VirtualInstallResult {
    data class Success(val packageName: String, val label: String, val updated: Boolean) : VirtualInstallResult
    data class Failure(val message: String) : VirtualInstallResult
}

/** State of the official Lawnchair launcher bundled as the vault Home inside the virtual space. */
data class BundledHomeStatus(
    val installed: Boolean,
    val installedVersionCode: Long?,
    val installedVersionName: String?,
    val bundledVersionCode: Long = VirtualSpace.BUNDLED_HOME_VERSION_CODE,
    val bundledVersionName: String = VirtualSpace.BUNDLED_HOME_VERSION_NAME,
    val bundledSha256: String = VirtualSpace.BUNDLED_HOME_SHA256,
) {
    val isCurrent: Boolean
        get() = installed && installedVersionCode == bundledVersionCode
}

sealed interface BundledHomeResult {
    data object Ready : BundledHomeResult
    data class Failure(val message: String) : BundledHomeResult
}

object VirtualSpace {
    private const val TAG = "CalcVault"
    private const val IMPORT_DIR = "virtual_import"
    const val ENGINE_UNAVAILABLE = "The virtual space engine is not available on this device"

    /**
     * Official Lawnchair v15.0.0-beta3.0 release APK bundled unchanged under
     * assets/lawnchair-v15.apk (Apache-2.0, see assets/LICENSE.txt and assets/NOTICE.txt).
     * It is installed into the virtual space as the guest Home and never listed as a
     * user-clonable app.
     */
    const val BUNDLED_HOME_PACKAGE = "app.lawnchair"
    const val BUNDLED_HOME_ACTIVITY = "app.lawnchair.LawnchairLauncher"
    const val BUNDLED_HOME_LABEL = "Lawnchair"
    const val BUNDLED_HOME_ASSET = "lawnchair-v15.apk"
    const val BUNDLED_HOME_VERSION_NAME = "15.Beta 3"
    const val BUNDLED_HOME_VERSION_CODE = 1500020300L
    const val BUNDLED_HOME_SHA256 = "d4200d0985169fd79ba1bd225d653f2a2fe7b50aa07cb0d05ca64c7623f86059"
    private const val BUNDLED_HOME_DIR = "lawnchair"
    private const val BUNDLED_HOME_APK = "lawnchair-v15.apk"
    private const val BUNDLED_HOME_SIZE = 17_314_003L

    private val bundledHomeMutex = Mutex()

    @Volatile
    var engineStarted: Boolean = false

    private val iconCache = LruCache<String, ImageBitmap>(96)

    private fun appContext(context: Context): Context = context.applicationContext

    // ---------------------------------------------------------------------------------------------
    // Reading virtual apps
    // ---------------------------------------------------------------------------------------------

    suspend fun listInstalledApps(context: Context): List<VaultApp> = withContext(Dispatchers.IO) {
        if (!engineStarted) return@withContext emptyList()
        val ctx = appContext(context)
        try {
            val core = VirtualCore.get()
            val result = ArrayList<VaultApp>()
            for (info in core.getInstalledApps(0)) {
                if (info == null) continue
                if (info.packageName == BUNDLED_HOME_PACKAGE) continue
                if (!core.isPackageLaunchable(info.packageName)) continue
                result += VaultApp(info.packageName, labelOf(ctx, info))
            }
            result.sortBy { it.label.lowercase() }
            result
        } catch (t: Throwable) {
            Log.w(TAG, "Could not list virtual apps", t)
            emptyList()
        }
    }

    private fun labelOf(context: Context, info: InstalledAppInfo): String {
        return try {
            val ai = info.getApplicationInfo(0)
            ai?.nonLocalizedLabel?.toString()?.takeIf { it.isNotBlank() }
                ?: labelFromResources(info, ai?.labelRes ?: 0)
                ?: info.packageName
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read label for ${info.packageName}", t)
            info.packageName
        }
    }

    /**
     * Guest apps are not installed in the host PackageManager, so their resources are loaded
     * straight from the engine's copy of the APK (base + splits).
     */
    private fun labelFromResources(info: InstalledAppInfo, labelRes: Int): String? {
        if (labelRes == 0) return null
        return try {
            VirtualCore.get().getResources(info.packageName)
                .getText(labelRes)?.toString()?.trim()?.takeIf { it.isNotBlank() }
        } catch (t: Throwable) {
            null
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Installed apps on the phone
    // ---------------------------------------------------------------------------------------------

    suspend fun listPhoneApps(context: Context): List<PhoneApp> = withContext(Dispatchers.IO) {
        val ctx = appContext(context)
        val pm = ctx.packageManager
        try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            val resolved = pm.queryIntentActivities(intent, 0)
            val seen = HashMap<String, PhoneApp>()
            for (ri in resolved) {
                val ai = ri.activityInfo?.applicationInfo ?: continue
                val pkg = ai.packageName
                if (pkg == ctx.packageName || pkg == BUNDLED_HOME_PACKAGE) continue
                if (seen.containsKey(pkg)) continue
                val label = try {
                    ri.loadLabel(pm).toString().takeIf { it.isNotBlank() }
                        ?: ai.loadLabel(pm).toString()
                } catch (t: Throwable) {
                    pkg
                }
                val system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                seen[pkg] = PhoneApp(pkg, label, system)
            }
            seen.values.sortedWith(
                compareBy<PhoneApp> { it.isSystem }.thenBy { it.label.lowercase() }
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Could not list phone apps", t)
            emptyList()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Installing / removing
    // ---------------------------------------------------------------------------------------------

    /** Clones an app that is already installed on the phone into the virtual space. */
    suspend fun installFromPhoneApp(context: Context, packageName: String): VirtualInstallResult =
        withContext(Dispatchers.IO) {
            if (!engineStarted) {
                return@withContext VirtualInstallResult.Failure(ENGINE_UNAVAILABLE)
            }
            if (packageName == BUNDLED_HOME_PACKAGE) {
                return@withContext VirtualInstallResult.Failure(
                    "Lawnchair is managed as CalcVault's bundled vault Home and can't be cloned from the phone"
                )
            }
            val ctx = appContext(context)
            val pm = ctx.packageManager
            val importRoot = File(ctx.cacheDir, IMPORT_DIR)
            val tmp = File(importRoot, "phone-${UUID.randomUUID()}")
            var installPath: String? = null
            try {
                val ai = pm.getApplicationInfo(packageName, 0)
                val splitDirs = splitSources(ai)
                val base = File(ai.sourceDir)
                if (!base.isFile) {
                    return@withContext VirtualInstallResult.Failure("App files are not readable on this phone")
                }
                if (splitDirs.isEmpty()) {
                    // Monolithic APK: VirtualCore can copy it straight from its installed location.
                    installPath = base.absolutePath
                } else {
                    if (!tmp.mkdirs()) {
                        return@withContext VirtualInstallResult.Failure("Could not prepare install folder")
                    }
                    // The engine's parser expects a cluster directory containing base.apk and
                    // one APK per split (split names come from each split manifest).
                    copyFile(base, File(tmp, "base.apk"))
                    val usedNames = HashSet<String>()
                    usedNames += "base.apk"
                    splitDirs.forEachIndexed { index, (path, preferredName) ->
                        val src = File(path)
                        if (!src.isFile) {
                            return@withContext VirtualInstallResult.Failure(
                                "A split file for this app is not readable on this phone"
                            )
                        }
                        val uniqueName = uniqueApkName(preferredName, index, usedNames)
                        copyFile(src, File(tmp, uniqueName))
                    }
                    installPath = tmp.absolutePath
                }
                val res = VirtualCore.get().installPackage(
                    installPath,
                    InstallStrategy.UPDATE_IF_EXIST,
                )
                if (res != null && res.isSuccess) {
                    val label = try {
                        ai.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: packageName
                    } catch (t: Throwable) {
                        packageName
                    }
                    iconCache.remove("v:$packageName")
                    VirtualInstallResult.Success(res.packageName ?: packageName, label, res.isUpdate)
                } else {
                    VirtualInstallResult.Failure(res?.error?.takeIf { it.isNotBlank() } ?: "Install failed")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Could not clone $packageName", t)
                VirtualInstallResult.Failure(t.message ?: "Could not read this app")
            } finally {
                if (tmp.exists()) tmp.deleteRecursively()
            }
        }

    /**
     * Pairs each installed split path with a safe `.apk` file name derived from its manifest split
     * name when available. Using the split name keeps files distinct and avoids relying on the
     * phone's internal split file naming.
     */
    private fun splitSources(ai: ApplicationInfo): List<Pair<String, String>> {
        val dirs = ai.splitSourceDirs ?: return emptyList()
        val names = ai.splitNames
        val seenPaths = HashSet<String>()
        val result = ArrayList<Pair<String, String>>()
        dirs.forEachIndexed { index, path ->
            if (path.isNullOrEmpty() || !seenPaths.add(path)) return@forEachIndexed
            val manifestName = names?.getOrNull(index)?.takeIf { isSafeSplitName(it) }
            val sourceName = File(path).name
                .takeIf { it.endsWith(".apk", ignoreCase = true) && !it.equals("base.apk", true) }
            val fileName = (manifestName?.let { "$it.apk" } ?: sourceName ?: "split_$index.apk")
            result += path to fileName
        }
        return result
    }

    private fun isSafeSplitName(name: String): Boolean {
        if (name.isBlank() || name == "." || name == ".." || name.equals("base", true)) return false
        return name.none { it == '/' || it == '\\' || it == '\u0000' }
    }

    private fun uniqueApkName(preferred: String, index: Int, used: MutableSet<String>): String {
        if (used.add(preferred)) return preferred
        val stem = preferred.removeSuffix(".apk").ifBlank { "split_$index" }
        var candidate = "${stem}_$index.apk"
        var suffix = 1
        while (!used.add(candidate)) {
            candidate = "${stem}_${index}_${suffix++}.apk"
        }
        return candidate
    }

    /** Installs a single APK the user picked from a file provider. Split bundles are not supported. */
    suspend fun installFromApkUri(context: Context, uri: Uri): VirtualInstallResult =
        withContext(Dispatchers.IO) {
            if (!engineStarted) {
                return@withContext VirtualInstallResult.Failure(ENGINE_UNAVAILABLE)
            }
            val ctx = appContext(context)
            val importRoot = File(ctx.cacheDir, IMPORT_DIR)
            val tmp = File(importRoot, "apk-${UUID.randomUUID()}")
            try {
                if (!tmp.mkdirs()) {
                    return@withContext VirtualInstallResult.Failure("Could not prepare install folder")
                }
                val apk = File(tmp, "base.apk")
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(apk).use { output -> input.copyTo(output, 64 * 1024) }
                } ?: return@withContext VirtualInstallResult.Failure("Could not open the selected file")
                if (apk.length() <= 0L) {
                    return@withContext VirtualInstallResult.Failure("The selected file is empty")
                }
                val archive = try {
                    ctx.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
                } catch (t: Throwable) {
                    null
                }
                if (archive?.packageName == BUNDLED_HOME_PACKAGE) {
                    return@withContext VirtualInstallResult.Failure(
                        "Lawnchair is managed as CalcVault's bundled vault Home and can't be replaced here"
                    )
                }
                val res = VirtualCore.get().installPackage(apk.absolutePath, InstallStrategy.UPDATE_IF_EXIST)
                if (res != null && res.isSuccess) {
                    val pkg = res.packageName ?: ""
                    val label = try {
                        VirtualCore.get().getInstalledAppInfo(pkg, 0)?.let { labelOf(ctx, it) } ?: pkg
                    } catch (t: Throwable) {
                        pkg
                    }
                    iconCache.remove("v:$pkg")
                    VirtualInstallResult.Success(pkg, label, res.isUpdate)
                } else {
                    VirtualInstallResult.Failure(
                        res?.error?.takeIf { it.isNotBlank() } ?: "This file could not be installed (is it a full APK?)"
                    )
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Could not install picked APK", t)
                VirtualInstallResult.Failure(t.message ?: "Could not read the selected file")
            } finally {
                if (tmp.exists()) tmp.deleteRecursively()
            }
        }

    suspend fun uninstall(packageName: String): Boolean = withContext(Dispatchers.IO) {
        if (!engineStarted) return@withContext false
        if (packageName == BUNDLED_HOME_PACKAGE) return@withContext false
        try {
            iconCache.remove("v:$packageName")
            VirtualCore.get().uninstallPackage(packageName)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not remove virtual app $packageName", t)
            false
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Launching
    // ---------------------------------------------------------------------------------------------

    /** Returns the launch intent for an app inside the virtual space, or null if it is not launchable. */
    suspend fun launchIntent(packageName: String): Intent? = withContext(Dispatchers.IO) {
        if (!engineStarted) return@withContext null
        try {
            VirtualCore.get().getLaunchIntent(packageName, 0)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not resolve launch intent for $packageName", t)
            null
        }
    }

    /** Starts a virtual app; returns true when the engine accepted the intent. */
    suspend fun startVirtualApp(intent: Intent): Boolean = withContext(Dispatchers.IO) {
        if (!engineStarted) return@withContext false
        try {
            VActivityManager.get().startActivity(intent, 0) == 0
        } catch (t: Throwable) {
            Log.w(TAG, "Could not start virtual app", t)
            false
        }
    }

    private sealed interface LaunchSignal {
        data object Opened : LaunchSignal
        data class Failed(val message: String) : LaunchSignal
        data object TimedOut : LaunchSignal
    }

    /**
     * Resolves and launches a cloned app.
     *
     * Registers a UI callback before starting the guest so failures raised while the guest
     * process is starting are reported instead of leaving the user on a blank screen. Waits a
     * short while for the guest's first activity to resume. Returns null once the launch has
     * succeeded (or is still in progress), or a short message explaining why it failed.
     * A failure reported after the wait is handed to [onLateFailure].
     */
    suspend fun launchApp(
        packageName: String,
        onLateFailure: (String) -> Unit = {},
    ): String? {
        if (!engineStarted) return ENGINE_UNAVAILABLE
        val intent = launchIntent(packageName)
            ?: return "No launchable screen found for this app"
        return launchIntentWithCallback(intent, onLateFailure)
    }

    /**
     * Explicit MAIN/HOME intent for the bundled Lawnchair launcher. Lawnchair declares no
     * CATEGORY_LAUNCHER activity, so the generic launch-intent lookup cannot find it.
     */
    private suspend fun bundledHomeIntent(): Intent? = withContext(Dispatchers.IO) {
        if (!engineStarted) return@withContext null
        try {
            val intent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .setComponent(ComponentName(BUNDLED_HOME_PACKAGE, BUNDLED_HOME_ACTIVITY))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            if (VirtualCore.get().resolveActivityInfo(intent, 0) == null) null else intent
        } catch (t: Throwable) {
            Log.w(TAG, "Could not resolve bundled Lawnchair", t)
            null
        }
    }

    /** Launches the bundled guest Lawnchair with the same failure callbacks as cloned apps. */
    suspend fun launchBundledHome(onLateFailure: (String) -> Unit = {}): String? {
        if (!engineStarted) return ENGINE_UNAVAILABLE
        val intent = bundledHomeIntent()
            ?: return "Bundled Lawnchair is not installed in the virtual space"
        return launchIntentWithCallback(intent, onLateFailure)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun launchIntentWithCallback(
        intent: Intent,
        onLateFailure: (String) -> Unit,
    ): String? {
        val signal = CompletableDeferred<LaunchSignal>()
        val lateNotified = AtomicBoolean(false)
        fun deliver(value: LaunchSignal) {
            if (!signal.complete(value)) {
                val alreadyTimedOut = signal.getCompleted() === LaunchSignal.TimedOut
                if (alreadyTimedOut && value is LaunchSignal.Failed &&
                    lateNotified.compareAndSet(false, true)
                ) {
                    onLateFailure(value.message)
                }
            }
        }

        val callback = object : VirtualCore.UiCallback() {
            override fun onAppOpened(packageName: String?, userId: Int) {
                deliver(LaunchSignal.Opened)
            }

            override fun onOpenFailed(packageName: String?, userId: Int) {
                deliver(LaunchSignal.Failed("The app could not open"))
            }

            override fun onOpenFailedWithReason(packageName: String?, userId: Int, reason: String?) {
                deliver(
                    LaunchSignal.Failed(
                        reason?.takeIf { it.isNotBlank() } ?: "The app could not open"
                    )
                )
            }
        }
        try {
            VirtualCore.get().setUiCallback(intent, callback)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not attach launch callback", t)
        }

        if (!startVirtualApp(intent)) return "The virtual space could not start this app"

        val outcome: LaunchSignal = withTimeoutOrNull(LAUNCH_CALLBACK_WAIT_MS) {
            signal.await()
        } ?: if (!signal.complete(LaunchSignal.TimedOut)) {
            signal.getCompleted()
        } else {
            LaunchSignal.TimedOut
        }
        return when (outcome) {
            LaunchSignal.Opened, LaunchSignal.TimedOut -> null
            is LaunchSignal.Failed -> outcome.message
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Bundled guest Lawnchair
    // ---------------------------------------------------------------------------------------------

    suspend fun bundledHomeStatus(): BundledHomeStatus = withContext(Dispatchers.IO) {
        if (!engineStarted) {
            return@withContext BundledHomeStatus(
                installed = false,
                installedVersionCode = null,
                installedVersionName = null,
            )
        }
        try {
            val pkg = VirtualCore.get()
                .getInstalledAppInfo(BUNDLED_HOME_PACKAGE, 0)
                ?.getPackageInfo(0)
            if (pkg == null) {
                BundledHomeStatus(
                    installed = false,
                    installedVersionCode = null,
                    installedVersionName = null,
                )
            } else {
                BundledHomeStatus(
                    installed = true,
                    installedVersionCode = versionCodeOf(pkg),
                    installedVersionName = pkg.versionName,
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read bundled Lawnchair status", t)
            BundledHomeStatus(
                installed = false,
                installedVersionCode = null,
                installedVersionName = null,
            )
        }
    }

    /**
     * Ensures the official Lawnchair APK bundled in assets is verified and installed in the
     * virtual space at the expected version. The asset is copied to private storage, its
     * SHA-256 is checked, and the install is serialized so concurrent callers cannot interleave.
     */
    suspend fun ensureBundledHome(context: Context): BundledHomeResult = withContext(Dispatchers.IO) {
        bundledHomeMutex.withLock {
            if (!engineStarted) return@withLock BundledHomeResult.Failure(ENGINE_UNAVAILABLE)
            val ctx = appContext(context)
            try {
                val core = VirtualCore.get()
                val installedPkg = core.getInstalledAppInfo(BUNDLED_HOME_PACKAGE, 0)
                    ?.getPackageInfo(0)
                if (installedPkg != null && versionCodeOf(installedPkg) == BUNDLED_HOME_VERSION_CODE) {
                    return@withLock BundledHomeResult.Ready
                }

                val installDir = File(ctx.filesDir, BUNDLED_HOME_DIR)
                val apk = File(installDir, BUNDLED_HOME_APK)
                if (!hasExpectedDigest(apk)) {
                    if (!installDir.exists() && !installDir.mkdirs()) {
                        return@withLock BundledHomeResult.Failure(
                            "Could not prepare the bundled Lawnchair install folder"
                        )
                    }
                    val tmp = File(installDir, "$BUNDLED_HOME_APK.tmp")
                    if (tmp.exists()) tmp.delete()
                    val digest = MessageDigest.getInstance("SHA-256")
                    ctx.assets.open(BUNDLED_HOME_ASSET).use { input ->
                        FileOutputStream(tmp).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                digest.update(buffer, 0, read)
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                    val actual = digest.digest().toHex()
                    if (actual != BUNDLED_HOME_SHA256) {
                        tmp.delete()
                        Log.e(TAG, "Bundled Lawnchair SHA-256 mismatch: $actual")
                        return@withLock BundledHomeResult.Failure(
                            "Bundled Lawnchair failed its integrity check"
                        )
                    }
                    if (apk.exists()) apk.delete()
                    if (!tmp.renameTo(apk)) {
                        tmp.delete()
                        return@withLock BundledHomeResult.Failure(
                            "Could not save the bundled Lawnchair launcher"
                        )
                    }
                }

                val res = core.installPackage(apk.absolutePath, InstallStrategy.UPDATE_IF_EXIST)
                if (res == null || !res.isSuccess) {
                    return@withLock BundledHomeResult.Failure(
                        res?.error?.takeIf { it.isNotBlank() }
                            ?: "Could not install the bundled Lawnchair launcher"
                    )
                }
                iconCache.remove("v:$BUNDLED_HOME_PACKAGE")
                val check = core.getInstalledAppInfo(BUNDLED_HOME_PACKAGE, 0)
                    ?.getPackageInfo(0)
                if (check == null || versionCodeOf(check) != BUNDLED_HOME_VERSION_CODE) {
                    return@withLock BundledHomeResult.Failure(
                        "Bundled Lawnchair was installed but its version could not be verified"
                    )
                }
                BundledHomeResult.Ready
            } catch (t: Throwable) {
                Log.w(TAG, "Could not prepare bundled Lawnchair", t)
                BundledHomeResult.Failure(
                    t.message?.takeIf { it.isNotBlank() } ?: "Could not prepare bundled Lawnchair"
                )
            }
        }
    }

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    private fun hasExpectedDigest(file: File): Boolean {
        if (!file.isFile || file.length() != BUNDLED_HOME_SIZE) return false
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().toHex() == BUNDLED_HOME_SHA256
        } catch (t: Throwable) {
            false
        }
    }

    private fun ByteArray.toHex(): String {
        val chars = "0123456789abcdef"
        val out = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            out.append(chars[v ushr 4])
            out.append(chars[v and 0x0F])
        }
        return out.toString()
    }

    private const val LAUNCH_CALLBACK_WAIT_MS = 12_000L

    // ---------------------------------------------------------------------------------------------
    // Icons
    // ---------------------------------------------------------------------------------------------

    /** Loads a launcher icon as an [ImageBitmap]; [virtualApp] selects the in-vault icon source. */
    suspend fun loadIcon(context: Context, packageName: String, virtualApp: Boolean): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val key = (if (virtualApp) "v:" else "h:") + packageName
            iconCache.get(key)?.let { return@withContext it }
            if (virtualApp && !engineStarted) return@withContext null
            val ctx = appContext(context)
            val pm = ctx.packageManager
            val drawable: Drawable? = try {
                if (virtualApp) {
                    val info = VirtualCore.get().getInstalledAppInfo(packageName, 0)
                    if (info == null) {
                        null
                    } else {
                        val ai = try {
                            info.getApplicationInfo(0)
                        } catch (t: Throwable) {
                            null
                        }
                        val res = try {
                            VirtualCore.get().getResources(packageName)
                        } catch (t: Throwable) {
                            null
                        }
                        val iconRes = ai?.icon ?: 0
                        if (res != null && iconRes != 0) {
                            try {
                                res.getDrawable(iconRes, null)
                            } catch (t: Throwable) {
                                null
                            }
                        } else {
                            null
                        }
                    }
                } else {
                    try {
                        pm.getApplicationIcon(packageName)
                    } catch (t: Throwable) {
                        val ri = pm.resolveActivity(
                            Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_LAUNCHER)
                                .setPackage(packageName),
                            0,
                        )
                        ri?.loadIcon(pm)
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Could not load icon for $packageName", t)
                null
            }
            val bitmap = drawable?.let { drawableToBitmap(it) }
            if (bitmap != null) iconCache.put(key, bitmap)
            bitmap
        }

    fun clearIconCache() {
        iconCache.evictAll()
    }

    fun cachedIcon(packageName: String, virtualApp: Boolean): ImageBitmap? =
        iconCache.get((if (virtualApp) "v:" else "h:") + packageName)

    private fun drawableToBitmap(drawable: Drawable): ImageBitmap? {
        if (drawable is BitmapDrawable) {
            val bmp = drawable.bitmap
            if (bmp != null && !bmp.isRecycled) return bmp.asImageBitmap()
        }
        return try {
            val size = 112
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        } catch (t: Throwable) {
            null
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Misc
    // ---------------------------------------------------------------------------------------------

    private fun copyFile(src: File, dst: File) {
        src.inputStream().use { input ->
            FileOutputStream(dst).use { output -> input.copyTo(output, 64 * 1024) }
        }
    }
}
