package io.github.maltsoup.calcvault.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import io.github.maltsoup.calcvault.MainActivity
import io.github.maltsoup.calcvault.ui.vault.VaultScreen
import io.github.maltsoup.calcvault.vault.VaultRepository
import io.github.maltsoup.calcvault.vault.VaultTarget

/**
 * Top-level switch of the disguise:
 *  - locked   → the calculator (PIN entry happens on its keypad, followed by "=")
 *  - unlocked → the encrypted vault
 */
@Composable
fun CalcVaultRoot(
    repository: VaultRepository,
    pendingTarget: VaultTarget? = null,
    calculatorResetToken: Int = 0,
    onPendingTargetConsumed: () -> Unit = {},
) {
    val activity = LocalContext.current.findMainActivity()
    val unlocked = repository.unlocked

    SideEffect { activity?.setSecureContent(unlocked) }

    if (unlocked) {
        VaultScreen(
            repository = repository,
            pendingTarget = pendingTarget,
            onPendingTargetConsumed = onPendingTargetConsumed,
            onRequestExternal = { activity?.allowExternalTransition() },
            onCancelExternal = { activity?.revokeExternalTransition() },
        )
    } else {
        CalculatorScreen(repository, resetToken = calculatorResetToken)
    }
}

private tailrec fun Context.findMainActivity(): MainActivity? = when (this) {
    is MainActivity -> this
    is ContextWrapper -> baseContext.findMainActivity()
    is Activity -> null
    else -> null
}
