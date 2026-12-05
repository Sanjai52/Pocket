package `in`.marxen.pocket

import android.app.Application
import `in`.marxen.pocket.data.local.AppContainer
import `in`.marxen.pocket.update.UpdateNotifications
import `in`.marxen.pocket.update.UpdateScheduler

class PocketApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        UpdateNotifications.createChannels(this)
        UpdateScheduler.sync(this, container.prefs)
    }
}
