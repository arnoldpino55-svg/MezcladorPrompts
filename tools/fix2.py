p='app/src/main/java/com/arnold/promptsvideo/Core.kt'
lines=open(p).read().split('\n')
assert 'fun splitMultiPaste' in lines[198]
new='''    fun splitMultiPaste(text: String): List<String> {
        val t = text.replace("\\r\\n", "\\n").trim()
        // Varios prompts separados por líneas en blanco; si no hay líneas en blanco, uno por línea.
        val chunks = if (Regex("\\n\\s*\\n").containsMatchIn(t)) t.split(Regex("\\n\\s*\\n+")) else t.split("\\n")
        return chunks.map { it.trim() }.filter { it.isNotEmpty() }
    }'''.split('\n')
lines[198:200]=new
open(p,'w').write('\n'.join(lines))
