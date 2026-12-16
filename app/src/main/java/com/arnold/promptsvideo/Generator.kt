package com.arnold.promptsvideo

import kotlin.random.Random

enum class Mode { ALEATORIO, FIJO, EXCLUIR }

data class CatRule(var mode: Mode = Mode.ALEATORIO, var fixed: String? = null)

data class GenOptions(
    var count: Int = 5,
    var rules: MutableMap<Cat, CatRule> = mutableMapOf(),
    /** Etiquetas filtro; vacío = todos los prompts. */
    var tags: MutableSet<String> = mutableSetOf(),
    /** Si es true, el prompt debe tener todas las etiquetas; si es false, al menos una. */
    var matchAllTags: Boolean = false
)

object Generator {

    fun promptMatchesTags(p: Prompt, tags: Set<String>, all: Boolean): Boolean {
        if (tags.isEmpty()) return true
        val have = p.tags.map { TextUtil.norm(it) }.toSet()
        val want = tags.map { TextUtil.norm(it) }
        return if (all) want.all { it in have } else want.any { it in have }
    }

    /** Conjunto de partes por categoría, sin duplicados (comparando sin mayúsculas ni acentos). */
    fun pool(prompts: List<Prompt>, tags: Set<String> = emptySet(), all: Boolean = false): Map<Cat, List<String>> {
        val res = LinkedHashMap<Cat, MutableList<String>>()
        val seen = HashMap<Cat, MutableSet<String>>()
        for (c in Cat.entries) { res[c] = mutableListOf(); seen[c] = mutableSetOf() }
        for (p in prompts) {
            if (!promptMatchesTags(p, tags, all)) continue
            // Sin filtro de etiquetas, los prompts de plantilla no se mezclan con los de video.
            if (tags.isEmpty() && p.isTemplate()) continue
            for (part in p.parts) {
                val k = TextUtil.key(part.text)
                if (k.isEmpty()) continue
                if (seen[part.cat]!!.add(k)) res[part.cat]!!.add(part.text.trim())
            }
        }
        return res
    }

    fun allTags(prompts: List<Prompt>): List<String> =
        prompts.flatMap { it.tags }.map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { TextUtil.norm(it) }.sortedBy { it.lowercase() }

    private fun assemble(chosen: Map<Cat, String>, neg: String?): GenItem {
        val pieces = Cat.ORDER.mapNotNull { chosen[it] }.map { it.trim().trimEnd(',', '.', ';') }.filter { it.isNotEmpty() }
        var text = pieces.joinToString(", ")
        if (text.isNotEmpty()) text = text.replaceFirstChar { it.uppercase() } + "."
        return GenItem(text = text, negative = neg?.trim()?.trimEnd(',', '.', ';') ?: "")
    }

    private fun sig(item: GenItem) = TextUtil.normalizePrompt(item.text) + "|" + TextUtil.normalizePrompt(item.negative)

    /**
     * Genera variaciones. Evita repetir exactamente prompts existentes, favoritos/historial previos
     * y duplicados dentro del mismo lote.
     */
    fun generate(data: AppData, opts: GenOptions, rnd: Random = Random.Default): List<GenItem> {
        val pools = pool(data.prompts, opts.tags, opts.matchAllTags)
        val existing = HashSet<String>()
        data.prompts.forEach { existing.add(TextUtil.normalizePrompt(it.text)) }
        data.history.forEach { existing.add(sig(it)) }
        val out = mutableListOf<GenItem>()
        val batch = HashSet<String>()
        val n = opts.count.coerceIn(1, 20)
        var attempts = 0
        val maxAttempts = n * 200 + 200
        var fallback: GenItem? = null
        while (out.size < n && attempts < maxAttempts) {
            attempts++
            val chosen = LinkedHashMap<Cat, String>()
            var empty = true
            for (c in Cat.ORDER) {
                val rule = opts.rules[c] ?: CatRule()
                val pool = pools[c] ?: emptyList()
                when (rule.mode) {
                    Mode.EXCLUIR -> {}
                    Mode.FIJO -> {
                        val f = rule.fixed
                        if (!f.isNullOrBlank()) { chosen[c] = f; empty = false }
                        else if (pool.isNotEmpty()) { chosen[c] = pool[rnd.nextInt(pool.size)]; empty = false }
                    }
                    Mode.ALEATORIO -> if (pool.isNotEmpty()) { chosen[c] = pool[rnd.nextInt(pool.size)]; empty = false }
                }
            }
            var neg: String? = null
            val nr = opts.rules[Cat.NEGATIVO] ?: CatRule()
            val np = pools[Cat.NEGATIVO] ?: emptyList()
            when (nr.mode) {
                Mode.EXCLUIR -> {}
                Mode.FIJO -> neg = nr.fixed?.takeIf { it.isNotBlank() } ?: np.randomOrNull(rnd)
                Mode.ALEATORIO -> neg = np.randomOrNull(rnd)
            }
            if (empty) break
            val item = assemble(chosen, neg)
            val s = sig(item)
            if (s in batch) continue
            if (TextUtil.normalizePrompt(item.text) in existing || s in existing) { fallback = fallback ?: item; continue }
            batch.add(s)
            out.add(item)
        }
        // Si no hay combinaciones nuevas posibles, se completa permitiendo repetidos, pero sin duplicar el lote.
        if (out.size < n) {
            attempts = 0
            while (out.size < n && attempts < maxAttempts) {
                attempts++
                val chosen = LinkedHashMap<Cat, String>()
                for (c in Cat.ORDER) {
                    val rule = opts.rules[c] ?: CatRule()
                    val pool = pools[c] ?: emptyList()
                    when (rule.mode) {
                        Mode.EXCLUIR -> {}
                        Mode.FIJO -> (rule.fixed?.takeIf { it.isNotBlank() } ?: pool.randomOrNull(rnd))?.let { chosen[c] = it }
                        Mode.ALEATORIO -> pool.randomOrNull(rnd)?.let { chosen[c] = it }
                    }
                }
                if (chosen.isEmpty()) break
                val nr = opts.rules[Cat.NEGATIVO] ?: CatRule()
                val np = pools[Cat.NEGATIVO] ?: emptyList()
                val neg = when (nr.mode) {
                    Mode.EXCLUIR -> null
                    Mode.FIJO -> nr.fixed?.takeIf { it.isNotBlank() } ?: np.randomOrNull(rnd)
                    Mode.ALEATORIO -> np.randomOrNull(rnd)
                }
                val item = assemble(chosen, neg)
                val s = sig(item)
                if (s in batch) continue
                batch.add(s)
                out.add(item)
            }
        }
        return out
    }

    fun seeds(): List<Prompt> {
        val samples = listOf(
            "A person walking slowly on a beach at sunset, gentle waves in the background, wide shot, slow dolly forward, golden hour lighting, cinematic, realistic, 4k, slow motion" to listOf("playa", "atardecer", "ejemplo"),
            "A city street at night, cars passing by with glowing headlights, rain on the pavement, aerial view, camera pans slowly to the right, neon lighting, cinematic, highly detailed. Negative prompt: blurry, low quality" to listOf("ciudad", "noche", "ejemplo"),
            "Un perro corriendo por un parque con árboles, plano medio, cámara en mano siguiendo al perro, luz de mañana, estilo documental, ritmo natural" to listOf("parque", "ejemplo")
        )
        return samples.map { (t, tags) -> Prompt(text = t, tags = tags.toMutableList(), parts = Splitter.split(t)) }.toMutableList()
    }
}
