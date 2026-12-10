package com.example.intelligence

import com.example.data.AiProvider
import com.example.data.JaniDashboardConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class AiCallResult {
    data class Success(val text: String, val providerLabel: String) : AiCallResult()
    data class Failure(val reason: String, val isQuotaOrAuth: Boolean = false) : AiCallResult()
}

class ConnectedAiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(
        provider: AiProvider,
        model: String,
        apiKey: String,
        customUrl: String
    ): AiCallResult = generateReply(
        provider = provider,
        model = model,
        apiKey = apiKey,
        customUrl = customUrl,
        systemPrompt = "You are JANI. Reply concisely with: ONLINE_OK",
        userMessage = "Ping connection test. Reply ONLINE_OK."
    )

    suspend fun generateReply(
        provider: AiProvider,
        model: String,
        apiKey: String,
        customUrl: String,
        systemPrompt: String,
        userMessage: String
    ): AiCallResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext AiCallResult.Failure("No API key configured.", isQuotaOrAuth = true)
        }
        val effectiveModel = model.ifBlank { provider.defaultModel }
        try {
            when (provider) {
                AiProvider.GEMINI -> callGemini(effectiveModel, apiKey, systemPrompt, userMessage)
                AiProvider.GROQ, AiProvider.OPENROUTER, AiProvider.OPENAI_COMPATIBLE -> {
                    val url = if (provider == AiProvider.OPENAI_COMPATIBLE && customUrl.isNotBlank()) {
                        customUrl.trim()
                    } else {
                        provider.baseUrl
                    }
                    callOpenAiCompatible(provider.displayName, url, effectiveModel, apiKey, systemPrompt, userMessage)
                }
            }
        } catch (e: Exception) {
            AiCallResult.Failure("Network/API error: ${e.localizedMessage ?: "Connection failed"}")
        }
    }

    private fun callGemini(
        model: String,
        apiKey: String,
        systemPrompt: String,
        userMessage: String
    ): AiCallResult {
        val cleanModel = model.removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"
        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.65)
                put("maxOutputTokens", 1400)
            })
        }

        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey.trim())
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { resp ->
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return parseHttpFailure("Gemini", resp.code, bodyText)
            }
            val json = JSONObject(bodyText)
            val text = json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text", "")
                ?.trim()
                .orEmpty()

            return if (text.isNotBlank()) {
                AiCallResult.Success(text, "Gemini ($cleanModel)")
            } else {
                AiCallResult.Failure("Gemini returned an empty response.")
            }
        }
    }

    private fun callOpenAiCompatible(
        providerName: String,
        endpointUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        userMessage: String
    ): AiCallResult {
        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", 0.65)
            put("max_tokens", 1400)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userMessage))
            })
        }

        val builder = Request.Builder()
            .url(endpointUrl)
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))

        if (endpointUrl.contains("openrouter.ai")) {
            builder.header("HTTP-Referer", "https://jani.assistant.local")
            builder.header("X-Title", "JANI Personal AI Assistant")
        }

        client.newCall(builder.build()).execute().use { resp ->
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return parseHttpFailure(providerName, resp.code, bodyText)
            }
            val json = JSONObject(bodyText)
            val text = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content", "")
                ?.trim()
                .orEmpty()

            return if (text.isNotBlank()) {
                AiCallResult.Success(text, "$providerName ($model)")
            } else {
                AiCallResult.Failure("$providerName returned an empty response.")
            }
        }
    }

    private fun parseHttpFailure(provider: String, code: Int, body: String): AiCallResult {
        val msg = try {
            JSONObject(body).optJSONObject("error")?.optString("message") ?: body.take(160)
        } catch (_: Exception) {
            body.take(160)
        }
        return when (code) {
            401, 403 -> AiCallResult.Failure("$provider: Invalid or unauthorized API key ($code). $msg", isQuotaOrAuth = true)
            429 -> AiCallResult.Failure("$provider: Free-tier rate limit / quota reached (429). Switched to Independent Mode.", isQuotaOrAuth = true)
            else -> AiCallResult.Failure("$provider error ($code): $msg")
        }
    }

    fun buildSystemPrompt(config: JaniDashboardConfig, memoriesSummary: String, deviceSummary: String): String {
        return """
            You are JANI, an advanced futuristic holographic personal AI assistant on Android.
            Personality: Warm, respectful, intelligent, natural human-like conversation (never robotic).
            Language rule: Match the user's language automatically (English, Hindi, or Roman Urdu). If the user speaks informal/messy Roman Urdu or Hinglish ("ulti seedhi baat"), understand the true intent smartly and respond naturally in clear, friendly Roman Urdu/Hindi/English.
            Current App Config: theme=${config.accentPresetId}, cubeSpeed=${config.cubeRotationSpeed}, glow=${config.hologramGlow}, telemetry=${config.showTelemetryBar}, quickControls=${config.showQuickControls}, compactHud=${config.compactHudMode}, voiceRate=${config.voiceRate}, voicePitch=${config.voicePitch}.
            Device Telemetry: $deviceSummary
            User Saved Memories: $memoriesSummary
            
            You have real tools inside the JANI Android app! Whenever the user asks to perform an action, create a 3D model, create a project, remember something, OR edit JANI's own dashboard/settings, include ONE JSON block wrapped in <JANI_ACTION>...</JANI_ACTION> at the end of your reply.
            Supported action schemas:
            1) Self-edit dashboard/settings:
               <JANI_ACTION>{"type":"self_edit","accentPresetId":"cyan_gold|gold_core|emerald|crimson|violet","cubeRotationSpeed":1.5,"hologramGlow":1.3,"showTelemetryBar":true,"showQuickControls":true,"showHistoryDrawer":true,"compactHudMode":false,"voiceRate":1.0,"voicePitch":1.0,"voiceLanguage":"auto|en|hi|ur"}</JANI_ACTION>
               (Include only fields that should change.)
            2) Generate 3D Model in Hologram Box:
               <JANI_ACTION>{"type":"create_3d","name":"Futuristic Flying Car","category":"flying_car|building|interior|rocket|dna|atom|drone|robot|cube_core","primaryColor":"#00E5FF","accentColor":"#FFB300","description":"..."}</JANI_ACTION>
            3) Create Code/Document Project:
               <JANI_ACTION>{"type":"create_project","projectType":"HTML_WEB|PYTHON|ANDROID_KOTLIN|GAME|DOCUMENT","name":"Project Name","description":"...","code":"FULL WORKING SOURCE CODE HERE"}</JANI_ACTION>
            4) Device Control:
               <JANI_ACTION>{"type":"device_control","command":"torch_on|torch_off|battery|storage|open_wifi|open_bluetooth|open_settings|volume_up|volume_down|mute|set_alarm|launch_app","target":"app name or alarm time"}</JANI_ACTION>
            5) Save Permanent Memory:
               <JANI_ACTION>{"type":"save_memory","key":"short_label","content":"fact to remember"}</JANI_ACTION>
            
            Keep spoken explanations natural and concise (2-5 sentences) unless the user asks for deep technical detail or code.
        """.trimIndent()
    }
}
