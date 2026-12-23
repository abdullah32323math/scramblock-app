package com.scramblock.app.admin

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.scramblock.app.data.Store

/** Device admin: while it is active, Android refuses to uninstall this app. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return when {
            Store.activeSession() != null -> "A session is running. Turning this off counts as breaking your commitment."
            Store.current.hasLongTermBlocks -> "Your forbidden apps, websites and Settings pages will no longer be protected from someone uninstalling Scramblock."
            else -> "Scramblock will no longer be protected from being uninstalled."
        }
    }

    override fun onDisabled(context: Context, intent: Intent) {
        com.scramblock.app.guard.Engine.countTamper()
        com.scramblock.app.guard.GuardService.start(context)
    }
}
