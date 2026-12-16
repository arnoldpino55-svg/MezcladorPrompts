package com.arnold.promptsvideo

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CoreTest {
    private fun seeded(): AppData = AppData().apply { prompts.addAll(Generator.seeds()); seeded = true }
    private fun catOf(parts: List<Part>, needle: String): Cat? = parts.firstOrNull { it.text.lowercase().contains(needle) }?.cat

    @Test fun splitEnglish() {
        val p = Splitter.split(Generator.seeds()[0].text)
        Splitter.split(Generator.seeds()[1].text).forEach { println(it.cat.key + " <- " + it.text) }
        p.forEach { println(it.cat.key + " <- " + it.text) }
        assertEquals(Cat.PERSONAJE, p[0].cat)
        assertTrue(p[0].text.contains("beach"))
        assertEquals(Cat.LUGAR, catOf(p, "waves"))
        assertEquals(Cat.PLANO, catOf(p, "wide shot"))
        assertEquals(Cat.CAMARA, catOf(p, "dolly"))
        assertEquals(Cat.LUZ, catOf(p, "golden hour"))
        assertEquals(Cat.ESTILO, catOf(p, "cinematic"))
        assertEquals(Cat.ESTILO, catOf(p, "4k"))
        assertEquals(Cat.RITMO, catOf(p, "slow motion"))
    }

    @Test fun splitSpanishAndNegative() {
        val p = Splitter.split(Generator.seeds()[2].text)
        Splitter.split(Generator.seeds()[1].text).forEach { println(it.cat.key + " <- " + it.text) }
        p.forEach { println(it.cat.key + " <- " + it.text) }
        assertEquals(Cat.PERSONAJE, p[0].cat)
        assertTrue(p[0].text.contains("parque"))
        assertEquals(Cat.PLANO, catOf(p, "plano medio"))
        assertEquals(Cat.CAMARA, catOf(p, "cámara en mano"))
        assertEquals(Cat.LUZ, catOf(p, "luz de mañana"))
        assertEquals(Cat.ESTILO, catOf(p, "documental"))
        assertEquals(Cat.RITMO, catOf(p, "ritmo"))

        val q = Splitter.split(Generator.seeds()[1].text)
        q.forEach { println(it.cat.key + " <- " + it.text) }
        assertEquals(Cat.NEGATIVO, catOf(q, "blurry"))
        assertEquals(Cat.NEGATIVO, catOf(q, "low quality"))
        assertEquals(Cat.CAMARA, catOf(q, "pans"))
        assertEquals(Cat.PLANO, catOf(q, "aerial"))
        assertEquals(Cat.LUZ, catOf(q, "neon"))

        val r = Splitter.split("A man reading a book, close-up, 50mm lens, no text, sin marcas de agua")
        assertEquals(Cat.PLANO, catOf(r, "close-up"))
        assertEquals(Cat.PLANO, catOf(r, "50mm"))
        assertEquals(Cat.NEGATIVO, catOf(r, "no text"))
        assertEquals(Cat.NEGATIVO, catOf(r, "marcas"))
    }

    @Test fun multiPaste() {
        val list = Splitter.splitMultiPaste("Prompt uno, a\n\nPrompt dos\nsigue\n\n\nPrompt tres")
        assertEquals(3, list.size)
        assertEquals("Prompt dos\nsigue", list[1])
        assertEquals(2, Splitter.splitMultiPaste("Uno, a\nDos, b").size)
    }

    @Test fun poolDedup() {
        val d = seeded()
        d.prompts.add(Prompt(text = "x", parts = mutableListOf(Part("Cinematic", Cat.ESTILO), Part("wide shot", Cat.ESTILO))))
        val pool = Generator.pool(d.prompts)
        val estilo = pool[Cat.ESTILO]!!
        println("estilo pool: " + estilo)
        assertEquals(1, estilo.count { TextUtil.key(it) == "cinematic" })
        val tagged = Generator.pool(d.prompts, setOf("noche"))
        assertTrue(tagged[Cat.LUGAR]!!.any { it.contains("city") })
        assertFalse(tagged[Cat.LUGAR]!!.any { it.contains("beach") })
    }

    @Test fun generate() {
        val d = seeded()
        val res = Generator.generate(d, GenOptions(count = 20), Random(1))
        res.forEach { println("GEN: " + it.fullText().replace("\n", " || ")) }
        assertTrue(res.isNotEmpty())
        assertTrue(res.size <= 20)
        val existing = d.prompts.map { TextUtil.normalizePrompt(it.text) }.toSet()
        res.forEach { assertFalse(TextUtil.normalizePrompt(it.text) in existing) }
        assertEquals(res.size, res.map { TextUtil.normalizePrompt(it.text) }.toSet().size)
        // orden: el personaje va primero
        res.forEach { assertTrue(it.text.startsWith("A person") || it.text.startsWith("A city") || it.text.startsWith("Un perro")) }
    }

    @Test fun fixedAndExcluded() {
        val d = seeded()
        val rules = mutableMapOf<Cat, CatRule>()
        rules[Cat.PERSONAJE] = CatRule(Mode.FIJO, "Un perro corriendo por un parque con árboles")
        rules[Cat.NEGATIVO] = CatRule(Mode.EXCLUIR)
        rules[Cat.RITMO] = CatRule(Mode.EXCLUIR)
        val res = Generator.generate(d, GenOptions(count = 8, rules = rules), Random(3))
        res.forEach { println("FIX: " + it.text) }
        assertTrue(res.isNotEmpty())
        res.forEach {
            assertTrue(it.text.startsWith("Un perro corriendo"))
            assertEquals("", it.negative)
            assertFalse(it.text.lowercase().contains("slow motion"))
        }
    }

    @Test fun tagFilter() {
        val d = seeded()
        val res = Generator.generate(d, GenOptions(count = 5, tags = mutableSetOf("noche")), Random(2))
        res.forEach { println("TAG: " + it.fullText().replace("\n", " || ")) }
        assertTrue(res.isNotEmpty())
        res.forEach { assertFalse(it.text.lowercase().contains("beach")); assertFalse(it.text.lowercase().contains("perro")) }
    }
}
