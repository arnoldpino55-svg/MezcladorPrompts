package com.arnold.promptsvideo

import java.text.Normalizer

/** Par de textos en español e inglés. */
data class Bi(val es: String, val en: String) {
    fun get(lang: String) = if (lang == "en") en else es
}

/** Detección simple de idioma (sin internet ni IA): cuenta palabras frecuentes. */
object Lang {
    private val ES = setOf("el", "la", "los", "las", "de", "del", "que", "y", "con", "en", "un", "una", "por", "para", "sin",
        "muy", "mismo", "misma", "cada", "fondo", "luz", "cámara", "camara", "plano", "persona", "cara", "ropa", "se", "al", "es",
        "su", "sus", "lento", "lenta", "atardecer", "noche", "calle", "estilo", "mujer", "hombre", "perro", "corriendo", "caminando")
    private val EN = setOf("the", "of", "and", "with", "in", "a", "an", "for", "without", "same", "each", "background", "light",
        "lighting", "camera", "shot", "person", "face", "clothing", "is", "to", "on", "at", "slow", "slowly", "sunset", "night",
        "street", "style", "woman", "man", "dog", "running", "walking", "no", "do", "not", "every", "panel", "panels")

    /** Puntaje (español, inglés) según palabras frecuentes y tildes. */
    fun scores(text: String): Pair<Int, Int> {
        val words = text.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
        var es = 0; var en = 0
        for (w in words) { if (w in ES) es++; if (w in EN) en++ }
        es += Regex("[áéíóúñ¿¡]").findAll(text.lowercase()).count()
        return es to en
    }

    fun detect(text: String): String { val (es, en) = scores(text); return if (es > en) "es" else "en" }
}

/**
 * Glosario sin internet para rellenar el otro idioma de forma aproximada.
 * Traduce frases conocidas (primero las más largas) y deja igual lo que no conoce.
 */
