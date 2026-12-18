package com.zhifang.salon.data.repo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.settingsDataStore by preferencesDataStore(name = "zhifang_settings")

data class AppSettings(
    val wakeWord: String = "小芳小芳",
    val pinEnabled: Boolean = true,
    val pinHash: String = AppSettingsStore.sha256("1234"),
    val voiceConfirmEnabled: Boolean = true,
    val llmEnabled: Boolean = true,
    val llmModelPath: String = "",
    val customPayQrPath: String = "",
    val customOwnerQrPath: String = "",
    val lastAutoBackupMillis: Long = 0L,
    // 坚果云 WebDAV 多设备同步配置
    val webDavEnabled: Boolean = false,
    val webDavUrl: String = "https://dav.jianguoyun.com/dav/",
    val webDavUsername: String = "",
    val webDavPassword: String = "",
    val lastCloudSyncMillis: Long = 0L
) {
    val isWebDavConfigured: Boolean
        get() = webDavUrl.isNotBlank() && webDavUsername.isNotBlank() && webDavPassword.isNotBlank()
}

class AppSettingsStore(private val context: Context) {
    private object Keys {
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val VOICE_CONFIRM = booleanPreferencesKey("voice_confirm")
        val LLM_ENABLED = booleanPreferencesKey("llm_enabled")
        val LLM_MODEL_PATH = stringPreferencesKey("llm_model_path")
        val CUSTOM_PAY_QR = stringPreferencesKey("custom_pay_qr")
        val CUSTOM_OWNER_QR = stringPreferencesKey("custom_owner_qr")
        val LAST_BACKUP = longPreferencesKey("last_auto_backup")
        val WEBDAV_ENABLED = booleanPreferencesKey("webdav_enabled")
        val WEBDAV_URL = stringPreferencesKey("webdav_url")
        val WEBDAV_USERNAME = stringPreferencesKey("webdav_username")
        val WEBDAV_PASSWORD = stringPreferencesKey("webdav_password")
        val LAST_CLOUD_SYNC = longPreferencesKey("last_cloud_sync")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { pref ->
        AppSettings(
            wakeWord = pref[Keys.WAKE_WORD] ?: "小芳小芳",
            pinEnabled = pref[Keys.PIN_ENABLED] ?: true,
            pinHash = pref[Keys.PIN_HASH] ?: sha256("1234"),
            voiceConfirmEnabled = pref[Keys.VOICE_CONFIRM] ?: true,
            llmEnabled = pref[Keys.LLM_ENABLED] ?: true,
            llmModelPath = pref[Keys.LLM_MODEL_PATH] ?: "",
            customPayQrPath = pref[Keys.CUSTOM_PAY_QR] ?: "",
            customOwnerQrPath = pref[Keys.CUSTOM_OWNER_QR] ?: "",
            lastAutoBackupMillis = pref[Keys.LAST_BACKUP] ?: 0L,
            webDavEnabled = pref[Keys.WEBDAV_ENABLED] ?: false,
            webDavUrl = pref[Keys.WEBDAV_URL] ?: "https://dav.jianguoyun.com/dav/",
            webDavUsername = pref[Keys.WEBDAV_USERNAME] ?: "",
            webDavPassword = pref[Keys.WEBDAV_PASSWORD] ?: "",
            lastCloudSyncMillis = pref[Keys.LAST_CLOUD_SYNC] ?: 0L
        )
    }

    suspend fun setWakeWord(word: String) {
        val clean = word.trim().ifEmpty { "小芳小芳" }
        context.settingsDataStore.edit { it[Keys.WAKE_WORD] = clean }
    }

    suspend fun setPinEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PIN_ENABLED] = enabled }
    }

    suspend fun setPinCode(pin4: String) {
        context.settingsDataStore.edit { it[Keys.PIN_HASH] = sha256(pin4) }
    }

    suspend fun setVoiceConfirmEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.VOICE_CONFIRM] = enabled }
    }

    suspend fun setLlmEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LLM_ENABLED] = enabled }
    }

    suspend fun setLlmModelPath(path: String) {
        context.settingsDataStore.edit { it[Keys.LLM_MODEL_PATH] = path }
    }

    suspend fun setCustomPayQrPath(path: String) {
        context.settingsDataStore.edit { it[Keys.CUSTOM_PAY_QR] = path }
    }

    suspend fun setCustomOwnerQrPath(path: String) {
        context.settingsDataStore.edit { it[Keys.CUSTOM_OWNER_QR] = path }
    }

    suspend fun setLastAutoBackup(millis: Long) {
        context.settingsDataStore.edit { it[Keys.LAST_BACKUP] = millis }
    }

    suspend fun saveWebDavConfig(
        enabled: Boolean,
        url: String,
        username: String,
        password: String
    ) {
        val cleanUrl = url.trim().ifEmpty { "https://dav.jianguoyun.com/dav/" }
            .let { if (it.endsWith("/")) it else "$it/" }
        context.settingsDataStore.edit {
            it[Keys.WEBDAV_ENABLED] = enabled
            it[Keys.WEBDAV_URL] = cleanUrl
            it[Keys.WEBDAV_USERNAME] = username.trim()
            it[Keys.WEBDAV_PASSWORD] = password.trim()
        }
    }

    suspend fun setWebDavEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WEBDAV_ENABLED] = enabled }
    }

    suspend fun setLastCloudSync(millis: Long) {
        context.settingsDataStore.edit { it[Keys.LAST_CLOUD_SYNC] = millis }
    }

    companion object {
        fun sha256(raw: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            return md.digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }
}
