package com.scramblock.app.admin

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.UserManager
import com.scramblock.app.data.Store

/**
 * Device admin, which stops Scramblock from being uninstalled while it's switched on.
 *
 * Earlier builds also offered an optional device owner mode, set up over ADB. It is gone, but a phone
 * may still have it set up. [retireOwnerMode] then quietly undoes everything that mode could have
 * switched on and gives up ownership, outside a running session.
 */
object Owner {
    fun admin(context: Context) = ComponentName(context, AdminReceiver::class.java)
    private fun dpm(context: Context) = context.getSystemService(DevicePolicyManager::class.java)

    fun isAdmin(context: Context): Boolean = try { dpm(context).isAdminActive(admin(context)) } catch (_: Exception) { false }
    private fun isOwner(context: Context): Boolean = try { dpm(context).isDeviceOwnerApp(context.packageName) } catch (_: Exception) { false }

    /** Every restriction the old device owner mode could set. */
    private val oldRestrictions = listOf(
        UserManager.DISALLOW_SAFE_BOOT,
        UserManager.DISALLOW_FACTORY_RESET,
        UserManager.DISALLOW_CONFIG_DATE_TIME,
        UserManager.DISALLOW_DEBUGGING_FEATURES,
    )

    /**
     * If this phone still has Scramblock as device owner from an earlier build, lift its restrictions,
     * the uninstall block and any app suspensions, then give up ownership. Waits while a session runs,
     * so a session started under the old rules ends under them; it runs again when the session ends.
     * Safe to call often: it does nothing once ownership is gone.
     */
    fun retireOwnerMode(context: Context) {
        if (!isOwner(context) || Store.activeSession() != null) return
        val d = dpm(context)
        val a = admin(context)
        try { d.setUninstallBlocked(a, context.packageName, false) } catch (_: Exception) {}
        for (r in oldRestrictions) try { d.clearUserRestriction(a, r) } catch (_: Exception) {}
        try {
            val pm = context.packageManager
            val suspended = pm.getInstalledApplications(0).map { it.packageName }
                .filter { p -> try { d.isPackageSuspended(a, p) } catch (_: Exception) { false } }
            val release = (suspended + Store.current.suspendedByUs).distinct()
            if (release.isNotEmpty()) d.setPackagesSuspended(a, release.toTypedArray(), false)
        } catch (_: Exception) {}
        Store.update { it.copy(suspendedByUs = emptySet()) }
        try { d.clearDeviceOwnerApp(context.packageName) } catch (_: Exception) {}
    }

    /** Remove device admin (outside sessions only), so the app can be uninstalled. */
    fun removeAdmin(context: Context): Boolean {
        if (Store.activeSession() != null) return false
        retireOwnerMode(context)
        return try { dpm(context).removeActiveAdmin(admin(context)); true } catch (_: Exception) { false }
    }
}
