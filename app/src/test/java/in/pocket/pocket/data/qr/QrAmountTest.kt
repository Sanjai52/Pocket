package `in`.marxen.pocket.data.qr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrAmountTest {
    @Test
    fun `parses rupees to paise`() {
        assertEquals(100L, QrAmount.parse("1"))
        assertEquals(150L, QrAmount.parse("1.5"))
        assertEquals(150L, QrAmount.parse("1.50"))
        assertEquals(123456L, QrAmount.parse("1,234.56"))
    }

    @Test
    fun `rejects invalid amounts`() {
        assertNull(QrAmount.parse(""))
        assertNull(QrAmount.parse("0"))
        assertNull(QrAmount.parse("-1"))
        assertNull(QrAmount.parse("1.234"))
        assertNull(QrAmount.parse("abc"))
    }

    @Test
    fun `formats paise with two decimals`() {
        assertEquals("12.34", QrAmount.format(1234))
    }
}
