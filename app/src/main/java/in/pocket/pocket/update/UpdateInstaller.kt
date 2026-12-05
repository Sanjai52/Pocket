package `in`.marxen.pocket.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File

class UpdateInstallException(message: String, cause: Throwable? = null) : Exception(message, cause)

object UpdateInstaller {
    fun canInstall(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun install(context: Context, update: StagedUpdate) {
        if (!canInstall(context)) {
            throw UpdateInstallException("Allow Pocket to install unknown apps first")
        }

        val file = File(update.path)
        if (!file.isFile || file.length() <= 0) {
            throw UpdateInstallException("The downloaded update file is missing")
        }

        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
        }
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)

        try {
            file.inputStream().use { input ->
                session.openWrite("base.apk", 0, file.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }

            val resultIntent = Intent(context, InstallResultReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, resultIntent, flags)
            session.commit(pendingIntent.intentSender)
        } catch (e: Exception) {
            runCatching { session.abandon() }
            throw UpdateInstallException("Could not start the installer: ${e.message}", e)
        } finally {
            runCatching { session.close() }
        }
    }
}
