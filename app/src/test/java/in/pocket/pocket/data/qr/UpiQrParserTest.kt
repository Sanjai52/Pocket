package `in`.marxen.pocket.data.qr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiQrParserTest {
    @Test
    fun `parses a merchant static qr`() {
        val payment = (UpiQrParser.parse(
            "upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411&tr=T1&tn=Lunch",
        ) as ParseResult.Valid).payment
        assertEquals("shop@okhdfcbank", payment.payeeVpa)
        assertEquals("Shop", payment.payeeName)
        assertEquals("5411", payment.merchantCategoryCode)
        assertNull(payment.qrAmountPaise)
        assertFalse(payment.hasSignature)
        assertEquals(QrKind.MERCHANT_STATIC, payment.kind)
    }

    @Test
    fun `parses a signed dynamic qr`() {
        val payment = (UpiQrParser.parse(
            "upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411&am=10.00&sign=abc&cu=INR",
        ) as ParseResult.Valid).payment
        assertEquals(1000L, payment.qrAmountPaise)
        assertTrue(payment.hasSignature)
        assertEquals(QrKind.MERCHANT_DYNAMIC, payment.kind)
    }

    @Test
    fun `rejects a non upi payload`() {
        assertEquals(ParseResult.NotUpi, UpiQrParser.parse("https://example.com"))
    }

    @Test
    fun `rejects a bad vpa`() {
        assertEquals(ParseResult.Invalid(ParseReason.BAD_VPA), UpiQrParser.parse("upi://pay?pa=nope"))
    }

    @Test
    fun `rejects non inr`() {
        assertEquals(
            ParseResult.Invalid(ParseReason.NON_INR),
            UpiQrParser.parse("upi://pay?pa=shop@okhdfcbank&mc=5411&cu=USD"),
        )
    }

    @Test
    fun `rejects duplicate pa`() {
        assertEquals(
            ParseResult.Invalid(ParseReason.DUPLICATE_PARAM),
            UpiQrParser.parse("upi://pay?pa=a@okhdfcbank&pa=b@okhdfcbank"),
        )
    }

    @Test
    fun `parses mam and treats am zero as absent`() {
        val payment = (UpiQrParser.parse(
            "upi://pay?pa=shop@okhdfcbank&mc=5411&am=0.00&mam=5.00",
        ) as ParseResult.Valid).payment
        assertNull(payment.qrAmountPaise)
        assertEquals(500L, payment.minAmountPaise)
    }

    @Test
    fun `rejects malformed percent escapes without crashing`() {
        assertEquals(
            ParseResult.Invalid(ParseReason.MALFORMED),
            UpiQrParser.parse("upi://pay?pa=shop@okhdfcbank&tn=50% off"),
        )
    }

    @Test
    fun `blank payee name is treated as absent`() {
        val payment = (UpiQrParser.parse(
            "upi://pay?pa=shop@okhdfcbank&pn=%20%20&mc=5411",
        ) as ParseResult.Valid).payment
        assertNull(payment.payeeName)
    }
}
