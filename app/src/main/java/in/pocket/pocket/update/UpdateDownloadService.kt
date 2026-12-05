package `in`.marxen.pocket.update

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import `in`.marxen.pocket.PocketApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class UpdateDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        UpdateNotifications.createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val request = DownloadRequest.from(intent)
        if (request == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running.compareAndSet(false, true)) {
            return START_NOT_STICKY
        }

        val notification = UpdateNotifications.downloading(this, request.versionName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                UpdateNotifications.DOWNLOAD_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(UpdateNotifications.DOWNLOAD_NOTIFICATION_ID, notification)
        }

        scope.launch {
            try {
                val destination = File(filesDir, "updates/Pocket-${request.versionCode}.apk")
                val asset = UpdateAsset(
                    abi = "universal",
                    url = request.url,
                    sha256 = request.sha256,
                    sizeBytes = request.sizeBytes,
                    signerSha256 = request.signerSha256,
                )
                UpdateDownloader().download(asset, destination)

                val app = application as PocketApplication
                val staged = StagedUpdate(
                    versionCode = request.versionCode,
                    versionName = request.versionName,
                    path = destination.absolutePath,
                    sha256 = request.sha256,
                    signerSha256 = request.signerSha256,
                    feedSerial = request.feedSerial,
                )
                app.container.prefs.setStagedUpdate(staged)
                app.container.prefs.setUpdateLastSerial(request.feedSerial)
                UpdateNotifications.showReady(this@UpdateDownloadService, staged)
            } catch (e: Exception) {
                UpdateNotifications.showDownloadFailed(this@UpdateDownloadService, e.message)
            } finally {
                running.set(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private data class DownloadRequest(
        val url: String,
        val sha256: String,
        val sizeBytes: Long,
        val versionCode: Long,
        val versionName: String,
        val signerSha256: String,
        val feedSerial: Long,
    ) {
        companion object {
            fun from(intent: Intent?): DownloadRequest? {
                if (intent == null) return null
                val url = intent.getStringExtra(EXTRA_URL) ?: return null
                val sha256 = intent.getStringExtra(EXTRA_SHA256) ?: return null
                val versionName = intent.getStringExtra(EXTRA_VERSION_NAME) ?: return null
                val signerSha256 = intent.getStringExtra(EXTRA_SIGNER_SHA256) ?: return null
                val sizeBytes = intent.getLongExtra(EXTRA_SIZE_BYTES, 0L)
                val versionCode = intent.getLongExtra(EXTRA_VERSION_CODE, 0L)
                val feedSerial = intent.getLongExtra(EXTRA_FEED_SERIAL, 0L)
                if (url.isBlank() || sha256.length != 64 || versionName.isBlank() ||
                    signerSha256.length != 64 || sizeBytes <= 0 || versionCode <= 0 || feedSerial <= 0
                ) {
                    return null
                }
                return DownloadRequest(url, sha256, sizeBytes, versionCode, versionName, signerSha256, feedSerial)
            }
        }
    }

    companion object {
        private const val EXTRA_URL = "update_url"
        private const val EXTRA_SHA256 = "update_sha256"
        private const val EXTRA_SIZE_BYTES = "update_size_bytes"
        private const val EXTRA_VERSION_CODE = "update_version_code"
        private const val EXTRA_VERSION_NAME = "update_version_name"
        private const val EXTRA_SIGNER_SHA256 = "update_signer_sha256"
        private const val EXTRA_FEED_SERIAL = "update_feed_serial"

        fun start(context: Context, result: UpdateCheckResult.Available) {
            val intent = Intent(context, UpdateDownloadService::class.java).apply {
                putExtra(EXTRA_URL, result.asset.url)
                putExtra(EXTRA_SHA256, result.asset.sha256)
                putExtra(EXTRA_SIZE_BYTES, result.asset.sizeBytes)
                putExtra(EXTRA_VERSION_CODE, result.version.versionCode)
                putExtra(EXTRA_VERSION_NAME, result.version.versionName)
                putExtra(EXTRA_SIGNER_SHA256, result.asset.signerSha256)
                putExtra(EXTRA_FEED_SERIAL, result.feedSerial)
            }
            context.startForegroundService(intent)
        }
    }
}
