package `in`.marxen.pocket.ui.qr

import `in`.marxen.pocket.core.money.formatPaiseAsRupees
import `in`.marxen.pocket.data.qr.QrAmount
import `in`.marxen.pocket.data.qr.ScannedUpiPayment

data class AmountValidation(
    val amountPaise: Long?,
    val error: String?,
    val willDropSignature: Boolean,
)

object PaymentSetupValidator {
    fun validateAmount(payment: ScannedUpiPayment, input: String): AmountValidation {
        val amountPaise = QrAmount.parse(input)
            ?: return AmountValidation(
                amountPaise = null,
                error = "Enter a valid amount",
                willDropSignature = false,
            )

        val minimum = payment.minAmountPaise
        if (minimum != null && amountPaise < minimum) {
            return AmountValidation(
                amountPaise = null,
                error = "Minimum amount is ${formatPaiseAsRupees(minimum)}",
                willDropSignature = false,
            )
        }

        return AmountValidation(
            amountPaise = amountPaise,
            error = null,
            willDropSignature = payment.hasSignature && amountPaise != payment.qrAmountPaise,
        )
    }
}
