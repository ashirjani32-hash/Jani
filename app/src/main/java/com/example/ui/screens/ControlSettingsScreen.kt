package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.control.AndroidControlEngine
import com.example.control.DeviceTelemetry
import com.example.control.InstalledAppInfo
import com.example.control.JaniNotificationListenerService
import com.example.data.AiProvider
import com.example.data.JaniDashboardConfig
import com.example.ui.theme.JaniAccentPreset

@Composable
fun ControlSettingsScreen(
    config: JaniDashboardConfig,
    telemetry: DeviceTelemetry,
    installedApps: List<InstalledAppInfo>,
    apiTestResult: String?,
    controlEngine: AndroidControlEngine,
    onToggleTorch: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onLaunchApp: (String) -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onPickAuthorizedFolder: () -> Unit,
    onSaveApi: (AiProvider, String, String, String) -> Unit,
    onTestApi: (AiProvider, String, String, String) -> Unit,
    onDisconnectApi: () -> Unit,
    onToggleConnectedMode: (Boolean) -> Unit,
    onSelfEdit: (
        accentPresetId: String?,
        cubeSpeed: Float?,
        hologramGlow: Float?,
        showTelemetry: Boolean?,
        showQuickControls: Boolean?,
        showHistory: Boolean?,
        compactHud: Boolean?,
        voiceLang: String?,
        voicePitch: Float?,
        voiceRate: Float?,
        continuousListening: Boolean?,
        backgroundService: Boolean?,
        wakeRequired: Boolean?
    ) -> Unit,
    onTestNaturalVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedProvider by remember(config.provider) { mutableStateOf(config.provider) }
    var selectedModel by remember(config.selectedModel) { mutableStateOf(config.selectedModel) }
    var rawApiKey by remember { mutableStateOf("") }
    var customUrl by remember(config.customEndpointUrl) { mutableStateOf(config.customEndpointUrl) }
    var showAppDrawer by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("DEVICE CONTROL & CORE SETTINGS", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)

        // 1. Optional Mode B API Key & Provider Panel
        SectionCard(title = "Mode B · Optional Connected AI (Free Tier Supported)", icon = Icons.Default.Key) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (config.operatingModeConnected && config.hasApiKey) "Connected AI Active" else "Mode A Independent (No API Required)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(config.lastApiStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Text("Calls recorded this device: ${config.apiUsageCount}", style = MaterialTheme.typography.labelSmall)
                }
                Switch(
                    checked = config.operatingModeConnected,
                    onCheckedChange = onToggleConnectedMode,
                    enabled = config.hasApiKey
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiProvider.entries.forEach { p ->
                    FilterChip(
                        selected = selectedProvider == p,
                        onClick = {
                            selectedProvider = p
                            selectedModel = p.defaultModel
                        },
                        label = { Text(p.displayName) }
                    )
                }
            }

            Text(selectedProvider.quotaInfo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                selectedProvider.models.forEach { m ->
                    FilterChip(
                        selected = selectedModel == m,
                        onClick = { selectedModel = m },
                        label = { Text(m) }
                    )
                }
            }

            OutlinedTextField(
                value = selectedModel,
                onValueChange = { selectedModel = it },
                label = { Text("Model ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedProvider == AiProvider.OPENAI_COMPATIBLE) {
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text("Custom Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = rawApiKey,
                onValueChange = { rawApiKey = it },
                label = { Text(if (config.hasApiKey) "API Key Saved (Enter new key to update)" else "Enter Free/Trial API Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("api_key_input")
            )

            apiTestResult?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onSaveApi(selectedProvider, selectedModel, rawApiKey, customUrl)
                        rawApiKey = ""
                    },
                    modifier = Modifier.testTag("save_api_button")
                ) { Text("Save Key") }

                OutlinedButton(
                    onClick = { onTestApi(selectedProvider, selectedModel, rawApiKey, customUrl) },
                    modifier = Modifier.testTag("test_api_button")
                ) { Text("Test Connection") }

                if (config.hasApiKey) {
                    OutlinedButton(onClick = onDisconnectApi) { Text("Disconnect") }
                }
            }
        }

        // 2. Voice & Multilingual Settings
        SectionCard(title = "Voice & Natural Human Speech", icon = Icons.Default.RecordVoiceOver) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("auto" to "Auto Detect", "en" to "English", "hi" to "Hindi", "ur" to "Roman Urdu").forEach { (code, label) ->
                    FilterChip(
                        selected = config.voiceLanguage == code,
                        onClick = { onSelfEdit(null, null, null, null, null, null, null, code, null, null, null, null, null) },
                        label = { Text(label) }
                    )
                }
            }

            SettingSwitchRow("Continuous Conversation Loop", config.continuousListening) {
                onSelfEdit(null, null, null, null, null, null, null, null, null, null, it, null, null)
            }
            SettingSwitchRow("Require Wake Phrase ('JANI suno')", config.wakePhraseRequired) {
                onSelfEdit(null, null, null, null, null, null, null, null, null, null, null, null, it)
            }
            SettingSwitchRow("Background Foreground Service", config.backgroundServiceEnabled) {
                onSelfEdit(null, null, null, null, null, null, null, null, null, null, null, it, null)
            }

            Text("Voice Speed: ${String.format("%.2f", config.voiceRate)}x", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = config.voiceRate,
                onValueChange = { onSelfEdit(null, null, null, null, null, null, null, null, null, it, null, null, null) },
                valueRange = 0.7f..1.4f
            )

            Text("Voice Pitch: ${String.format("%.2f", config.voicePitch)}", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = config.voicePitch,
                onValueChange = { onSelfEdit(null, null, null, null, null, null, null, null, it, null, null, null, null) },
                valueRange = 0.75f..1.35f
            )

            OutlinedButton(onClick = onTestNaturalVoice) {
                Text("Test Natural Voice")
            }
        }

        // 3. JANI Self-Edit HUD & Appearance Engine
        SectionCard(title = "Self-Edit Dashboard & Hologram Customizer", icon = Icons.Default.Palette) {
            Text("Tip: You can also tell JANI 'Make dashboard gold', 'Speed up cube', or 'Hide telemetry'.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                JaniAccentPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = config.accentPresetId == preset.id,
                        onClick = { onSelfEdit(preset.id, null, null, null, null, null, null, null, null, null, null, null, null) },
                        label = { Text(preset.label) }
                    )
                }
            }

            Text("3D Cube Rotation Speed: ${String.format("%.1f", config.cubeRotationSpeed)}x", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = config.cubeRotationSpeed,
                onValueChange = { onSelfEdit(null, it, null, null, null, null, null, null, null, null, null, null, null) },
                valueRange = 0.2f..3.0f
            )

            Text("Hologram Glow Intensity: ${String.format("%.1f", config.hologramGlow)}", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = config.hologramGlow,
                onValueChange = { onSelfEdit(null, null, it, null, null, null, null, null, null, null, null, null, null) },
                valueRange = 0.4f..1.9f
            )

            SettingSwitchRow("Show Telemetry Bar", config.showTelemetryBar) {
                onSelfEdit(null, null, null, it, null, null, null, null, null, null, null, null, null)
            }
            SettingSwitchRow("Show Quick Controls", config.showQuickControls) {
                onSelfEdit(null, null, null, null, it, null, null, null, null, null, null, null, null)
            }
            SettingSwitchRow("Show Command History Drawer", config.showHistoryDrawer) {
                onSelfEdit(null, null, null, null, null, it, null, null, null, null, null, null, null)
            }
            SettingSwitchRow("Compact HUD Mode", config.compactHudMode) {
                onSelfEdit(null, null, null, null, null, null, it, null, null, null, null, null, null)
            }
        }

        // 4. Modular Android Device Controls
        SectionCard(title = "Android Control Deck", icon = Icons.Default.Apps) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onToggleTorch) {
                    Icon(Icons.Default.FlashlightOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(if (telemetry.torchOn) "Torch ON" else "Torch OFF")
                }
                OutlinedButton(onClick = { showAppDrawer = true }) {
                    Icon(Icons.Default.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Apps (${installedApps.size})")
                }
                OutlinedButton(onClick = { controlEngine.openSettingsScreen(Settings.ACTION_WIFI_SETTINGS) }) {
                    Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Wi-Fi")
                }
                OutlinedButton(onClick = { controlEngine.openSettingsScreen(Settings.ACTION_BLUETOOTH_SETTINGS) }) {
                    Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Bluetooth")
                }
                OutlinedButton(onClick = { controlEngine.openDisplaySettings() }) {
                    Text("Display")
                }
            }

            Text("Media Volume: ${telemetry.mediaVolumePercent}%", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = telemetry.mediaVolumePercent.toFloat(),
                onValueChange = { onVolumeChange(it.toInt()) },
                valueRange = 0f..100f
            )
        }

        // 5. Transparent Permissions & Storage Folder
        SectionCard(title = "Security, Permissions & Folder Access", icon = Icons.Default.Security) {
            Text(
                "JANI never accesses private data silently and always requests confirmation before calls, SMS, or deletions.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onRequestMicPermission) { Text("Mic Permission") }
                OutlinedButton(onClick = onRequestNotifPermission) { Text("Notif Permission") }
                OutlinedButton(onClick = onRequestContactsPermission) { Text("Contacts") }
                OutlinedButton(onClick = { controlEngine.openNotificationListenerSettings() }) {
                    Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(if (JaniNotificationListenerService.isAuthorized(context)) "Notif Reader ON" else "Enable Notif Reader")
                }
                OutlinedButton(onClick = { controlEngine.openBatteryOptimizationSettings() }) {
                    Text("Battery Opt")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPickAuthorizedFolder) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Select Export Folder")
                }
                Text(
                    if (config.authorizedFolderUri.isBlank()) "Using private app storage" else "SAF folder authorized",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }

    if (showAppDrawer) {
        AlertDialog(
            onDismissRequest = { showAppDrawer = false },
            title = { Text("Launch Installed App") },
            text = {
                Column(modifier = Modifier.height(300.dp).verticalScroll(rememberScrollState())) {
                    installedApps.forEach { appInfo ->
                        TextButton(
                            onClick = {
                                showAppDrawer = false
                                onLaunchApp(appInfo.packageName)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(appInfo.label, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppDrawer = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
