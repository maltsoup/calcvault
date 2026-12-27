package io.github.maltsoup.calcvault

import android.app.Application
import io.github.maltsoup.calcvault.vault.VaultRepository

class CalcVaultApplication : Application() {
    lateinit var repository: VaultRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = VaultRepository(this)
    }
}
