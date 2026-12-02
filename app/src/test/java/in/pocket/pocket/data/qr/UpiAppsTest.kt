package `in`.marxen.pocket.data.qr

import org.junit.Assert.assertEquals
import org.junit.Test

class UpiAppsTest {
    @Test
    fun `known payment apps come before other apps`() {
        val sorted = UpiApps.sortForDisplay(
            listOf(
                UpiApp("com.example.navi", "Navi"),
                UpiApp("com.google.android.apps.nbu.paisa.user", "Google Pay"),
                UpiApp("in.org.npci.upiapp", "BHIM"),
            ),
        )

        assertEquals(
            listOf("Google Pay", "BHIM", "Navi"),
            sorted.map { it.label },
        )
    }

    @Test
    fun `duplicate packages keep one tile`() {
        val sorted = UpiApps.sortForDisplay(
            listOf(
                UpiApp("com.example.upi", "Example UPI"),
                UpiApp("com.example.upi", "Example UPI"),
            ),
        )

        assertEquals(1, sorted.size)
    }

    @Test
    fun `image share list excludes apps that cannot receive the image`() {
        val filtered = UpiApps.onlyImageShareCapable(
            apps = listOf(
                UpiApp("com.example.noshare", "No Share"),
                UpiApp("com.google.android.apps.nbu.paisa.user", "Google Pay"),
                UpiApp("in.org.npci.upiapp", "BHIM"),
            ),
            canReceive = { it != "com.example.noshare" },
        )

        assertEquals(
            listOf("Google Pay", "BHIM"),
            filtered.map { it.label },
        )
    }
}
