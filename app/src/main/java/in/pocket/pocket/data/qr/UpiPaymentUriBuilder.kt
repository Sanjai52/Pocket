package `in`.marxen.pocket.data.qr

import java.util.Locale

data class RebuiltUpiUri(
    val uri: String,
    val signatureDropped: Boolean,
)

object UpiPaymentUriBuilder {
    fun build(scanned: ScannedUpiPayment, amountPaise: Long): RebuiltUpiUri {
        require(amountPaise > 0) { "amountPaise must be positive" }
        if (scanned.qrAmountPaise == amountPaise) {
            return RebuiltUpiUri(scanned.rawUri, signatureDropped = false)
        }

        val base = scanned.rawUri.substringBefore('?')
        val query = scanned.rawUri.substringAfter('?', "")
        val kept = query.split('&')
            .filter { it.isNotEmpty() }
            .filterNot { pair ->
                val key = pair.substringBefore('=').lowercase(Locale.ROOT)
                key == "am" || key == "sign" || key == "cu"
            }

        val rebuilt = buildString {
            append(base)
            append('?')
            append(kept.joinToString("&"))
            if (kept.isNotEmpty()) append('&')
            append("am=").append(QrAmount.format(amountPaise))
            append("&cu=INR")
        }
        return RebuiltUpiUri(rebuilt, signatureDropped = scanned.hasSignature)
    }
}
