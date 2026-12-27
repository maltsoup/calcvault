package io.github.maltsoup.calcvault

import android.app.Application
import android.content.Context
import android.util.Log
import com.lody.virtual.client.core.VirtualCore
import com.lody.virtual.client.stub.VASettings
import io.github.maltsoup.calcvault.vault.VaultRepository
import io.github.maltsoup.calcvault.virtual.VirtualSpace

class CalcVaultApplication : Application() {
    lateinit var repository: VaultRepository
        private set

    private var engineUp = false

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        if (base == null) return
        // Xposed module loading is not supported by the encrypted vault (and breaks on
        // Android 14+); keep it off on every Android version. The flag must exist before the
        // engine starts in each process (main, :x server, :p0... stub processes).
        try {
            base.getFileStreamPath(".disable_xposed").createNewFile()
        } catch (t: Throwable) {
            Log.w(TAG, "Could not write virtual-engine Xposed flag", t)
        }
        // The virtual-space engine must start in every process (main, server :x, stub app
        // processes :p0...), before any Activity/Service of ours runs.
        engineUp = try {
            VASettings.ENABLE_IO_REDIRECT = true
            VASettings.ENABLE_INNER_SHORTCUT = false
            VirtualCore.get().startup(base)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Virtual space engine failed to start", t)
            false
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (engineUp) {
            try {
                VirtualCore.get().initialize(object : VirtualCore.VirtualInitializer() {})
                VirtualSpace.engineStarted = true
            } catch (t: Throwable) {
                Log.e(TAG, "Virtual space engine failed to initialize", t)
            }
        }
        // Never let a virtual-space engine problem take the calculator/vault down with it:
        // if startup failed we are certainly in a process that needs the vault repository
        // (stub processes have no UI and an unused repository is harmless).
        val isMain = if (!engineUp) {
            true
        } else {
            try {
                VirtualCore.get().isMainProcess
            } catch (t: Throwable) {
                Log.w(TAG, "Could not determine process type", t)
                true
            }
        }
        if (isMain) {
            repository = VaultRepository(this)
        }
    }

    companion object {
        private const val TAG = "CalcVault"
    }
}
