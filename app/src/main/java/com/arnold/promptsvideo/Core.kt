package com.arnold.promptsvideo

import java.text.Normalizer
import java.util.UUID

/** Categorías de partes de un prompt. */
enum class Cat(val key: String, val label: String) {
    PERSONAJE("personaje", "Personaje / sujeto"),
    ACCION("accion", "Acción / movimiento"),
    LUGAR("lugar", "Lugar / ambiente"),
    PLANO("plano", "Plano / lente"),
    CAMARA("camara", "Movimiento de cámara"),
    LUZ("luz", "Iluminación"),
    ESTILO("estilo", "Estilo / calidad"),
    RITMO("ritmo", "Ritmo / duración"),
    NEGATIVO("negativo", "Negativo"),
    OTROS("otros", "Otros");

    companion object {
        fun fromKey(k: String?): Cat = entries.firstOrNull { it.key == k } ?: OTROS
        /** Orden en que se arma el prompt final. */
        val ORDER = listOf(PERSONAJE, ACCION, LUGAR, PLANO, CAMARA, LUZ, ESTILO, RITMO, OTROS)
        /** Orden en que se muestran en la pantalla de generar. */
        val UI_ORDER = listOf(PERSONAJE, ACCION, LUGAR, PLANO, CAMARA, LUZ, ESTILO, RITMO, OTROS, NEGATIVO)
    }
}

data class Part(var text: String, var cat: Cat)

data class Prompt(
    var id: String = UUID.randomUUID().toString(),
    var text: String = "",
    var tags: MutableList<String> = mutableListOf(),
    var parts: MutableList<Part> = mutableListOf(),
    var created: Long = System.currentTimeMillis(),
    var favorite: Boolean = false,
    /** Versión en español (vacío = se rellena con el glosario al mostrar). */
    var textEs: String = "",
    /** Versión en inglés (vacío = se rellena con el glosario al mostrar). */
    var textEn: String = "",
    /** Negativo aparte (solo plantillas). */
    var negEs: String = "",
    var negEn: String = ""
) {
    /** Si no tiene ningún idioma guardado, guarda el texto en el idioma detectado. */
    fun fillLangs() {
        if (textEs.isBlank() && textEn.isBlank() && text.isNotBlank()) {
            if (Lang.detect(text) == "es") textEs = text else textEn = text
        }
    }
    fun textOf(lang: String): String = (if (lang == "en") textEn else textEs).ifBlank { Glossary.to(lang, text) }
    /** true si el idioma pedido no está guardado y se muestra traducido con el glosario. */
    fun isAuto(lang: String): Boolean = (if (lang == "en") textEn else textEs).isBlank() && Lang.detect(text) != lang
    fun negOf(lang: String): String = (if (lang == "en") negEn else negEs).ifBlank { if (lang == "en") Glossary.to("en", negEs) else Glossary.to("es", negEn) }
    fun full(lang: String): String {
        val n = negOf(lang)
        return if (n.isBlank()) textOf(lang) else textOf(lang) + "\n\n" + (if (lang == "en") "Negative prompt: " else "Prompt negativo: ") + n
    }
}

data class GenItem(
    var id: String = UUID.randomUUID().toString(),
    var text: String = "",
    var negative: String = "",
    var created: Long = System.currentTimeMillis(),
    var favorite: Boolean = false,
    var textEs: String = "",
    var textEn: String = "",
    var negEs: String = "",
    var negEn: String = ""
) {
    fun fullText(): String = if (negative.isBlank()) text else text + "\nNegative prompt: " + negative
    fun textOf(lang: String): String = (if (lang == "en") textEn else textEs).ifBlank { Glossary.to(lang, text) }
    fun negOf(lang: String): String = (if (lang == "en") negEn else negEs).ifBlank { Glossary.to(lang, negative) }
    fun full(lang: String): String {
        val n = negOf(lang)
        return if (n.isBlank()) textOf(lang) else textOf(lang) + "\n" + (if (lang == "en") "Negative prompt: " else "Prompt negativo: ") + n
    }
}

class AppData {
    var prompts: MutableList<Prompt> = mutableListOf()
    var history: MutableList<GenItem> = mutableListOf()
    var seeded: Boolean = false
    /** Ids de prompts de plantilla ya agregados alguna vez (para no volver a agregarlos si el usuario los borra). */
    var templatesAdded: MutableSet<String> = mutableSetOf()
    var templatesSeeded: Boolean = false
}

