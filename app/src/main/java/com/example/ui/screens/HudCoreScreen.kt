package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.control.DeviceTelemetry
import com.example.data.CommandHistoryEntity
import com.example.data.JaniDashboardConfig
import com.example.ui.ActiveHologramModel
import com.example.ui.theme.JaniAccentPreset
import com.example.ui.components.HologramBox
import com.example.voice.HologramVoiceState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HudCoreScreen(
    config: JaniDashboardConfig,
    telemetry: DeviceTelemetry,
    isOnline: Boolean,
    voiceState: HologramVoiceState,
    audioLevel: Float,
    partialTranscript: String,
    isMicActive: Boolean,
    activeModel: ActiveHologramModel,
    lastReply: String,
    history: List<CommandHistoryEntity>,
    onSendCommand: (String) -> Unit,
    onToggleMic: () -> Unit,
    onStopSpeaking: () -> Unit,
    onToggleTorch: () -> Unit,
    onResetHologram: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var commandText by remember { mutableStateOf("") }
    var clockStr by remember { mutableStateOf("") }
    var dateStr by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault())
        while (true) {
            val now = Date()
            clockStr = timeFmt.format(now)
            dateStr = dateFmt.format(now)
            delay(1000L)
        }
    }

    val accent = JaniAccentPreset.fromId(config.accentPresetId)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscapeOrWide = maxWidth >= 680.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Telemetry HUD Bar
            AnimatedVisibility(visible = config.showTelemetryBar) {
                TelemetryHudBar(
                    clockStr = clockStr,
                    dateStr = dateStr,
                    telemetry = telemetry,
                    isOnline = isOnline,
                    config = config
                )
            }

            if (isLandscapeOrWide) {
                // Landscape-First Holographic Cockpit
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Left / Center: Large Square 3D Hologram Box
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        HologramBox(
                            voiceState = voiceState,
                            audioLevel = audioLevel,
                            activeModel = activeModel,
                            accentPreset = accent,
                            cubeSpeed = config.cubeRotationSpeed,
                            hologramGlow = config.hologramGlow,
                            modifier = Modifier
                                .fillMaxHeight()
                                .widthIn(max = 460.dp)
                        )
                    }

                    // Right Pane: Voice Feed, Quick Controls, History & Input
                    Column(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceResponseCard(
                            voiceState = voiceState,
                            audioLevel = audioLevel,
                            partialTranscript = partialTranscript,
                            lastReply = lastReply,
                            isMicActive = isMicActive,
                            onToggleMic = onToggleMic,
                            onStopSpeaking = onStopSpeaking
                        )

                        AnimatedVisibility(visible = config.showQuickControls && !config.compactHudMode) {
                            QuickControlsStrip(
                                torchOn = telemetry.torchOn,
                                onToggleTorch = onToggleTorch,
                                onFlyingCarDemo = { onSendCommand("JANI create a futuristic flying car 3D model") },
                                onResetHolo = onResetHologram,
                                onOpenSettings = onOpenSettings
                            )
                        }

                        if (config.showHistoryDrawer && !config.compactHudMode) {
                            CommandHistoryPanel(
                                history = history,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        CommandInputBar(
                            value = commandText,
                            onValueChange = { commandText = it },
                            onSend = {
                                if (commandText.isNotBlank()) {
                                    onSendCommand(commandText)
                                    commandText = ""
                                }
                            }
                        )
                    }
                }
            } else {
                // Compact Portrait Layout
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HologramBox(
                        voiceState = voiceState,
                        audioLevel = audioLevel,
                        activeModel = activeModel,
                        accentPreset = accent,
                        cubeSpeed = config.cubeRotationSpeed,
                        hologramGlow = config.hologramGlow,
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .widthIn(max = 360.dp)
                    )

                    VoiceResponseCard(
                        voiceState = voiceState,
                        audioLevel = audioLevel,
                        partialTranscript = partialTranscript,
                        lastReply = lastReply,
                        isMicActive = isMicActive,
                        onToggleMic = onToggleMic,
                        onStopSpeaking = onStopSpeaking
                    )

                    AnimatedVisibility(visible = config.showQuickControls && !config.compactHudMode) {
                        QuickControlsStrip(
                            torchOn = telemetry.torchOn,
                            onToggleTorch = onToggleTorch,
                            onFlyingCarDemo = { onSendCommand("JANI create a futuristic flying car 3D model") },
                            onResetHolo = onResetHologram,
                            onOpenSettings = onOpenSettings
                        )
                    }

                    if (config.showHistoryDrawer && !config.compactHudMode && history.isNotEmpty()) {
                        CommandHistoryPanel(
                            history = history.take(4),
                            modifier = Modifier.height(170.dp)
                        )
                    }
                }

                CommandInputBar(
                    value = commandText,
                    onValueChange = { commandText = it },
                    onSend = {
                        if (commandText.isNotBlank()) {
                            onSendCommand(commandText)
                            commandText = ""
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun TelemetryHudBar(
    clockStr: String,
    dateStr: String,
    telemetry: DeviceTelemetry,
    isOnline: Boolean,
    config: JaniDashboardConfig
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text("JANI CORE", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                Text(dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(clockStr, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = if (telemetry.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                    contentDescription = "Battery level",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text("${telemetry.batteryPercent}%", style = MaterialTheme.typography.labelMedium)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = if (isOnline) Icons.Default.Wifi else Icons.Default.WifiOff,
                    contentDescription = "Network status",
                    tint = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(if (isOnline) "ONLINE" else "OFFLINE", style = MaterialTheme.typography.labelMedium)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Default.Memory, contentDescription = "CPU and RAM", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("RAM ${telemetry.ramUsedPercent}% · ${telemetry.cpuCores}C", style = MaterialTheme.typography.labelMedium)
            }

            val modeLabel = if (config.operatingModeConnected && config.hasApiKey) {
                "MODE B · ${config.provider.name}"
            } else {
                "MODE A · INDEPENDENT"
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            ) {
                Text(
                    text = modeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun VoiceResponseCard(
    voiceState: HologramVoiceState,
    audioLevel: Float,
    partialTranscript: String,
    lastReply: String,
    isMicActive: Boolean,
    onToggleMic: () -> Unit,
    onStopSpeaking: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (voiceState) {
                            HologramVoiceState.LISTENING -> "LISTENING CONTINUOUSLY..."
                            HologramVoiceState.PROCESSING -> "ANALYZING INTENT..."
                            HologramVoiceState.SPEAKING -> "JANI SPEAKING"
                            HologramVoiceState.PAUSED_BY_AUDIO_FOCUS -> "MIC RELEASED (OTHER APP)"
                            HologramVoiceState.IDLE -> "STANDBY · TAP MIC OR TYPE"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (partialTranscript.isNotBlank()) {
                        Text(
                            text = "\"$partialTranscript\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (voiceState == HologramVoiceState.SPEAKING) {
                        FilledIconButton(
                            onClick = onStopSpeaking,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("stop_speaking_button"),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Icon(Icons.Default.StopCircle, contentDescription = stringResource(R.string.cd_stop_speaking))
                        }
                    }

                    FilledIconButton(
                        onClick = onToggleMic,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .testTag("mic_toggle_button"),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isMicActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (isMicActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            imageVector = if (isMicActive) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = stringResource(R.string.cd_mic_toggle)
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { audioLevel.coerceIn(0.05f, 1f) },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                color = if (voiceState == HologramVoiceState.SPEAKING) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Text(
                text = lastReply,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun QuickControlsStrip(
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    onFlyingCarDemo: () -> Unit,
    onResetHolo: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AssistChip(
            onClick = onToggleTorch,
            label = { Text(if (torchOn) "Torch ON" else "Torch") },
            leadingIcon = {
                Icon(
                    if (torchOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                    contentDescription = "Toggle Torch",
                    modifier = Modifier.size(18.dp)
                )
            },
            modifier = Modifier.testTag("quick_torch_chip")
        )
        AssistChip(
            onClick = onFlyingCarDemo,
            label = { Text("3D Flying Car") },
            leadingIcon = { Icon(Icons.Default.ViewInAr, contentDescription = "Generate 3D Flying Car", modifier = Modifier.size(18.dp)) }
        )
        AssistChip(
            onClick = onResetHolo,
            label = { Text("Cube Core") },
            leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = "Reset Cube Core", modifier = Modifier.size(18.dp)) }
        )
        AssistChip(
            onClick = onOpenSettings,
            label = { Text("API & Controls") },
            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = "Open Settings", modifier = Modifier.size(18.dp)) }
        )
    }
}

@Composable
private fun CommandHistoryPanel(
    history: List<CommandHistoryEntity>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        if (history.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Try: 'JANI, create a futuristic flying car' · 'Torch jala do' · '25 into 18 plus 40' · 'Theme gold kar do'",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(history, key = { it.id }) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "YOU: ${item.userInput}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = item.modeUsed,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.janiResponse,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f).testTag("command_input"),
            placeholder = { Text("Speak or type (English / Hindi / Roman Urdu)...") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() })
        )
        FilledIconButton(
            onClick = onSend,
            modifier = Modifier.size(52.dp).testTag("send_command_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.cd_send_command))
        }
    }
}
