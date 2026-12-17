package com.arnold.promptsvideo

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

class BilingualTest {
    private lateinit var cat: TplCatalog

    @Before fun setup() { cat = TplCatalog.parse(File("src/main/assets/plantillas.json").readText()) }

    private val catKeys = listOf("rostro", "cuerpo", "expresiones", "editorial", "parejas", "corregir", "nitidez", "negativos", "guia")

    @Test fun everyBundledPromptHasEsEnCategoryAndDescription() {
        assertEquals(catKeys, cat.categories.map { it.first })
        assertEquals(listOf("Rostro y cabeza", "Cuerpo completo y giros", "Expresiones y gestos", "Fotos editoriales y estudio",
            "Imagen de parejas", "Corregir rostro, cuerpo y ropa", "Mejorar nitidez y realismo", "Prompts negativos (qué evitar)",
            "Hojas combinadas y guía"), cat.categories.map { it.second })
        for (k in catKeys) assertTrue(k, cat.prompts.any { it.cat == k })
        for (p in cat.prompts) {
            assertTrue(p.id + " en", p.text.isNotBlank())
            assertTrue(p.id + " es", p.textEs.isNotBlank())
            assertNotEquals(p.id + " es distinto de en", p.text.trim(), p.textEs.trim())
            assertEquals(p.id + " negativo en ambos idiomas", p.neg.isBlank(), p.negEs.isBlank())
            assertTrue(p.id + " categoría", p.cat in catKeys)
            assertTrue(p.id + " título", p.title.isNotBlank())
            assertTrue(p.id + " para qué sirve", p.why.isNotBlank())
            assertEquals(p.id + " idioma es", "es", Lang.detect(p.textEs))
            assertEquals(p.id + " idioma en", "en", Lang.detect(p.text))
            assertEquals(p.id + " mismas líneas", p.text.split("\n").size, p.textEs.split("\n").size)
        }
    }

    @Test fun seedsAreBilingual() {
        for (s in Generator.seeds()) {
            assertTrue(s.textEs.isNotBlank()); assertTrue(s.textEn.isNotBlank())
            assertEquals("es", Lang.detect(s.textEs)); assertEquals("en", Lang.detect(s.textEn))
        }
    }

    @Test fun builderProducesBothLanguagesForEveryType() {
        for (t in TemplateBuilder.TYPES) {
            for (f in t.formats.indices) for (pn in t.panels.indices) {
                val o = TemplateBuilder.defaults(t.key); o.format = f; o.panels = pn
                val b = TemplateBuilder.buildBoth(cat, o)
                assertTrue(t.key, b.en.isNotBlank() && b.es.isNotBlank())
                assertFalse(b.es.contains("[PASTE")); assertFalse(b.es.contains("[PEGA"))
                assertEquals(t.key + " líneas f=" + f + " p=" + pn, b.en.lines().size, b.es.lines().size)
                assertEquals(t.key, "es", Lang.detect(b.es))
                assertEquals(TemplateBuilder.build(cat, o), b.en)
            }
            val o = TemplateBuilder.defaults(t.key)
            o.whiteBg = false; o.noText = false; o.body = false; o.clothing = false; o.negative = false
            val b = TemplateBuilder.buildBoth(cat, o)
            println("===== " + t.key + " mínimo ES\n" + b.es)
            assertEquals(t.key, b.en.lines().size, b.es.lines().size)
            assertFalse(t.key, b.es.contains("BLOQUEO DE CUERPO")); assertFalse(t.key, b.es.contains("BLOQUEO DE ROPA"))
            assertFalse(t.key, b.es.contains("EVITAR:")); assertFalse(t.key, b.es.contains("Prompt negativo"))
        }
        val o = TemplateBuilder.defaults("rostro"); o.format = 2
        val b = TemplateBuilder.buildBoth(cat, o)
        assertTrue(b.es, b.es.startsWith("Crea UNA sola imagen fotorrealista, VERTICAL 9:16 FULL HD (1080x1920)"))
        val e = TemplateBuilder.buildBoth(cat, TemplateBuilder.defaults("editorial"))
        assertTrue(e.es.contains("Prompt negativo: " + cat.byId("neg")!!.textEs))
        val r = TemplateBuilder.defaults("rostro"); r.body = true; r.clothing = true
        val rb = TemplateBuilder.buildBoth(cat, r)
        assertTrue(rb.es.contains(TemplateBuilder.BODY_CLAUDE_ES)); assertTrue(rb.es.contains(TemplateBuilder.CLOTH_CLAUDE_ES))
    }

    private val bad = Regex("(?i)polera|topless|bikini|desnud|nude|shirtless|sexy|lingerie|lencer")

