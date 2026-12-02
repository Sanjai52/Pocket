package `in`.marxen.pocket.ui.qr

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import `in`.marxen.pocket.data.qr.ParseResult
import `in`.marxen.pocket.data.qr.UpiQrParser

data class QRScannerUiState(
    val isScanning: Boolean = true,
    val error: String? = null,
    val scannedPayment: ParseResult? = null,
)

class QRScannerViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(QRScannerUiState())
    val uiState: StateFlow<QRScannerUiState> = _uiState.asStateFlow()

    fun onBarcodeScanned(rawValue: String) {
        if (_uiState.value.scannedPayment != null) return

        when (val result = UpiQrParser.parse(rawValue)) {
            is ParseResult.Valid -> _uiState.update {
                it.copy(scannedPayment = result, isScanning = false)
            }
            is ParseResult.Invalid -> _uiState.update {
                it.copy(error = "Invalid QR: ${result.reason}")
            }
            is ParseResult.NotUpi -> _uiState.update {
                it.copy(error = "This isn't a UPI payment QR")
            }
        }
    }

    fun onGalleryError(message: String) {
        _uiState.update { it.copy(error = message) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}
