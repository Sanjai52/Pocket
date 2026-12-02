package `in`.marxen.pocket.data.qr

import com.google.zxing.common.BitMatrix
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class UpiQrImageTest {
    @Test
    fun `maps modules to black and white pixels`() {
        val matrix = BitMatrix(2, 2)
        matrix.set(0, 0)
        matrix.set(1, 1)

        assertArrayEquals(
            intArrayOf(
                0xFF000000.toInt(),
                0xFFFFFFFF.toInt(),
                0xFFFFFFFF.toInt(),
                0xFF000000.toInt(),
            ),
            UpiQrImage.toArgb(matrix),
        )
    }
}