    @Test fun couplePromptsAreBilingualAndClean() {
        val couples = cat.prompts.filter { it.cat == "parejas" }
        assertEquals(5, couples.size)
        for (p in couples) {
            assertTrue(p.id, p.text.contains("Person A") && p.text.contains("Person B") && p.text.contains("SEPARATION"))
            assertTrue(p.id, p.textEs.contains("Persona A") && p.textEs.contains("Persona B") && p.textEs.contains("SEPARACIÓN"))
            assertTrue(p.id, p.neg.contains("merged faces")); assertTrue(p.id, p.negEs.contains("caras fusionadas"))
            assertFalse(p.id, bad.containsMatchIn(p.text + p.textEs))
        }
        assertNotNull(cat.byId("pareja_neg"))
    }

    @Test fun coupleBuilderProducesValidEsEn() {
        val o = CoupleBuilder.Options()
        for (fr in CoupleBuilder.FRAMINGS.indices) for (st in CoupleBuilder.SETTINGS.indices) for (li in CoupleBuilder.LIGHTINGS.indices) for (fm in CoupleBuilder.FORMATS.indices) {
            o.framing = fr; o.setting = st; o.lighting = li; o.format = fm
            val b = CoupleBuilder.build(o)
            assertTrue(b.en.contains(CoupleBuilder.LOCK_A_EN) && b.en.contains(CoupleBuilder.LOCK_B_EN) && b.en.contains(CoupleBuilder.SEP_EN))
            assertTrue(b.es.contains(CoupleBuilder.LOCK_A_ES) && b.es.contains(CoupleBuilder.LOCK_B_ES) && b.es.contains(CoupleBuilder.SEP_ES))
            assertTrue(b.en.contains(CoupleBuilder.FRAMINGS[fr].en) && b.es.contains(CoupleBuilder.FRAMINGS[fr].es))
            assertEquals("es", Lang.detect(b.es)); assertEquals("en", Lang.detect(b.en))
            assertEquals(b.en.lines().size, b.es.lines().size)
            assertFalse(bad.containsMatchIn(b.en.substringBefore("Negative prompt") + b.es.substringBefore("Prompt negativo")))
        }
        println("===== pareja ES\n" + CoupleBuilder.build(CoupleBuilder.Options()).es)
        val off = CoupleBuilder.Options(lockA = false, clothing = false, negative = false)
        val b = CoupleBuilder.build(off)
        assertFalse(b.en.contains("PERSON A IDENTITY LOCK")); assertTrue(b.en.contains("PERSON B IDENTITY LOCK"))
        assertFalse(b.es.contains("BLOQUEO DE IDENTIDAD PERSONA A")); assertFalse(b.es.contains("BLOQUEO DE ROPA"))
        assertFalse(b.en.contains("Negative prompt")); assertFalse(b.es.contains("Prompt negativo"))
        assertTrue(b.en.contains("SEPARATION")); assertTrue(b.es.contains("SEPARACIÓN"))
    }

    private fun item(id: String) = cat.byId(id)!!.let { Combiner.Item("tpl:" + it.id, it.title, it.textEs, it.text, it.negEs, it.neg) }

    @Test fun combinerMergesCleanlyInEsAndEn() {
        val items = listOf(item("pareja_retrato"), item("pareja_exterior"), item("nit2"))
        val m = Combiner.merge(items)
        println("===== combinado EN\n" + m.en)
        assertTrue(m.en.indexOf("waist-up portrait") < m.en.indexOf("walking side by side"))
        assertTrue(m.es.indexOf("cintura hacia arriba") < m.es.indexOf("caminando lado a lado"))
        assertEquals(1, Regex("Negative prompt:").findAll(m.en).count())
        assertEquals(1, Regex("Prompt negativo:").findAll(m.es).count())
        val negEn = m.en.substringAfter("Negative prompt: ").split(",").map { TextUtil.norm(it) }
        assertEquals(negEn.size, negEn.toSet().size)
        assertEquals(1, negEn.count { it == "merged faces" })
        val negEs = m.es.substringAfter("Prompt negativo: ").split(",").map { TextUtil.norm(it) }
        assertEquals(negEs.size, negEs.toSet().size)
        assertEquals(1, negEs.count { it == "caras fusionadas" })
        assertEquals(1, Regex("PERSON A IDENTITY LOCK").findAll(m.en).count())
        assertEquals(1, Regex("BLOQUEO DE IDENTIDAD PERSONA A").findAll(m.es).count())
        assertFalse(m.en.contains("Prompt negativo")); assertFalse(m.es.contains("Negative prompt"))
        val g = Combiner.merge(listOf(item("body"), item("face")))
        assertFalse(Regex("(?m)^AVOID:").containsMatchIn(g.en))
        assertFalse(Regex("(?m)^EVITAR:").containsMatchIn(g.es))
        assertEquals("a, b, c", Combiner.mergeNegatives(listOf("a, b", "B, c.", "  a ")))
        val rev = Combiner.merge(items.reversed())
        assertTrue(rev.en.indexOf("walking side by side") < rev.en.indexOf("waist-up portrait"))
    }

