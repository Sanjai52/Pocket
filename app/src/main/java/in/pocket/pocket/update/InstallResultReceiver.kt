package `in`.marxen.pocket.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import `in`.marxen.pocket.PocketApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_SUCCESS) {
            val app = context.applicationContext as? PocketApplication
            if (app != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    app.container.prefs.clearStagedUpdate()
                }
            }
            UpdateNotifications.showInstalled(context)
        } else {
            UpdateNotifications.showInstallFailed(
                context,
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
            )
        }
    }
}
