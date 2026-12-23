package com.scramblock.app

import android.app.Application
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import com.scramblock.app.data.Vault
import com.scramblock.app.guard.GuardService
import com.scramblock.app.guard.Notifications

class ScramblockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TrustedClock.init(this)
        Vault.init(this)
        Store.init(this)
        Notifications.createChannels(this)
        if (Store.current.setupDone) GuardService.start(this)
    }
}
