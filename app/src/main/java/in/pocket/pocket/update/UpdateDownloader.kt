package `in`.marxen.pocket.update

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

class UpdateDownloadException(message: String, cause: Throwable? = null) : Exception(message, cause)

class UpdateDownloader {
    fun download(asset: UpdateAsset, destination: File) {
        HttpFetcher.withStream(asset.url, UpdateConfig.MAX_APK_BYTES) { input ->
            writeAndVerify(input, asset, destination)
        }
    }

    internal fun writeAndVerify(input: InputStream, asset: UpdateAsset, destination: File) {
        val parent = destination.parentFile
            ?: throw UpdateDownloadException("Update destination has no parent directory")
        if (!parent.exists() && !parent.mkdirs()) {
            throw UpdateDownloadException("Could not create the update directory")
        }

        val partial = File(parent, destination.name + ".part")
        partial.delete()
        destination.delete()

        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            partial.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > asset.sizeBytes || total > UpdateConfig.MAX_APK_BYTES) {
                        throw UpdateDownloadException("Downloaded file is larger than expected")
                    }
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
            }

            if (total != asset.sizeBytes) {
                throw UpdateDownloadException("Downloaded file size does not match the update feed")
            }

            val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualSha256.equals(asset.sha256, ignoreCase = true)) {
                throw UpdateDownloadException("Downloaded APK hash does not match the update feed")
            }

            if (!partial.renameTo(destination)) {
                partial.copyTo(destination, overwrite = true)
                partial.delete()
            }
        } catch (e: UpdateDownloadException) {
            partial.delete()
            destination.delete()
            throw e
        } catch (e: Exception) {
            partial.delete()
            destination.delete()
            throw UpdateDownloadException("Update download failed: ${e.message}", e)
        } finally {
            runCatching { input.close() }
        }
    }
}
