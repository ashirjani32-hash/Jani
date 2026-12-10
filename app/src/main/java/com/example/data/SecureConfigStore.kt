package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.janiConfigDataStore: DataStore<Preferences> by preferencesDataStore(name = "jani_settings")

enum class AiProvider(
    val id: String,
    val displayName: String,
    val defaultModel: String,
    val models: List<String>,
    val quotaInfo: String,
    val baseUrl: String
) {
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini (Free Tier)",
        defaultModel = "gemini-2.5-flash",
        models = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-2.5-pro"),
        quotaInfo = "Free tier via Google AI Studio key: rate-limited RPM/RPD quotas apply; availability depends on Google Cloud & network.",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta"
    ),
    GROQ(
        id = "groq",
        displayName = "Groq Cloud (Free Tier)",
        defaultModel = "llama-3.3-70b-versatile",
        models = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "mixtral-8x7b-32768"),
        quotaInfo = "Free tier has tokens-per-minute & daily request limits; fast inference when online.",
        baseUrl = "https://api.groq.com/openai/v1/chat/completions"
    ),
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter (Free Models)",
        defaultModel = "meta-llama/llama-3.3-70b-instruct:free",
        models = listOf(
            "meta-llama/llama-3.3-70b-instruct:free",
            "google/gemini-2.0-flash-exp:free",
            "mistralai/mistral-7b-instruct:free"
        ),
        quotaInfo = "Community :free models have shared RPM caps and occasional queue delays; never 100% SLA.",
        baseUrl = "https://openrouter.ai/api/v1/chat/completions"
    ),
    OPENAI_COMPATIBLE(
        id = "custom",
        displayName = "OpenAI / Custom Endpoint",
        defaultModel = "gpt-4o-mini",
        models = listOf("gpt-4o-mini", "gpt-4o", "deepseek-chat"),
        quotaInfo = "Requires active billing or local Ollama/LM-Studio endpoint; subject to provider limits.",
        baseUrl = "https://api.openai.com/v1/chat/completions"
    );

    companion object {
        fun fromId(id: String): AiProvider =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GEMINI
    }
}

data class JaniDashboardConfig(
    val operatingModeConnected: Boolean = false, // false = Mode A Independent, true = Mode B Connected if key exists
    val provider: AiProvider = AiProvider.GEMINI,
    val selectedModel: String = AiProvider.GEMINI.defaultModel,
    val customEndpointUrl: String = AiProvider.OPENAI_COMPATIBLE.baseUrl,
    val hasApiKey: Boolean = false,
    val apiUsageCount: Int = 0,
    val lastApiStatus: String = "Independent Mode Ready",
    val accentPresetId: String = "cyan_gold",
    val cubeRotationSpeed: Float = 1.0f,
    val hologramGlow: Float = 1.0f,
    val showTelemetryBar: Boolean = true,
    val showQuickControls: Boolean = true,
    val showHistoryDrawer: Boolean = true,
    val compactHudMode: Boolean = false,
    val voiceLanguage: String = "auto", // auto, en, hi, ur
    val voicePitch: Float = 1.02f,
    val voiceRate: Float = 0.98f,
    val continuousListening: Boolean = true,
    val backgroundServiceEnabled: Boolean = false,
    val wakePhraseRequired: Boolean = false,
    val noiseFilterThreshold: Int = 3,
    val authorizedFolderUri: String = ""
)

class SecureConfigStore(private val context: Context) {

