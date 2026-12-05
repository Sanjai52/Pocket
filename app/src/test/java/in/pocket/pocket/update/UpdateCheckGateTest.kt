package `in`.marxen.pocket.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class UpdateCheckGateTest {

    @Test
    fun `disabled automatic checks are skipped`() {
        assertFalse(
            UpdateCheckGate.shouldCheck(
                nowMs = 1_000_000,
                lastCheckAtMs = 0,
                enabled = false,
                force = false,
            ),
        )
    }

    @Test
    fun `manual check runs even when automatic checks are disabled`() {
        assertTrue(
            UpdateCheckGate.shouldCheck(
                nowMs = 1_000_000,
                lastCheckAtMs = 0,
                enabled = false,
                force = true,
            ),
        )
    }

    @Test
    fun `first automatic check runs immediately`() {
        assertTrue(
            UpdateCheckGate.shouldCheck(
                nowMs = 1_000_000,
                lastCheckAtMs = 0,
                enabled = true,
                force = false,
            ),
        )
    }

    @Test
    fun `automatic check waits for the interval`() {
        val now = TimeUnit.HOURS.toMillis(UpdateConfig.CHECK_INTERVAL_HOURS)
        assertFalse(
            UpdateCheckGate.shouldCheck(
                nowMs = now,
                lastCheckAtMs = 1,
                enabled = true,
                force = false,
            ),
        )
    }

    @Test
    fun `automatic check runs after the interval`() {
        val interval = TimeUnit.HOURS.toMillis(UpdateConfig.CHECK_INTERVAL_HOURS)
        assertTrue(
            UpdateCheckGate.shouldCheck(
                nowMs = interval + 2,
                lastCheckAtMs = 1,
                enabled = true,
                force = false,
            ),
        )
    }
}
