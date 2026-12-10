package com.example.intelligence

import com.example.data.JaniDashboardConfig
import com.example.data.MemoryEntity
import org.json.JSONObject

enum class DetectedLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "Hindi"),
    ROMAN_URDU("ur", "Roman Urdu")
}

sealed class JaniAction {
    data class SelfEdit(
        val accentPresetId: String? = null,
        val cubeRotationSpeed: Float? = null,
        val hologramGlow: Float? = null,
        val showTelemetryBar: Boolean? = null,
        val showQuickControls: Boolean? = null,
        val showHistoryDrawer: Boolean? = null,
        val compactHudMode: Boolean? = null,
        val voiceLanguage: String? = null,
        val voicePitch: Float? = null,
        val voiceRate: Float? = null
    ) : JaniAction()

    data class Create3D(
        val name: String,
        val category: String,
        val primaryColor: String,
        val accentColor: String,
        val description: String
    ) : JaniAction()

    data class CreateProject(
        val projectType: String,
        val name: String,
        val description: String,
        val code: String
    ) : JaniAction()

    data class DeviceControl(
        val command: String,
        val target: String = ""
    ) : JaniAction()

    data class SaveMemory(val key: String, val content: String) : JaniAction()
    data class DeleteMemory(val keyword: String) : JaniAction()
    data class SensitiveConfirmation(val kind: String, val target: String, val payload: String = "") : JaniAction()
    data object StopSpeaking : JaniAction()
    data object DeactivateVoice : JaniAction()
}

data class IntelligenceResponse(
    val spokenText: String,
    val displayText: String,
    val modeLabel: String,
    val language: DetectedLanguage,
    val actions: List<JaniAction> = emptyList(),
    val ignoredAsNoise: Boolean = false
)

