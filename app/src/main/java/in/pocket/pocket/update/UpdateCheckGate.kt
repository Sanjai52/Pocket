package `in`.marxen.pocket.update

import java.util.concurrent.TimeUnit

object UpdateCheckGate {
    fun shouldCheck(
        nowMs: Long,
        lastCheckAtMs: Long,
        enabled: Boolean,
        force: Boolean,
    ): Boolean {
        if (force) return true
        if (!enabled) return false
        if (lastCheckAtMs <= 0) return true
        val intervalMs = TimeUnit.HOURS.toMillis(UpdateConfig.CHECK_INTERVAL_HOURS)
        return nowMs - lastCheckAtMs >= intervalMs
    }
}
