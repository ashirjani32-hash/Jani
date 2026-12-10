package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.JaniViewModel
import com.example.ui.screens.ControlSettingsScreen
import com.example.ui.screens.HudCoreScreen
import com.example.ui.screens.KnowledgeMemoryScreen
import com.example.ui.screens.ProjectStudioScreen
import com.example.ui.theme.JaniAccentPreset
import com.example.ui.theme.JaniTheme

const val ROUTE_HUD = "hud_core"
const val ROUTE_STUDIO = "project_studio"
const val ROUTE_KNOWLEDGE = "knowledge_memory"
const val ROUTE_SETTINGS = "control_settings"

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JaniRootApp()
        }
    }
}

@Composable
fun JaniRootApp(vm: JaniViewModel = viewModel()) {
    val config by vm.config.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val isOnline by vm.isOnline.collectAsStateWithLifecycle()
    val voiceState by vm.voiceState.collectAsStateWithLifecycle()
    val audioLevel by vm.audioLevel.collectAsStateWithLifecycle()
    val partialTranscript by vm.partialTranscript.collectAsStateWithLifecycle()
    val isMicActive by vm.isMicActive.collectAsStateWithLifecycle()
    val activeModel by vm.activeModel.collectAsStateWithLifecycle()
    val lastReply by vm.lastReply.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    val activityLogs by vm.activityLogs.collectAsStateWithLifecycle()
    val knowledgeQuery by vm.knowledgeQuery.collectAsStateWithLifecycle()
    val knowledgeDomain by vm.knowledgeDomain.collectAsStateWithLifecycle()
    val knowledgeEntries by vm.filteredKnowledge.collectAsStateWithLifecycle()
    val installedApps by vm.installedApps.collectAsStateWithLifecycle()
    val apiTestResult by vm.apiTestResult.collectAsStateWithLifecycle()
    val statusBanner by vm.statusBanner.collectAsStateWithLifecycle()
    val pendingConfirmation by vm.pendingConfirmation.collectAsStateWithLifecycle()

    val accent = JaniAccentPreset.fromId(config.accentPresetId)
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.toggleListening()
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) vm.saveAuthorizedFolderUri(uri)
    }

    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearBanner()
        }
    }

    val destinations = remember {
        listOf(
            NavDestination(ROUTE_HUD, "Core", Icons.Filled.ViewInAr, Icons.Outlined.ViewInAr),
            NavDestination(ROUTE_STUDIO, "Studio", Icons.Filled.Widgets, Icons.Outlined.Widgets),
            NavDestination(ROUTE_KNOWLEDGE, "Memory", Icons.Filled.MenuBook, Icons.Outlined.MenuBook),
            NavDestination(ROUTE_SETTINGS, "Control", Icons.Filled.Settings, Icons.Outlined.Settings)
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HUD

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val handleMicToggle: () -> Unit = {
        if (vm.voiceEngine.hasMicPermission()) {
            vm.toggleListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    JaniTheme(accentPreset = accent) {
        val bgBrush = Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.background,
                MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                MaterialTheme.colorScheme.background
            )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
        ) {
            val useRail = maxWidth >= 680.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0f),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                        ) {
                            destinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                        ) {
                            destinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        NavHost(navController = navController, startDestination = ROUTE_HUD) {
                            composable(ROUTE_HUD) {
                                HudCoreScreen(
                                    config = config,
                                    telemetry = telemetry,
                                    isOnline = isOnline,
                                    voiceState = voiceState,
                                    audioLevel = audioLevel,
                                    partialTranscript = partialTranscript,
                                    isMicActive = isMicActive,
                                    activeModel = activeModel,
                                    lastReply = lastReply,
                                    history = history,
                                    onSendCommand = { vm.submitCommand(it, speakResult = true) },
                                    onToggleMic = handleMicToggle,
                                    onStopSpeaking = { vm.voiceEngine.stopSpeakingOnly() },
                                    onToggleTorch = { vm.toggleTorch() },
                                    onResetHologram = { vm.resetHologramToCube() },
                                    onOpenSettings = { navigateTo(ROUTE_SETTINGS) }
                                )
                            }
                            composable(ROUTE_STUDIO) {
                                ProjectStudioScreen(
                                    projects = projects,
                                    onCreateProject = { type, name, prompt -> vm.createProjectFromStudio(type, name, prompt) },
                                    onCreate3DModel = { prompt ->
                                        vm.submitCommand(prompt, speakResult = false)
                                        navigateTo(ROUTE_HUD)
                                    },
                                    onOpenInHologram = { proj ->
                                        vm.openProjectInHologram(proj)
                                        navigateTo(ROUTE_HUD)
                                    },
                                    onSaveEdits = { proj, code -> vm.updateProjectCode(proj, code) },
                                    onExportProject = { proj -> vm.exportProjectToAuthorizedFolder(proj) },
                                    onDeleteProject = { proj -> vm.requestDeleteProject(proj) }
                                )
                            }
                            composable(ROUTE_KNOWLEDGE) {
                                KnowledgeMemoryScreen(
                                    knowledgeQuery = knowledgeQuery,
                                    knowledgeDomain = knowledgeDomain,
                                    knowledgeEntries = knowledgeEntries,
                                    memories = memories,
                                    activityLogs = activityLogs,
                                    onFilterChange = { q, d -> vm.updateKnowledgeFilter(q, d) },
                                    onAskOnline = { q -> vm.submitCommand(q, speakResult = false) },
                                    onAddMemory = { k, c, cat -> vm.addMemory(k, c, cat) },
                                    onDeleteMemory = { id -> vm.deleteMemory(id) }
                                )
                            }
                            composable(ROUTE_SETTINGS) {
                                val app = vm.getApplication<JaniApplication>()
                                ControlSettingsScreen(
                                    config = config,
                                    telemetry = telemetry,
                                    installedApps = installedApps,
                                    apiTestResult = apiTestResult,
                                    controlEngine = app.controlEngine,
                                    onToggleTorch = { vm.toggleTorch() },
                                    onVolumeChange = { vm.setVolumePercent(it) },
                                    onLaunchApp = { pkg -> vm.launchApp(pkg) },
                                    onRequestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    onRequestContactsPermission = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                                    onRequestNotifPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    onPickAuthorizedFolder = { folderPickerLauncher.launch(null) },
                                    onSaveApi = { p, m, k, u -> vm.saveApiConfig(p, m, k, u) },
                                    onTestApi = { p, m, k, u -> vm.testApiConnection(p, m, k, u) },
                                    onDisconnectApi = { vm.disconnectApi() },
                                    onToggleConnectedMode = { vm.setModeConnected(it) },
                                    onSelfEdit = { a, cs, hg, st, sq, sh, ch, vl, vp, vr, cl, bg, wr ->
                                        vm.updateSelfEdit(a, cs, hg, st, sq, sh, ch, vl, vp, vr, cl, bg, wr)
                                    },
                                    onTestNaturalVoice = {
                                        vm.voiceEngine.speak(
                                            "Assalam-o-Alaikum! Main JANI hoon. Meri awaz aur holographic core bilkul active hain.",
                                            "ur"
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        pendingConfirmation?.let { pending ->
            AlertDialog(
                onDismissRequest = { vm.dismissSensitiveAction() },
                title = { Text("Confirm Sensitive Action") },
                text = {
                    Text(
                        when (pending.kind) {
                            "call" -> "Allow JANI to open the phone dialer for '${pending.target}'?"
                            "sms" -> "Allow JANI to open SMS composer for '${pending.target}'?"
                            "delete_project" -> "Permanently delete this project and its saved file?"
                            else -> "Confirm action: ${pending.kind}"
                        }
                    )
                },
                confirmButton = {
                    Button(onClick = { vm.confirmSensitiveAction() }) { Text("Confirm") }
                },
                dismissButton = {
                    TextButton(onClick = { vm.dismissSensitiveAction() }) { Text("Cancel") }
                }
            )
        }
    }
}
