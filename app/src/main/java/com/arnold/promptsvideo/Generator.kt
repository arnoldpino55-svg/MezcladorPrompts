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
    var matchAllTags: Boolean = false,
    /** Modo de generación (en la UI parte en TOMA_FIEL; aquí por defecto MEZCLA_LIBRE por compatibilidad). */
    var genMode: GenMode = GenMode.MEZCLA_LIBRE,
    /** Id de un prompt específico de la biblioteca para usar como base (null = cualquiera). */
    var basePromptId: String? = null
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

    /** Textos conocidos en los dos idiomas (plantillas y prompts con ES y EN guardados). */
    private var dict: Map<String, Bi> = emptyMap()

    fun bilingualDict(prompts: List<Prompt>): Map<String, Bi> {
        val m = HashMap<String, Bi>()
        for (p in prompts) {
            if (p.textEs.isNotBlank() && p.textEn.isNotBlank()) {
                val b = Bi(p.textEs.trim(), p.textEn.trim())
                m[TextUtil.key(p.textEs)] = b; m[TextUtil.key(p.textEn)] = b
            }
            if (p.negEs.isNotBlank() && p.negEn.isNotBlank()) {
                val b = Bi(p.negEs.trim(), p.negEn.trim())
                m[TextUtil.key(p.negEs)] = b; m[TextUtil.key(p.negEn)] = b
            }
        }
        return m
    }

    /** Pasa una parte al idioma pedido: usa la versión guardada si existe, si no el glosario. */
    fun piece(lang: String, s: String): String = dict[TextUtil.key(s)]?.get(lang) ?: Glossary.to(lang, s)

    private fun join(pieces: List<String>): String {
        var text = pieces.map { it.trim().trimEnd(',', '.', ';') }.filter { it.isNotEmpty() }.joinToString(", ")
        if (text.isNotEmpty()) text = text.replaceFirstChar { it.uppercase() } + "."
        return text
    }

    private fun assemble(chosen: Map<Cat, String>, neg: String?): GenItem {
        val pieces = Cat.ORDER.mapNotNull { chosen[it] }.map { it.trim().trimEnd(',', '.', ';') }.filter { it.isNotEmpty() }
        val n = neg?.trim()?.trimEnd(',', '.', ';') ?: ""
        return GenItem(text = join(pieces), negative = n,
            textEs = join(pieces.map { piece("es", it) }), textEn = join(pieces.map { piece("en", it) }),
            negEs = if (n.isEmpty()) "" else piece("es", n).trim().trimEnd('.'), negEn = if (n.isEmpty()) "" else piece("en", n).trim().trimEnd('.'))
    }

    private fun sig(item: GenItem) = TextUtil.normalizePrompt(item.text) + "|" + TextUtil.normalizePrompt(item.negative)

    /**
     * Genera variaciones. Evita repetir exactamente prompts existentes, favoritos/historial previos
     * y duplicados dentro del mismo lote.
     */
    fun generate(data: AppData, opts: GenOptions, rnd: Random = Random.Default): List<GenItem> {
        if (opts.genMode != GenMode.MEZCLA_LIBRE) return ShotComposer.generateShots(data, opts, rnd)
        val pools = pool(data.prompts, opts.tags, opts.matchAllTags)
        dict = bilingualDict(data.prompts)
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
        val other = mapOf(
            0 to "Una persona caminando lentamente por una playa al atardecer, olas suaves en el fondo, plano general, dolly lento hacia adelante, iluminación de hora dorada, cinematográfico, realista, 4K, cámara lenta",
            1 to "Una calle de la ciudad de noche, autos pasando con los focos encendidos, lluvia sobre el pavimento, vista aérea, la cámara hace un paneo lento a la derecha, iluminación de neón, cinematográfico, muy detallado. Prompt negativo: borroso, baja calidad",
            2 to "A dog running through a park with trees, medium shot, handheld camera following the dog, morning light, documentary style, natural pace"
        )
        return samples.mapIndexed { i, (t, tags) ->
            val p = Prompt(text = t, tags = tags.toMutableList(), parts = Splitter.split(t))
            if (Lang.detect(t) == "es") { p.textEs = t; p.textEn = other[i]!! } else { p.textEn = t; p.textEs = other[i]!! }
            p
        }.toMutableList()
    }
}
