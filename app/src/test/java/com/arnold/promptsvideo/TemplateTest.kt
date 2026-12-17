package com.arnold.promptsvideo

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

class TemplateTest {
    private lateinit var cat: TplCatalog

    @Before fun setup() {
        cat = TplCatalog.parse(File("src/main/assets/plantillas.json").readText())
    }

    @Test fun catalogContents() {
        assertEquals(37, cat.prompts.size)
        val byCat = cat.prompts.groupingBy { it.cat }.eachCount()
        println(byCat)
        assertEquals(5, byCat["rostro"]); assertEquals(6, byCat["cuerpo"]); assertEquals(2, byCat["expresiones"])
        assertEquals(3, byCat["editorial"]); assertEquals(5, byCat["parejas"]); assertEquals(5, byCat["corregir"])
        assertEquals(3, byCat["nitidez"]); assertEquals(2, byCat["negativos"]); assertEquals(6, byCat["guia"])
        assertEquals(9, cat.categories.size)
        // sin duplicados también en español
        assertEquals(cat.prompts.size, cat.prompts.map { TextUtil.normalizePrompt(it.textEs) }.toSet().size)
        // sin duplicados
        assertEquals(cat.prompts.size, cat.prompts.map { TextUtil.normalizePrompt(it.text) }.toSet().size)
        // nada sugerente
        val bad = Regex("(?i)polera|topless|bikini|desnud|nude|shirtless|sexy|lingerie")
        cat.prompts.forEach { assertFalse(it.id, bad.containsMatchIn(it.text)); assertFalse(it.id, bad.containsMatchIn(it.textEs)) }
        // ranking: rostro empieza por el #1 (22 puntos)
        assertEquals("face", cat.prompts.filter { it.cat == "rostro" }.minByOrNull { it.order }!!.id)
    }

    @Test fun defaultsAreVerbatimBase() {
        for (t in TemplateBuilder.TYPES) {
            val out = TemplateBuilder.build(cat, TemplateBuilder.defaults(t.key))
            println("===== " + t.key + "\n" + out + "\n")
            assertTrue(t.key, out.isNotBlank())
            assertFalse(t.key, out.contains("[PASTE ONE BLOCK BELOW]"))
            val base = cat.byId(t.baseId)!!.text
            if (t.key != "360") {
                // con opciones por defecto el prompt base queda igual, salvo el negativo agregado si no traía
                val baseNoNeg = base.trim()
                assertTrue(t.key + " base preserved", out.startsWith(baseNoNeg.substringBefore("\n\nNEGATIVE:").trim().lines().first()))
            } else {
                assertTrue(out.contains(TemplateBuilder.SPEC_360))
            }
        }
    }

    @Test fun faceDefaultsKeepText() {
        val out = TemplateBuilder.build(cat, TemplateBuilder.defaults("rostro"))
        assertEquals(cat.byId("face")!!.text.trim(), out)
    }

    @Test fun togglesRemoveBlocks() {
        val o = TemplateBuilder.defaults("giro")
        val full = TemplateBuilder.build(cat, o)
        assertTrue(full.contains("BODY LOCK:"))
        assertTrue(full.contains("CLOTHING LOCK:"))
        assertTrue(full.contains("#FFFFFF"))
        assertTrue(full.contains("AVOID:"))
        o.body = false
        o.clothing = false
        o.negative = false
        o.whiteBg = false
        o.noText = false
        val out = TemplateBuilder.build(cat, o)
        println("===== giro minimal\n" + out)
        assertFalse(out.contains("BODY LOCK:"))
        assertFalse(out.contains("CLOTHING LOCK:"))
        assertFalse(out.contains("AVOID:"))
        assertFalse(out.contains("#FFFFFF"))
        assertFalse(out.contains("No text, no labels"))
        assertTrue(out.contains("IDENTITY LOCK - FACE"))
        o.identity = false
        val out2 = TemplateBuilder.build(cat, o)
        assertFalse(out2.contains("IDENTITY LOCK"))
    }

