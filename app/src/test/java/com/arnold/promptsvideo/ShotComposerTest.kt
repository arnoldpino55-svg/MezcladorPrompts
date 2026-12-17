package com.arnold.promptsvideo

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class ShotComposerTest {

    private val badDoubleWord = Regex("(?i)\\b(en|con|de|el|la|un|una|a|in|on|with|the|an|plano|camera|cámara|camara|style|estilo|ritmo|pace|toma|shot)\\s+\\1\\b")
    private val badPunct = Regex("(,,|\\.\\.|,\\.|\\.,|\\s,|\\s\\.)")

    private fun assertCleanProse(text: String, expectedLang: String) {
        assertTrue("Vacío", text.isNotBlank())
        assertTrue("Debe iniciar con mayúscula: " + text, text[0].isUpperCase())
        assertTrue("Debe terminar en punto: " + text, text.endsWith("."))
        assertFalse("Palabras repetidas: " + text, badDoubleWord.containsMatchIn(text))
        assertFalse("Puntuación doble o mal espaciada: " + text, badPunct.containsMatchIn(text))
        assertFalse("Artículo roto 'a an': " + text, Regex("(?i)\\ba an\\b").containsMatchIn(text))
        assertFalse("Artículo roto 'un toma': " + text, Regex("(?i)\\bun toma\\b").containsMatchIn(text))
        assertEquals("Idioma esperado (" + expectedLang + "): " + text, expectedLang, Lang.detect(text))
        // Cada oración después de ". " empieza en mayúscula
        Regex("\\.\\s+([a-zA-ZáéíóúñÁÉÍÓÚÑ])").findAll(text).forEach { m ->
            val ch = m.groupValues[1][0]
            assertTrue("Oración en minúscula en: " + text, ch.isUpperCase())
        }
    }

    @Test fun sceneAnalyzerRejectsClashesAndAllowsCompatible() {
        val sunsetBeach = SceneAnalyzer.analyze("A person walking slowly on a beach at sunset")
        val midnightAlley = SceneAnalyzer.analyze("A dark midnight alley in the city with neon lights")
        val indoorStudio = SceneAnalyzer.analyze("A portrait inside an indoor studio with soft backdrop")
        val oceanWaves = SceneAnalyzer.analyze("Gentle ocean waves on the beach")
        val goldenLight = SceneAnalyzer.analyze("golden hour lighting")
        val neonLight = SceneAnalyzer.analyze("neon lighting at night")
        val wideShot = SceneAnalyzer.analyze("wide shot, slow dolly forward")

        assertEquals(TimeOfDay.GOLDEN, sunsetBeach.time)
        assertEquals(EnvKind.NATURE, sunsetBeach.env)
        assertEquals(TimeOfDay.NIGHT, midnightAlley.time)
        assertEquals(EnvKind.URBAN, midnightAlley.env)
        assertEquals(EnvKind.INDOOR, indoorStudio.env)
        assertEquals(EnvKind.NATURE, oceanWaves.env)

        assertFalse("sunset beach vs midnight alley", SceneAnalyzer.isCompatible(sunsetBeach, midnightAlley))
        assertFalse("indoor studio vs ocean waves", SceneAnalyzer.isCompatible(indoorStudio, oceanWaves))
        assertFalse("sunset beach vs neon night", SceneAnalyzer.isCompatible(sunsetBeach, neonLight))
        assertTrue("sunset beach vs golden light", SceneAnalyzer.isCompatible(sunsetBeach, goldenLight))
        assertTrue("midnight alley vs neon night", SceneAnalyzer.isCompatible(midnightAlley, neonLight))
        assertTrue("wide shot compatible with sunset beach", SceneAnalyzer.isCompatible(sunsetBeach, wideShot))
        assertTrue("wide shot compatible with indoor studio", SceneAnalyzer.isCompatible(indoorStudio, wideShot))
    }

    @Test fun allTemplatesProduceCleanEsAndEnProse() {
        val spec = ShotSpec(
            subject = Bi("Una persona caminando lentamente por una playa al atardecer", "A person walking slowly on a beach at sunset"),
            setting = Bi("olas suaves en el fondo", "gentle waves in the background"),
            shot = Bi("plano general", "wide shot"),
            camera = Bi("dolly lento hacia adelante", "slow dolly forward"),
            lighting = Bi("iluminación de hora dorada", "golden hour lighting"),
            style = Bi("estilo cinematográfico realista", "realistic cinematic style"),
            pace = Bi("cámara lenta", "slow motion")
        )
        for (i in 0 until ShotComposer.TEMPLATE_COUNT) {
            val bi = ShotComposer.compose(spec, i)
            println("TPL " + i + " ES: " + bi.es)
            println("TPL " + i + " EN: " + bi.en)
            assertCleanProse(bi.es, "es")
            assertCleanProse(bi.en, "en")
            assertTrue(bi.es.lowercase().contains("playa al atardecer"))
            assertTrue(bi.en.lowercase().contains("beach at sunset"))
        }
    }

    @Test fun polishFixesDuplicatePrepositionsAndPunctuation() {
        assertEquals("En plano medio con luz natural.", ShotComposer.polish("en en plano plano medio con con luz natural..", "es"))
        assertEquals("In a wide shot with slow motion.", ShotComposer.polish("in in a a wide shot with with slow motion , .", "en"))
    }

    @Test fun faithfulModePreservesAnchorAndProducesBilingualShots() {
        val d = AppData().apply { prompts.addAll(Generator.seeds()); seeded = true }
        val beach = d.prompts[0]
        val opts = GenOptions(count = 5, genMode = GenMode.TOMA_FIEL, basePromptId = beach.id)
        val res = Generator.generate(d, opts, Random(7))
        assertEquals(5, res.size)
        // Sin repetidos
        assertEquals(5, res.map { TextUtil.normalizePrompt(it.textEs) }.toSet().size)
        res.forEachIndexed { i, item ->
            println("EX_BEACH_" + i + "_ES: " + item.full("es"))
            println("EX_BEACH_" + i + "_EN: " + item.full("en"))
            assertCleanProse(item.textEs, "es")
            assertCleanProse(item.textEn, "en")
            assertTrue("Debe conservar la playa (ES): " + item.textEs, item.textEs.lowercase().contains("playa"))
            assertTrue("Debe conservar la playa (EN): " + item.textEn, item.textEn.lowercase().contains("beach"))
            // No debe colarse luz de neón nocturna ni calle de noche en la playa al atardecer
            assertFalse("No neón en playa: " + item.textEn, item.textEn.lowercase().contains("neon"))
            assertFalse("No noche en playa: " + item.textEn, item.textEn.lowercase().contains("night"))
            assertFalse("No perro prestado en playa: " + item.textEn, item.textEn.lowercase().contains("dog") || item.textEs.lowercase().contains("perro"))
            assertFalse("No '4k look': " + item.textEn, item.textEn.lowercase().contains("4k look"))
            assertEquals("", item.negative)
            assertFalse(item.full("es").contains("Prompt negativo:"))
            assertFalse(item.full("en").contains("Negative prompt:"))
        }
    }

    @Test fun faithfulModeKeepsNegativeOnNewLineWhenPresent() {
        val d = AppData().apply { prompts.addAll(Generator.seeds()); seeded = true }
        val cityNight = d.prompts[1]
        val opts = GenOptions(count = 3, genMode = GenMode.TOMA_FIEL, basePromptId = cityNight.id)
        val res = Generator.generate(d, opts, Random(11))
        assertEquals(3, res.size)
        res.forEachIndexed { i, item ->
            println("EX_NIGHT_" + i + "_ES: " + item.full("es"))
            println("EX_NIGHT_" + i + "_EN: " + item.full("en"))
            assertCleanProse(item.textEs, "es")
            assertCleanProse(item.textEn, "en")
            assertTrue(item.textEn.lowercase().contains("city street"))
            assertTrue(item.full("es").contains("\nPrompt negativo:"))
            assertTrue(item.full("en").contains("\nNegative prompt:"))
            assertFalse("No luz de mañana en noche: " + item.textEn, item.textEn.lowercase().contains("morning light"))
            assertFalse("No hora dorada en noche: " + item.textEn, item.textEn.lowercase().contains("golden hour"))
        }
    }

    @Test fun coherentModeNeverMixesDayNightOrIndoorOutdoor() {
        val d = AppData().apply {
            prompts.add(Prompt(
                id = "p1",
                text = "A woman walking on a beach at sunset, gentle ocean waves, wide shot, golden hour lighting",
                textEn = "A woman walking on a beach at sunset, gentle ocean waves, wide shot, golden hour lighting",
                textEs = "Una mujer caminando en una playa al atardecer, olas suaves del océano, plano general, iluminación de hora dorada",
                parts = Splitter.split("A woman walking on a beach at sunset, gentle ocean waves, wide shot, golden hour lighting")
            ))
            prompts.add(Prompt(
                id = "p2",
                text = "A runner in a midnight alley downtown, neon lighting, handheld camera, rain on the pavement",
                textEn = "A runner in a midnight alley downtown, neon lighting, handheld camera, rain on the pavement",
                textEs = "Un corredor en un callejón de medianoche en el centro, iluminación de neón, cámara en mano, lluvia sobre el pavimento",
                parts = Splitter.split("A runner in a midnight alley downtown, neon lighting, handheld camera, rain on the pavement")
            ))
            prompts.add(Prompt(
                id = "p3",
                text = "A chef cooking inside an indoor studio kitchen, close-up, studio lighting",
                textEn = "A chef cooking inside an indoor studio kitchen, close-up, studio lighting",
                textEs = "Un chef cocinando dentro de una cocina de estudio interior, primer plano, iluminación de estudio",
                parts = Splitter.split("A chef cooking inside an indoor studio kitchen, close-up, studio lighting")
            ))
            prompts.add(Prompt(
                id = "p4",
                text = "Un perro corriendo por un parque con árboles, luz de mañana, plano medio, estilo documental",
                textEs = "Un perro corriendo por un parque con árboles, luz de mañana, plano medio, estilo documental",
                textEn = "A dog running through a park with trees, morning light, medium shot, documentary style",
                parts = Splitter.split("Un perro corriendo por un parque con árboles, luz de mañana, plano medio, estilo documental")
            ))
            seeded = true
        }
        val res = Generator.generate(d, GenOptions(count = 15, genMode = GenMode.TOMA_COHERENTE), Random(42))
        assertTrue(res.size >= 10)
        for (item in res) {
            assertCleanProse(item.textEs, "es")
            assertCleanProse(item.textEn, "en")
            val en = item.textEn.lowercase()
            // Nunca playa al atardecer + callejón de medianoche / neón
            if (en.contains("beach") || en.contains("sunset")) {
                assertFalse("Choque playa+medianoche: " + en, en.contains("midnight") || en.contains("alley") || en.contains("neon"))
            }
            // Nunca estudio interior + olas del océano / parque
            if (en.contains("studio") || en.contains("indoor") || en.contains("kitchen")) {
                assertFalse("Choque interior+océano: " + en, en.contains("ocean") || en.contains("waves") || en.contains("beach") || en.contains("park"))
            }
            // Nunca parque de mañana + medianoche / neón
            if (en.contains("morning")) {
                assertFalse("Choque mañana+noche: " + en, en.contains("midnight") || en.contains("neon") || en.contains("night"))
            }
        }
    }

    @Test fun worksWithSinglePromptInLibraryAndRespectsRules() {
        val d = AppData().apply {
            val txt = "Un perro corriendo por un parque con árboles, plano medio, luz de mañana"
            prompts.add(Prompt(id = "only", text = txt, textEs = txt, textEn = "", parts = Splitter.split(txt)))
            seeded = true
        }
        val res = Generator.generate(d, GenOptions(count = 5, genMode = GenMode.TOMA_FIEL), Random(5))
        assertEquals(5, res.size)
        assertEquals(5, res.map { TextUtil.normalizePrompt(it.textEs) }.toSet().size)
        res.forEachIndexed { i, item ->
            if (i == 0) {
                println("EX_SINGLE_ES: " + item.textEs)
                println("EX_SINGLE_EN: " + item.textEn)
            }
            assertCleanProse(item.textEs, "es")
            assertCleanProse(item.textEn, "en")
            assertTrue(item.textEs.lowercase().contains("perro"))
        }

        // Excluir iluminación y ritmo
        val rules = mutableMapOf(Cat.LUZ to CatRule(Mode.EXCLUIR), Cat.RITMO to CatRule(Mode.EXCLUIR))
        val res2 = Generator.generate(d, GenOptions(count = 3, rules = rules, genMode = GenMode.TOMA_FIEL), Random(9))
        assertEquals(3, res2.size)
        res2.forEach {
            assertFalse(it.textEs.lowercase().contains("cámara lenta"))
            assertFalse(it.textEn.lowercase().contains("slow motion"))
        }
    }
}
