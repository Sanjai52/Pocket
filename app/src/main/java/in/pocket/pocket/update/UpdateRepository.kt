package `in`.marxen.pocket.update

import android.content.Context
import `in`.marxen.pocket.data.prefs.PocketPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class UpdateRepository(
    private val context: Context,
    private val prefs: PocketPrefs,
    private val checker: UpdateChecker = UpdateChecker(),
) {
    suspend fun check(force: Boolean = false): UpdateCheckResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val enabled = prefs.autoUpdateEnabled.first()
        val lastCheckAt = prefs.updateLastCheckAt.first()
        if (!UpdateCheckGate.shouldCheck(now, lastCheckAt, enabled, force)) {
            return@withContext UpdateCheckResult.Skipped
        }

        val device = UpdateDeviceStateFactory.create(context, prefs.updateLastSerial.first())
        val result = checker.check(device)

        when (result) {
            is UpdateCheckResult.UpToDate -> {
                prefs.setUpdateLastCheckAt(now)
                prefs.setUpdateLastSerial(result.feedSerial)
            }
            is UpdateCheckResult.Paused -> {
                prefs.setUpdateLastCheckAt(now)
                prefs.setUpdateLastSerial(result.feedSerial)
            }
            is UpdateCheckResult.Available -> {
                // Keep the serial uncommitted until the APK is staged, so a metered-network
                // check can be retried when Wi-Fi becomes available.
                prefs.setUpdateLastCheckAt(0L)
            }
            is UpdateCheckResult.Rejected -> {
                prefs.setUpdateLastCheckAt(now)
            }
            is UpdateCheckResult.Failed -> Unit
            UpdateCheckResult.Skipped -> Unit
        }

        result
    }
}
