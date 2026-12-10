package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ProjectEntity

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ProjectStudioScreen(
    projects: List<ProjectEntity>,
    onCreateProject: (type: String, name: String, prompt: String) -> Unit,
    onCreate3DModel: (prompt: String) -> Unit,
    onOpenInHologram: (ProjectEntity) -> Unit,
    onSaveEdits: (ProjectEntity, String) -> Unit,
    onExportProject: (ProjectEntity) -> Unit,
    onDeleteProject: (ProjectEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val types = listOf("3D Model", "HTML Website", "Python Program", "Android App", "HTML5 Game", "Document")
    var selectedType by remember { mutableStateOf("3D Model") }
    var projectName by remember { mutableStateOf("") }
    var projectPrompt by remember { mutableStateOf("") }

    var editingProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var editCodeBuffer by remember { mutableStateOf("") }
    var previewHtmlProject by remember { mutableStateOf<ProjectEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("3D HOLOGRAM & PROJECT STUDIO", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    types.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t) }
                        )
                    }
                }

                if (selectedType != "3D Model") {
                    OutlinedTextField(
                        value = projectName,
                        onValueChange = { projectName = it },
                        label = { Text("Project Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = projectPrompt,
                    onValueChange = { projectPrompt = it },
                    label = {
                        Text(
                            if (selectedType == "3D Model") "Describe 3D model (e.g. futuristic flying car, skyscraper, DNA, rocket, interior)"
                            else "Describe what to build"
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("studio_prompt_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = {
                            val prompt = projectPrompt.trim()
                            if (prompt.isNotBlank()) {
                                if (selectedType == "3D Model") {
                                    onCreate3DModel("JANI create 3D $prompt")
                                } else {
                                    onCreateProject(selectedType, projectName.ifBlank { "JANI $selectedType" }, prompt)
                                }
                                projectName = ""
                                projectPrompt = ""
                            }
                        },
                        modifier = Modifier.testTag("studio_generate_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (selectedType == "3D Model") "Generate in 3D Box" else "Generate & Save")
                    }
                }
            }
        }

        Text("SAVED PROJECTS & 3D PROTOTYPES (${projects.size})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)

        if (projects.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.ViewInAr, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("No saved projects yet. Generate a 3D Flying Car, Website, Python tool, or Game above.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(projects, key = { it.id }) { proj ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(proj.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                    Text("${proj.type} · ${proj.fileName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                }
                                IconButton(onClick = { onDeleteProject(proj) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete project", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                            Text(proj.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (proj.type == "3D_MODEL") {
                                    Button(onClick = { onOpenInHologram(proj) }) {
                                        Icon(Icons.Default.ViewInAr, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Load 3D")
                                    }
                                }
                                if (proj.type == "HTML_WEB" || proj.type == "GAME") {
                                    Button(onClick = { previewHtmlProject = proj }) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text("Preview")
                                    }
                                }
                                OutlinedButton(onClick = {
                                    editingProject = proj
                                    editCodeBuffer = proj.codeContent
                                }) {
                                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Edit File")
                                }
                                OutlinedButton(onClick = { onExportProject(proj) }) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Export")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingProject?.let { proj ->
        AlertDialog(
            onDismissRequest = { editingProject = null },
            title = { Text("Edit ${proj.fileName}") },
            text = {
                OutlinedTextField(
                    value = editCodeBuffer,
                    onValueChange = { editCodeBuffer = it },
                    modifier = Modifier.fillMaxWidth().height(280.dp)
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSaveEdits(proj, editCodeBuffer)
                    editingProject = null
                }) { Text("Save & Validate") }
            },
            dismissButton = {
                TextButton(onClick = { editingProject = null }) { Text("Cancel") }
            }
        )
    }

    previewHtmlProject?.let { proj ->
        AlertDialog(
            onDismissRequest = { previewHtmlProject = null },
            title = { Text("Live Preview · ${proj.name}") },
            text = {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            loadDataWithBaseURL(null, proj.codeContent, "text/html", "UTF-8", null)
                        }
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { previewHtmlProject = null }) { Text("Close") }
            }
        )
    }
}
