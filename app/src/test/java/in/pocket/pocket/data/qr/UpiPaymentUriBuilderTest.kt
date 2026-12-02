package `in`.marxen.pocket.data.qr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiPaymentUriBuilderTest {
    private fun payment(raw: String) =
        (UpiQrParser.parse(raw) as ParseResult.Valid).payment

    @Test
    fun `adds amount to an unsigned merchant qr`() {
        val result = UpiPaymentUriBuilder.build(
            payment("upi://pay?pa=shop@okhdfcbank&pn=My%20Shop&mc=5411&tr=T1"),
            1234,
        )
        assertEquals(
            "upi://pay?pa=shop@okhdfcbank&pn=My%20Shop&mc=5411&tr=T1&am=12.34&cu=INR",
            result.uri,
        )
        assertFalse(result.signatureDropped)
    }

    @Test
    fun `changing a signed amount drops sign once`() {
        val result = UpiPaymentUriBuilder.build(
            payment("upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411&am=10.00&sign=abc&cu=INR"),
            2500,
        )
        assertEquals(
            "upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411&am=25.00&cu=INR",
            result.uri,
        )
        assertTrue(result.signatureDropped)
        assertEquals(1, result.uri.split("&am=").size - 1)
        assertEquals(0, result.uri.split("&sign=").size - 1)
    }

    @Test
    fun `unchanged signed amount passes the raw uri through`() {
        val raw = "upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411&am=10.00&sign=abc&cu=INR"
        val result = UpiPaymentUriBuilder.build(payment(raw), 1000)
        assertEquals(raw, result.uri)
        assertFalse(result.signatureDropped)
    }

    @Test
    fun `preserves raw percent encoding`() {
        val result = UpiPaymentUriBuilder.build(
            payment("upi://pay?pa=shop@okhdfcbank&pn=My%20Shop&mc=5411"),
            100,
        )
        assertTrue(result.uri.contains("pn=My%20Shop"))
        assertFalse(result.uri.contains("pn=My+Shop"))
    }
}
