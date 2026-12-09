package com.nothing.essentialremapper.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nothing.essentialremapper.model.AppExecutors
import com.nothing.essentialremapper.model.ConfigStore
import com.nothing.essentialremapper.model.PrivilegeMode
import com.nothing.essentialremapper.privilege.PrivilegeManager

/**
 * Restarts RootInputService automatically after device reboot when screen-off root monitoring is enabled.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return

        val appCtx = context.applicationContext
        val config = ConfigStore(appCtx)
        if (!config.rootScreenOffEnabled) return

        val pendingResult = goAsync()
        AppExecutors.io.execute {
            try {
                if (PrivilegeManager.resolveEffectiveMode(config) == PrivilegeMode.ROOT && PrivilegeManager.hasRoot()) {
                    appCtx.startForegroundService(Intent(appCtx, RootInputService::class.java))
                }
            } catch (_: Throwable) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
