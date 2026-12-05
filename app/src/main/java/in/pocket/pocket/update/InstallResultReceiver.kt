package `in`.marxen.pocket.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import `in`.marxen.pocket.PocketApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmation == null) {
                    UpdateNotifications.showInstallFailed(
                        context,
                        "The installer did not provide a confirmation prompt.",
                    )
                    return
                }
                confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirmation) }
                    .onFailure {
                        UpdateNotifications.showInstallFailed(context, it.message)
                    }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                val app = context.applicationContext as? PocketApplication
                if (app != null) {
                    CoroutineScope(Dispatchers.IO).launch {
                        app.container.prefs.clearStagedUpdate()
                    }
                }
                UpdateNotifications.showInstalled(context)
            }

            else -> UpdateNotifications.showInstallFailed(
                context,
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
            )
        }
    }
}