fun Prompt.isTemplate(): Boolean = tags.any { TextUtil.norm(it) == "plantilla" }

object TextUtil {
    fun norm(s: String): String {
        val n = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return n.replace(Regex("[^a-z0-9/]+"), " ").trim()
    }
    fun key(s: String): String = norm(s)
    fun normalizePrompt(s: String): String = norm(s)
}

object Splitter {
    private val NEG_MARK = Regex("(?i)\\b(negative(\\s+prompt)?|negativo|prompt\\s+negativo)\\s*[:\\-–]")
    private val NEG_START = Regex("^(no|not|without|avoid|sin|evitar|evita)\\s+\\S")

    // Palabras clave por categoría. Frases de varias palabras permitidas.
    private val KW: Map<Cat, List<String>> = mapOf(
        Cat.CAMARA to listOf(
            "dolly", "dolly in", "dolly out", "pan", "panning", "pans", "orbit", "orbiting", "orbital", "zoom", "zoom in", "zoom out",
            "tracking", "tracking shot", "handheld", "hand held", "steadicam", "crane", "tilt", "tilting", "push in", "push-in",
            "pull back", "pull out", "truck", "trucking", "pedestal", "gimbal", "drone", "flyover", "fly through", "camera moves",
            "camera movement", "camera pans", "camera slowly", "camera orbits", "camera follows", "camera", "follow shot", "arc shot",
            "whip pan", "static camera", "locked camera", "locked off", "pov", "first person", "parallax", "vertigo",
            "camara", "paneo", "panea", "orbita", "orbitando", "seguimiento", "camara en mano", "grua", "travelling", "traveling",
            "acercamiento", "alejamiento", "la camara", "plano secuencia", "movimiento de camara", "dron", "vuelo de dron", "camara fija",
            "camara estatica", "giro de camara", "camara sigue"
        ),
        Cat.PLANO to listOf(
            "close up", "closeup", "close-up", "extreme close up", "wide", "wide shot", "wide angle", "ultra wide", "medium shot",
            "long shot", "establishing shot", "full shot", "full body", "cowboy shot", "over the shoulder", "low angle", "high angle",
            "birds eye", "aerial", "aerial view", "top down", "overhead", "macro", "lens", "mm", "35mm", "50mm", "85mm", "24mm", "anamorphic",
            "depth of field", "shallow depth of field", "bokeh", "fisheye", "telephoto", "framing", "shot on", "eye level", "dutch angle",
            "primer plano", "primerisimo primer plano", "plano", "plano medio", "plano general", "plano americano", "plano detalle",
            "gran angular", "angular", "lente", "vista aerea", "vista cenital", "angulo bajo", "angulo alto", "contrapicado", "picado",
            "toma", "encuadre", "profundidad de campo", "plano cenital"
        ),
        Cat.LUZ to listOf(
            "light", "lighting", "lit", "sunlight", "moonlight", "golden hour", "blue hour", "backlit", "backlight", "rim light",
            "soft light", "hard light", "neon", "shadow", "shadows", "glow", "volumetric", "god rays", "lens flare",
            "candlelight", "firelight", "illuminated", "silhouette", "bright", "dim", "dark", "sunny", "overcast", "hdr lighting",
            "luz", "luces", "iluminacion", "iluminado", "iluminada", "contraluz", "sombras", "sombra", "resplandor", "brillante",
            "oscuro", "oscura", "soleado", "nublado", "luz dorada", "hora dorada", "silueta", "neones", "rayos de luz"
        ),
        Cat.RITMO to listOf(
            "slow motion", "slow-motion", "slowmo", "slow mo", "timelapse", "time lapse", "time-lapse", "seconds", "second", "sec",
            "duration", "fps", "pacing", "speed", "real time", "real-time", "hyperlapse", "frames",
            "camara lenta", "ritmo", "duracion", "segundos", "segundo", "velocidad", "tiempo real", "acelerado", "lapso de tiempo"
        ),
        Cat.ESTILO to listOf(
            "cinematic", "4k", "8k", "hd", "uhd", "realistic", "photorealistic", "photo realistic", "hyperrealistic", "hyper realistic",
            "film", "film grain", "35mm film", "style", "anime", "cartoon", "3d render", "render", "octane", "unreal engine", "detailed",
            "highly detailed", "ultra detailed", "high detail", "quality", "high quality", "masterpiece", "professional", "color grading",
            "color grade", "vibrant", "muted colors", "vintage", "retro", "documentary", "noir", "fantasy", "sci fi", "sci-fi", "dreamy",
            "aesthetic", "sharp", "sharp focus", "ultra realistic", "imax", "kodachrome", "vhs", "watercolor", "oil painting", "illustration",
            "cinematografico", "cinematografica", "realista", "fotorrealista", "hiperrealista", "estilo", "pelicula", "detallado",
            "detallada", "calidad", "alta calidad", "profesional", "colores vibrantes", "documental", "estetica", "nitido", "nitida",
            "animacion", "acuarela", "grano de pelicula"
        ),
        Cat.LUGAR to listOf(
            "beach", "city", "street", "forest", "woods", "park", "room", "mountain", "mountains", "desert", "ocean", "sea", "lake",
            "river", "field", "meadow", "garden", "kitchen", "cafe", "coffee shop", "restaurant", "studio", "office", "road", "highway",
            "alley", "rooftop", "sky", "night", "sunset", "sunrise", "dawn", "dusk", "rain", "rainy", "snow", "snowy", "fog", "foggy",
            "mist", "misty", "indoors", "outdoors", "indoor", "outdoor", "background", "landscape", "countryside", "village", "castle",
            "library", "bedroom", "living room", "market", "bridge", "waterfall", "jungle", "island", "coast", "shore", "clouds", "storm",
            "autumn", "winter", "spring", "summer", "evening", "morning", "noon", "underwater", "space", "interior", "exterior", "downtown",
            "playa", "ciudad", "calle", "bosque", "parque", "habitacion", "montana", "montanas", "desierto", "oceano", "mar", "lago",
            "rio", "campo", "jardin", "cocina", "estudio", "oficina", "carretera", "camino", "callejon", "azotea", "cielo", "noche",
            "atardecer", "amanecer", "anochecer", "lluvia", "nieve", "niebla", "interior", "exterior", "fondo", "paisaje", "pueblo",
            "castillo", "biblioteca", "dormitorio", "sala", "mercado", "puente", "cascada", "selva", "isla", "costa", "nubes", "tormenta",
            "otono", "invierno", "primavera", "verano", "tarde", "manana", "bajo el agua", "espacio"
        ),
        Cat.ACCION to listOf(
            "walking", "walks", "walk", "running", "runs", "run", "jogging", "dancing", "dances", "dance", "turning", "turns", "turn",
            "looking", "looks", "smiling", "smiles", "smile", "laughing", "laughs", "sitting", "sits", "standing", "stands", "jumping",
            "jumps", "waving", "riding", "rides", "flying", "flies", "swimming", "swims", "eating", "drinking", "talking",
            "moving", "moves", "spinning", "spins", "floating", "falling", "rising", "playing", "reading", "writing", "cooking",
            "driving", "drives", "cycling", "surfing", "skating", "climbing", "holding", "reaching", "throwing", "catching",
            "blowing", "flowing", "swaying", "rustling", "drifting", "rolling", "passing", "approaching", "leaving", "entering",
            "opening", "closing", "raising", "lowering", "nodding", "pointing", "hugging", "gesturing", "action", "motion", "movement",
            "caminando", "camina", "caminar", "corriendo", "corre", "correr", "bailando", "baila", "girando", "gira", "mirando", "mira",
            "sonriendo", "sonrie", "riendo", "rie", "sentado", "sentada", "de pie", "parado", "saltando", "salta", "saludando", "saluda",
            "volando", "vuela", "nadando", "nada", "comiendo", "bebiendo", "hablando", "habla", "moviendose", "movimiento", "flotando",
            "cayendo", "jugando", "leyendo", "cocinando", "conduciendo", "andando", "paseando", "pasea", "accion", "levantando"
        ),
        Cat.PERSONAJE to listOf(
            "person", "people", "man", "woman", "boy", "girl", "child", "kid", "character", "guy", "lady", "elderly", "old man",
            "old woman", "dog", "cat", "horse", "bird", "animal", "robot", "car", "cars", "motorcycle", "bicycle", "boat", "ship",
            "train", "plane", "airplane", "astronaut", "knight", "wizard", "chef", "musician", "athlete", "surfer", "hiker",
            "figure", "subject", "he", "she", "his", "her", "wearing", "dressed", "outfit", "jacket", "dress", "hat", "coat",
            "persona", "personas", "hombre", "mujer", "nino", "nina", "chico", "chica", "personaje", "anciano", "anciana", "perro",
            "gato", "caballo", "pajaro", "ave", "animal", "auto", "coche", "moto", "bicicleta", "barco", "tren", "avion", "astronauta",
            "caballero", "sujeto", "vistiendo", "lleva", "vestido", "vestida", "chaqueta", "sombrero", "abrigo"
        )
    )

