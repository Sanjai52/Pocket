package `in`.marxen.pocket.ui.qr

import `in`.marxen.pocket.data.qr.ParseResult
import `in`.marxen.pocket.data.qr.UpiQrParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BASE = "upi://pay?pa=shop@okhdfcbank&mc=5411"

private fun payment(raw: String) =
    (UpiQrParser.parse(raw) as ParseResult.Valid).payment

class PaymentSetupValidatorTest {
    @Test
    fun `rejects empty amount`() {
        assertNotNull(PaymentSetupValidator.validateAmount(payment(BASE), "").error)
    }

    @Test
    fun `accepts two decimals`() {
        assertEquals(1234L, PaymentSetupValidator.validateAmount(payment(BASE), "12.34").amountPaise)
    }

    @Test
    fun `rejects three decimals`() {
        assertNotNull(PaymentSetupValidator.validateAmount(payment(BASE), "12.345").error)
    }

    @Test
    fun `enforces mam`() {
        val result = PaymentSetupValidator.validateAmount(payment("$BASE&mam=5.00"), "4.99")
        assertNotNull(result.error)
        assertNull(result.amountPaise)
    }

    @Test
    fun `warns when a signed amount changes`() {
        val result = PaymentSetupValidator.validateAmount(payment("$BASE&am=10.00&sign=abc"), "25.00")
        assertTrue(result.willDropSignature)
    }

    @Test
    fun `does not warn when a signed amount is unchanged`() {
        val result = PaymentSetupValidator.validateAmount(payment("$BASE&am=10.00&sign=abc"), "10.00")
        assertFalse(result.willDropSignature)
    }
}
