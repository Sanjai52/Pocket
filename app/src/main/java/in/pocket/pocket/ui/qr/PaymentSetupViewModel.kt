package `in`.marxen.pocket.ui.qr

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import `in`.marxen.pocket.core.date.asiaKolkataToday
import `in`.marxen.pocket.data.local.entity.CategoryEntity
import `in`.marxen.pocket.data.local.entity.SubcategoryEntity
import `in`.marxen.pocket.data.local.entity.TransactionEntity
import `in`.marxen.pocket.data.prefs.PocketPrefs
import `in`.marxen.pocket.data.qr.ParseResult
import `in`.marxen.pocket.data.qr.ScannedUpiPayment
import `in`.marxen.pocket.data.qr.UpiPaymentUriBuilder
import `in`.marxen.pocket.data.qr.UpiQrEncoder
import `in`.marxen.pocket.data.qr.UpiQrImage
import `in`.marxen.pocket.data.qr.UpiQrParser
import `in`.marxen.pocket.data.qr.UpiShareIntent
import `in`.marxen.pocket.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

data class PaymentSetupUiState(
    val payment: ScannedUpiPayment? = null,
    val amountInput: String = "",
    val amountPaise: Long? = null,
    val amountError: String? = null,
    val selectedCategoryId: Long? = null,
    val selectedSubcategoryId: Long? = null,
    val willDropSignature: Boolean = false,
    val isPreparingQr: Boolean = false,
    val showAppPicker: Boolean = false,
    val qrImageUri: Uri? = null,
    val shareIntent: Intent? = null,
    val showConfirm: Boolean = false,
    val navigateHome: Boolean = false,
    val message: String? = null,
    val showAddCategoryDialog: Boolean = false,
    val customCategoryName: String = "",
    val showAddSubcategoryDialog: Boolean = false,
    val customSubcategoryName: String = "",
)

