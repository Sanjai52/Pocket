package `in`.marxen.pocket.data.qr

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

object UpiShareIntent {
    const val MIME_TYPE = "image/png"

    fun build(context: Context, packageName: String, imageUri: Uri): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, imageUri)
            clipData = ClipData.newUri(context.contentResolver, "UPI QR", imageUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Keep the UPI app in its own task. Otherwise it can sit on top of
            // Pocket's task and the user has to close it before Pocket resumes.
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setPackage(packageName)
        }

    fun canReceive(packageManager: PackageManager, packageName: String): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE
            setPackage(packageName)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }
        return resolved.any { result ->
            result.activityInfo?.packageName == packageName
        }
    }
}
