package io.github.maltsoup.calcvault.virtual

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log

/**
 * Opens the phone's system Home settings screen.
 *
 * CalcVault no longer lists or launches external home launchers: the vault Home is the official
 * Lawnchair launcher bundled inside CalcVault and run as a guest app in the virtual space.
 * System Home settings remain useful when the user also wants to change the phone's real
 * default launcher.
 */
object Launchers {
    private const val TAG = "CalcVault"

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
}