object Glossary {
    // inglés -> español
    val PAIRS: List<Pair<String, String>> = listOf(
        "golden hour lighting" to "iluminación de hora dorada", "golden hour" to "hora dorada", "blue hour" to "hora azul",
        "at sunset" to "al atardecer", "sunset" to "atardecer", "sunrise" to "amanecer", "at night" to "de noche", "night" to "noche",
        "in the morning" to "en la mañana", "morning light" to "luz de mañana", "daylight" to "luz de día", "natural light" to "luz natural",
        "soft light" to "luz suave", "soft lighting" to "iluminación suave", "studio lighting" to "iluminación de estudio",
        "neon lighting" to "iluminación de neón", "neon lights" to "luces de neón", "backlight" to "contraluz", "backlit" to "a contraluz",
        "rim light" to "luz de borde", "lighting" to "iluminación", "light" to "luz", "shadows" to "sombras", "shadow" to "sombra",
        "extreme close-up" to "primerísimo primer plano", "extreme close up" to "primerísimo primer plano", "close-up" to "primer plano",
        "close up" to "primer plano", "closeup" to "primer plano", "medium shot" to "plano medio", "wide shot" to "plano general",
        "long shot" to "plano general", "full body shot" to "plano de cuerpo completo", "full body" to "cuerpo completo", "full shot" to "plano entero",
        "establishing shot" to "plano de situación", "over the shoulder" to "sobre el hombro", "low angle" to "ángulo bajo",
        "high angle" to "ángulo alto", "aerial view" to "vista aérea", "aerial shot" to "toma aérea", "top down" to "vista cenital",
        "bird's eye view" to "vista de pájaro", "eye level" to "a la altura de los ojos", "wide angle" to "gran angular",
        "shallow depth of field" to "poca profundidad de campo", "depth of field" to "profundidad de campo", "bokeh" to "bokeh",
        "slow dolly forward" to "dolly lento hacia adelante", "dolly forward" to "dolly hacia adelante", "dolly in" to "dolly hacia adentro",
        "dolly out" to "dolly hacia afuera", "camera pans slowly to the right" to "la cámara hace un paneo lento a la derecha",
        "camera pans slowly to the left" to "la cámara hace un paneo lento a la izquierda", "camera pans" to "la cámara hace un paneo",
        "pans slowly" to "paneo lento", "slow pan" to "paneo lento", "pan" to "paneo", "tracking shot" to "plano de seguimiento",
        "handheld camera" to "cámara en mano", "handheld" to "cámara en mano", "static camera" to "cámara fija", "camera follows" to "la cámara sigue",
        "camera orbits" to "la cámara orbita", "orbit shot" to "plano en órbita", "zoom in" to "acercamiento", "zoom out" to "alejamiento",
        "slow motion" to "cámara lenta", "time-lapse" to "time-lapse", "drone shot" to "toma de dron", "camera" to "cámara",
        "cinematic" to "cinematográfico", "realistic" to "realista", "photorealistic" to "fotorrealista", "hyperrealistic" to "hiperrealista",
        "documentary style" to "estilo documental", "film grain" to "grano de película", "high detail" to "alto detalle",
        "highly detailed" to "muy detallado", "sharp focus" to "enfoque nítido", "sharp" to "nítido", "4k" to "4K", "8k" to "8K",
        "natural pace" to "ritmo natural", "slow pace" to "ritmo lento", "fast pace" to "ritmo rápido", "seconds" to "segundos",
        "a person" to "una persona", "a woman" to "una mujer", "a man" to "un hombre", "a girl" to "una niña", "a boy" to "un niño",
        "a dog" to "un perro", "a cat" to "un gato", "person" to "persona", "woman" to "mujer", "man" to "hombre", "people" to "personas",
        "couple" to "pareja", "two people" to "dos personas", "walking slowly" to "caminando lento", "walking" to "caminando",
        "running" to "corriendo", "dancing" to "bailando", "smiling" to "sonriendo", "laughing" to "riendo", "talking" to "conversando",
        "sitting" to "sentado", "standing" to "de pie", "looking at the camera" to "mirando a la cámara", "looking at each other" to "mirándose",
        "on a beach" to "en una playa", "on the beach" to "en la playa", "beach" to "playa", "gentle waves" to "olas suaves", "waves" to "olas",
        "in the background" to "en el fondo", "background" to "fondo", "a city street" to "una calle de la ciudad", "city street" to "calle de la ciudad",
        "street" to "calle", "city" to "ciudad", "park" to "parque", "forest" to "bosque", "mountains" to "montañas", "mountain" to "montaña",
        "trees" to "árboles", "rain on the pavement" to "lluvia sobre el pavimento", "rain" to "lluvia", "snow" to "nieve", "fog" to "niebla",
        "cars passing by" to "autos pasando", "glowing headlights" to "focos encendidos", "cars" to "autos", "car" to "auto",
        "studio" to "estudio", "white background" to "fondo blanco", "pure white background" to "fondo blanco puro", "seamless" to "sin costuras",
        "same person" to "misma persona", "same face" to "misma cara", "identity lock" to "bloqueo de identidad", "face" to "cara",
        "hair" to "pelo", "eyes" to "ojos", "skin" to "piel", "clothing" to "ropa", "clothes" to "ropa", "outfit" to "ropa", "shoes" to "zapatos",
        "jacket" to "chaqueta", "dress" to "vestido", "shirt" to "camisa", "jeans" to "jeans", "red" to "rojo", "blue" to "azul",
        "green" to "verde", "black" to "negro", "white" to "blanco", "warm" to "cálido", "cold" to "frío", "soft" to "suave",
        "slowly" to "lentamente", "slow" to "lento", "fast" to "rápido", "gentle" to "suave", "beautiful" to "hermoso",
        "no text" to "sin texto", "no watermark" to "sin marca de agua", "watermark" to "marca de agua", "blurry" to "borroso",
        "blur" to "desenfoque", "distorted" to "distorsionado", "deformed hands" to "manos deformes", "extra fingers" to "dedos extra",
        "bad anatomy" to "mala anatomía", "low quality" to "baja calidad", "low resolution" to "baja resolución", "cartoon" to "caricatura",
        "3d render" to "render 3D", "plastic skin" to "piel plástica", "identity drift" to "deriva de identidad", "text" to "texto",
        "logo" to "logo", "negative prompt" to "prompt negativo", "avoid" to "evitar",
        "and" to "y", "with" to "con", "without" to "sin", "the" to "el", "of" to "de", "in" to "en", "on" to "en", "at" to "en",
        "to the right" to "a la derecha", "to the left" to "a la izquierda", "by" to "por", "from" to "desde", "for" to "para"
    )

