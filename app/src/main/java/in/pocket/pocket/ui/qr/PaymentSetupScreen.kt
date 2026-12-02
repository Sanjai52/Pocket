package `in`.marxen.pocket.ui.qr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import `in`.marxen.pocket.core.money.formatPaiseAsRupees
import `in`.marxen.pocket.data.local.AppContainer
import `in`.marxen.pocket.data.local.entity.CategoryEntity
import `in`.marxen.pocket.data.local.entity.SubcategoryEntity
import `in`.marxen.pocket.data.qr.ScannedUpiPayment
import `in`.marxen.pocket.data.qr.UpiApp
import `in`.marxen.pocket.data.qr.UpiApps
import `in`.marxen.pocket.ui.common.CategoryGrid
import `in`.marxen.pocket.ui.common.SubcategoryChips
import `in`.marxen.pocket.ui.common.AddCategoryDialog
import `in`.marxen.pocket.ui.common.AddSubcategoryDialog
import `in`.marxen.pocket.ui.theme.PocketBeige
import `in`.marxen.pocket.ui.theme.PocketGreen
import `in`.marxen.pocket.ui.theme.PocketText
import `in`.marxen.pocket.ui.theme.PocketTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun PaymentSetupScreen(
    scannedPaymentUri: String,
    onBack: () -> Unit,
    onFinished: () -> Unit,
    appContainer: AppContainer,
    viewModel: PaymentSetupViewModel = viewModel(
        factory = PaymentSetupViewModel.Factory(
            scannedPaymentUri,
            appContainer.repository,
            appContainer.prefs,
        ),
    ),
) {
    val uiState by viewModel.uiState.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val subcategories by viewModel.subcategories.collectAsState()
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    val paymentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { _ ->
        viewModel.onShareReturned(context)
    }

    var refreshKey by remember { mutableIntStateOf(0) }
    var shareApps by remember { mutableStateOf<List<UpiApp>?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(refreshKey) {
        shareApps = withContext(Dispatchers.IO) {
            runCatching {
                UpiApps.imageShareApps(context.packageManager)
            }.getOrDefault(emptyList())
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.payment != null) {
        if (uiState.payment != null) {
            delay(150)
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(uiState.shareIntent) {
        val intent = uiState.shareIntent ?: return@LaunchedEffect
        try {
            paymentLauncher.launch(intent)
        } catch (_: Exception) {
            viewModel.onShareLaunchFailed("No UPI app can receive the QR image")
        } finally {
            viewModel.onShareLaunched()
        }
    }

    LaunchedEffect(uiState.navigateHome) {
        if (uiState.navigateHome) onFinished()
    }

    LaunchedEffect(uiState.message) {
        val message = uiState.message ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    val payment = uiState.payment
    if (payment == null) {
        PaymentUnavailable(onBack = onBack)
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PocketBeige)
            .imePadding(),
    ) {
        Header(onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PayeeLine(payment)
            AmountCard(
                uiState = uiState,
                focusRequester = focusRequester,
                onAmountChanged = viewModel::onAmountChanged,
                onDone = {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                },
            )
            CategoryCard(
                uiState = uiState,
                categories = categories,
                subcategories = subcategories,
                onCategorySelected = {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    viewModel.onCategorySelected(it)
                },
                onSubcategorySelected = viewModel::onSubcategorySelected,
                onAddCustomCategory = viewModel::showAddCategoryDialog,
                onAddCustomSubcategory = viewModel::showAddSubcategoryDialog,
            )
        }

        BottomCta(
            uiState = uiState,
            onPay = {
                keyboardController?.hide()
                focusManager.clearFocus()
                viewModel.onPayClicked()
            },
            onClose = {
                keyboardController?.hide()
                focusManager.clearFocus()
                onFinished()
            },
        )
    }

    if (uiState.showAppPicker) {
        UpiAppPickerSheet(
            apps = shareApps,
            onAppSelected = {
                keyboardController?.hide()
                focusManager.clearFocus()
                viewModel.onAppSelected(context, it)
            },
            onDismiss = {
                keyboardController?.hide()
                focusManager.clearFocus()
                viewModel.onDismissAppPicker(context)
            },
        )
    }

    if (uiState.showConfirm) {
        ConfirmationDialog(uiState, payment, viewModel)
    }

    if (uiState.showAddCategoryDialog) {
        AddCategoryDialog(
            name = uiState.customCategoryName,
            onNameChange = viewModel::updateCustomCategoryName,
            onDismiss = viewModel::dismissAddCategoryDialog,
            onConfirm = viewModel::addCustomCategory,
        )
    }

    if (uiState.showAddSubcategoryDialog) {
        AddSubcategoryDialog(
            name = uiState.customSubcategoryName,
            onNameChange = viewModel::updateCustomSubcategoryName,
            onDismiss = viewModel::dismissAddSubcategoryDialog,
            onConfirm = viewModel::addCustomSubcategory,
        )
    }
}

@Composable
private fun Header(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Scan and Pay",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = PocketText,
            textAlign = TextAlign.Center,
        )
        IconButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = PocketText,
            )
        }
    }
}

