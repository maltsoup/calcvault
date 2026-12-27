package io.github.maltsoup.calcvault.virtual

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log

/** One home launcher installed on the phone (for example Lawnchair or the stock launcher). */
data class HomeLauncher(
    val packageName: String,
    val label: String,
    val isDefault: Boolean,
)

data class LauncherSnapshot(
    val launchers: List<HomeLauncher>,
    val defaultPackage: String?,
    val preferredPackage: String?,
)

/**
 * Detects home launchers installed on the phone and opens them on request.
 *
 * CalcVault does not bundle a launcher. It only lists apps that already declare a HOME activity
 * (such as Lawnchair when the user installed it) and asks the system to start them.
 */
object Launchers {
    private const val TAG = "CalcVault"
    private const val PREFS = "calcvault_prefs"
    private const val KEY_PREFERRED = "preferred_home_launcher"
    const val LAWNCHAIR_RELEASES_URL = "https://github.com/LawnchairLauncher/lawnchair/releases/latest"

    fun snapshot(context: Context): LauncherSnapshot {
        val defaultPkg = defaultHomePackage(context)
        val preferred = preferredPackage(context)
        return LauncherSnapshot(
            launchers = listLaunchers(context, defaultPkg),
            defaultPackage = defaultPkg,
            preferredPackage = preferred,
        )
    }

    /** Every installed app that exposes a HOME activity, excluding CalcVault itself. */
    fun listLaunchers(context: Context, defaultPackage: String? = defaultHomePackage(context)): List<HomeLauncher> {
        val ctx = context.applicationContext
        val pm = ctx.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = try {
            pm.queryIntentActivities(homeIntent, 0)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not query home launchers", t)
            emptyList()
        }
        val seen = HashMap<String, HomeLauncher>()
        for (ri in resolved) {
            val ai = ri.activityInfo?.applicationInfo ?: continue
            val pkg = ai.packageName
            if (pkg == ctx.packageName || pkg == "android") continue
            if (seen.containsKey(pkg)) continue
            val label = try {
                ri.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: pkg
            } catch (t: Throwable) {
                pkg
            }
            seen[pkg] = HomeLauncher(
                packageName = pkg,
                label = label,
                isDefault = pkg == defaultPackage,
            )
        }
        return seen.values.sortedWith(
            compareByDescending<HomeLauncher> { it.isDefault }.thenBy { it.label.lowercase() }
        )
    }

    /** Package of the phone's current default home app, or null when it cannot be determined. */
    fun defaultHomePackage(context: Context): String? {
        val ctx = context.applicationContext
        return try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            @Suppress("DEPRECATION")
            val resolved = ctx.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            val pkg = resolved?.activityInfo?.packageName
            pkg?.takeIf { it != "android" && it != ctx.packageName }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not resolve default home", t)
            null
        }
    }

    fun preferredPackage(context: Context): String? {
        return try {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_PREFERRED, null)
        } catch (t: Throwable) {
            null
        }
    }

    fun setPreferred(context: Context, packageName: String?) {
        try {
            val editor = context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
            if (packageName.isNullOrBlank()) editor.remove(KEY_PREFERRED) else editor.putString(KEY_PREFERRED, packageName)
            editor.apply()
        } catch (t: Throwable) {
            Log.w(TAG, "Could not save preferred launcher", t)
        }
    }

    /** Starts the HOME activity of [packageName]. Returns false when it could not be opened. */
    fun launch(context: Context, packageName: String): Boolean {
        val ctx = context.applicationContext
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setPackage(packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            ctx.startActivity(intent)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Could not launch home launcher $packageName", t)
            false
        }
    }

    /** Opens the system screen where the user picks the phone's default home app. */
    fun openHomeSettings(context: Context): Boolean {
        val ctx = context.applicationContext
        val candidates = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in candidates) {
            try {
                ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (t: Throwable) {
                Log.w(TAG, "Could not open ${intent.action}", t)
            }
        }
        return false
    }

    /** Opens a web page in the user's browser (used only for the optional Lawnchair link). */
    fun openUrl(context: Context, url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.applicationContext.startActivity(intent)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Could not open $url", t)
            false
        }
    }
}