    private object Keys {
        val MODE_CONNECTED = booleanPreferencesKey("mode_connected")
        val PROVIDER = stringPreferencesKey("ai_provider")
        val MODEL = stringPreferencesKey("ai_model")
        val CUSTOM_URL = stringPreferencesKey("custom_url")
        val ENCRYPTED_KEY = stringPreferencesKey("encrypted_api_key")
        val API_USAGE = intPreferencesKey("api_usage_count")
        val LAST_API_STATUS = stringPreferencesKey("last_api_status")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CUBE_SPEED = floatPreferencesKey("cube_speed")
        val HOLO_GLOW = floatPreferencesKey("holo_glow")
        val SHOW_TELEMETRY = booleanPreferencesKey("show_telemetry")
        val SHOW_QUICK_CONTROLS = booleanPreferencesKey("show_quick_controls")
        val SHOW_HISTORY = booleanPreferencesKey("show_history")
        val COMPACT_HUD = booleanPreferencesKey("compact_hud")
        val VOICE_LANG = stringPreferencesKey("voice_lang")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_RATE = floatPreferencesKey("voice_rate")
        val CONTINUOUS_LISTENING = booleanPreferencesKey("continuous_listening")
        val BG_SERVICE = booleanPreferencesKey("bg_service")
        val WAKE_REQUIRED = booleanPreferencesKey("wake_required")
        val NOISE_FILTER = intPreferencesKey("noise_filter")
        val AUTH_FOLDER_URI = stringPreferencesKey("auth_folder_uri")
    }

    val configFlow: Flow<JaniDashboardConfig> = context.janiConfigDataStore.data.map { prefs ->
        val provider = AiProvider.fromId(prefs[Keys.PROVIDER] ?: AiProvider.GEMINI.id)
        JaniDashboardConfig(
            operatingModeConnected = prefs[Keys.MODE_CONNECTED] ?: false,
            provider = provider,
            selectedModel = prefs[Keys.MODEL] ?: provider.defaultModel,
            customEndpointUrl = prefs[Keys.CUSTOM_URL] ?: AiProvider.OPENAI_COMPATIBLE.baseUrl,
            hasApiKey = !prefs[Keys.ENCRYPTED_KEY].isNullOrBlank(),
            apiUsageCount = prefs[Keys.API_USAGE] ?: 0,
            lastApiStatus = prefs[Keys.LAST_API_STATUS] ?: "Independent Mode Active",
            accentPresetId = prefs[Keys.ACCENT_PRESET] ?: "cyan_gold",
            cubeRotationSpeed = prefs[Keys.CUBE_SPEED] ?: 1.0f,
            hologramGlow = prefs[Keys.HOLO_GLOW] ?: 1.0f,
            showTelemetryBar = prefs[Keys.SHOW_TELEMETRY] ?: true,
            showQuickControls = prefs[Keys.SHOW_QUICK_CONTROLS] ?: true,
            showHistoryDrawer = prefs[Keys.SHOW_HISTORY] ?: true,
            compactHudMode = prefs[Keys.COMPACT_HUD] ?: false,
            voiceLanguage = prefs[Keys.VOICE_LANG] ?: "auto",
            voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.02f,
            voiceRate = prefs[Keys.VOICE_RATE] ?: 0.98f,
            continuousListening = prefs[Keys.CONTINUOUS_LISTENING] ?: true,
            backgroundServiceEnabled = prefs[Keys.BG_SERVICE] ?: false,
            wakePhraseRequired = prefs[Keys.WAKE_REQUIRED] ?: false,
            noiseFilterThreshold = prefs[Keys.NOISE_FILTER] ?: 3,
            authorizedFolderUri = prefs[Keys.AUTH_FOLDER_URI] ?: ""
        )
    }

    suspend fun saveApiCredentials(
        provider: AiProvider,
        model: String,
        rawApiKey: String,
        customUrl: String
    ) {
        val encrypted = if (rawApiKey.isNotBlank()) encryptString(rawApiKey.trim()) else ""
        context.janiConfigDataStore.edit { prefs ->
            prefs[Keys.PROVIDER] = provider.id
            prefs[Keys.MODEL] = model.ifBlank { provider.defaultModel }
            prefs[Keys.CUSTOM_URL] = customUrl.ifBlank { AiProvider.OPENAI_COMPATIBLE.baseUrl }
            if (encrypted.isNotBlank()) {
                prefs[Keys.ENCRYPTED_KEY] = encrypted
                prefs[Keys.MODE_CONNECTED] = true
                prefs[Keys.LAST_API_STATUS] = "Credentials Saved (Encrypted)"
            }
        }
    }

