package io.github.leonfox28.hyperosfcmguard.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.leonfox28.hyperosfcmguard.core.MilletGuardManager
import io.github.leonfox28.hyperosfcmguard.data.AppPreferences

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action != Intent.ACTION_BOOT_COMPLETED &&
                action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
                action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val prefs = AppPreferences.get(context)
        if (!prefs.settings.value.autoGuardEnabled) return

        MilletGuardManager.ensureProtected(
            context = context,
            requiredPackages = prefs.settings.value.pinnedPackages,
            reason = "开机/更新自启",
        )
        runCatching { GuardForegroundService.start(context) }
    }
}
