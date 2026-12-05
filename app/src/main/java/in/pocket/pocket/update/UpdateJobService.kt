package `in`.marxen.pocket.update

import android.app.job.JobParameters
import android.app.job.JobService
import `in`.marxen.pocket.PocketApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class UpdateJobService : JobService() {
    private var scope: CoroutineScope? = null

    override fun onCreate() {
        super.onCreate()
        UpdateNotifications.createChannels(this)
    }

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = application as? PocketApplication ?: return false
        val jobScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = jobScope

        jobScope.launch {
            try {
                val result = app.container.updateRepository.check(force = false)
                if (result is UpdateCheckResult.Available) {
                    val staged = app.container.prefs.stagedUpdate.first()
                    when {
                        staged != null && staged.versionCode >= result.version.versionCode -> {
                            UpdateNotifications.showReady(app, staged)
                        }
                        UpdateNetwork.isUnmetered(app) -> {
                            runCatching { UpdateDownloadService.start(app, result) }
                                .onFailure {
                                    UpdateNotifications.showAvailable(app, result.version.versionName)
                                }
                        }
                        else -> {
                            UpdateNotifications.showAvailable(app, result.version.versionName)
                        }
                    }
                }
            } catch (_: Exception) {
                // A failed periodic check is retried by the next scheduled job.
            } finally {
                params?.let { jobFinished(it, false) }
                jobScope.cancel()
                scope = null
            }
        }

        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        scope?.cancel()
        scope = null
        return true
    }
}