    private fun strip(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private class Rule(val re: Regex, val to: String)

    private val toEs: List<Rule> by lazy { rules(PAIRS.map { it.first to it.second }) }
    private val toEn: List<Rule> by lazy {
        val rev = LinkedHashMap<String, String>()
        // en el sentido inverso, la primera aparición manda (las frases más largas van antes)
        for ((e, s) in PAIRS) {
            if (s !in rev) rev[s] = e
            val st = strip(s)
            if (st !in rev) rev[st] = e
        }
        rules(rev.entries.map { it.key to it.value } + listOf("la" to "the", "los" to "the", "las" to "the", "un" to "a", "una" to "a", "del" to "of the", "al" to "to the"))
    }

    private fun rules(pairs: List<Pair<String, String>>): List<Rule> =
        pairs.distinctBy { it.first.lowercase() }.sortedByDescending { it.first.length }.map { (from, to) ->
            Rule(Regex("(?i)(?<![\\p{L}\\p{N}])" + Regex.escape(from) + "(?![\\p{L}\\p{N}])"), to)
        }

    private fun apply(text: String, rules: List<Rule>): String {
        if (text.isBlank()) return text
        val slots = mutableListOf<String>()
        var s = text
        for (r in rules) {
            s = r.re.replace(s) { m ->
                val src = m.value
                var out = r.to
                if (src.isNotEmpty() && src[0].isUpperCase() && out.isNotEmpty()) out = out.replaceFirstChar { it.uppercase() }
                slots.add(out)
                "\u0001" + (slots.size - 1) + "\u0002"
            }
        }
        return Regex("\u0001(\\d+)\u0002").replace(s) { slots[it.groupValues[1].toInt()] }
    }

    fun toSpanish(text: String) = apply(text, toEs)
    fun toEnglish(text: String) = apply(text, toEn)

    /** Devuelve el texto en el idioma pedido: si ya está en ese idioma lo deja igual. */
    fun to(lang: String, text: String): String {
        if (text.isBlank()) return text
        val (es, en) = Lang.scores(text)
        // empate (frases cortas sin palabras frecuentes): se intenta traducir igual con el glosario
        if (es != en && (if (es > en) "es" else "en") == lang) return text
        return if (lang == "es") toSpanish(text) else toEnglish(text)
    }
}

/** Une varios prompts elegidos en uno nuevo, en español y en inglés. */
object Combiner {
    data class Item(val key: String, val title: String, val es: String, val en: String, val negEs: String = "", val negEn: String = "")

    private val NEG_LINE = Regex("(?i)^\\s*(negative prompt|prompt negativo|negative|negativo|avoid|evitar|evita)\\s*(\\([^)]*\\))?\\s*:\\s*")

    /** Separa las líneas de negativo (AVOID:, NEGATIVE:, EVITAR:…) del resto. */
    private fun splitNeg(text: String): Pair<List<String>, List<String>> {
        val pos = mutableListOf<String>(); val neg = mutableListOf<String>()
        for (l in text.replace("\r\n", "\n").split("\n")) {
            val m = NEG_LINE.find(l)
            if (m != null) neg.add(l.substring(m.range.last + 1)) else pos.add(l)
        }
        return pos to neg
    }