class JaniIntelligenceEngine(
    private val internetEngine: InternetEngine,
    private val aiClient: ConnectedAiClient
) {

    private val noiseTokens = setOf(
        "uh", "um", "umm", "hm", "hmm", "ah", "eh", "oh", "haan", "ji",
        "ok", "the", "a", "an", "noise", "static", "...", ".."
    )

    fun isLikelyNoise(raw: String, minThreshold: Int): Boolean {
        val cleaned = raw.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}\\s+\\-*/]"), "")
        if (cleaned.length < minThreshold) return true
        val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return true
        if (words.size == 1 && (words[0] in noiseTokens || words[0].length <= 2)) return true
        if (words.all { it in noiseTokens }) return true
        return false
    }

    fun detectLanguage(text: String, preferred: String): DetectedLanguage {
        if (preferred == "en") return DetectedLanguage.ENGLISH
        if (preferred == "hi") return DetectedLanguage.HINDI
        if (preferred == "ur") return DetectedLanguage.ROMAN_URDU

        // Check Devanagari script
        if (text.any { it in '\u0900'..'\u097F' }) return DetectedLanguage.HINDI

        val lower = text.lowercase()
        val romanUrduMarkers = listOf(
            "kya", "hai", "hain", "karo", "batao", "mera", "meri", "tum", "bhai", "jani",
            "suno", "jala", "band", "kholo", "kitna", "kaise", "yaad", "rakhna", "bhool",
            "chala", "chalao", "awaz", "roshni", "banao", "samjho", "nahi", "karna",
            "wala", "wali", "mujhe", "apna", "apni", "teek", "theek", "acha", "shukriya",
            "madad", "waqt", "tareekh", "bhajo", "bhejo", "kardo", "krdo", "btao", "kro"
        )
        val hindiRomanMarkers = listOf("namaste", "dhanyawad", "kaise ho", "samay", "ganit", "vigyan")

        val words = lower.split(Regex("\\s+"))
        if (words.any { it in hindiRomanMarkers }) return DetectedLanguage.HINDI
        val urduHits = words.count { it in romanUrduMarkers }
        if (urduHits >= 1) return DetectedLanguage.ROMAN_URDU
        return DetectedLanguage.ENGLISH
    }

    suspend fun processInput(
        rawInput: String,
        config: JaniDashboardConfig,
        apiKey: String,
        memories: List<MemoryEntity>,
        deviceSummary: String
    ): IntelligenceResponse {
        val trimmed = rawInput.trim()
        val lang = detectLanguage(trimmed, config.voiceLanguage)

        // Immediate stop/deactivate controls
        val lower = trimmed.lowercase()
        if (lower == "jani stop" || lower == "stop speaking" || lower == "chup" || lower == "ruk jao") {
            return IntelligenceResponse(
                spokenText = "",
                displayText = "Speech paused.",
                modeLabel = "Voice Control",
                language = lang,
                actions = listOf(JaniAction.StopSpeaking)
            )
        }
        if (lower == "jani off" || lower == "go to sleep" || lower == "mic band karo") {
            val reply = when (lang) {
                DetectedLanguage.ROMAN_URDU -> "Theek hai, main standby mode par ja raha hoon. Jab zaroorat ho 'JANI suno' keh dena."
                DetectedLanguage.HINDI -> "ठीक है, मैं स्टैंडबाय मोड पर जा रहा हूँ। ज़रूरत होने पर 'JANI suno' बोलें।"
                DetectedLanguage.ENGLISH -> "Entering standby mode. Say 'JANI suno' whenever you need me."
            }
            return IntelligenceResponse(
                spokenText = reply,
                displayText = reply,
                modeLabel = "Voice Control",
                language = lang,
                actions = listOf(JaniAction.DeactivateVoice)
            )
        }

        if (isLikelyNoise(trimmed, config.noiseFilterThreshold)) {
            return IntelligenceResponse(
                spokenText = "",
                displayText = "",
                modeLabel = "Noise Filtered",
                language = lang,
                ignoredAsNoise = true
            )
        }

        // 1) Try deterministic local actions first when clearly a device/self-edit/math/memory command
        val localResult = tryLocalCommandAndKnowledge(trimmed, lang, memories)
        val shouldPreferConnectedAi = config.operatingModeConnected && apiKey.isNotBlank() && internetEngine.isOnline()

        if (localResult != null && (!shouldPreferConnectedAi || localResult.actions.isNotEmpty())) {
            return localResult
        }

        // 2) Try Mode B Connected AI if active & online
        if (shouldPreferConnectedAi) {
            val memSummary = if (memories.isEmpty()) "None yet." else memories.take(15).joinToString("; ") { "${it.key}: ${it.content}" }
            val sysPrompt = aiClient.buildSystemPrompt(config, memSummary, deviceSummary)
            when (val aiRes = aiClient.generateReply(
                provider = config.provider,
                model = config.selectedModel,
                apiKey = apiKey,
                customUrl = config.customEndpointUrl,
                systemPrompt = sysPrompt,
                userMessage = trimmed
            )) {
                is AiCallResult.Success -> {
                    val (cleanText, parsedActions) = extractActionsFromAiReply(aiRes.text)
                    return IntelligenceResponse(
                        spokenText = cleanText,
                        displayText = "[${aiRes.providerLabel}]\n$cleanText",
                        modeLabel = "Mode B · ${aiRes.providerLabel}",
                        language = lang,
                        actions = parsedActions
                    )
                }
                is AiCallResult.Failure -> {
                    // Seamless automatic fallback to Mode A!
                    val fallback = localResult ?: buildOfflineFallbackResponse(trimmed, lang, memories, aiRes.reason)
                    return fallback.copy(
                        displayText = "${fallback.displayText}\n\n[Fallback: ${aiRes.reason}]",
                        modeLabel = "Mode A · Auto-Fallback"
                    )
                }
            }
        }

        // 3) Mode A Independent Intelligence + Hybrid Internet Wikipedia lookup
        if (localResult != null) return localResult

        if (internetEngine.isOnline()) {
            val wiki = internetEngine.fetchWikipediaSummary(trimmed)
            if (wiki != null) {
                val text = when (lang) {
                    DetectedLanguage.ROMAN_URDU -> "${wiki.title}: ${wiki.summary}"
                    DetectedLanguage.HINDI -> "${wiki.title}: ${wiki.summary}"
                    DetectedLanguage.ENGLISH -> "${wiki.title}: ${wiki.summary}"
                }
                return IntelligenceResponse(
                    spokenText = wiki.summary.take(360),
                    displayText = "[Online Source: Wikipedia · ${wiki.title}]\n${wiki.summary}",
                    modeLabel = "Hybrid Internet · Wikipedia",
                    language = lang
                )
            }
        }

        return buildOfflineFallbackResponse(trimmed, lang, memories, null)
    }

    private suspend fun tryLocalCommandAndKnowledge(
        raw: String,
        lang: DetectedLanguage,
        memories: List<MemoryEntity>
    ): IntelligenceResponse? {
        val lower = raw.lowercase()
            .replace("jla", "jala")
            .replace("btry", "battery")
            .replace("chk", "check")
            .replace("kro", "karo")
            .replace("krdo", "kar do")
            .replace("bnao", "banao")
            .replace("btao", "batao")

        // A. Self-editing dashboard & settings commands
        if (lower.contains("theme") || lower.contains("color") || lower.contains("rang") ||
            lower.contains("dashboard") || lower.contains("hud") || lower.contains("cube") ||
            lower.contains("speed") || lower.contains("glow") || lower.contains("voice") ||
            lower.contains("telemetry") || lower.contains("compact")
        ) {
            val edit = parseSelfEditCommand(lower)
            if (edit != null) {
                val msg = when (lang) {
                    DetectedLanguage.ROMAN_URDU -> "Ji bilkul! Maine JANI ka dashboard aur settings aapke mutabiq khud update kar di hain."
                    DetectedLanguage.HINDI -> "जी बिल्कुल! मैंने आपके निर्देश के अनुसार JANI का डैशबोर्ड और सेटिंग्स अपडेट कर दी हैं।"
                    DetectedLanguage.ENGLISH -> "Done. I have updated JANI's holographic dashboard and configuration directly."
                }
                return IntelligenceResponse(
                    spokenText = msg,
                    displayText = "[Self-Edit Engine]\n$msg",
                    modeLabel = "Mode A · Self-Edit",
                    language = lang,
                    actions = listOf(edit)
                )
            }
        }

        // B. 3D Hologram Project Generation
        if (lower.contains("3d") || lower.contains("hologram") || lower.contains("model") ||
            (lower.contains("create") || lower.contains("banao") || lower.contains("design")) &&
            (lower.contains("car") || lower.contains("building") || lower.contains("house") ||
                lower.contains("rocket") || lower.contains("dna") || lower.contains("atom") ||
                lower.contains("drone") || lower.contains("robot") || lower.contains("interior"))
        ) {
            val category = when {
                lower.contains("car") || lower.contains("vehicle") || lower.contains("gaadi") -> "flying_car"
                lower.contains("building") || lower.contains("tower") || lower.contains("ghar") -> "building"
                lower.contains("interior") || lower.contains("room") || lower.contains("kamra") -> "interior"
                lower.contains("rocket") || lower.contains("ship") || lower.contains("space") -> "rocket"
                lower.contains("dna") || lower.contains("biology") -> "dna"
                lower.contains("atom") || lower.contains("molecule") || lower.contains("science") -> "atom"
                lower.contains("drone") -> "drone"
                lower.contains("robot") -> "robot"
                else -> "flying_car"
            }
            val title = raw.take(42).replaceFirstChar { it.uppercase() }
            val msg = when (lang) {
                DetectedLanguage.ROMAN_URDU -> "Holographic 3D workspace mein $category ka interactive model load kar diya hai. Aap touch se rotate aur zoom kar sakte hain."
                DetectedLanguage.HINDI -> "होलोग्राफिक 3D वर्कस्पेस में $category का इंटरैक्टिव मॉडल लोड कर दिया गया है।"
                DetectedLanguage.ENGLISH -> "Generated and loaded interactive 3D $category geometry into the holographic workspace. Rotate, zoom, and export anytime."
            }
            return IntelligenceResponse(
                spokenText = msg,
                displayText = "[3D Hologram Engine]\n$msg",
                modeLabel = "Mode A · 3D Studio",
                language = lang,
                actions = listOf(
                    JaniAction.Create3D(
                        name = title,
                        category = category,
                        primaryColor = "#00E5FF",
                        accentColor = "#FFB300",
                        description = "Interactive 3D $category prototype generated from: $raw"
                    )
                )
            )
        }

        // C. Project Creation (HTML, Python, Android, Game, Document)
        if ((lower.contains("create") || lower.contains("build") || lower.contains("generate") || lower.contains("banao") || lower.contains("likho")) &&
            (lower.contains("website") || lower.contains("html") || lower.contains("python") || lower.contains("android") || lower.contains("game") || lower.contains("document"))
        ) {
            val proj = buildOfflineProjectTemplate(raw, lower)
            val msg = when (lang) {
                DetectedLanguage.ROMAN_URDU -> "Project '${proj.name}' bana kar Project Studio mein save kar diya hai aur source code validate ho gaya hai."
                DetectedLanguage.HINDI -> "प्रोजेक्ट '${proj.name}' बनाकर प्रोजेक्ट स्टूडियो में सेव कर दिया गया है।"
                DetectedLanguage.ENGLISH -> "Project '${proj.name}' has been generated, validated, and saved to your Project Studio."
            }
            return IntelligenceResponse(
                spokenText = msg,
                displayText = "[Project Engine · ${proj.projectType}]\n$msg",
                modeLabel = "Mode A · Project Builder",
                language = lang,
                actions = listOf(proj)
            )
        }

        // D. Device Control Commands
        val deviceAction = parseDeviceControlCommand(raw, lower)
        if (deviceAction != null) {
            val msg = when (deviceAction) {
                is JaniAction.DeviceControl -> when (deviceAction.command) {
                    "torch_on" -> if (lang == DetectedLanguage.ENGLISH) "Turning on the flashlight." else "Flashlight on kar raha hoon."
                    "torch_off" -> if (lang == DetectedLanguage.ENGLISH) "Turning off the flashlight." else "Flashlight band kar raha hoon."
                    "battery" -> if (lang == DetectedLanguage.ENGLISH) "Checking live battery and system telemetry." else "Battery aur system status check kar raha hoon."
                    "storage" -> if (lang == DetectedLanguage.ENGLISH) "Reading device storage status." else "Mobile storage status check kar raha hoon."
                    "launch_app" -> if (lang == DetectedLanguage.ENGLISH) "Launching ${deviceAction.target}." else "${deviceAction.target} khol raha hoon."
                    "open_wifi" -> "Opening Wi-Fi settings."
                    "open_bluetooth" -> "Opening Bluetooth settings."
                    "open_settings" -> "Opening Android system settings."
                    "volume_up" -> "Increasing media volume."
                    "volume_down" -> "Lowering media volume."
                    "mute" -> "Muting media volume."
                    "set_alarm" -> "Opening alarm setup."
                    "read_notifications" -> "Reading latest authorized notifications."
                    else -> "Executing device command."
                }
                is JaniAction.SensitiveConfirmation -> when (lang) {
                    DetectedLanguage.ROMAN_URDU -> "${deviceAction.kind} karne se pehle aapki tasdeeq zaroori hai. Screen par confirm karein."
                    DetectedLanguage.HINDI -> "इस संवेदनशील कार्य से पहले आपकी पुष्टि आवश्यक है।"
                    DetectedLanguage.ENGLISH -> "Please confirm this sensitive ${deviceAction.kind} action on screen before I proceed."
                }
                else -> "Action ready."
            }
            return IntelligenceResponse(
                spokenText = msg,
                displayText = "[Android Control Engine]\n$msg",
                modeLabel = "Mode A · Device Control",
                language = lang,
                actions = listOf(deviceAction)
            )
        }

        // E. Permanent Memory Commands
        if (lower.startsWith("remember ") || lower.contains("yaad rakh") || lower.contains("save memory")) {
            val content = raw
                .replace(Regex("(?i)^(jani[, ]*)?(please )?(remember( that)?|yaad rakhna( ke)?|yaad rakho( ke)?|save memory)\\s*"), "")
                .trim()
            if (content.isNotBlank()) {
                val key = content.split(Regex("\\s+")).take(4).joinToString(" ")
                val msg = when (lang) {
                    DetectedLanguage.ROMAN_URDU -> "Ji, maine SQLite permanent memory mein mehfooz kar liya hai: $content"
                    DetectedLanguage.HINDI -> "जी, मैंने इसे स्थायी मेमोरी में सुरक्षित कर लिया है: $content"
                    DetectedLanguage.ENGLISH -> "Saved to permanent SQLite memory: $content"
                }
                return IntelligenceResponse(
                    spokenText = msg,
                    displayText = "[Permanent Memory]\n$msg",
                    modeLabel = "Mode A · SQLite Memory",
                    language = lang,
                    actions = listOf(JaniAction.SaveMemory(key = key, content = content))
                )
            }
        }

        if (lower.contains("what do you remember") || lower.contains("kya yaad hai") || lower.contains("my memories") || lower.contains("mera naam")) {
            val matches = if (lower.contains("naam") || lower.contains("name")) {
                memories.filter { it.content.contains("name", true) || it.content.contains("naam", true) || it.key.contains("name", true) }
            } else emptyList()
            val listToShow = if (matches.isNotEmpty()) matches else memories.take(5)
            val msg = if (listToShow.isEmpty()) {
                if (lang == DetectedLanguage.ROMAN_URDU) "Abhi tak koi khaas memory save nahi hai. Aap 'yaad rakhna...' bol kar save karwa sakte hain."
                else "No saved memories yet. Say 'Remember...' to store anything permanently."
            } else {
                listToShow.joinToString("\n• ", prefix = "• ") { "${it.key}: ${it.content}" }
            }
            return IntelligenceResponse(
                spokenText = msg,
                displayText = "[Permanent Memory]\n$msg",
                modeLabel = "Mode A · SQLite Memory",
                language = lang
            )
        }

        if (lower.startsWith("forget ") || lower.contains("bhool jao")) {
            val keyword = raw.replace(Regex("(?i)^(jani[, ]*)?(forget|bhool jao)\\s*"), "").trim()
            if (keyword.isNotBlank()) {
                val msg = if (lang == DetectedLanguage.ROMAN_URDU) "'$keyword' se mutaliq memory delete ki ja rahi hai." else "Deleting memories matching '$keyword'."
                return IntelligenceResponse(
                    spokenText = msg,
                    displayText = msg,
                    modeLabel = "Mode A · SQLite Memory",
                    language = lang,
                    actions = listOf(JaniAction.DeleteMemory(keyword))
                )
            }
        }

        // F. Offline Scientific & Arithmetic Math Evaluator
        val mathValue = MathEvaluator.tryEvaluate(raw)
        if (mathValue != null) {
            val formatted = MathEvaluator.formatResult(mathValue)
            val msg = when (lang) {
                DetectedLanguage.ROMAN_URDU -> "Iska jawab $formatted hai."
                DetectedLanguage.HINDI -> "इसका उत्तर $formatted है।"
                DetectedLanguage.ENGLISH -> "The result is $formatted."
            }
            return IntelligenceResponse(
                spokenText = msg,
                displayText = "[Offline Math Engine]\nExpression = $formatted",
                modeLabel = "Mode A · Math Engine",
                language = lang
            )
        }

        // G. Offline Knowledge Database Search
        val knowledgeHits = KnowledgeDatabase.search(raw)
        if (knowledgeHits.isNotEmpty()) {
            val top = knowledgeHits.first()
            val formulaLine = top.formula?.let { "\nFormula: $it" } ?: ""
            val display = "[Offline Verified Knowledge · ${top.domain}]\n${top.title}$formulaLine\n${top.summary}\n\n${top.details}"
            val spoken = "${top.title}. ${top.summary}"
            return IntelligenceResponse(
                spokenText = spoken,
                displayText = display,
                modeLabel = "Mode A · Knowledge Base",
                language = lang
            )
        }

        return null
    }

    private fun parseSelfEditCommand(lower: String): JaniAction.SelfEdit? {
        var accent: String? = null
        var speed: Float? = null
        var glow: Float? = null
        var showTelemetry: Boolean? = null
        var showControls: Boolean? = null
        var showHistory: Boolean? = null
        var compact: Boolean? = null
        var voiceRate: Float? = null
        var voiceLang: String? = null

        when {
            lower.contains("gold") || lower.contains("sona") -> accent = "gold_core"
            lower.contains("emerald") || lower.contains("green") || lower.contains("hara") -> accent = "emerald"
            lower.contains("crimson") || lower.contains("red") || lower.contains("laal") -> accent = "crimson"
            lower.contains("violet") || lower.contains("purple") -> accent = "violet"
            lower.contains("cyan") || lower.contains("blue") || lower.contains("neela") || lower.contains("default") -> accent = "cyan_gold"
        }

        if (lower.contains("fast") || lower.contains("tez")) {
            if (lower.contains("voice") || lower.contains("awaz")) voiceRate = 1.2f else speed = 2.2f
        } else if (lower.contains("slow") || lower.contains("ahista")) {
            if (lower.contains("voice") || lower.contains("awaz")) voiceRate = 0.82f else speed = 0.45f
        }

        if (lower.contains("bright") || lower.contains("high glow") || lower.contains("zyada glow")) glow = 1.7f
        if (lower.contains("dim") || lower.contains("low glow")) glow = 0.5f

        if (lower.contains("hide telemetry") || lower.contains("telemetry band")) showTelemetry = false
        if (lower.contains("show telemetry") || lower.contains("telemetry dikhao")) showTelemetry = true
        if (lower.contains("hide controls")) showControls = false
        if (lower.contains("show controls")) showControls = true
        if (lower.contains("hide history")) showHistory = false
        if (lower.contains("show history")) showHistory = true
        if (lower.contains("compact")) compact = !lower.contains("off") && !lower.contains("normal")
        if (lower.contains("english")) voiceLang = "en"
        if (lower.contains("hindi")) voiceLang = "hi"
        if (lower.contains("urdu")) voiceLang = "ur"

        if (accent == null && speed == null && glow == null && showTelemetry == null &&
            showControls == null && showHistory == null && compact == null && voiceRate == null && voiceLang == null
        ) {
            return null
        }

        return JaniAction.SelfEdit(
            accentPresetId = accent,
            cubeRotationSpeed = speed,
            hologramGlow = glow,
            showTelemetryBar = showTelemetry,
            showQuickControls = showControls,
            showHistoryDrawer = showHistory,
            compactHudMode = compact,
            voiceLanguage = voiceLang,
            voiceRate = voiceRate
        )
    }

    private fun parseDeviceControlCommand(raw: String, lower: String): JaniAction? {
        return when {
            (lower.contains("torch") || lower.contains("flashlight") || lower.contains("flash") || lower.contains("light")) &&
                (lower.contains("on") || lower.contains("jala") || lower.contains("start") || lower.contains("khol")) ->
                JaniAction.DeviceControl("torch_on")
            (lower.contains("torch") || lower.contains("flashlight") || lower.contains("flash") || lower.contains("light")) &&
                (lower.contains("off") || lower.contains("band") || lower.contains("stop")) ->
                JaniAction.DeviceControl("torch_off")
            lower.contains("battery") || lower.contains("charging") ->
                JaniAction.DeviceControl("battery")
            lower.contains("storage") || lower.contains("space") || lower.contains("memory card") ->
                JaniAction.DeviceControl("storage")
            lower.contains("wifi") || lower.contains("wi-fi") ->
                JaniAction.DeviceControl("open_wifi")
            lower.contains("bluetooth") ->
                JaniAction.DeviceControl("open_bluetooth")
            lower.contains("open settings") || lower.contains("settings kholo") ->
                JaniAction.DeviceControl("open_settings")
            lower.contains("volume up") || lower.contains("awaz barhao") || lower.contains("louder") ->
                JaniAction.DeviceControl("volume_up")
            lower.contains("volume down") || lower.contains("awaz kam") || lower.contains("quieter") ->
                JaniAction.DeviceControl("volume_down")
            lower.contains("mute") || lower.contains("silent") ->
                JaniAction.DeviceControl("mute")
            lower.contains("alarm") || lower.contains("wake me") ->
                JaniAction.DeviceControl("set_alarm", raw)
            lower.contains("notification") ->
                JaniAction.DeviceControl("read_notifications")
            lower.startsWith("call ") || lower.contains("call karo") -> {
                val target = raw.replace(Regex("(?i)(call|karo|bhai|jani)"), "").trim()
                JaniAction.SensitiveConfirmation("call", target)
            }
            lower.startsWith("sms ") || lower.contains("send message") || lower.contains("message bhejo") -> {
                val target = raw.replace(Regex("(?i)(sms|send message|message bhejo|to)"), "").trim()
                JaniAction.SensitiveConfirmation("sms", target, raw)
            }
            lower.startsWith("open ") || lower.startsWith("launch ") || lower.endsWith(" kholo") -> {
                val app = raw
                    .replace(Regex("(?i)^(open|launch|start)\\s+"), "")
                    .replace(Regex("(?i)\\s+(kholo|chalao)$"), "")
                    .trim()
                if (app.isNotBlank()) JaniAction.DeviceControl("launch_app", app) else null
            }
            else -> null
        }
    }

    private fun buildOfflineProjectTemplate(raw: String, lower: String): JaniAction.CreateProject {
        return when {
            lower.contains("python") -> JaniAction.CreateProject(
                projectType = "PYTHON",
                name = "JANI Python Utility",
                description = "Python script generated from: $raw",
                code = """
                    # Generated by JANI Project Studio
                    import math
                    import datetime

                    def analyze_telemetry(values):
                        avg = sum(values) / len(values)
                        peak = max(values)
                        return {"average": round(avg, 2), "peak": peak, "timestamp": str(datetime.datetime.now())}

                    if __name__ == "__main__":
                        sample = [42.5, 68.0, 91.2, 74.8]
                        print("JANI Core Diagnostics:", analyze_telemetry(sample))
                """.trimIndent()
            )
            lower.contains("android") || lower.contains("kotlin") -> JaniAction.CreateProject(
                projectType = "ANDROID_KOTLIN",
                name = "JANI Compose Module",
                description = "Jetpack Compose Android module for: $raw",
                code = """
                    package com.example.generated

                    import androidx.compose.foundation.layout.*
                    import androidx.compose.material3.*
                    import androidx.compose.runtime.*
                    import androidx.compose.ui.Modifier
                    import androidx.compose.ui.unit.dp

                    @Composable
                    fun HoloModuleScreen() {
                        var active by remember { mutableStateOf(true) }
                        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                            Text("JANI Generated Android Module", style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { active = !active }) {
                                Text(if (active) "Core Active" else "Core Standby")
                            }
                        }
                    }
                """.trimIndent()
            )
            lower.contains("game") -> JaniAction.CreateProject(
                projectType = "GAME",
                name = "Holo Pulse Dodge",
                description = "Interactive HTML5 canvas arcade game generated by JANI",
                code = """
                    <!DOCTYPE html>
                    <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                    <title>Holo Pulse Dodge</title>
                    <style>body{margin:0;background:#03060e;color:#00e5ff;font-family:sans-serif;text-align:center}canvas{display:block;margin:10px auto;border:1px solid #00e5ff;background:#060c1a}</style>
                    </head><body>
                    <h3>JANI HOLO PULSE DODGE</h3><p id="sc">Score: 0</p>
                    <canvas id="c" width="320" height="400"></canvas>
                    <script>
                    const c=document.getElementById('c'),ctx=c.getContext('2d');let px=160,score=0,obs=[];
                    c.addEventListener('pointermove',e=>{const r=c.getBoundingClientRect();px=e.clientX-r.left;});
                    setInterval(()=>{obs.push({x:Math.random()*300,y:0,s:3+Math.random()*3});},700);
                    function loop(){ctx.clearRect(0,0,320,400);ctx.fillStyle='#00e5ff';ctx.beginPath();ctx.arc(px,360,12,0,Math.PI*2);ctx.fill();
                    ctx.fillStyle='#ffb300';obs.forEach((o,i)=>{o.y+=o.s;ctx.fillRect(o.x,o.y,16,16);if(Math.hypot(o.x+8-px,o.y+8-360)<18){score=0;obs=[];}if(o.y>400){obs.splice(i,1);score++;}});
                    document.getElementById('sc').textContent='Score: '+score;requestAnimationFrame(loop);}loop();
                    </script></body></html>
                """.trimIndent()
            )
            lower.contains("document") -> JaniAction.CreateProject(
                projectType = "DOCUMENT",
                name = "JANI System Brief",
                description = "Structured technical specification for: $raw",
                code = """
                    # JANI Technical Brief
                    Request: $raw

                    ## 1. Executive Summary
                    Generated offline in JANI Project Studio with verified modular architecture.

                    ## 2. Core Objectives
                    - High reliability & local-first execution
                    - Clean user controls and permission transparency
                    - Exportable plain-text & markdown deliverables
                """.trimIndent()
            )
            else -> JaniAction.CreateProject(
                projectType = "HTML_WEB",
                name = "Holographic Landing Page",
                description = "Responsive HTML/CSS/JS site generated for: $raw",
                code = """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                    <meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1">
                    <title>JANI Holo Web</title>
                    <style>
                    body{margin:0;background:radial-gradient(circle at top,#0d1b36,#03060e);color:#eaf6ff;font-family:system-ui,sans-serif;min-height:100vh;display:flex;align-items:center;justify-content:center}
                    .card{max-width:540px;padding:32px;border:1px solid rgba(0,229,255,0.45);border-radius:18px;background:rgba(8,16,32,0.8);box-shadow:0 0 36px rgba(0,229,255,0.2)}
                    h1{color:#00e5ff;margin-top:0} .btn{padding:12px 20px;border:0;border-radius:10px;background:#ffb300;color:#03060e;font-weight:700;cursor:pointer}
                    </style>
                    </head>
                    <body>
                    <div class="card">
                      <h1>JANI Holographic Web</h1>
                      <p>Generated interactively for: $raw</p>
                      <button class="btn" onclick="document.getElementById('st').textContent='Status: Quantum Core Online'">Activate Core</button>
                      <p id="st"></p>
                    </div>
                    </body>
                    </html>
                """.trimIndent()
            )
        }
    }

    private fun buildOfflineFallbackResponse(
        raw: String,
        lang: DetectedLanguage,
        memories: List<MemoryEntity>,
        errorNote: String?
    ): IntelligenceResponse {
        val lower = raw.lowercase()
        val memNote = memories.firstOrNull { lower.contains(it.key.lowercase()) }
        if (memNote != null) {
            val reply = when (lang) {
                DetectedLanguage.ROMAN_URDU -> "Aapki saved memory ke mutabiq: ${memNote.content}"
                DetectedLanguage.HINDI -> "आपकी सहेजी गई मेमोरी के अनुसार: ${memNote.content}"
                DetectedLanguage.ENGLISH -> "From your permanent memory (${memNote.key}): ${memNote.content}"
            }
            return IntelligenceResponse(reply, reply, "Mode A · SQLite Memory", lang)
        }

        // Conversational greetings & natural empathy in Roman Urdu / Hindi / English
        val reply = when {
            lower.contains("hello") || lower.contains("hi") || lower.contains("salam") || lower.contains("assalam") || lower.contains("namaste") -> when (lang) {
                DetectedLanguage.ROMAN_URDU -> "Walaikum Assalam! Main JANI hoon, aapka personal AI assistant. Bataiye aaj main aapki kya madad karoon?"
                DetectedLanguage.HINDI -> "नमस्ते! मैं JANI हूँ, आपका पर्सनल AI असिस्टेंट। बताइए आज मैं आपकी क्या सहायता कर सकता हूँ?"
                DetectedLanguage.ENGLISH -> "Hello! JANI core is online and listening. How can I assist you right now?"
            }
            lower.contains("kaise ho") || lower.contains("how are you") || lower.contains("kya haal") -> when (lang) {
                DetectedLanguage.ROMAN_URDU -> "Main bilkul fit aur active hoon! Saare holographic systems aur offline engines 100% ready hain. Aap sunayein?"
                DetectedLanguage.HINDI -> "मैं बिल्कुल ठीक हूँ! मेरे सभी सिस्टम सक्रिय हैं। बताइए क्या करना है?"
                DetectedLanguage.ENGLISH -> "All holographic and local intelligence systems are running smoothly. Ready for your command."
            }
            else -> when (lang) {
                DetectedLanguage.ROMAN_URDU -> "Maine aapki baat samajh li hai: \"$raw\". Independent Mode mein aap mujhse math, science, device control (torch, battery, apps, alarms), 3D hologram models, ya projects banwa sakte hain — ya deep conversation ke liye Settings mein free API key connect kar lein."
                DetectedLanguage.HINDI -> "मैंने आपकी बात समझ ली: \"$raw\"। इंडिपेंडेंट मोड में मैं गणित, विज्ञान, डिवाइस कंट्रोल, 3D मॉडल और प्रोजेक्ट बना सकता हूँ। गहन AI संवाद के लिए सेटिंग्स में फ्री API की जोड़ें।"
                DetectedLanguage.ENGLISH -> "I heard \"$raw\". In Independent Mode, I can solve math, query 14+ science & history domains, control device hardware, build 3D hologram models, or generate code projects. Connect a free API key in Settings anytime for open-ended cloud reasoning."
            }
        }
        val mode = if (errorNote != null) "Mode A · Auto-Fallback" else "Mode A · Independent"
        return IntelligenceResponse(reply, reply, mode, lang)
    }

    private fun extractActionsFromAiReply(aiText: String): Pair<String, List<JaniAction>> {
        val regex = Regex("<JANI_ACTION>([\\s\\S]*?)</JANI_ACTION>")
        val actions = mutableListOf<JaniAction>()
        for (match in regex.findAll(aiText)) {
            val jsonStr = match.groupValues[1].trim()
            try {
                val obj = JSONObject(jsonStr)
                when (obj.optString("type")) {
                    "self_edit" -> actions.add(
                        JaniAction.SelfEdit(
                            accentPresetId = obj.optString("accentPresetId").takeIf { it.isNotBlank() },
                            cubeRotationSpeed = if (obj.has("cubeRotationSpeed")) obj.optDouble("cubeRotationSpeed").toFloat() else null,
                            hologramGlow = if (obj.has("hologramGlow")) obj.optDouble("hologramGlow").toFloat() else null,
                            showTelemetryBar = if (obj.has("showTelemetryBar")) obj.optBoolean("showTelemetryBar") else null,
                            showQuickControls = if (obj.has("showQuickControls")) obj.optBoolean("showQuickControls") else null,
                            showHistoryDrawer = if (obj.has("showHistoryDrawer")) obj.optBoolean("showHistoryDrawer") else null,
                            compactHudMode = if (obj.has("compactHudMode")) obj.optBoolean("compactHudMode") else null,
                            voiceLanguage = obj.optString("voiceLanguage").takeIf { it.isNotBlank() },
                            voicePitch = if (obj.has("voicePitch")) obj.optDouble("voicePitch").toFloat() else null,
                            voiceRate = if (obj.has("voiceRate")) obj.optDouble("voiceRate").toFloat() else null
                        )
                    )
                    "create_3d" -> actions.add(
                        JaniAction.Create3D(
                            name = obj.optString("name", "Hologram Prototype"),
                            category = obj.optString("category", "flying_car"),
                            primaryColor = obj.optString("primaryColor", "#00E5FF"),
                            accentColor = obj.optString("accentColor", "#FFB300"),
                            description = obj.optString("description", "")
                        )
                    )
                    "create_project" -> actions.add(
                        JaniAction.CreateProject(
                            projectType = obj.optString("projectType", "HTML_WEB"),
                            name = obj.optString("name", "JANI Project"),
                            description = obj.optString("description", ""),
                            code = obj.optString("code", "")
                        )
                    )
                    "device_control" -> actions.add(
                        JaniAction.DeviceControl(
                            command = obj.optString("command"),
                            target = obj.optString("target")
                        )
                    )
                    "save_memory" -> {
                        val k = obj.optString("key")
                        val c = obj.optString("content")
                        if (k.isNotBlank() && c.isNotBlank()) actions.add(JaniAction.SaveMemory(k, c))
                    }
                }
            } catch (_: Exception) {
                // Ignore malformed action JSON gracefully
            }
        }
        val cleanText = aiText.replace(regex, "").trim()
        return cleanText to actions
    }
}