    // Prioridad para empates: las categorías más específicas primero.
    private val PRIORITY = listOf(Cat.CAMARA, Cat.PLANO, Cat.RITMO, Cat.LUZ, Cat.ESTILO, Cat.ACCION, Cat.LUGAR, Cat.PERSONAJE)

    private val KW_NORM: Map<Cat, List<String>> = KW.mapValues { e -> e.value.map { TextUtil.norm(it) }.filter { it.isNotEmpty() }.distinct() }

    private fun matches(padded: String, kw: String): Boolean = padded.contains(" " + kw + " ")

    fun classify(fragment: String, index: Int): Cat {
        val raw = fragment.trim().lowercase()
        if (NEG_START.containsMatchIn(raw)) return Cat.NEGATIVO
        if (index == 0) {
            // El primer fragmento suele describir al sujeto: si nombra un personaje y no habla de cámara/plano, es Personaje.
            val pad0 = " " + TextUtil.norm(fragment) + " "
            val hasSubject = KW_NORM[Cat.PERSONAJE]!!.any { matches(pad0, it) }
            val technical = KW_NORM[Cat.CAMARA]!!.any { matches(pad0, it) } || KW_NORM[Cat.PLANO]!!.any { matches(pad0, it) }
            if (hasSubject && !technical) return Cat.PERSONAJE
        }
        val padded = " " + TextUtil.norm(fragment) + " "
        // "24mm", "35 mm" etc.
        val lens = Regex("\\b\\d{1,3}\\s?mm\\b").containsMatchIn(fragment.lowercase())
        var best: Cat? = null
        var bestScore = 0
        for (c in PRIORITY) {
            var score = KW_NORM[c]!!.count { matches(padded, it) }
            if (c == Cat.PLANO && lens) score += 1
            if (score > bestScore) { bestScore = score; best = c }
        }
        if (best != null) return best
        return if (index == 0) Cat.PERSONAJE else Cat.OTROS
    }