    suspend fun disconnectApiKey() {
        context.janiConfigDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_KEY)
            prefs[Keys.MODE_CONNECTED] = false
            prefs[Keys.LAST_API_STATUS] = "Disconnected — Mode A Independent"
        }
    }

    suspend fun getDecryptedApiKey(): String {
        val prefs = context.janiConfigDataStore.data.first()
        val encrypted = prefs[Keys.ENCRYPTED_KEY] ?: return ""
        return decryptString(encrypted)
    }

    suspend fun setConnectedMode(enabled: Boolean) {
        context.janiConfigDataStore.edit { prefs ->
            prefs[Keys.MODE_CONNECTED] = enabled
        }
    }

    suspend fun updateApiStatus(status: String, incrementUsage: Boolean = false) {
        context.janiConfigDataStore.edit { prefs ->
            prefs[Keys.LAST_API_STATUS] = status
            if (incrementUsage) {
                prefs[Keys.API_USAGE] = (prefs[Keys.API_USAGE] ?: 0) + 1
            }
        }
    }

    suspend fun updateSelfEditConfig(
        accentPresetId: String? = null,
        cubeRotationSpeed: Float? = null,
        hologramGlow: Float? = null,
        showTelemetryBar: Boolean? = null,
        showQuickControls: Boolean? = null,
        showHistoryDrawer: Boolean? = null,
        compactHudMode: Boolean? = null,
        voiceLanguage: String? = null,
        voicePitch: Float? = null,
        voiceRate: Float? = null,
        continuousListening: Boolean? = null,
        backgroundServiceEnabled: Boolean? = null,
        wakePhraseRequired: Boolean? = null,
        noiseFilterThreshold: Int? = null,
        authorizedFolderUri: String? = null
    ) {
        context.janiConfigDataStore.edit { prefs ->
            accentPresetId?.let { prefs[Keys.ACCENT_PRESET] = it }
            cubeRotationSpeed?.let { prefs[Keys.CUBE_SPEED] = it.coerceIn(0.2f, 3.5f) }
            hologramGlow?.let { prefs[Keys.HOLO_GLOW] = it.coerceIn(0.3f, 2.0f) }
            showTelemetryBar?.let { prefs[Keys.SHOW_TELEMETRY] = it }
            showQuickControls?.let { prefs[Keys.SHOW_QUICK_CONTROLS] = it }
            showHistoryDrawer?.let { prefs[Keys.SHOW_HISTORY] = it }
            compactHudMode?.let { prefs[Keys.COMPACT_HUD] = it }
            voiceLanguage?.let { prefs[Keys.VOICE_LANG] = it }
            voicePitch?.let { prefs[Keys.VOICE_PITCH] = it.coerceIn(0.6f, 1.5f) }
            voiceRate?.let { prefs[Keys.VOICE_RATE] = it.coerceIn(0.6f, 1.6f) }
            continuousListening?.let { prefs[Keys.CONTINUOUS_LISTENING] = it }
            backgroundServiceEnabled?.let { prefs[Keys.BG_SERVICE] = it }
            wakePhraseRequired?.let { prefs[Keys.WAKE_REQUIRED] = it }
            noiseFilterThreshold?.let { prefs[Keys.NOISE_FILTER] = it.coerceIn(1, 8) }
            authorizedFolderUri?.let { prefs[Keys.AUTH_FOLDER_URI] = it }
        }
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "jani_api_master_key"
        val existing = keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptString(plain: String): String {
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encrypted.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            ""
        }
    }

    private fun decryptString(encoded: String): String {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivSize = combined[0].toInt()
            val iv = combined.copyOfRange(1, 1 + ivSize)
            val cipherText = combined.copyOfRange(1 + ivSize, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}