@Composable
private fun PayeeLine(payment: ScannedUpiPayment) {
    val displayName = payment.payeeName?.takeIf { it.isNotBlank() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Paying to",
            style = MaterialTheme.typography.labelMedium,
            color = PocketTextSecondary,
        )
        Text(
            text = displayName ?: "UPI payment",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = PocketText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "UPI ID: ${payment.payeeVpa}",
            style = MaterialTheme.typography.bodySmall,
            color = PocketTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AmountCard(
    uiState: PaymentSetupUiState,
    focusRequester: FocusRequester,
    onAmountChanged: (String) -> Unit,
    onDone: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Amount",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = PocketText,
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = uiState.amountInput,
                onValueChange = onAmountChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                placeholder = { Text("0.00") },
                prefix = {
                    Text(
                        text = "\u20B9",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                singleLine = true,
                isError = uiState.amountError != null,
                supportingText = uiState.amountError?.let { error -> { Text(error) } },
                shape = RoundedCornerShape(12.dp),
            )
            if (uiState.willDropSignature) {
                Spacer(modifier = Modifier.height(12.dp))
                SignatureDropWarning(
                    text = "Changing the amount removes the merchant signature. " +
                        "This QR may stop working in some UPI apps.",
                )
            }
        }
    }
}

@Composable
private fun CategoryCard(
    uiState: PaymentSetupUiState,
    categories: List<CategoryEntity>,
    subcategories: List<SubcategoryEntity>,
    onCategorySelected: (Long) -> Unit,
    onSubcategorySelected: (Long) -> Unit,
    onAddCustomCategory: () -> Unit,
    onAddCustomSubcategory: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Category",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = PocketText,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Used for this expense",
                style = MaterialTheme.typography.bodySmall,
                color = PocketTextSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))

            CategoryGrid(
                categories = categories,
                selectedCategoryId = uiState.selectedCategoryId,
                onCategorySelected = onCategorySelected,
                onAddCustomCategory = onAddCustomCategory,
            )

            if (uiState.selectedCategoryId != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Subcategory",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PocketText,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Optional",
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketTextSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                SubcategoryChips(
                    subcategories = subcategories,
                    selectedSubcategoryId = uiState.selectedSubcategoryId,
                    onSubcategorySelected = onSubcategorySelected,
                    onAddCustomSubcategory = onAddCustomSubcategory,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpiAppPickerSheet(
    apps: List<UpiApp>?,
    onAppSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            Text(
                text = "Choose UPI app",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = PocketText,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Only apps that can receive the QR image are shown.",
                style = MaterialTheme.typography.bodySmall,
                color = PocketTextSecondary,
            )
            Spacer(modifier = Modifier.height(16.dp))

            when {
                apps == null -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = PocketGreen,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Finding UPI apps\u2026",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketTextSecondary,
                        )
                    }
                }

                apps.isEmpty() -> {
                    Text(
                        text = "No installed UPI app can receive the QR image.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PocketTextSecondary,
                    )
                }

                else -> {
                    val rows = apps.chunked(3)
                    rows.forEachIndexed { index, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowItems.forEach { app ->
                                UpiAppTile(
                                    app = app,
                                    selected = false,
                                    onClick = { onAppSelected(app.packageName) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                        if (index != rows.lastIndex) {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(
                    text = "Close",
                    color = PocketTextSecondary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun UpiAppIcon(
    app: UpiApp,
    modifier: Modifier = Modifier,
) {
    val icon = rememberUpiAppIcon(app.packageName)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = app.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(30.dp),
            )
        } else {
            Text(
                text = app.label.take(1).uppercase(Locale.ROOT),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PocketGreen,
            )
        }
    }
}

@Composable
private fun UpiAppTile(
    app: UpiApp,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) PocketGreen.copy(alpha = 0.12f) else PocketBeige)
            .border(
                width = 1.5.dp,
                color = if (selected) PocketGreen else Color.Transparent,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        UpiAppIcon(app = app, modifier = Modifier.size(44.dp))
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = app.label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) PocketGreen else PocketText,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun rememberUpiAppIcon(packageName: String): ImageBitmap? {
    val packageManager = LocalContext.current.packageManager
    val sizePx = with(LocalDensity.current) { 40.dp.roundToPx() }

    return remember(packageName, sizePx) {
        runCatching {
            val drawable = packageManager.getApplicationIcon(packageName)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
}

@Composable
private fun BottomCta(
    uiState: PaymentSetupUiState,
    onPay: () -> Unit,
    onClose: () -> Unit,
) {
    val canPay = uiState.amountPaise != null &&
        uiState.selectedCategoryId != null &&
        !uiState.isPreparingQr

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Button(
            onClick = onPay,
            enabled = canPay,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PocketGreen),
        ) {
            if (uiState.isPreparingQr) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Preparing QR\u2026",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            } else {
                Text(
                    text = "Pay securely",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        TextButton(onClick = onClose) {
            Text(
                text = "Close",
                color = PocketTextSecondary,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun SignatureDropWarning(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFFFF6E5))
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "\u26A0\uFE0F",
            fontSize = 14.sp,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF8A5A00),
        )
    }
}

@Composable
private fun ConfirmationDialog(
    uiState: PaymentSetupUiState,
    payment: ScannedUpiPayment,
    viewModel: PaymentSetupViewModel,
) {
    val merchant = payment.payeeName ?: payment.payeeVpa
    val amount = uiState.amountPaise?.let { formatPaiseAsRupees(it) } ?: "the amount"

    AlertDialog(
        onDismissRequest = { viewModel.onDismissConfirm() },
        title = { Text("Payment to $merchant") },
        text = { Text("Did you pay $amount?") },
        confirmButton = {
            TextButton(onClick = { viewModel.onConfirmPaid() }) {
                Text(
                    text = "Yes, record",
                    color = PocketGreen,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.onDismissConfirm() }) {
                Text(
                    text = "No",
                    color = PocketTextSecondary,
                )
            }
        },
    )
}

@Composable
private fun PaymentUnavailable(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PocketBeige)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "\u26A0\uFE0F",
            fontSize = 48.sp,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Payment details unavailable",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = PocketText,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "That QR code can't be used for a UPI payment. Scan a UPI QR or choose a valid image.",
            style = MaterialTheme.typography.bodyMedium,
            color = PocketTextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onBack,
            colors = ButtonDefaults.buttonColors(containerColor = PocketGreen),
        ) {
            Text("Go Back")
        }
    }
}