@OptIn(ExperimentalCoroutinesApi::class)
class PaymentSetupViewModel(
    private val scannedPaymentUri: String,
    private val repository: TransactionRepository,
    private val prefs: PocketPrefs,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PaymentSetupUiState())
    val uiState: StateFlow<PaymentSetupUiState> = _uiState.asStateFlow()

    val categories: StateFlow<List<CategoryEntity>> = repository.getActiveCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subcategories: StateFlow<List<SubcategoryEntity>> = _uiState
        .map { it.selectedCategoryId }
        .distinctUntilChanged()
        .flatMapLatest { categoryId ->
            if (categoryId != null) {
                repository.getActiveSubcategoriesByCategoryId(categoryId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var pendingUpiUri: String? = null
    private var awaitingShareReturn = false

    init {
        when (val result = UpiQrParser.parse(scannedPaymentUri)) {
            is ParseResult.Valid -> _uiState.update {
                it.copy(payment = result.payment)
            }
            is ParseResult.Invalid -> _uiState.update {
                it.copy(message = "This QR code can't be used for a UPI payment")
            }
            is ParseResult.NotUpi -> _uiState.update {
                it.copy(message = "This isn't a UPI payment QR")
            }
        }

        viewModelScope.launch {
            try {
                val availableCategories = repository.getActiveCategories().first()
                val selectedCategoryId = PaymentCategorySelection.defaultCategoryId(
                    availableCategories,
                )

                if (selectedCategoryId == null) {
                    _uiState.update { it.copy(message = "Could not load categories") }
                } else {
                    _uiState.update { it.copy(selectedCategoryId = selectedCategoryId) }
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(message = "Could not load categories") }
            }
        }
    }

    fun onAmountChanged(input: String) {
        val payment = _uiState.value.payment ?: return
        val cleaned = input.replace(",", "").replace("\u20B9", "").trim()
        val validation = PaymentSetupValidator.validateAmount(payment, cleaned)

        _uiState.update {
            it.copy(
                amountInput = cleaned,
                amountPaise = validation.amountPaise,
                amountError = validation.error,
                willDropSignature = validation.willDropSignature,
            )
        }
    }

    fun onCategorySelected(categoryId: Long) {
        _uiState.update {
            it.copy(
                selectedCategoryId = categoryId,
                selectedSubcategoryId = null,
            )
        }
    }

    fun onSubcategorySelected(subcategoryId: Long) {
        if (_uiState.value.selectedCategoryId == null) return
        _uiState.update { it.copy(selectedSubcategoryId = subcategoryId) }
    }

    fun showAddCategoryDialog() {
        _uiState.update { it.copy(showAddCategoryDialog = true, customCategoryName = "") }
    }

    fun dismissAddCategoryDialog() {
        _uiState.update { it.copy(showAddCategoryDialog = false, customCategoryName = "") }
    }

    fun updateCustomCategoryName(name: String) {
        _uiState.update { it.copy(customCategoryName = name) }
    }

    fun addCustomCategory() {
        val name = _uiState.value.customCategoryName.trim()
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.insertCategory(CategoryEntity(name = name))
            _uiState.update {
                it.copy(
                    selectedCategoryId = id,
                    selectedSubcategoryId = null,
                    showAddCategoryDialog = false,
                    customCategoryName = "",
                )
            }
        }
    }

    fun showAddSubcategoryDialog() {
        if (_uiState.value.selectedCategoryId == null) return
        _uiState.update { it.copy(showAddSubcategoryDialog = true, customSubcategoryName = "") }
    }

    fun dismissAddSubcategoryDialog() {
        _uiState.update { it.copy(showAddSubcategoryDialog = false, customSubcategoryName = "") }
    }

    fun updateCustomSubcategoryName(name: String) {
        _uiState.update { it.copy(customSubcategoryName = name) }
    }

    fun addCustomSubcategory() {
        val name = _uiState.value.customSubcategoryName.trim()
        val categoryId = _uiState.value.selectedCategoryId ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.insertSubcategory(
                SubcategoryEntity(name = name, categoryId = categoryId),
            )
            _uiState.update {
                it.copy(
                    selectedSubcategoryId = id,
                    showAddSubcategoryDialog = false,
                    customSubcategoryName = "",
                )
            }
        }
    }

    fun onPayClicked() {
        val state = _uiState.value
        val payment = state.payment ?: return
        val amountPaise = state.amountPaise ?: return
        if (state.isPreparingQr) return

        if (state.selectedCategoryId == null) {
            _uiState.update { it.copy(message = "Select a category") }
            return
        }

        val rebuilt = try {
            UpiPaymentUriBuilder.build(payment, amountPaise)
        } catch (_: Exception) {
            _uiState.update { it.copy(message = "Could not prepare the payment") }
            return
        }

        pendingUpiUri = rebuilt.uri
        _uiState.update {
            it.copy(
                showAppPicker = true,
                willDropSignature = rebuilt.signatureDropped,
                message = null,
            )
        }
    }

    fun onAppSelected(context: Context, packageName: String) {
        val state = _uiState.value
        val upiUri = pendingUpiUri ?: return
        if (state.isPreparingQr) return
        if (!UpiShareIntent.canReceive(context.packageManager, packageName)) {
            _uiState.update {
                it.copy(message = "This app can't receive the QR image")
            }
            return
        }

        _uiState.update {
            it.copy(
                isPreparingQr = true,
                showAppPicker = false,
                message = null,
            )
        }

        // Stay ready for the user to come back from the UPI app, whether that app
        // finishes with a result or simply keeps running in its own task.
        awaitingShareReturn = true

        val appContext = context.applicationContext
        viewModelScope.launch {
            try {
                val imageUri = withContext(Dispatchers.IO) {
                    UpiQrImage.clearCache(appContext)
                    val bitmap = UpiQrImage.toBitmap(UpiQrEncoder.encode(upiUri))
                    UpiQrImage.writeToCache(appContext, bitmap)
                }
                _uiState.update {
                    it.copy(
                        isPreparingQr = false,
                        qrImageUri = imageUri,
                        shareIntent = UpiShareIntent.build(context, packageName, imageUri),
                    )
                }
            } catch (_: Exception) {
                awaitingShareReturn = false
                _uiState.update {
                    it.copy(
                        isPreparingQr = false,
                        showAppPicker = true,
                        message = "Could not prepare the QR image",
                    )
                }
            }
        }
    }

    fun onShareLaunched() {
        _uiState.update { it.copy(shareIntent = null) }
    }

    fun onShareLaunchFailed(message: String) {
        awaitingShareReturn = false
        _uiState.update {
            it.copy(
                isPreparingQr = false,
                shareIntent = null,
                showAppPicker = true,
                message = message,
            )
        }
    }

    /**
     * Called when Pocket comes back to the foreground. Some UPI apps keep their
     * payment screen open and never return an activity result, so the activity
     * result callback alone cannot be relied on for the confirmation prompt.
     */
    fun onScreenResumed(context: Context) {
        if (!awaitingShareReturn) return
        onShareReturned(context)
    }

    fun onShareReturned(context: Context) {
        if (!awaitingShareReturn) return
        awaitingShareReturn = false
        UpiQrImage.clearCache(context.applicationContext)
        pendingUpiUri = null
        _uiState.update {
            it.copy(
                showConfirm = true,
                showAppPicker = false,
                qrImageUri = null,
            )
        }
    }

    fun onDismissAppPicker(context: Context) {
        awaitingShareReturn = false
        UpiQrImage.clearCache(context.applicationContext)
        pendingUpiUri = null
        _uiState.update {
            it.copy(
                showAppPicker = false,
                qrImageUri = null,
            )
        }
    }

    fun onConfirmPaid() {
        val state = _uiState.value
        val payment = state.payment ?: return
        val amountPaise = state.amountPaise ?: return
        val categoryId = state.selectedCategoryId

        if (categoryId == null) {
            _uiState.update {
                it.copy(showConfirm = false, message = "Category not available")
            }
            return
        }

        viewModelScope.launch {
            val now = Instant.now()
            try {
                repository.insertTransaction(
                    TransactionEntity(
                        type = "EXPENSE",
                        amountPaise = amountPaise,
                        categoryId = categoryId,
                        subcategoryId = state.selectedSubcategoryId,
                        merchant = payment.payeeName ?: payment.payeeVpa,
                        transactionDate = asiaKolkataToday(),
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(showConfirm = false, message = "Could not record the payment")
                }
                return@launch
            }

            try {
                prefs.setLastSelectedCategory(categoryId)
            } catch (_: Exception) {
                // The expense is already recorded; a preference write must not trigger a retry.
            }

            _uiState.update {
                it.copy(showConfirm = false, navigateHome = true)
            }
        }
    }

    fun onDismissConfirm() {
        _uiState.update { it.copy(showConfirm = false, navigateHome = true) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    class Factory(
        private val scannedPaymentUri: String,
        private val repository: TransactionRepository,
        private val prefs: PocketPrefs,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PaymentSetupViewModel(scannedPaymentUri, repository, prefs) as T
        }
    }
}
