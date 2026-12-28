package io.github.maltsoup.calcvault.vault

/**
 * Vault screens that can be requested through a synthetic launcher shortcut exposed to the
 * bundled guest Lawnchair launcher.
 *
 * [wire] values are stored in the trampoline activities' `VAULT_TARGET` manifest meta-data and
 * passed to [io.github.maltsoup.calcvault.MainActivity] in [EXTRA_VAULT_TARGET]. Keep the three
 * in sync (also guarded by unit tests).
 */
enum class VaultTarget(val wire: String) {
    IMAGES("images"),
    VIDEOS("videos"),
    FILES("files"),
    APPS("apps"),
    SETTINGS("settings"),

    /** Return to the calculator facade and clear its current expression. */
    LOCK("lock");

    companion object {
        const val EXTRA_VAULT_TARGET = "io.github.maltsoup.calcvault.extra.VAULT_TARGET"
        const val META_VAULT_TARGET = "io.github.maltsoup.calcvault.VAULT_TARGET"

        @JvmStatic
        fun fromWire(value: String?): VaultTarget? {
            if (value.isNullOrEmpty()) return null
            return entries.firstOrNull { it.wire == value }
        }
    }
}