    /** Une cláusulas negativas separadas por comas, sin repetir (sin importar mayúsculas ni acentos). */
    fun mergeNegatives(list: List<String>): String {
        val seen = HashSet<String>(); val out = mutableListOf<String>()
        for (n in list) for (c in n.split(Regex("[,;]"))) {
            val t = c.trim().trimEnd('.').trim()
            if (t.isEmpty()) continue
            if (seen.add(TextUtil.norm(t))) out.add(t)
        }
        return out.joinToString(", ")
    }

    private fun mergeLang(items: List<Item>, lang: String): String {
        val blocks = mutableListOf<String>(); val negs = mutableListOf<String>()
        val seenLines = HashSet<String>()
        for (it in items) {
            val (pos, neg) = splitNeg(if (lang == "en") it.en else it.es)
            negs.addAll(neg)
            negs.add(if (lang == "en") it.negEn else it.negEs)
            // quita líneas largas repetidas exactamente (p. ej. el mismo fondo blanco en dos prompts)
            val lines = pos.filter { l ->
                val k = TextUtil.norm(l)
                !(k.length > 40 && !seenLines.add(k))
            }
            val b = lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
            if (b.isNotEmpty()) blocks.add(b)
        }
        var text = blocks.joinToString("\n\n")
        val neg = mergeNegatives(negs)
        if (neg.isNotEmpty()) text += (if (text.isEmpty()) "" else "\n\n") + (if (lang == "en") "Negative prompt: " else "Prompt negativo: ") + neg
        return text
    }

    fun merge(items: List<Item>): Bi = Bi(mergeLang(items, "es"), mergeLang(items, "en"))
}

/** Constructor de imágenes de pareja (2 personas) con identidad fija para cada una. */
object CoupleBuilder {
    data class Opt(val label: String, val en: String, val es: String)
    data class Options(
        var format: Int = 0, var framing: Int = 0, var setting: Int = 0, var lighting: Int = 0,
        var lockA: Boolean = true, var lockB: Boolean = true, var clothing: Boolean = true, var negative: Boolean = true
    )

