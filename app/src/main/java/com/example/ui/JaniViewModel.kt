package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.JaniApplication
import com.example.control.CapturedNotification
import com.example.control.DeviceTelemetry
import com.example.control.InstalledAppInfo
import com.example.control.JaniNotificationListenerService
import com.example.data.ActivityLogEntity
import com.example.data.AiProvider
import com.example.data.CommandHistoryEntity
import com.example.data.JaniDashboardConfig
import com.example.data.MemoryEntity
import com.example.data.ProjectEntity
import com.example.data.ReminderEntity
import com.example.intelligence.AiCallResult
import com.example.intelligence.JaniAction
import com.example.intelligence.KnowledgeDatabase
import com.example.intelligence.KnowledgeEntry
import com.example.projects.Model3DExporter
import com.example.voice.HologramVoiceState
import com.example.voice.JaniVoiceService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

data class ActiveHologramModel(
    val name: String = "JANI Core",
    val category: String = "cube_core",
    val primaryColor: String = "#00E5FF",
    val accentColor: String = "#FFB300",
    val description: String = "Default holographic operating core"
)

data class PendingConfirmation(
    val kind: String,
    val target: String,
    val payload: String
)

class JaniViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as JaniApplication
    private val repo = app.repository
    private val configStore = app.configStore
    private val control = app.controlEngine
    private val intelligence = app.intelligenceEngine
    private val internet = app.internetEngine
    private val aiClient = app.aiClient
    val voiceEngine = app.voiceEngine

    val config: StateFlow<JaniDashboardConfig> = configStore.configFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, JaniDashboardConfig())

    val memories: StateFlow<List<MemoryEntity>> = repo.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<CommandHistoryEntity>> = repo.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val projects: StateFlow<List<ProjectEntity>> = repo.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reminders: StateFlow<List<ReminderEntity>> = repo.reminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activityLogs: StateFlow<List<ActivityLogEntity>> = repo.activityLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<CapturedNotification>> = JaniNotificationListenerService.notifications
    val voiceState: StateFlow<HologramVoiceState> = voiceEngine.voiceState
    val audioLevel: StateFlow<Float> = voiceEngine.audioLevel
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val isMicActive: StateFlow<Boolean> = voiceEngine.isMicActive

    private val _telemetry = MutableStateFlow(control.readTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _isOnline = MutableStateFlow(internet.isOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _activeModel = MutableStateFlow(ActiveHologramModel())
    val activeModel: StateFlow<ActiveHologramModel> = _activeModel.asStateFlow()

    private val _lastReply = MutableStateFlow("JANI Core Online. Say 'JANI suno' or tap the microphone to speak in English, Hindi, or Roman Urdu.")
    val lastReply: StateFlow<String> = _lastReply.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _apiTestResult = MutableStateFlow<String?>(null)
    val apiTestResult: StateFlow<String?> = _apiTestResult.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _knowledgeQuery = MutableStateFlow("")
    private val _knowledgeDomain = MutableStateFlow("All")
    val knowledgeDomain: StateFlow<String> = _knowledgeDomain.asStateFlow()
    val knowledgeQuery: StateFlow<String> = _knowledgeQuery.asStateFlow()

    val filteredKnowledge: StateFlow<List<KnowledgeEntry>> = combine(_knowledgeQuery, _knowledgeDomain) { q, d ->
        KnowledgeDatabase.search(q, d)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), KnowledgeDatabase.entries)

    init {
        viewModelScope.launch {
            configStore.configFlow.collect { cfg ->
                voiceEngine.updateSettings(
                    continuous = cfg.continuousListening,
                    wakeRequired = cfg.wakePhraseRequired,
                    languageCode = cfg.voiceLanguage,
                    pitch = cfg.voicePitch,
                    rate = cfg.voiceRate
                )
            }
        }
        viewModelScope.launch {
            app.spokenEvents.collect { transcript ->
                submitCommand(transcript, speakResult = true)
            }
        }
        viewModelScope.launch {
            _installedApps.value = control.listInstalledApps()
            while (true) {
                _telemetry.value = control.readTelemetry()
                _isOnline.value = internet.isOnline()
                delay(4000L)
            }
        }
    }

    fun submitCommand(rawText: String, speakResult: Boolean = true) {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) return

        viewModelScope.launch {
            voiceEngine.setProcessingState()
            val cfg = config.value
            val apiKey = configStore.getDecryptedApiKey()
            val memSnapshot = repo.getMemoriesSnapshot()
            val tel = control.readTelemetry()
            val deviceSummary = "Battery ${tel.batteryPercent}% (charging=${tel.isCharging}), Free Storage ${String.format("%.1f", tel.storageFreeGb)}GB, RAM ${tel.ramUsedPercent}%, Online=${internet.isOnline()}"

            val response = intelligence.processInput(
                rawInput = trimmed,
                config = cfg,
                apiKey = apiKey,
                memories = memSnapshot,
                deviceSummary = deviceSummary
            )

            if (response.ignoredAsNoise) {
                if (isMicActive.value && cfg.continuousListening) {
                    voiceEngine.startListeningLoop()
                }
                return@launch
            }

            if (response.modeLabel.startsWith("Mode B")) {
                configStore.updateApiStatus("Connected · ${cfg.provider.displayName}", incrementUsage = true)
            }

            executeActions(response.actions, trimmed)

            _lastReply.value = response.displayText
            repo.recordInteraction(
                userInput = trimmed,
                janiResponse = response.displayText,
                modeUsed = response.modeLabel,
                language = response.language.label
            )

            if (speakResult && response.spokenText.isNotBlank()) {
                voiceEngine.speak(response.spokenText, response.language.code)
            } else if (isMicActive.value && cfg.continuousListening) {
                voiceEngine.startListeningLoop()
            }
        }
    }

    private suspend fun executeActions(actions: List<JaniAction>, originalPrompt: String) {
        for (action in actions) {
            when (action) {
                is JaniAction.StopSpeaking -> voiceEngine.stopSpeakingOnly()
                is JaniAction.DeactivateVoice -> {
                    voiceEngine.stopListeningLoop()
                    JaniVoiceService.stop(app)
                }
                is JaniAction.SelfEdit -> {
                    configStore.updateSelfEditConfig(
                        accentPresetId = action.accentPresetId,
                        cubeRotationSpeed = action.cubeRotationSpeed,
                        hologramGlow = action.hologramGlow,
                        showTelemetryBar = action.showTelemetryBar,
                        showQuickControls = action.showQuickControls,
                        showHistoryDrawer = action.showHistoryDrawer,
                        compactHudMode = action.compactHudMode,
                        voiceLanguage = action.voiceLanguage,
                        voicePitch = action.voicePitch,
                        voiceRate = action.voiceRate
                    )
                    repo.logActivity("Self-Edit", "Updated dashboard/theme config dynamically")
                    _statusBanner.value = "JANI updated its own interface configuration."
                }
                is JaniAction.Create3D -> {
                    _activeModel.value = ActiveHologramModel(
                        name = action.name,
                        category = action.category,
                        primaryColor = action.primaryColor,
                        accentColor = action.accentColor,
                        description = action.description
                    )
                    val objCode = Model3DExporter.exportAsObj(action.name, action.category)
                    val gltfJson = Model3DExporter.exportAsGltfJson(action.name, action.category, action.primaryColor, action.accentColor)
                    val safeName = action.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                    val savedFile = control.saveProjectFileLocally("${safeName}.obj", objCode)
                    repo.saveProject(
                        ProjectEntity(
                            name = action.name,
                            type = "3D_MODEL",
                            description = action.description.ifBlank { "3D Hologram ${action.category}" },
                            fileName = "${safeName}.obj",
                            filePath = savedFile.absolutePath,
                            codeContent = objCode,
                            sceneSpecJson = JSONObject().apply {
                                put("category", action.category)
                                put("primaryColor", action.primaryColor)
                                put("accentColor", action.accentColor)
                                put("gltfPreview", gltfJson)
                            }.toString()
                        )
                    )
                    repo.logActivity("3D Studio", "Generated 3D model '${action.name}' (${action.category})")
                    _statusBanner.value = "Loaded 3D '${action.name}' into Hologram Box."
                }
                is JaniAction.CreateProject -> {
                    val ext = when (action.projectType) {
                        "HTML_WEB", "GAME" -> "html"
                        "PYTHON" -> "py"
                        "ANDROID_KOTLIN" -> "kt"
                        else -> "md"
                    }
                    val safeName = action.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                    val fileName = "${safeName}.$ext"
                    val file = control.saveProjectFileLocally(fileName, action.code)
                    if (file.exists() && file.length() > 0) {
                        repo.saveProject(
                            ProjectEntity(
                                name = action.name,
                                type = action.projectType,
                                description = action.description,
                                fileName = fileName,
                                filePath = file.absolutePath,
                                codeContent = action.code
                            )
                        )
                        repo.logActivity("Project Created", "$fileName (${file.length()} bytes)")
                        _statusBanner.value = "Created & verified $fileName"
                    }
                }
                is JaniAction.SaveMemory -> {
                    repo.saveMemory(action.key, action.content)
                    repo.logActivity("Memory Saved", action.key)
                }
                is JaniAction.DeleteMemory -> {
                    val count = repo.deleteMemoryByKeyword(action.keyword)
                    repo.logActivity("Memory Deleted", "Removed $count matching '${action.keyword}'")
                }
                is JaniAction.SensitiveConfirmation -> {
                    _pendingConfirmation.value = PendingConfirmation(action.kind, action.target, action.payload)
                }
                is JaniAction.DeviceControl -> handleDeviceControl(action.command, action.target, originalPrompt)
            }
        }
    }

    private suspend fun handleDeviceControl(command: String, target: String, prompt: String) {
        when (command) {
            "torch_on" -> {
                val res = control.setTorch(true)
                repo.logActivity("Torch", if (res.isSuccess) "Enabled" else res.exceptionOrNull()?.message ?: "Unavailable")
                _telemetry.value = control.readTelemetry()
            }
            "torch_off" -> {
                control.setTorch(false)
                repo.logActivity("Torch", "Disabled")
                _telemetry.value = control.readTelemetry()
            }
            "battery", "storage" -> {
                val tel = control.readTelemetry()
                _telemetry.value = tel
                _lastReply.value = "Battery: ${tel.batteryPercent}% (${if (tel.isCharging) "Charging" else "Discharging"})\nStorage Free: ${String.format("%.1f", tel.storageFreeGb)} GB / ${String.format("%.1f", tel.storageTotalGb)} GB\nRAM Used: ${tel.ramUsedPercent}% (${tel.ramFreeMb} MB free) · ${tel.cpuCores} CPU cores"
                repo.logActivity("Telemetry", "Read battery/storage/RAM status")
            }
            "open_wifi" -> control.openSettingsScreen(Settings.ACTION_WIFI_SETTINGS)
            "open_bluetooth" -> control.openSettingsScreen(Settings.ACTION_BLUETOOTH_SETTINGS)
            "open_settings" -> control.openSettingsScreen(Settings.ACTION_SETTINGS)
            "volume_up" -> {
                control.adjustVolume(2)
                _telemetry.value = control.readTelemetry()
            }
            "volume_down" -> {
                control.adjustVolume(-2)
                _telemetry.value = control.readTelemetry()
            }
            "mute" -> {
                control.muteMedia()
                _telemetry.value = control.readTelemetry()
            }
            "set_alarm" -> {
                val ok = control.createAlarm(target.ifBlank { prompt })
                repo.addReminder(target.ifBlank { "JANI Alarm" }, "Scheduled")
                repo.logActivity("Alarm", if (ok) "Launched alarm setup" else "Saved local reminder")
            }
            "launch_app" -> {
                val res = control.launchAppByName(target)
                if (res.isFailure) {
                    _statusBanner.value = res.exceptionOrNull()?.message ?: "Could not open app"
                } else {
                    repo.logActivity("Launch App", res.getOrNull() ?: target)
                }
            }
            "read_notifications" -> {
                val list = notifications.value
                _lastReply.value = if (!JaniNotificationListenerService.isAuthorized(app)) {
                    "Notification Listener is not enabled yet. Enable it in Control & Settings."
                } else if (list.isEmpty()) {
                    "No recent notifications captured."
                } else {
                    list.take(4).joinToString("\n") { "• ${it.title}: ${it.text}" }
                }
            }
        }
    }

    fun confirmSensitiveAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            when (pending.kind) {
                "call" -> {
                    control.openDialer(pending.target)
                    repo.logActivity("Call Dialer", "Opened dialer for ${pending.target}")
                }
                "sms" -> {
                    control.openSmsComposer(pending.target, pending.payload)
                    repo.logActivity("SMS Composer", "Opened SMS composer for ${pending.target}")
                }
                "delete_project" -> {
                    val id = pending.target.toLongOrNull()
                    if (id != null) {
                        control.deleteLocalProjectFile(pending.payload)
                        repo.deleteProject(id)
                        repo.logActivity("Delete Project", "Deleted project #$id")
                    }
                }
            }
        }
    }

    fun dismissSensitiveAction() {
        _pendingConfirmation.value = null
    }

    fun toggleListening(useBackgroundService: Boolean = config.value.backgroundServiceEnabled) {
        if (isMicActive.value) {
            voiceEngine.stopListeningLoop()
            JaniVoiceService.stop(app)
        } else {
            if (useBackgroundService) {
                JaniVoiceService.start(app)
            } else {
                voiceEngine.startListeningLoop()
            }
        }
    }

    fun toggleTorch() {
        viewModelScope.launch {
            val next = !telemetry.value.torchOn
            val res = control.setTorch(next)
            if (res.isFailure) {
                _statusBanner.value = res.exceptionOrNull()?.message ?: "Torch unavailable"
            }
            _telemetry.value = control.readTelemetry()
        }
    }

    fun setVolumePercent(pct: Int) {
        control.setVolumePercent(pct)
        _telemetry.value = control.readTelemetry()
    }

    fun launchApp(packageOrName: String) {
        val res = control.launchAppByName(packageOrName)
        if (res.isFailure) _statusBanner.value = res.exceptionOrNull()?.message
    }

    fun openProjectInHologram(project: ProjectEntity) {
        if (project.type == "3D_MODEL") {
            val obj = try { JSONObject(project.sceneSpecJson) } catch (_: Exception) { JSONObject() }
            _activeModel.value = ActiveHologramModel(
                name = project.name,
                category = obj.optString("category", "flying_car"),
                primaryColor = obj.optString("primaryColor", "#00E5FF"),
                accentColor = obj.optString("accentColor", "#FFB300"),
                description = project.description
            )
            _statusBanner.value = "Loaded '${project.name}' into Hologram Core."
        }
    }

    fun resetHologramToCube() {
        _activeModel.value = ActiveHologramModel()
    }

    fun requestDeleteProject(project: ProjectEntity) {
        _pendingConfirmation.value = PendingConfirmation(
            kind = "delete_project",
            target = project.id.toString(),
            payload = project.filePath
        )
    }

    fun updateProjectCode(project: ProjectEntity, newCode: String) {
        viewModelScope.launch {
            val file = control.saveProjectFileLocally(project.fileName, newCode)
            repo.updateProject(project.copy(codeContent = newCode, filePath = file.absolutePath))
            _statusBanner.value = "Saved edits to ${project.fileName}"
        }
    }

    fun exportProjectToAuthorizedFolder(project: ProjectEntity) {
        val uriStr = config.value.authorizedFolderUri
        if (uriStr.isBlank()) {
            _statusBanner.value = "Select an authorized folder in Settings first."
            return
        }
        viewModelScope.launch {
            try {
                val treeUri = Uri.parse(uriStr)
                val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                    treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri)
                )
                val targetUri = DocumentsContract.createDocument(
                    app.contentResolver,
                    parentDocUri,
                    "text/plain",
                    project.fileName
                )
                if (targetUri != null) {
                    app.contentResolver.openOutputStream(targetUri)?.use { out ->
                        out.write(project.codeContent.toByteArray(Charsets.UTF_8))
                    }
                    repo.logActivity("Export File", "Exported ${project.fileName} to authorized folder")
                    _statusBanner.value = "Exported ${project.fileName} to chosen folder."
                } else {
                    _statusBanner.value = "Could not create file in selected folder."
                }
            } catch (e: Exception) {
                _statusBanner.value = "Export failed: ${e.localizedMessage}"
            }
        }
    }

    fun createProjectFromStudio(type: String, name: String, prompt: String) {
        val fullPrompt = "create $type project named $name for $prompt"
        submitCommand(fullPrompt, speakResult = false)
    }

    fun saveAuthorizedFolderUri(uri: Uri) {
        viewModelScope.launch {
            try {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            configStore.updateSelfEditConfig(authorizedFolderUri = uri.toString())
            _statusBanner.value = "Authorized folder connected."
        }
    }

    fun saveApiConfig(provider: AiProvider, model: String, rawKey: String, customUrl: String) {
        viewModelScope.launch {
            configStore.saveApiCredentials(provider, model, rawKey, customUrl)
            repo.logActivity("API Config", "Saved encrypted credentials for ${provider.displayName}")
            _statusBanner.value = "API settings encrypted & saved."
        }
    }

    fun testApiConnection(provider: AiProvider, model: String, rawKey: String, customUrl: String) {
        viewModelScope.launch {
            _apiTestResult.value = "Testing connection to ${provider.displayName}..."
            val keyToUse = rawKey.ifBlank { configStore.getDecryptedApiKey() }
            val result = aiClient.testConnection(provider, model, keyToUse, customUrl)
            _apiTestResult.value = when (result) {
                is AiCallResult.Success -> "Connected (${result.providerLabel}): ${result.text.take(60)}"
                is AiCallResult.Failure -> "Test failed: ${result.reason}"
            }
        }
    }

    fun disconnectApi() {
        viewModelScope.launch {
            configStore.disconnectApiKey()
            _apiTestResult.value = "Disconnected. Running in Mode A Independent."
        }
    }

    fun setModeConnected(enabled: Boolean) {
        viewModelScope.launch { configStore.setConnectedMode(enabled) }
    }

    fun updateSelfEdit(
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
        wakePhraseRequired: Boolean? = null
    ) {
        viewModelScope.launch {
            configStore.updateSelfEditConfig(
                accentPresetId = accentPresetId,
                cubeRotationSpeed = cubeRotationSpeed,
                hologramGlow = hologramGlow,
                showTelemetryBar = showTelemetryBar,
                showQuickControls = showQuickControls,
                showHistoryDrawer = showHistoryDrawer,
                compactHudMode = compactHudMode,
                voiceLanguage = voiceLanguage,
                voicePitch = voicePitch,
                voiceRate = voiceRate,
                continuousListening = continuousListening,
                backgroundServiceEnabled = backgroundServiceEnabled,
                wakePhraseRequired = wakePhraseRequired
            )
            if (backgroundServiceEnabled == false) {
                JaniVoiceService.stop(app)
            }
        }
    }

    fun updateKnowledgeFilter(query: String? = null, domain: String? = null) {
        query?.let { _knowledgeQuery.value = it }
        domain?.let { _knowledgeDomain.value = it }
    }

    fun addMemory(key: String, content: String, category: String) {
        if (key.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            repo.saveMemory(key, content, category)
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { repo.deleteMemory(id) }
    }

    fun toggleReminder(id: Long, done: Boolean) {
        viewModelScope.launch { repo.toggleReminder(id, done) }
    }

    fun addReminder(title: String, timeLabel: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repo.addReminder(title, timeLabel.ifBlank { "Anytime" }) }
    }

    fun clearHistory() {
        viewModelScope.launch { repo.clearHistory() }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
