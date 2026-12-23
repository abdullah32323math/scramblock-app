package com.scramblock.app.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.scramblock.app.admin.Owner

/** Brings protection back after a restart or an app update. The session's end time is kept on disk. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        GuardService.start(context)
        Engine.tick(context)
        Alarms.reschedule(context)
        Owner.retireOwnerMode(context)
        com.scramblock.app.data.UsageInsights.scheduleDailySave(context)
    }
}
