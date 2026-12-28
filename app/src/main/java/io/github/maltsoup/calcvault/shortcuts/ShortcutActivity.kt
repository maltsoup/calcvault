package io.github.maltsoup.calcvault.shortcuts

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.github.maltsoup.calcvault.MainActivity
import io.github.maltsoup.calcvault.vault.VaultTarget

/**
 * Private, invisible trampolines that let the bundled guest Lawnchair launcher open screens of
 * CalcVault's encrypted vault.
 *
 * The guest launcher runs inside the virtual-space engine, so it cannot start CalcVault's
 * activities directly. These activities are discovered through their [VaultTarget.META_VAULT_TARGET]
 * manifest meta-data, shown as synthetic launcher icons, and immediately hand over to
 * [MainActivity] with the target in [VaultTarget.EXTRA_VAULT_TARGET].
 *
 * MainActivity is always locked while a guest app is in the foreground, so the requested vault
 * screen is reached only after the PIN is entered on the calculator.
 */
abstract class ShortcutActivity : Activity() {

    protected abstract val target: VaultTarget

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(VaultTarget.EXTRA_VAULT_TARGET, target.wire)
            }
            startActivity(intent)
        } catch (_: Throwable) {
            // Nothing sensible to do if the host activity cannot be started; close silently.
        } finally {
            finish()
        }
        overridePendingTransition(0, 0)
    }
}

class ImagesActivity : ShortcutActivity() {
    override val target = VaultTarget.IMAGES
}

class VideosActivity : ShortcutActivity() {
    override val target = VaultTarget.VIDEOS
}

class FilesActivity : ShortcutActivity() {
    override val target = VaultTarget.FILES
}

class AppsActivity : ShortcutActivity() {
    override val target = VaultTarget.APPS
}

class SettingsActivity : ShortcutActivity() {
    override val target = VaultTarget.SETTINGS
}

class CalculatorActivity : ShortcutActivity() {
    override val target = VaultTarget.LOCK
}
