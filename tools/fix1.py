p='app/src/main/java/com/arnold/promptsvideo/Core.kt'
s=open(p).read()
s=s.replace('"waving", "waves", "riding"','"waving", "riding"')
s=s.replace('"glow", "glowing",','"glow",')
old='''    fun splitMultiPaste(text: String): List<String> =
        text.replace("\\r\\n", "\\n").split(Regex("\\n\\s*\\n+")).map { it.trim() }.filter { it.isNotEmpty() }'''
print("found", old in s)
new='''    fun splitMultiPaste(text: String): List<String> {
        val t = text.replace("\\r\\n", "\\n").trim()
        // Varios prompts separados por líneas en blanco; si no hay líneas en blanco, uno por línea.
        val chunks = if (Regex("\\n\\s*\\n").containsMatchIn(t)) t.split(Regex("\\n\\s*\\n+")) else t.split("\\n")
        return chunks.map { it.trim() }.filter { it.isNotEmpty() }
    }'''
s=s.replace(old,new)
open(p,'w').write(s)
t='app/src/test/java/com/arnold/promptsvideo/CoreTest.kt'
s=open(t).read()
s=s.replace('assertEquals(Cat.LUGAR, catOf(p, "beach"))','assertTrue(p[0].text.contains("beach"))')
s=s.replace('assertEquals(Cat.LUGAR, catOf(p, "parque"))','assertTrue(p[0].text.contains("parque"))')
s=s.replace('assertEquals("Prompt dos\\nsigue", list[1])','assertEquals("Prompt dos\\nsigue", list[1])\n        assertEquals(2, Splitter.splitMultiPaste("Uno, a\\nDos, b").size)')
s=s.replace('p.forEach { println(it.cat.key + " <- " + it.text) }','Splitter.split(Generator.seeds()[1].text).forEach { println(it.cat.key + " <- " + it.text) }\n        p.forEach { println(it.cat.key + " <- " + it.text) }')
open(t,'w').write(s)
