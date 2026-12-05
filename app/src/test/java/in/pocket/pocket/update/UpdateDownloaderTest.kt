package `in`.marxen.pocket.update

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest

class UpdateDownloaderTest {

    private val bytes = "signed-pocket-apk".toByteArray()
    private val sha256 = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }

    @Test
    fun `valid download is written and verified`() {
        val destination = temporaryDestination()
        val asset = asset()

        UpdateDownloader().writeAndVerify(ByteArrayInputStream(bytes), asset, destination)

        assertTrue(destination.exists())
        assertArrayEquals(bytes, destination.readBytes())
        destination.delete()
    }

    @Test
    fun `hash mismatch removes the partial file`() {
        val destination = temporaryDestination()
        val asset = asset(sha256 = "c".repeat(64))

        assertThrows(UpdateDownloadException::class.java) {
            UpdateDownloader().writeAndVerify(ByteArrayInputStream(bytes), asset, destination)
        }

        assertFalse(destination.exists())
        assertFalse(File(destination.parentFile, destination.name + ".part").exists())
    }

    @Test
    fun `size mismatch removes the partial file`() {
        val destination = temporaryDestination()
        val asset = asset(sizeBytes = bytes.size.toLong() + 1)

        assertThrows(UpdateDownloadException::class.java) {
            UpdateDownloader().writeAndVerify(ByteArrayInputStream(bytes), asset, destination)
        }

        assertFalse(destination.exists())
        assertFalse(File(destination.parentFile, destination.name + ".part").exists())
    }

    private fun temporaryDestination(): File {
        val file = File(System.getProperty("java.io.tmpdir"), "pocket-update-${System.nanoTime()}.apk")
        file.delete()
        return file
    }

    private fun asset(
        sha256: String = this.sha256,
        sizeBytes: Long = bytes.size.toLong(),
    ) = UpdateAsset(
        abi = "arm64-v8a",
        url = "https://github.com/Sanjai52/Pocket/releases/download/v1.8/Pocket-arm64-v8a.apk",
        sha256 = sha256,
        sizeBytes = sizeBytes,
        signerSha256 = "b".repeat(64),
    )
}
