package `in`.marxen.pocket.data.qr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.zxing.common.BitMatrix
import java.io.File

object UpiQrImage {
    private const val CACHE_DIR = "qr"
    private const val MAX_AGE_MS = 10 * 60 * 1000L

    fun toArgb(matrix: BitMatrix): IntArray {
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
        return pixels
    }

    fun toBitmap(matrix: BitMatrix): Bitmap =
        Bitmap.createBitmap(
            toArgb(matrix),
            matrix.width,
            matrix.height,
            Bitmap.Config.ARGB_8888,
        )

    fun writeToCache(context: Context, bitmap: Bitmap): Uri {
        val directory = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
        val now = System.currentTimeMillis()
        directory.listFiles()
            ?.filter { now - it.lastModified() > MAX_AGE_MS }
            ?.forEach { it.delete() }

        val file = File(directory, "upi_$now.png")
        file.outputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                "Could not encode the QR image"
            }
        }
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }

    fun clearCache(context: Context) {
        File(context.cacheDir, CACHE_DIR)
            .listFiles()
            ?.forEach { runCatching { it.delete() } }
    }
}
