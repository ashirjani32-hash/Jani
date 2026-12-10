package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.ActiveHologramModel
import com.example.ui.theme.JaniAccentPreset
import com.example.voice.HologramVoiceState
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun HologramBox(
    voiceState: HologramVoiceState,
    audioLevel: Float,
    activeModel: ActiveHologramModel,
    accentPreset: JaniAccentPreset,
    cubeSpeed: Float,
    hologramGlow: Float,
    modifier: Modifier = Modifier
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.14f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .border(
                width = 1.5.dp,
                brush = Brush.linearGradient(listOf(primaryColor.copy(alpha = 0.7f), secondaryColor.copy(alpha = 0.5f))),
                shape = RoundedCornerShape(20.dp)
            )
            .semantics { contentDescription = "Interactive 3D holographic workspace" }
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(Color.TRANSPARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            pageLoaded = true
                        }
                    }
                    loadUrl("file:///android_asset/hologram/index.html")
                    webViewRef = this
                }
            }
        )

        // Futuristic HUD Corner Brackets Overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val len = 24.dp.toPx()
            val pad = 10.dp.toPx()
            val c1 = primaryColor.copy(alpha = 0.85f)
            val c2 = secondaryColor.copy(alpha = 0.75f)

            // Top-left
            drawLine(c1, Offset(pad, pad), Offset(pad + len, pad), stroke)
            drawLine(c1, Offset(pad, pad), Offset(pad, pad + len), stroke)
            // Top-right
            drawLine(c2, Offset(size.width - pad, pad), Offset(size.width - pad - len, pad), stroke)
            drawLine(c2, Offset(size.width - pad, pad), Offset(size.width - pad, pad + len), stroke)
            // Bottom-left
            drawLine(c2, Offset(pad, size.height - pad), Offset(pad + len, size.height - pad), stroke)
            drawLine(c2, Offset(pad, size.height - pad), Offset(pad, size.height - pad - len), stroke)
            // Bottom-right
            drawLine(c1, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - len, size.height - pad), stroke)
            drawLine(c1, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - len), stroke)
        }
    }

    LaunchedEffect(pageLoaded, voiceState, audioLevel) {
        if (!pageLoaded) return@LaunchedEffect
        val stateName = when (voiceState) {
            HologramVoiceState.IDLE -> "IDLE"
            HologramVoiceState.LISTENING -> "LISTENING"
            HologramVoiceState.PROCESSING -> "PROCESSING"
            HologramVoiceState.SPEAKING -> "SPEAKING"
            HologramVoiceState.PAUSED_BY_AUDIO_FOCUS -> "PAUSED"
        }
        webViewRef?.evaluateJavascript(
            "window.JaniHolo && window.JaniHolo.setState('$stateName', $audioLevel);",
            null
        )
    }

    LaunchedEffect(pageLoaded, accentPreset, cubeSpeed, hologramGlow) {
        if (!pageLoaded) return@LaunchedEffect
        val pHex = JSONObject.quote(accentPreset.hexPrimary)
        val sHex = JSONObject.quote(accentPreset.hexSecondary)
        webViewRef?.evaluateJavascript(
            "window.JaniHolo && window.JaniHolo.setConfig($pHex, $sHex, $cubeSpeed, $hologramGlow);",
            null
        )
    }

    LaunchedEffect(pageLoaded, activeModel) {
        if (!pageLoaded) return@LaunchedEffect
        val cat = JSONObject.quote(activeModel.category)
        val pCol = JSONObject.quote(activeModel.primaryColor)
        val aCol = JSONObject.quote(activeModel.accentColor)
        val title = JSONObject.quote(activeModel.name)
        webViewRef?.evaluateJavascript(
            "window.JaniHolo && window.JaniHolo.loadModel($cat, $pCol, $aCol, $title);",
            null
        )
    }
}
