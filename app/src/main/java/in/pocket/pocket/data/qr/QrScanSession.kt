package `in`.marxen.pocket.data.qr

object QrScanSession {
    private var scannedUri: String? = null

    fun set(rawUri: String) {
        scannedUri = rawUri
    }

    fun consume(): String? = scannedUri.also { scannedUri = null }
}
