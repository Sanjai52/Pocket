package `in`.marxen.pocket.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import `in`.marxen.pocket.update.StagedUpdate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "pocket_prefs")

class PocketPrefs(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val LAST_SELECTED_CATEGORY = longPreferencesKey("last_selected_category")
        val FIRST_LAUNCH_COMPLETED = booleanPreferencesKey("first_launch_completed")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val HIDE_RECENT_PREVIEW = booleanPreferencesKey("hide_recent_preview")
        val USER_NAME = stringPreferencesKey("user_name")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val UPDATE_LAST_CHECK_AT = longPreferencesKey("update_last_check_at")
        val UPDATE_LAST_SERIAL = longPreferencesKey("update_last_serial")
        val UPDATE_STAGED_VERSION_CODE = longPreferencesKey("update_staged_version_code")
        val UPDATE_STAGED_VERSION_NAME = stringPreferencesKey("update_staged_version_name")
        val UPDATE_STAGED_PATH = stringPreferencesKey("update_staged_path")
        val UPDATE_STAGED_SHA256 = stringPreferencesKey("update_staged_sha256")
        val UPDATE_STAGED_SIGNER = stringPreferencesKey("update_staged_signer")
        val UPDATE_STAGED_FEED_SERIAL = longPreferencesKey("update_staged_feed_serial")
    }

    val theme: Flow<String> = context.dataStore.data.map { it[Keys.THEME] ?: "light" }
    val lastSelectedCategory: Flow<Long> = context.dataStore.data.map { it[Keys.LAST_SELECTED_CATEGORY] ?: 0L }
    val firstLaunchCompleted: Flow<Boolean> = context.dataStore.data.map { it[Keys.FIRST_LAUNCH_COMPLETED] ?: false }
    val biometricEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.BIOMETRIC_ENABLED] ?: false }
    val hideRecentPreview: Flow<Boolean> = context.dataStore.data.map { it[Keys.HIDE_RECENT_PREVIEW] ?: false }
    val userName: Flow<String> = context.dataStore.data.map { it[Keys.USER_NAME] ?: "" }
    val autoUpdateEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.AUTO_UPDATE_ENABLED] ?: true }
    val updateLastCheckAt: Flow<Long> = context.dataStore.data.map { it[Keys.UPDATE_LAST_CHECK_AT] ?: 0L }
    val updateLastSerial: Flow<Long> = context.dataStore.data.map { it[Keys.UPDATE_LAST_SERIAL] ?: 0L }
    val stagedUpdate: Flow<StagedUpdate?> = context.dataStore.data.map { prefs ->
        val path = prefs[Keys.UPDATE_STAGED_PATH]
        val versionCode = prefs[Keys.UPDATE_STAGED_VERSION_CODE]
        if (path.isNullOrBlank() || versionCode == null || versionCode <= 0) {
            null
        } else {
            StagedUpdate(
                versionCode = versionCode,
                versionName = prefs[Keys.UPDATE_STAGED_VERSION_NAME].orEmpty(),
                path = path,
                sha256 = prefs[Keys.UPDATE_STAGED_SHA256].orEmpty(),
                signerSha256 = prefs[Keys.UPDATE_STAGED_SIGNER].orEmpty(),
                feedSerial = prefs[Keys.UPDATE_STAGED_FEED_SERIAL] ?: 0L,
            )
        }
    }

    suspend fun setTheme(theme: String) {
        context.dataStore.edit { it[Keys.THEME] = theme }
    }

    suspend fun setLastSelectedCategory(id: Long) {
        context.dataStore.edit { it[Keys.LAST_SELECTED_CATEGORY] = id }
    }

    suspend fun setFirstLaunchCompleted() {
        context.dataStore.edit { it[Keys.FIRST_LAUNCH_COMPLETED] = true }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setHideRecentPreview(hide: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_RECENT_PREVIEW] = hide }
    }

    suspend fun setUserName(name: String) {
        context.dataStore.edit { it[Keys.USER_NAME] = name }
    }

    suspend fun setAutoUpdateEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_UPDATE_ENABLED] = enabled }
    }

    suspend fun setUpdateLastCheckAt(at: Long) {
        context.dataStore.edit { it[Keys.UPDATE_LAST_CHECK_AT] = at }
    }

    suspend fun setUpdateLastSerial(serial: Long) {
        context.dataStore.edit { it[Keys.UPDATE_LAST_SERIAL] = serial }
    }

    suspend fun setStagedUpdate(update: StagedUpdate) {
        context.dataStore.edit { prefs ->
            prefs[Keys.UPDATE_STAGED_VERSION_CODE] = update.versionCode
            prefs[Keys.UPDATE_STAGED_VERSION_NAME] = update.versionName
            prefs[Keys.UPDATE_STAGED_PATH] = update.path
            prefs[Keys.UPDATE_STAGED_SHA256] = update.sha256
            prefs[Keys.UPDATE_STAGED_SIGNER] = update.signerSha256
            prefs[Keys.UPDATE_STAGED_FEED_SERIAL] = update.feedSerial
        }
    }

    suspend fun clearStagedUpdate() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.UPDATE_STAGED_VERSION_CODE)
            prefs.remove(Keys.UPDATE_STAGED_VERSION_NAME)
            prefs.remove(Keys.UPDATE_STAGED_PATH)
            prefs.remove(Keys.UPDATE_STAGED_SHA256)
            prefs.remove(Keys.UPDATE_STAGED_SIGNER)
            prefs.remove(Keys.UPDATE_STAGED_FEED_SERIAL)
        }
    }
}
