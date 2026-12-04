package `in`.marxen.pocket.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import `in`.marxen.pocket.MainActivity
import `in`.marxen.pocket.R

object UpdateNotifications {
    private const val CHANNEL_ID = "pocket_updates"
    const val DOWNLOAD_NOTIFICATION_ID = 7201
    private const val READY_NOTIFICATION_ID = 7202
    private const val AVAILABLE_NOTIFICATION_ID = 7203
    private const val DOWNLOAD_FAILED_NOTIFICATION_ID = 7204
    private const val INSTALLED_NOTIFICATION_ID = 7205
    private const val INSTALL_FAILED_NOTIFICATION_ID = 7206

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Pocket updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Update checks, downloads, and installation prompts"
        }
        manager.createNotificationChannel(channel)
    }

    fun downloading(context: Context, versionName: String): Notification {
        return base(context, "Downloading Pocket $versionName", "Preparing the update…")
            .setOngoing(true)
            .setProgress(0, 0, true)
            .setOnlyAlertOnce(true)
            .build()
    }

    fun showAvailable(context: Context, versionName: String) {
        val notification = base(
            context,
            "Update available",
            "Pocket $versionName is available. Connect to Wi-Fi to download.",
        ).setContentIntent(openApp(context)).build()
        notify(context, AVAILABLE_NOTIFICATION_ID, notification)
    }

    fun showReady(context: Context, update: StagedUpdate) {
        val notification = base(
            context,
            "Update ready",
            "Pocket ${update.versionName} is ready. Open Pocket to install.",
        ).setContentIntent(openApp(context)).build()
        notify(context, READY_NOTIFICATION_ID, notification)
    }

    fun showDownloadFailed(context: Context, message: String?) {
        val notification = base(
            context,
            "Update download failed",
            message ?: "Open Pocket and try again from Settings.",
        ).setContentIntent(openApp(context)).build()
        notify(context, DOWNLOAD_FAILED_NOTIFICATION_ID, notification)
    }

    fun showInstalled(context: Context) {
        val notification = base(context, "Pocket updated", "The new version is installed.")
            .setContentIntent(openApp(context))
            .build()
        notify(context, INSTALLED_NOTIFICATION_ID, notification)
    }

    fun showInstallFailed(context: Context, message: String?) {
        val notification = base(
            context,
            "Update could not be installed",
            message ?: "Open Pocket to retry.",
        ).setContentIntent(openApp(context)).build()
        notify(context, INSTALL_FAILED_NOTIFICATION_ID, notification)
    }

    private fun base(context: Context, title: String, text: String): Notification.Builder {
        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
    }

    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun notify(context: Context, id: Int, notification: Notification) {
        context.getSystemService(NotificationManager::class.java)?.notify(id, notification)
    }
}
