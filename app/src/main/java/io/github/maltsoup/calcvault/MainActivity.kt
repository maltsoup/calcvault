package io.github.maltsoup.calcvault

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.maltsoup.calcvault.ui.CalcVaultRoot
import io.github.maltsoup.calcvault.ui.theme.CalcVaultTheme
import io.github.maltsoup.calcvault.vault.VaultRepository
import io.github.maltsoup.calcvault.vault.VaultTarget
import java.util.concurrent.atomic.AtomicLong

class MainActivity : ComponentActivity() {

    private lateinit var repository: VaultRepository
    private val externalTransitionAt = AtomicLong(0L)

    /** Vault tab requested by a synthetic launcher shortcut, consumed once the vault is open. */
    private var pendingTarget by mutableStateOf<VaultTarget?>(null)

    /** Incremented to clear the calculator display (the "Calculator" shortcut). */
    private var calculatorResetToken by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = (application as CalcVaultApplication).repository
        if (savedInstanceState != null) {
            pendingTarget = VaultTarget.fromWire(savedInstanceState.getString(STATE_PENDING_TARGET))
            calculatorResetToken = savedInstanceState.getInt(STATE_RESET_TOKEN, 0)
        } else {
            handleTargetIntent(intent)
        }
        enableEdgeToEdge()
        setContent {
            CalcVaultTheme(mode = repository.themeMode) {
                CalcVaultRoot(
                    repository = repository,
                    pendingTarget = pendingTarget,
                    calculatorResetToken = calculatorResetToken,
                    onPendingTargetConsumed = { pendingTarget = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleTargetIntent(intent)
    }

    private fun handleTargetIntent(intent: Intent?) {
        val raw = intent?.getStringExtra(VaultTarget.EXTRA_VAULT_TARGET) ?: return
        intent.removeExtra(VaultTarget.EXTRA_VAULT_TARGET)
        val target = VaultTarget.fromWire(raw) ?: return
        if (target == VaultTarget.LOCK) {
            pendingTarget = null
            repository.lock()
            calculatorResetToken += 1
        } else {
            pendingTarget = target
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PENDING_TARGET, pendingTarget?.wire)
        outState.putInt(STATE_RESET_TOKEN, calculatorResetToken)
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
        // Launching the bundled guest Lawnchair is intentionally NOT an external flow: the
        // guest launcher runs in the foreground while the host vault stays locked.
        if (!isExternalFlow && !isChangingConfigurations) repository.lock()
        setSecureContent(repository.unlocked)
    }

    override fun onDestroy() {
        externalTransitionAt.set(0L)
        super.onDestroy()
    }

    companion object {
        private const val EXTERNAL_GRACE_MS = 5_000L
        private const val STATE_PENDING_TARGET = "calcvault.pending_vault_target"
        private const val STATE_RESET_TOKEN = "calcvault.calculator_reset_token"
    }
}