    /** Divide un prompt en fragmentos por comas, puntos, punto y coma, saltos de línea y barras verticales. */
    fun fragments(text: String): List<String> =
        text.split(Regex("[,;.!?\\n\\r|]+(?=\\s|$)|\\n+"))
            .map { it.trim().trim('-', '•', '*', ' ') }
            .filter { it.isNotEmpty() }

    fun split(text: String): MutableList<Part> {
        val out = mutableListOf<Part>()
        val m = NEG_MARK.find(text)
        val positive = if (m != null) text.substring(0, m.range.first) else text
        val negative = if (m != null) text.substring(m.range.last + 1) else ""
        fragments(positive).forEachIndexed { i, f -> out.add(Part(f, classify(f, i))) }
        if (negative.isNotBlank()) {
            fragments(negative).forEach { f -> out.add(Part(f, Cat.NEGATIVO)) }
        }
        return out
    }

    /** Separa varios prompts pegados juntos (separados por líneas en blanco). */
    fun splitMultiPaste(text: String): List<String> {
        val t = text.replace("\r\n", "\n").trim()
        // Varios prompts separados por líneas en blanco; si no hay líneas en blanco, uno por línea.
        val chunks = if (Regex("\n\\s*\n").containsMatchIn(t)) t.split(Regex("\n\\s*\n+")) else t.split("\n")
        return chunks.map { it.trim() }.filter { it.isNotEmpty() }
    }
}
