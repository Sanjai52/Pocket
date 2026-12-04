package `in`.marxen.pocket.update

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import `in`.marxen.pocket.data.prefs.PocketPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

object UpdateScheduler {
    fun schedule(context: Context) {
        val jobScheduler = context.getSystemService(JobScheduler::class.java) ?: return
        val component = ComponentName(context, UpdateJobService::class.java)
        val job = JobInfo.Builder(UpdateConfig.UPDATE_JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(TimeUnit.HOURS.toMillis(UpdateConfig.CHECK_INTERVAL_HOURS))
            .setPersisted(true)
            .build()

        runCatching { jobScheduler.schedule(job) }
    }

    fun cancel(context: Context) {
        context.getSystemService(JobScheduler::class.java)?.cancel(UpdateConfig.UPDATE_JOB_ID)
    }

    fun ensureScheduled(context: Context, enabled: Boolean) {
        if (enabled) schedule(context) else cancel(context)
    }

    fun sync(context: Context, prefs: PocketPrefs) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            ensureScheduled(context, prefs.autoUpdateEnabled.first())
        }
    }
}
