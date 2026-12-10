package com.example

import com.example.data.JaniDashboardConfig
import com.example.intelligence.ConnectedAiClient
import com.example.intelligence.DetectedLanguage
import com.example.intelligence.InternetEngine
import com.example.intelligence.JaniAction
import com.example.intelligence.JaniIntelligenceEngine
import com.example.intelligence.KnowledgeDatabase
import com.example.intelligence.MathEvaluator
import com.example.projects.Model3DExporter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JaniEngineTest {

    @Test
    fun mathEvaluator_handlesScientificAndRomanUrdu() {
        val v1 = MathEvaluator.tryEvaluate("sqrt(144) + 25 * 4")
        assertEquals(112.0, v1!!, 0.001)

        val v2 = MathEvaluator.tryEvaluate("25 into 4 jama 10 kitna hota hai")
        assertEquals(110.0, v2!!, 0.001)
    }

    @Test
    fun knowledgeDatabase_findsVerifiedDomains() {
        val hits = KnowledgeDatabase.search("Newton second law")
        assertTrue(hits.isNotEmpty())
        assertEquals("Physics", hits.first().domain)
        assertTrue(hits.first().verified)
    }

    @Test
    fun intelligenceEngine_filtersNoiseAndUnderstandsBilingualCommands() = runTest {
        val engine = JaniIntelligenceEngine(InternetEngine(null), ConnectedAiClient())
        val cfg = JaniDashboardConfig()

        val noiseResp = engine.processInput("uh", cfg, "", emptyList(), "Battery 80%")
        assertTrue(noiseResp.ignoredAsNoise)

        val urduLang = engine.detectLanguage("Bhai Jani torch jala do", "auto")
        assertEquals(DetectedLanguage.ROMAN_URDU, urduLang)

        val torchResp = engine.processInput("Bhai Jani torch jla do", cfg, "", emptyList(), "Battery 80%")
        assertTrue(torchResp.actions.any { it is JaniAction.DeviceControl && it.command == "torch_on" })

        val carResp = engine.processInput("JANI, create a futuristic flying car", cfg, "", emptyList(), "Battery 80%")
        assertTrue(carResp.actions.any { it is JaniAction.Create3D && it.category == "flying_car" })

        val editResp = engine.processInput("Dashboard ka color gold kar do", cfg, "", emptyList(), "Battery 80%")
        assertTrue(editResp.actions.any { it is JaniAction.SelfEdit && it.accentPresetId == "gold_core" })
    }

    @Test
    fun model3DExporter_generatesValidObjAndGltf() {
        val obj = Model3DExporter.exportAsObj("SkyRunner", "flying_car")
        assertTrue(obj.contains("v "))
        assertTrue(obj.contains("f "))

        val gltf = Model3DExporter.exportAsGltfJson("SkyRunner", "flying_car", "#00E5FF", "#FFB300")
        assertNotNull(gltf)
        assertTrue(gltf.contains("\"version\": \"2.0\""))
    }
}