    @Test fun faceAddBodyAndClothing() {
        val o = TemplateBuilder.defaults("rostro")
        o.body = true; o.clothing = true
        val out = TemplateBuilder.build(cat, o)
        assertTrue(out.contains(TemplateBuilder.BODY_CLAUDE))
        assertTrue(out.contains(TemplateBuilder.CLOTH_CLAUDE))
        o.negative = false
        val out2 = TemplateBuilder.build(cat, o)
        assertFalse(out2.contains("AVOID:"))
    }

    @Test fun formatChange() {
        val o = TemplateBuilder.defaults("rostro")
        o.format = 2 // 9:16
        val out = TemplateBuilder.build(cat, o)
        println("===== rostro 9:16\n" + out)
        assertTrue(out.startsWith("Create ONE single photorealistic image, VERTICAL 9:16 FULL HD (1080x1920), a clean 4x3 grid"))
        assertFalse(out.contains("landscape 4:3"))
    }

    @Test fun editorialNegativeAddedAndHeadSection() {
        val o = TemplateBuilder.defaults("editorial")
        val out = TemplateBuilder.build(cat, o)
        assertTrue(out.contains("Negative prompt: " + cat.byId("neg")!!.text))
        val h = TemplateBuilder.defaults("cabeza")
        h.identity = false
        val ho = TemplateBuilder.build(cat, h)
        println("===== cabeza sin identidad\n" + ho)
        assertFalse(ho.contains("IDENTITY LOCK - CRITICAL"))
        assertFalse(ho.contains("Maximum resemblance"))
        assertTrue(ho.contains("DETAIL:"))
        h.whiteBg = false; h.noText = false
        val ho2 = TemplateBuilder.build(cat, h)
        println("===== cabeza sin fondo ni texto\n" + ho2)
        assertFalse(ho2.contains("#FFFFFF"))
        assertFalse(ho2.contains("No text"))
        assertTrue(ho2.contains("three-point studio lighting"))
    }

    @Test fun templatesAddedWithoutWipingLibrary() {
        val d = AppData()
        d.prompts.addAll(Generator.seeds())
        d.prompts.add(Prompt(text = "Mi prompt propio, walking", tags = mutableListOf("mio")))
        d.seeded = true
        val before = d.prompts.size
        assertTrue(Store.addTemplates(d, cat))
        assertEquals(before + cat.prompts.size, d.prompts.size)
        assertTrue(d.prompts.any { it.text.startsWith("Mi prompt propio") })
        val tpl = d.prompts.filter { it.isTemplate() }
        assertEquals(cat.prompts.size, tpl.size)
        tpl.forEach { p -> assertTrue(p.parts.count { it.cat != Cat.NEGATIVO } == 1) }
        // segunda vez no duplica
        assertFalse(Store.addTemplates(d, cat))
        assertEquals(before + cat.prompts.size, d.prompts.size)
        // si el usuario borra uno, no vuelve
        d.prompts.remove(tpl.first())
        Store.addTemplates(d, cat)
        assertEquals(before + cat.prompts.size - 1, d.prompts.size)
    }

    @Test fun generatorIgnoresTemplatesUnlessFiltered() {
        val d = AppData()
        d.prompts.addAll(Generator.seeds()); d.seeded = true
        Store.addTemplates(d, cat)
        val poolAll = Generator.pool(d.prompts)
        // pool() incluye todo; el generador filtra
        val res = Generator.generate(d, GenOptions(count = 20), kotlin.random.Random(5))
        res.forEach { assertFalse(it.text.contains("IDENTITY LOCK")); assertFalse(it.text.contains("photorealistic image, landscape")) }
        val filtered = Generator.generate(d, GenOptions(count = 3, tags = mutableSetOf("plantilla")), kotlin.random.Random(5))
        println("filtrado plantilla: " + filtered.map { it.text.take(80) })
        assertTrue(filtered.isNotEmpty())
        assertTrue(Generator.pool(d.prompts, setOf("plantilla"))[Cat.OTROS]!!.isNotEmpty())
    }
}