    @Test fun oldJsonMigratesCleanly() {
        val v10 = """{"app":"MezcladorPrompts","version":1,"seeded":true,"prompts":[
            {"id":"a","text":"A woman walking on the beach at sunset, wide shot","tags":["mio"],"favorite":true},
            {"id":"b","text":"Un perro corriendo en el parque, plano medio, luz natural","tags":[]}],
            "history":[{"id":"h","text":"A city street at night, slow pan","negative":"blurry","favorite":true}]}"""
        val d = Store.fromJson(v10)
        val a = d.prompts.first { it.id == "a" }; val b = d.prompts.first { it.id == "b" }
        assertEquals(a.text, a.textEn); assertEquals("", a.textEs)
        assertEquals(b.text, b.textEs); assertEquals("", b.textEn)
        assertTrue(a.isAuto("es")); assertFalse(a.isAuto("en"))
        assertTrue(a.textOf("es"), a.textOf("es").contains("playa")); assertTrue(b.textOf("en"), b.textOf("en").contains("medium shot"))
        val h = d.history.first()
        assertTrue(h.favorite); assertEquals(h.text, h.textEn); assertEquals("blurry", h.negEn)
        assertTrue(h.full("es"), h.full("es").contains("Prompt negativo: borroso"))
        assertTrue(Store.addTemplates(d, cat))
        assertEquals(2 + cat.prompts.size, d.prompts.size)
        assertTrue(d.prompts.first { it.id == "a" }.favorite)

        val faceQ = org.json.JSONObject.quote(cat.byId("face")!!.text)
        val negQ = org.json.JSONObject.quote(cat.byId("neg")!!.text)
        val v12 = "{\"app\":\"MezcladorPrompts\",\"version\":1,\"seeded\":true,\"templatesSeeded\":true,\"templatesAdded\":[\"face\",\"neg\"]," +
            "\"prompts\":[{\"id\":\"tpl_face\",\"text\":" + faceQ + ",\"tags\":[\"plantilla\",\"Rostro 4×3\"],\"favorite\":true,\"parts\":[{\"text\":\"x\",\"cat\":\"otros\"}]}," +
            "{\"id\":\"u1\",\"text\":" + negQ + ",\"tags\":[\"plantilla\",\"Negativo\",\"mio\"]}],\"history\":[]}"
        val d2 = Store.fromJson(v12)
        assertTrue(Store.addTemplates(d2, cat))
        val f = d2.prompts.first { it.id == "tpl_face" }
        assertTrue(f.favorite)
        assertEquals(listOf("plantilla", "Rostro y cabeza"), f.tags)
        assertEquals(cat.byId("face")!!.textEs, f.textEs)
        assertEquals(cat.byId("face")!!.text, f.textEn)
        val n = d2.prompts.first { it.id == "u1" }
        assertEquals(listOf("plantilla", "Prompts negativos (qué evitar)", "mio"), n.tags)
        assertEquals(cat.prompts.size, d2.prompts.size)
        assertEquals(1, d2.prompts.count { TextUtil.normalizePrompt(it.text) == TextUtil.normalizePrompt(cat.byId("face")!!.text) })
        assertFalse(Store.addTemplates(d2, cat))

        a.textEs = "Una mujer caminando por la playa al atardecer, plano general"
        val back = Store.fromJson(Store.toJson(d))
        val a2 = back.prompts.first { it.id == "a" }
        assertEquals(a.textEs, a2.textEs); assertEquals(a.textEn, a2.textEn)
        assertEquals(h.textEn, back.history.first().textEn)
        val t2 = back.prompts.first { it.id == "tpl_face" }
        assertEquals(cat.byId("face")!!.textEs, t2.textEs)
    }

    @Test fun generatedPromptsHaveEsAndEn() {
        val d = AppData(); d.prompts.addAll(Generator.seeds()); d.seeded = true
        val res = Generator.generate(d, GenOptions(count = 6), kotlin.random.Random(3))
        assertTrue(res.isNotEmpty())
        for (g in res) {
            assertTrue(g.textEs.isNotBlank()); assertTrue(g.textEn.isNotBlank())
            if (g.negative.isNotBlank()) { assertTrue(g.negEs.isNotBlank()); assertTrue(g.negEn.isNotBlank()) }
        }
        println("generado: " + res.first().textEs + " | " + res.first().textEn)
        Store.addTemplates(d, cat)
        val f = Generator.generate(d, GenOptions(count = 2, tags = mutableSetOf("plantilla")), kotlin.random.Random(1))
        for (g in f) assertTrue(g.textEs, cat.prompts.any { g.textEs.lowercase().contains(it.textEs.take(40).lowercase()) })
    }

    @Test fun glossaryTranslatesCommonPhrases() {
        assertEquals("Iluminación de hora dorada, plano general", Glossary.toSpanish("Golden hour lighting, wide shot"))
        assertEquals("medium shot, natural light", Glossary.toEnglish("plano medio, luz natural"))
        assertEquals("es", Lang.detect("Un perro corriendo en el parque"))
        assertEquals("en", Lang.detect("A dog running in the park"))
        assertEquals("ya en español", Glossary.to("es", "ya en español"))
        assertEquals("natural pace", Glossary.to("en", "ritmo natural"))
        assertEquals("luz natural", Glossary.to("es", "luz natural"))
    }
}
