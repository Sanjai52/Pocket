package `in`.marxen.pocket.update

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.util.zip.GZIPInputStream

object HttpFetcher {
    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val USER_AGENT = "Pocket-Updater/1"

    fun readBytes(url: String, maxBytes: Int): ByteArray {
        return withStream(url, maxBytes.toLong()) { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw IOException("Response exceeds the allowed size")
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }
    }

    fun <T> withStream(url: String, maxBytes: Long? = null, block: (InputStream) -> T): T {
        val connection = open(url)
        try {
            val declaredLength = connection.contentLengthLong
            if (maxBytes != null && declaredLength > maxBytes) {
                throw IOException("Response exceeds the allowed size")
            }
            val raw = connection.inputStream
            val input = if (connection.contentEncoding.equals("gzip", ignoreCase = true)) {
                GZIPInputStream(raw)
            } else {
                raw
            }
            return input.use(block)
        } finally {
            connection.disconnect()
        }
    }

    private fun open(initialUrl: String): HttpURLConnection {
        var current = parse(initialUrl)
        var redirects = 0

        while (true) {
            validate(current)
            val connection = current.toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", "application/json, application/octet-stream")

            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank() || ++redirects > MAX_REDIRECTS) {
                    throw IOException("Too many update-download redirects")
                }
                current = current.resolve(location)
                continue
            }

            if (code !in 200..299) {
                connection.disconnect()
                throw IOException("Update request failed with HTTP $code")
            }

            return connection
        }
    }

    private fun parse(url: String): URI {
        return try {
            URI(url)
        } catch (e: Exception) {
            throw IOException("Invalid update URL", e)
        }
    }

    private fun validate(uri: URI) {
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw IOException("Only HTTPS update URLs are allowed")
        }
        val host = uri.host ?: throw IOException("Update URL has no host")
        if (!UpdateConfig.isAllowedDownloadHost(host)) {
            throw IOException("Unapproved update host: $host")
        }
    }
}
