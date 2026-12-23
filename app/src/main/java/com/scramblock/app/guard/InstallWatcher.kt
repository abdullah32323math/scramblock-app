package com.scramblock.app.guard

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.scramblock.app.R
import com.scramblock.app.data.Store

/** Reacts the moment a forbidden app lands on the phone, from the Play Store or anywhere else. */
object InstallWatcher {
    fun onPackageAdded(context: Context, pkg: String) {
        if (pkg == context.packageName) return
        val pm = context.packageManager
        val label = try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { null }
        val blocks = Store.current.installBlocks
        // A newly installed app that isn't forbidden is covered by a running whole-phone lock automatically.
        if (!Policy.matchesInstallBlock(pkg, label, blocks)) return
        val name = label ?: pkg
        Notifications.alert(context, context.getString(R.string.notif_install_blocked_title),
            context.getString(R.string.notif_install_blocked_text, name))
        Policy.noteOwnUninstallPrompt()
        try {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {}
    }
}
