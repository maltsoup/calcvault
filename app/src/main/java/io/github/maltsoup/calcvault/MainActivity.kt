package io.github.maltsoup.calcvault

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.maltsoup.calcvault.ui.CalcVaultRoot
import io.github.maltsoup.calcvault.ui.theme.CalcVaultTheme
import io.github.maltsoup.calcvault.vault.VaultRepository
import java.util.concurrent.atomic.AtomicLong

class MainActivity : ComponentActivity() {

    private lateinit var repository: VaultRepository
    private val externalTransitionAt = AtomicLong(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = (application as CalcVaultApplication).repository
        enableEdgeToEdge()
        setContent {
            CalcVaultTheme(mode = repository.themeMode) {
                CalcVaultRoot(repository)
            }
        }
    }

    /**
     * Marks that the next stop is caused by a system picker or external viewer. Valid for a
     * few seconds only, so a stale mark can never stop a genuine background lock.
     */
    fun allowExternalTransition() {
        externalTransitionAt.set(SystemClock.uptimeMillis())
    }

    /** Cancels a pending external transition (for example when no viewer app could be opened). */
    fun revokeExternalTransition() {
        externalTransitionAt.set(0L)
    }

    /** FLAG_SECURE is enabled only while unlocked; the calculator screen stays screenshottable. */
    fun setSecureContent(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onStop() {
        super.onStop()
        val allowedAt = externalTransitionAt.getAndSet(0L)
        val isExternalFlow = repository.unlocked && allowedAt != 0L &&
            SystemClock.uptimeMillis() - allowedAt < EXTERNAL_GRACE_MS
        // Always call lock() when leaving the foreground: it also cancels in-flight PIN checks
        // and invalidates pending unlocks. Rotation keeps the vault open in the new activity.
        if (!isExternalFlow && !isChangingConfigurations) repository.lock()
        setSecureContent(repository.unlocked)
    }

    override fun onDestroy() {
        externalTransitionAt.set(0L)
        super.onDestroy()
    }

    companion object {
        private const val EXTERNAL_GRACE_MS = 5_000L
    }
}
