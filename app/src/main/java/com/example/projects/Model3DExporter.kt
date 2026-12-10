package com.example.projects

import org.json.JSONArray
import org.json.JSONObject

object Model3DExporter {

    private data class BoxSpec(val cx: Float, val cy: Float, val cz: Float, val sx: Float, val sy: Float, val sz: Float)

    private fun boxesForCategory(category: String): List<BoxSpec> = when (category) {
        "flying_car" -> listOf(
            BoxSpec(0f, 0f, 0f, 1.85f, 0.34f, 0.84f),
            BoxSpec(-0.1f, 0.28f, 0f, 0.95f, 0.28f, 0.62f),
            BoxSpec(0.85f, -0.05f, 0f, 0.45f, 0.16f, 0.72f),
            BoxSpec(-0.75f, 0.18f, 0f, 0.25f, 0.08f, 1.05f),
            BoxSpec(0.62f, -0.22f, 0.56f, 0.35f, 0.12f, 0.35f),
            BoxSpec(0.62f, -0.22f, -0.56f, 0.35f, 0.12f, 0.35f),
            BoxSpec(-0.62f, -0.22f, 0.56f, 0.35f, 0.12f, 0.35f),
            BoxSpec(-0.62f, -0.22f, -0.56f, 0.35f, 0.12f, 0.35f)
        )
        "building" -> listOf(
            BoxSpec(0f, -0.65f, 0f, 1.3f, 0.45f, 1.3f),
            BoxSpec(0f, -0.05f, 0f, 0.95f, 0.85f, 0.95f),
            BoxSpec(0f, 0.65f, 0f, 0.60f, 0.65f, 0.60f),
            BoxSpec(0f, 1.25f, 0f, 0.14f, 0.75f, 0.14f)
        )
        "interior" -> listOf(
            BoxSpec(0f, -0.6f, 0f, 2.0f, 0.08f, 1.6f),
            BoxSpec(0f, 0.1f, -0.76f, 2.0f, 1.4f, 0.08f),
            BoxSpec(-0.96f, 0.1f, 0f, 0.08f, 1.4f, 1.6f),
            BoxSpec(0f, -0.25f, 0.05f, 0.85f, 0.08f, 0.52f)
        )
        "rocket" -> listOf(
            BoxSpec(0f, 0f, 0f, 0.6f, 1.25f, 0.6f),
            BoxSpec(0f, 0.85f, 0f, 0.35f, 0.5f, 0.35f),
            BoxSpec(0.36f, -0.45f, 0f, 0.28f, 0.45f, 0.06f),
            BoxSpec(-0.36f, -0.45f, 0f, 0.28f, 0.45f, 0.06f)
        )
        "drone" -> listOf(
            BoxSpec(0f, 0f, 0f, 0.65f, 0.22f, 0.42f),
            BoxSpec(0f, 0f, 0f, 1.65f, 0.07f, 0.12f),
            BoxSpec(0f, 0f, 0f, 0.12f, 0.07f, 1.65f)
        )
        "robot" -> listOf(
            BoxSpec(0f, 0.78f, 0f, 0.44f, 0.40f, 0.40f),
            BoxSpec(0f, 0.15f, 0f, 0.75f, 0.72f, 0.44f),
            BoxSpec(-0.56f, 0.12f, 0f, 0.22f, 0.68f, 0.22f),
            BoxSpec(0.56f, 0.12f, 0f, 0.22f, 0.68f, 0.22f)
        )
        else -> listOf(
            BoxSpec(0f, 0f, 0f, 1.28f, 1.28f, 1.28f),
            BoxSpec(0f, 0f, 0f, 0.68f, 0.68f, 0.68f)
        )
    }

    fun exportAsObj(name: String, category: String): String {
        val sb = StringBuilder()
        sb.appendLine("# JANI 3D Hologram Export")
        sb.appendLine("# Object: $name ($category)")
        sb.appendLine("o ${name.replace(" ", "_")}")
        var vOffset = 1
        boxesForCategory(category).forEachIndexed { idx, b ->
            val hx = b.sx / 2f
            val hy = b.sy / 2f
            val hz = b.sz / 2f
            val vertices = listOf(
                Triple(b.cx - hx, b.cy - hy, b.cz + hz),
                Triple(b.cx + hx, b.cy - hy, b.cz + hz),
                Triple(b.cx + hx, b.cy + hy, b.cz + hz),
                Triple(b.cx - hx, b.cy + hy, b.cz + hz),
                Triple(b.cx - hx, b.cy - hy, b.cz - hz),
                Triple(b.cx + hx, b.cy - hy, b.cz - hz),
                Triple(b.cx + hx, b.cy + hy, b.cz - hz),
                Triple(b.cx - hx, b.cy + hy, b.cz - hz)
            )
            sb.appendLine("g part_$idx")
            for (v in vertices) {
                sb.appendLine("v ${v.first} ${v.second} ${v.third}")
            }
            val faces = listOf(
                listOf(0, 1, 2, 3), listOf(5, 4, 7, 6),
                listOf(3, 2, 6, 7), listOf(4, 5, 1, 0),
                listOf(1, 5, 6, 2), listOf(4, 0, 3, 7)
            )
            for (f in faces) {
                val a = vOffset + f[0]
                val c1 = vOffset + f[1]
                val c2 = vOffset + f[2]
                val d = vOffset + f[3]
                sb.appendLine("f $a $c1 $c2")
                sb.appendLine("f $a $c2 $d")
            }
            vOffset += 8
        }
        return sb.toString()
    }

    fun exportAsGltfJson(name: String, category: String, primaryHex: String, accentHex: String): String {
        val boxes = boxesForCategory(category)
        val nodeIndices = (boxes.indices).joinToString(", ")
        val nodesJson = boxes.mapIndexed { idx, b ->
            """
            |    {
            |      "name": "${escapeJson("${category}_part_$idx")}",
            |      "translation": [${b.cx}, ${b.cy}, ${b.cz}],
            |      "scale": [${b.sx}, ${b.sy}, ${b.sz}]
            |    }""".trimMargin()
        }.joinToString(",\n")

        return """
            |{
            |  "asset": {
            |    "version": "2.0",
            |    "generator": "JANI 3D Hologram Studio"
            |  },
            |  "scene": 0,
            |  "scenes": [
            |    {
            |      "name": "${escapeJson(name)}",
            |      "nodes": [$nodeIndices]
            |    }
            |  ],
            |  "nodes": [
            |$nodesJson
            |  ],
            |  "extras": {
            |    "category": "${escapeJson(category)}",
            |    "primaryColor": "${escapeJson(primaryHex)}",
            |    "accentColor": "${escapeJson(accentHex)}"
            |  }
            |}
        """.trimMargin()
    }

    private fun escapeJson(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")
}