    val FORMATS = listOf(
        Opt("Vertical 4:5", "vertical 4:5 (high resolution)", "vertical 4:5 (alta resolución)"),
        Opt("Vertical 9:16", "VERTICAL 9:16 (1080x1920)", "VERTICAL 9:16 (1080x1920)"),
        Opt("Horizontal 16:9", "horizontal 16:9 (3840x2160)", "horizontal 16:9 (3840x2160)"),
        Opt("Horizontal 4:3", "landscape 4:3 (high resolution)", "horizontal 4:3 (alta resolución)")
    )
    val FRAMINGS = listOf(
        Opt("Retrato medio cuerpo", "FRAMING: waist-up portrait, both people side by side, both faces fully visible and the same size.",
            "ENCUADRE: retrato de la cintura hacia arriba, las dos personas lado a lado, ambas caras completamente visibles y del mismo tamaño."),
        Opt("Cuerpo completo", "FRAMING: full body head to toe, both people standing side by side, feet visible, same scale.",
            "ENCUADRE: cuerpo completo de la cabeza a los pies, las dos personas de pie lado a lado, pies visibles, misma escala."),
        Opt("Primer plano de ambos", "FRAMING: head-and-shoulders close-up of both people, faces at the same height, both fully visible.",
            "ENCUADRE: primer plano de cabeza y hombros de las dos personas, caras a la misma altura, ambas completamente visibles."),
        Opt("Momento espontáneo", "FRAMING: medium shot, candid moment, both people talking or laughing naturally, both faces recognizable.",
            "ENCUADRE: plano medio, momento espontáneo, las dos personas conversando o riendo con naturalidad, ambas caras reconocibles."),
        Opt("Hoja de referencia 4×3", "FRAMING: clean 4x3 grid of 12 equal panels with thin white gutters: 1-4 both full body (front, three-quarter left, three-quarter right, back); 5-8 both waist-up (front, smiling, looking at each other, side view); 9-10 Person A head-and-shoulders; 11-12 Person B head-and-shoulders.",
            "ENCUADRE: cuadrícula limpia 4x3 de 12 paneles iguales con separadores blancos finos: 1-4 ambas de cuerpo completo (frente, tres cuartos izquierda, tres cuartos derecha, espalda); 5-8 ambas de la cintura hacia arriba (frente, sonriendo, mirándose, de lado); 9-10 Persona A cabeza y hombros; 11-12 Persona B cabeza y hombros.")
    )
    val SETTINGS = listOf(
        Opt("Estudio fondo blanco", "SETTING: pure white seamless studio background #FFFFFF.", "LUGAR: fondo de estudio blanco puro sin costuras #FFFFFF."),
        Opt("Estudio editorial gris", "SETTING: seamless warm-gray studio backdrop, clean editorial look.", "LUGAR: fondo de estudio gris cálido sin costuras, estilo editorial limpio."),
        Opt("Parque o calle (casual)", "SETTING: city park or quiet street during the day, everyday atmosphere.", "LUGAR: parque de la ciudad o calle tranquila de día, ambiente cotidiano."),
        Opt("Café o interior", "SETTING: cozy café or bright home interior, everyday atmosphere.", "LUGAR: café acogedor o interior de casa luminoso, ambiente cotidiano."),
        Opt("Ciudad cinematográfica", "SETTING: city street with soft background blur, cinematic atmosphere.", "LUGAR: calle de la ciudad con el fondo suavemente desenfocado, ambiente cinematográfico.")
    )
    val LIGHTINGS = listOf(
        Opt("Luz suave de estudio", "LIGHTING: soft even studio light, gentle shadows, 85mm look.", "LUZ: luz de estudio suave y pareja, sombras suaves, aspecto 85mm."),
        Opt("Luz natural de día", "LIGHTING: natural daylight, soft shadows, true colors.", "LUZ: luz natural de día, sombras suaves, colores reales."),
        Opt("Hora dorada", "LIGHTING: warm golden-hour light, soft backlight, natural skin tones.", "LUZ: luz cálida de hora dorada, contraluz suave, tonos de piel naturales."),
        Opt("Cinematográfica suave", "LIGHTING: soft cinematic lighting, gentle contrast, natural color grading, 35mm film look.", "LUZ: iluminación cinematográfica suave, contraste ligero, corrección de color natural, aspecto de película 35mm.")
    )

