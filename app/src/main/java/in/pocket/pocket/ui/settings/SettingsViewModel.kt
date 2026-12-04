package `in`.marxen.pocket.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import `in`.marxen.pocket.data.backup.BackupManager
import `in`.marxen.pocket.data.local.PocketDatabase
import `in`.marxen.pocket.data.prefs.PocketPrefs
import `in`.marxen.pocket.data.repository.TransactionRepository
import `in`.marxen.pocket.update.StagedUpdate
import `in`.marxen.pocket.update.UpdateCheckResult
import `in`.marxen.pocket.update.UpdateDownloadService
import `in`.marxen.pocket.update.UpdateInstaller
import `in`.marxen.pocket.update.UpdateNetwork
import `in`.marxen.pocket.update.UpdateRepository
import `in`.marxen.pocket.update.UpdateScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(
    private val prefs: PocketPrefs,
    private val repository: TransactionRepository,
    private val database: PocketDatabase,
    private val context: Context,
    private val updateRepository: UpdateRepository,
) : ViewModel() {

    private val backupManager = BackupManager()

    @Suppress("DEPRECATION")
    val appVersion: String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()

    private val _backupMessage = MutableStateFlow<String?>(null)
    val backupMessage: StateFlow<String?> = _backupMessage.asStateFlow()

    val userName: StateFlow<String> = prefs.userName.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        "",
    )

    val biometricEnabled: StateFlow<Boolean> = prefs.biometricEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false,
    )

    val hideRecentPreview: StateFlow<Boolean> = prefs.hideRecentPreview.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false,
    )

    val autoUpdateEnabled: StateFlow<Boolean> = prefs.autoUpdateEnabled.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        true,
    )

    val stagedUpdate: StateFlow<StagedUpdate?> = prefs.stagedUpdate.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null,
    )

    private var checkInProgress = false

    private val _updateMessage = MutableStateFlow<String?>(null)

    val updateStatus: StateFlow<String> = combine(
        autoUpdateEnabled,
        stagedUpdate,
        _updateMessage,
    ) { enabled, staged, message ->
        when {
            staged != null -> "Pocket ${staged.versionName} is ready to install"
            message != null -> message
            enabled -> "Automatic checks enabled"
            else -> "Automatic checks off"
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        "Automatic checks enabled",
    )

    fun setUserName(name: String) {
        val trimmed = name.trim()
        val normalized = if (trimmed.isBlank()) {
            trimmed
        } else {
            trimmed.split(" ").joinToString(" ") { word ->
                word.lowercase().replaceFirstChar { it.titlecase() }
            }
        }
        viewModelScope.launch { prefs.setUserName(normalized) }
    }

    fun toggleBiometric(enabled: Boolean) {
        viewModelScope.launch { prefs.setBiometricEnabled(enabled) }
    }

    fun toggleHideRecentPreview(hide: Boolean) {
        viewModelScope.launch { prefs.setHideRecentPreview(hide) }
    }

    fun setAutoUpdate(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAutoUpdateEnabled(enabled)
            withContext(Dispatchers.IO) {
                UpdateScheduler.ensureScheduled(context, enabled)
            }
        }
    }

    fun checkForUpdates() {
        if (checkInProgress) return
        checkInProgress = true
        viewModelScope.launch {
            try {
                val result = updateRepository.check(force = true)
                _updateMessage.value = when (result) {
                    is UpdateCheckResult.Available -> {
                        if (!UpdateNetwork.isUnmetered(context)) {
                            "Update available. Connect to Wi-Fi to download."
                        } else {
                            runCatching { UpdateDownloadService.start(context, result) }.fold(
                                onSuccess = { "Downloading Pocket ${result.version.versionName}…" },
                                onFailure = { "Could not start download: ${it.message}" },
                            )
                        }
                    }
                    is UpdateCheckResult.UpToDate -> "Pocket is up to date"
                    is UpdateCheckResult.Paused -> result.message ?: "Updates are paused"
                    is UpdateCheckResult.Rejected -> result.message
                    is UpdateCheckResult.Failed -> "Could not check for updates. Try again later."
                    UpdateCheckResult.Skipped -> "Update check skipped"
                }
            } catch (e: Exception) {
                _updateMessage.value = e.message ?: "Update check failed"
            } finally {
                checkInProgress = false
            }
        }
    }

    fun canInstallUpdates(): Boolean = UpdateInstaller.canInstall(context)

    fun installUpdate() {
        val staged = stagedUpdate.value
        if (staged == null) {
            _updateMessage.value = "No update is ready to install"
            return
        }
        if (!UpdateInstaller.canInstall(context)) {
            _updateMessage.value = "Allow Pocket to install unknown apps"
            return
        }
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { UpdateInstaller.install(context, staged) }
            }.onFailure {
                _updateMessage.value = it.message ?: "Could not start installer"
            }
        }
    }

    fun deleteAllData(onComplete: () -> Unit) {
        viewModelScope.launch {
            database.clearAllTables()
            onComplete()
        }
    }

    fun createBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val json = backupManager.createBackup(database)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray())
                }
                _backupMessage.value = "Backup created successfully"
            } catch (e: Exception) {
                _backupMessage.value = "Backup failed: ${e.message}"
            }
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val json = context.contentResolver.openInputStream(uri)?.use { inp ->
                    inp.readBytes().decodeToString()
                } ?: run {
                    _backupMessage.value = "Failed to read backup file"
                    return@launch
                }
                backupManager.restoreBackup(database, json)
                _backupMessage.value = "Restore completed successfully"
            } catch (e: Exception) {
                _backupMessage.value = "Restore failed: ${e.message}"
            }
        }
    }

    fun exportCsv(uri: Uri) {
        viewModelScope.launch {
            try {
                val transactions = database.transactionDao().getAll()
                val categoryNames = database.categoryDao().getAllSync().associate { it.id to it.name }
                val subcategoryNames = database.subcategoryDao().getAll().associate { it.id to it.name }
                val paymentMethodNames = database.paymentMethodDao().getAll().associate { it.id to it.name }
                val csv = backupManager.exportCsv(transactions, categoryNames, subcategoryNames, paymentMethodNames)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray())
                }
                _backupMessage.value = "CSV exported successfully"
            } catch (e: Exception) {
                _backupMessage.value = "Export failed: ${e.message}"
            }
        }
    }

    fun clearMessage() {
        _backupMessage.value = null
    }

    class Factory(
        private val prefs: PocketPrefs,
        private val repository: TransactionRepository,
        private val database: PocketDatabase,
        private val context: Context,
        private val updateRepository: UpdateRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(prefs, repository, database, context, updateRepository) as T
        }
    }
}
