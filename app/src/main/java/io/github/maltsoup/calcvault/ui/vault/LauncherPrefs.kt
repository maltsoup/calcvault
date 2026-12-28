package io.github.maltsoup.calcvault.ui.vault

import android.content.Context

/**
 * Tiny preference store for the vault launcher layout: which cloned apps the user removed from
 * the Home workspace. Removing from Home only hides the shortcut; the app stays installed in the
 * virtual space and remains available in the All Apps drawer and Cloned Apps manager.
 */
object LauncherPrefs {
    private const val PREFS = "vault_launcher"
    private const val KEY_HIDDEN = "hidden_home_packages"

    fun hiddenPackages(context: Context): Set<String> = try {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        decodeHiddenHomePackages(prefs.getString(KEY_HIDDEN, null))
    } catch (_: Throwable) {
        emptySet()
    }

    fun saveHiddenPackages(context: Context, packages: Set<String>) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_HIDDEN, encodeHiddenHomePackages(packages)).apply()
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
}