    const val LOCK_A_EN = "PERSON A IDENTITY LOCK: Person A must be exactly the person in reference set A (first sheet or photos): same face shape, eyes, eyebrows, nose, lips, ears, skin tone and texture, marks, hairline, hairstyle, hair color and length, age, height and build."
    const val LOCK_A_ES = "BLOQUEO DE IDENTIDAD PERSONA A: la Persona A debe ser exactamente la persona del juego de referencias A (primera hoja o fotos): misma forma de cara, ojos, cejas, nariz, labios, orejas, tono y textura de piel, marcas, nacimiento del pelo, peinado, color y largo del pelo, edad, estatura y contextura."
    const val LOCK_B_EN = "PERSON B IDENTITY LOCK: Person B must be exactly the person in reference set B (second sheet or photos): same face shape, eyes, eyebrows, nose, lips, ears, skin tone and texture, marks, hairline, hairstyle, hair color and length, age, height and build."
    const val LOCK_B_ES = "BLOQUEO DE IDENTIDAD PERSONA B: la Persona B debe ser exactamente la persona del juego de referencias B (segunda hoja o fotos): misma forma de cara, ojos, cejas, nariz, labios, orejas, tono y textura de piel, marcas, nacimiento del pelo, peinado, color y largo del pelo, edad, estatura y contextura."
    const val SEP_EN = "SEPARATION: two clearly different people. Never blend, average or swap faces, skin tone, hair or body between Person A and Person B. Keep their real height difference."
    const val SEP_ES = "SEPARACIÓN: dos personas claramente distintas. Nunca mezcles, promedies ni intercambies caras, tono de piel, pelo o cuerpo entre la Persona A y la Persona B. Mantén su diferencia de estatura real."
    const val CLOTH_EN = "CLOTHING LOCK: each person wears exactly their own outfit from their own references (garments, colors, prints, fabric, fit, shoes, accessories). Do not swap or redesign clothes."
    const val CLOTH_ES = "BLOQUEO DE ROPA: cada persona lleva exactamente su propia ropa de sus propias referencias (prendas, colores, estampados, tela, calce, zapatos, accesorios). No intercambies ni rediseñes la ropa."
    const val SAFE_EN = "Friendly, natural, non-sexualized everyday body language, both fully and normally dressed."
    const val SAFE_ES = "Lenguaje corporal cotidiano, amistoso, natural y no sexualizado, ambos vestidos de forma normal y completa."
    const val QUALITY_EN = "Photorealistic, natural skin texture, sharp detail. No text, labels, logos or watermarks."
    const val QUALITY_ES = "Fotorrealista, textura de piel natural, detalle nítido. Sin texto, etiquetas, logos ni marcas de agua."
    const val NEG_EN = "merged faces, blended features, face swap, same face on both people, look-alike people, identity drift, extra person, missing person, beautified, airbrushed, plastic skin, deformed hands, extra fingers, sexualized pose, revealing clothing, cartoon, 3D render, blurry, text, watermark, logo"
    const val NEG_ES = "caras fusionadas, rasgos mezclados, cambio de cara, misma cara en ambas personas, personas parecidas, deriva de identidad, persona extra, persona faltante, embellecido, retocado con aerógrafo, piel plástica, manos deformes, dedos extra, pose sexualizada, ropa reveladora, caricatura, render 3D, borroso, texto, marca de agua, logo"

    fun build(o: Options): Bi {
        val f = FORMATS[o.format.coerceIn(0, FORMATS.size - 1)]
        val fr = FRAMINGS[o.framing.coerceIn(0, FRAMINGS.size - 1)]
        val st = SETTINGS[o.setting.coerceIn(0, SETTINGS.size - 1)]
        val li = LIGHTINGS[o.lighting.coerceIn(0, LIGHTINGS.size - 1)]
        fun one(en: Boolean): String {
            val L = mutableListOf<String>()
            L.add(if (en) "Create ONE single photorealistic image, " + f.en + ", of TWO different real people together: Person A from reference set A and Person B from reference set B. Do NOT create new people."
                  else "Crea UNA sola imagen fotorrealista, " + f.es + ", de DOS personas reales distintas juntas: la Persona A del juego de referencias A y la Persona B del juego de referencias B. NO crees personas nuevas.")
            L.add(if (en) fr.en else fr.es)
            L.add(if (en) st.en else st.es)
            L.add(if (en) li.en else li.es)
            L.add("")
            if (o.lockA) L.add(if (en) LOCK_A_EN else LOCK_A_ES)
            if (o.lockB) L.add(if (en) LOCK_B_EN else LOCK_B_ES)
            L.add(if (en) SEP_EN else SEP_ES)
            if (o.clothing) L.add(if (en) CLOTH_EN else CLOTH_ES)
            L.add("")
            L.add(if (en) SAFE_EN else SAFE_ES)
            L.add(if (en) QUALITY_EN else QUALITY_ES)
            if (o.negative) { L.add(""); L.add(if (en) "Negative prompt: " + NEG_EN else "Prompt negativo: " + NEG_ES) }
            return L.joinToString("\n").trim()
        }
        return Bi(one(false), one(true))
    }
}
