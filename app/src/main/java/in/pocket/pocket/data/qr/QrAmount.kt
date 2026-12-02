package `in`.marxen.pocket.data.qr

import java.math.BigDecimal

object QrAmount {
    private val MAX = BigDecimal("999999999.99")

    fun parse(input: String): Long? {
        val cleaned = input.replace(",", "").replace("₹", "").trim()
        if (cleaned.isEmpty()) return null
        val value = runCatching { BigDecimal(cleaned) }.getOrNull() ?: return null
        if (value <= BigDecimal.ZERO || value > MAX) return null
        if (value.stripTrailingZeros().scale() > 2) return null
        return runCatching { value.movePointRight(2).longValueExact() }.getOrNull()
    }

    fun format(paise: Long): String {
        require(paise > 0) { "paise must be positive" }
        return BigDecimal.valueOf(paise, 2).toPlainString()
    }
}
