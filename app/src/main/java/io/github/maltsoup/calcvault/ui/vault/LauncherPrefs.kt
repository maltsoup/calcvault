package io.github.maltsoup.calcvault.ui.vault

import android.content.Context

/**
 * Tiny preference store for the vault launcher layout and home options: which cloned apps the
 * user removed from the Home workspace, the chosen wallpaper and whether newly cloned apps are
 * added to Home automatically. Removing from Home only hides the shortcut; the app stays
 * installed in the virtual space and remains available in the All Apps drawer and Cloned Apps
 * manager.
 */
object LauncherPrefs {
    private const val PREFS = "vault_launcher"
    private const val KEY_HIDDEN = "hidden_home_packages"
    private const val KEY_WALLPAPER = "wallpaper_id"
    private const val KEY_ADD_NEW_TO_HOME = "add_new_to_home"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hiddenPackages(context: Context): Set<String> = try {
        decodeHiddenHomePackages(prefs(context).getString(KEY_HIDDEN, null))
    } catch (_: Throwable) {
        emptySet()
    }

    fun saveHiddenPackages(context: Context, packages: Set<String>) {
        try {
            prefs(context).edit()
                .putString(KEY_HIDDEN, encodeHiddenHomePackages(packages))
                .apply()
        } catch (_: Throwable) {
            // Best effort only.
        }
    }

    fun setHiddenFromHome(context: Context, packageName: String, hidden: Boolean) {
        val current = hiddenPackages(context)
        val updated = if (hidden) current + packageName else current - packageName
        if (updated != current) saveHiddenPackages(context, updated)
    }

    fun resetHiddenPackage(context: Context, packageName: String) {
        if (packageName.isNotBlank()) setHiddenFromHome(context, packageName, false)
    }

    fun wallpaper(context: Context): LauncherWallpaper = try {
        LauncherWallpaper.fromKey(prefs(context).getString(KEY_WALLPAPER, null))
    } catch (_: Throwable) {
        LauncherWallpaper.MATERIAL_YOU
    }

    fun saveWallpaper(context: Context, wallpaper: LauncherWallpaper) {
        try {
            prefs(context).edit().putString(KEY_WALLPAPER, wallpaper.id).apply()
        } catch (_: Throwable) {
            // Best effort only.
        }
    }

    fun addNewToHome(context: Context): Boolean = try {
        prefs(context).getBoolean(KEY_ADD_NEW_TO_HOME, true)
    } catch (_: Throwable) {
        true
    }

    fun saveAddNewToHome(context: Context, enabled: Boolean) {
        try {
            prefs(context).edit().putBoolean(KEY_ADD_NEW_TO_HOME, enabled).apply()
        } catch (_: Throwable) {
            // Best effort only.
        }
    }
}
