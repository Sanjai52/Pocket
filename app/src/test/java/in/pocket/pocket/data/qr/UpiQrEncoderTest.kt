package `in`.marxen.pocket.data.qr

import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

private const val TEST_FIXTURE_URI =
    "upi://pay?pa=pocket.test@okhdfcbank&pn=Pocket%20Test%20Merchant&mc=5411&tr=POCKETTEST1&tn=Test%20payment&cu=INR"

class UpiQrEncoderTest {
    @Test
    fun `encodes and decodes the exact upi uri`() {
        val payload =
            "upi://pay?pa=pocket.test@okhdfcbank&pn=Pocket%20Test%20Merchant&mc=5411&tr=POCKETTEST1"

        val matrix = UpiQrEncoder.encode(payload)

        assertEquals(1024, matrix.width)
        assertEquals(1024, matrix.height)
        assertEquals(payload, decode(matrix))
    }

    @Test
    fun `writes the emulator fixture`() {
        val directory = File("build/test-qr").apply { mkdirs() }
        val file = File(directory, "upi-test.png")

        writePng(UpiQrEncoder.encode(TEST_FIXTURE_URI), file)

        assertTrue(file.length() > 0)
    }

    private fun decode(matrix: BitMatrix): String {
        val pixels = IntArray(matrix.width * matrix.height)
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                pixels[y * matrix.width + x] = if (matrix[x, y]) {
                    0xFF000000.toInt()
                } else {
                    0xFFFFFFFF.toInt()
                }
            }
        }
        val source = RGBLuminanceSource(matrix.width, matrix.height, pixels)
        return MultiFormatReader()
            .decode(BinaryBitmap(HybridBinarizer(source)))
            .text
    }

    private fun writePng(matrix: BitMatrix, file: File) {
        val image = BufferedImage(matrix.width, matrix.height, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                image.setRGB(
                    x,
                    y,
                    if (matrix[x, y]) 0x000000 else 0xFFFFFF,
                )
            }
        }
        ImageIO.write(image, "png", file)
    }
}
