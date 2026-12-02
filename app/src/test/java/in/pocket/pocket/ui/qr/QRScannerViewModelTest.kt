package `in`.marxen.pocket.ui.qr

import `in`.marxen.pocket.data.qr.ParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QRScannerViewModelTest {
    @Test
    fun `valid upi qr is accepted once`() {
        val vm = QRScannerViewModel()
        vm.onBarcodeScanned("upi://pay?pa=shop@okhdfcbank&pn=Shop&mc=5411")
        assertTrue(vm.uiState.value.scannedPayment is ParseResult.Valid)
        vm.onBarcodeScanned("upi://pay?pa=other@okhdfcbank&pn=Other&mc=5411")
        assertEquals(
            "shop@okhdfcbank",
            (vm.uiState.value.scannedPayment as ParseResult.Valid).payment.payeeVpa,
        )
    }

    @Test
    fun `non upi qr shows an error`() {
        val vm = QRScannerViewModel()
        vm.onBarcodeScanned("https://example.com")
        assertNull(vm.uiState.value.scannedPayment)
        assertEquals("This isn't a UPI payment QR", vm.uiState.value.error)
    }

    @Test
    fun `gallery error is surfaced`() {
        val vm = QRScannerViewModel()
        vm.onGalleryError("Could not read that image")
        assertEquals("Could not read that image", vm.uiState.value.error)
    }

    @Test
    fun `malformed escape shows an error instead of crashing`() {
        val vm = QRScannerViewModel()
        vm.onBarcodeScanned("upi://pay?pa=shop@okhdfcbank&tn=50% off")
        assertNull(vm.uiState.value.scannedPayment)
        assertEquals("Invalid QR: MALFORMED", vm.uiState.value.error)
    }
}
