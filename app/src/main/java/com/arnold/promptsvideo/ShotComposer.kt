package com.arnold.promptsvideo

import kotlin.random.Random

/** Modo de generación en la pantalla Generar. */
enum class GenMode(val key: String, val label: String) {
    /** Mantiene el sujeto/acción/lugar de un prompt original y varía cámara, plano, luz compatible, estilo y ritmo. */
    TOMA_FIEL("toma_fiel", "Fiel al original"),
    /** Mezcla sujetos y lugares solo cuando son compatibles en hora del día y entorno. */
    TOMA_COHERENTE("toma_coherente", "Escena nueva coherente"),
    /** Mezcla libre de fragmentos separados por comas (modo clásico). */
    MEZCLA_LIBRE("mezcla_libre", "Mezcla libre")
}

enum class TimeOfDay { NEUTRAL, DAY, GOLDEN, NIGHT }
enum class EnvKind { NEUTRAL, INDOOR, OUTDOOR, URBAN, NATURE }

data class SceneContext(val time: TimeOfDay = TimeOfDay.NEUTRAL, val env: EnvKind = EnvKind.NEUTRAL)

/** Parte bilingüe de una toma con su contexto de hora y entorno. */
data class ShotPart(val es: String, val en: String, val ctx: SceneContext = SceneContext())

/** Componentes de una toma de video escrita. */
data class ShotSpec(
    val subject: Bi,
    val setting: Bi? = null,
    val shot: Bi? = null,
    val camera: Bi? = null,
    val lighting: Bi? = null,
    val style: Bi? = null,
    val pace: Bi? = null,
    val negative: Bi? = null
)

/** Analiza la hora del día y el entorno de un texto para evitar mezclas que choquen. */
object SceneAnalyzer {
    private val NIGHT_KW = listOf(
        "night", "midnight", "noche", "medianoche", "nocturno", "nocturna", "neon", "neón",
        "headlights", "focos encendidos", "streetlights", "farolas", "moonlit", "luna",
        "starry", "estrellas", "dark alley", "callejon oscuro", "madrugada", "after dark", "nightfall"
    )
    private val GOLDEN_KW = listOf(
        "sunset", "sunrise", "golden hour", "atardecer", "amanecer", "hora dorada",
        "dusk", "dawn", "twilight", "crepusculo", "ocaso", "alba", "blue hour", "hora azul"
    )
    private val DAY_KW = listOf(
        "morning", "daylight", "midday", "noon", "sunny", "bright day", "manana", "luz de manana",
        "de dia", "luz de dia", "mediodia", "soleado", "soleada", "afternoon", "tarde soleada"
    )

    private val INDOOR_KW = listOf(
        "indoor", "interior", "studio", "estudio", "bedroom", "habitacion", "kitchen", "cocina",
        "living room", "sala de estar", "office", "oficina", "cafe", "cafeteria", "restaurant",
        "restaurante", "library", "biblioteca", "gym", "gimnasio", "hallway", "pasillo",
        "casa", "departamento", "bar", "theater", "teatro", "museum", "museo", "classroom",
        "backdrop", "fondo blanco", "fondo de estudio", "cyclorama", "white background",
        "studio lighting", "iluminacion de estudio", "luz de estudio", "room"
    )
    private val NATURE_KW = listOf(
        "beach", "playa", "ocean", "oceano", "sea", "mar", "waves", "olas", "forest", "bosque",
        "woods", "selva", "jungle", "mountain", "montana", "montanas", "river", "rio",
        "lake", "lago", "desert", "desierto", "valley", "valle", "cliff", "acantilado",
        "meadow", "pradera", "campo", "waterfall", "cascada", "canyon", "canon",
        "park", "parque", "trees", "arboles", "garden", "jardin", "trail", "sendero", "snow", "nieve"
    )
    private val URBAN_KW = listOf(
        "city", "ciudad", "street", "calle", "alley", "callejon", "avenue", "avenida",
        "downtown", "highway", "autopista", "road", "carretera", "pavement", "pavimento",
        "sidewalk", "vereda", "acera", "buildings", "edificios", "skyscraper", "rascacielos",
        "traffic", "trafico", "cars", "autos", "crosswalk", "bridge", "puente", "rooftop", "azotea",
        "urban", "urbano", "urbana", "barrio", "esquina", "plaza"
    )
    private val OUTDOOR_KW = listOf(
        "outdoor", "exterior", "aire libre", "sky", "cielo", "clouds", "nubes",
        "rain", "lluvia", "wind", "viento", "fog", "niebla", "sun", "sol"
    )

    private fun hasAny(paddedNorm: String, kws: List<String>): Boolean =
        kws.any { paddedNorm.contains(" " + TextUtil.norm(it) + " ") }

    fun analyze(text: String): SceneContext {
        if (text.isBlank()) return SceneContext()
        val p = " " + TextUtil.norm(text) + " "
        val time = when {
            hasAny(p, NIGHT_KW) -> TimeOfDay.NIGHT
            hasAny(p, GOLDEN_KW) -> TimeOfDay.GOLDEN
            hasAny(p, DAY_KW) -> TimeOfDay.DAY
            else -> TimeOfDay.NEUTRAL
        }
        val env = when {
            hasAny(p, INDOOR_KW) -> EnvKind.INDOOR
            hasAny(p, NATURE_KW) -> EnvKind.NATURE
            hasAny(p, URBAN_KW) -> EnvKind.URBAN
            hasAny(p, OUTDOOR_KW) -> EnvKind.OUTDOOR
            else -> EnvKind.NEUTRAL
        }
        return SceneContext(time, env)
    }

    /** True si dos contextos pueden convivir en la misma toma sin contradecirse. */
    fun isCompatible(a: SceneContext, b: SceneContext): Boolean {
        if (a.time != TimeOfDay.NEUTRAL && b.time != TimeOfDay.NEUTRAL && a.time != b.time) return false
        if (a.env == EnvKind.NEUTRAL || b.env == EnvKind.NEUTRAL || a.env == b.env) return true
        // Interior choca con cualquier exterior (naturaleza, urbano o genérico)
        if (a.env == EnvKind.INDOOR || b.env == EnvKind.INDOOR) return false
        // Naturaleza (playa, bosque, montaña) choca con urbano (calle, tráfico, callejón)
        if ((a.env == EnvKind.NATURE && b.env == EnvKind.URBAN) ||
            (a.env == EnvKind.URBAN && b.env == EnvKind.NATURE)) return false
        return true
    }

    fun combine(a: SceneContext, b: SceneContext): SceneContext {
        val t = if (a.time != TimeOfDay.NEUTRAL) a.time else b.time
        val e = when {
            a.env == EnvKind.INDOOR || a.env == EnvKind.NATURE || a.env == EnvKind.URBAN -> a.env
            b.env != EnvKind.NEUTRAL -> b.env
            else -> a.env
        }
        return SceneContext(t, e)
    }
}

/** Banco pequeño sin internet de frases cinematográficas de apoyo cuando la biblioteca tiene pocos prompts. */
object ShotBank {
    val SHOTS = listOf(
        ShotPart("plano general", "wide shot"),
        ShotPart("plano medio", "medium shot"),
        ShotPart("primer plano", "close-up"),
        ShotPart("plano entero", "full shot"),
        ShotPart("encuadre a la altura de los ojos", "eye-level framing"),
        ShotPart("plano con poca profundidad de campo", "shallow depth-of-field shot"),
        ShotPart("toma con lente de 35mm", "35mm lens shot")
    )

    val CAMERAS = listOf(
        ShotPart("la cámara avanza lentamente en dolly", "the camera glides forward in a slow dolly"),
        ShotPart("la cámara hace un paneo suave", "the camera pans smoothly"),
        ShotPart("seguimiento estable de la cámara", "a steady tracking shot"),
        ShotPart("cámara en mano con movimiento sutil", "subtle handheld camera movement"),
        ShotPart("la cámara retrocede lentamente revelando el entorno", "the camera slowly pulls back to reveal the surroundings"),
        ShotPart("movimiento orbital lento alrededor de la escena", "a slow orbital camera move"),
        ShotPart("cámara fija con composición estable", "a locked-off static camera")
    )

    val LIGHTINGS = listOf(
        ShotPart("luz natural suave", "soft natural lighting", SceneContext(TimeOfDay.NEUTRAL, EnvKind.NEUTRAL)),
        ShotPart("iluminación equilibrada con sombras suaves", "balanced lighting with gentle shadows", SceneContext(TimeOfDay.NEUTRAL, EnvKind.NEUTRAL)),
        ShotPart("luz natural de día", "natural daylight", SceneContext(TimeOfDay.DAY, EnvKind.OUTDOOR)),
        ShotPart("luz de mañana clara y suave", "bright, soft morning light", SceneContext(TimeOfDay.DAY, EnvKind.NEUTRAL)),
        ShotPart("iluminación cálida de hora dorada", "warm golden-hour lighting", SceneContext(TimeOfDay.GOLDEN, EnvKind.NEUTRAL)),
        ShotPart("contraluz cálido de atardecer", "warm sunset backlighting", SceneContext(TimeOfDay.GOLDEN, EnvKind.OUTDOOR)),
        ShotPart("iluminación nocturna ambiental", "ambient night lighting", SceneContext(TimeOfDay.NIGHT, EnvKind.NEUTRAL)),
        ShotPart("luces nocturnas con reflejos suaves", "night lighting with soft reflections", SceneContext(TimeOfDay.NIGHT, EnvKind.NEUTRAL))
    )

    val STYLES = listOf(
        ShotPart("estilo cinematográfico realista", "realistic cinematic style"),
        ShotPart("estética de película en 35mm", "35mm film aesthetic"),
        ShotPart("estilo documental natural", "natural documentary style"),
        ShotPart("imagen nítida y detallada en 4K", "crisp, detailed 4K imagery"),
        ShotPart("acabado fotorrealista de cine", "photorealistic cinema look")
    )

    val PACES = listOf(
        ShotPart("ritmo lento y fluido", "slow, fluid pace"),
        ShotPart("cámara lenta sutil", "subtle slow motion"),
        ShotPart("ritmo natural y continuo", "natural, continuous pace"),
        ShotPart("ritmo sereno y pausado", "calm, unhurried pace")
    )
}

/** Redacta tomas de video escritas con sentido en español y en inglés. */
object ShotComposer {

    const val TEMPLATE_COUNT = 7

    private fun cleanRaw(s: String): String =
        s.trim().replace(Regex("\\s+"), " ").trimEnd(',', '.', ';', ':', ' ')

    private fun lowerFirst(s: String): String {
        val t = cleanRaw(s)
        if (t.isEmpty()) return t
        if (t.length >= 2 && t[0].isUpperCase() && t[1].isUpperCase()) return t
        return t.replaceFirstChar { it.lowercase() }
    }

    private fun upperFirst(s: String): String {
        val t = cleanRaw(s)
        if (t.isEmpty()) return t
        return t.replaceFirstChar { it.uppercase() }
    }

    // ---------- Normalizadores de frases en español ----------
    private fun esSetting(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(en|con|sobre|bajo|frente|entre|por|junto|alrededor|mientras)\\b").containsMatchIn(t) -> t
            Regex("^(una?\\s+)?(calle|ciudad|playa|parque|bosque|montaña|montana|estudio|habitación|habitacion|cocina|oficina|café|cafe|interior|exterior|callejón|callejon|plaza|barrio|casa)\\b").containsMatchIn(t) -> "en " + t
            else -> "con " + t
        }
    }

    private fun esShot(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(en|con|desde|a)\\b").containsMatchIn(t) -> t
            Regex("^(lente|poca profundidad|profundidad de campo|gran angular)\\b").containsMatchIn(t) -> "con " + t
            else -> "en " + t
        }
    }

    private fun esCameraClause(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(la cámara|la camara|el dron)\\b").containsMatchIn(t) -> upperFirst(t)
            Regex("^(cámara|camara)\\b").containsMatchIn(t) -> "Se graba con " + t
            Regex("^(seguimiento|movimiento|paneo|dolly|acercamiento|alejamiento|travelling|traveling|plano)\\b").containsMatchIn(t) ->
                "La cámara realiza un " + t
            Regex("^toma\\b").containsMatchIn(t) -> "La cámara realiza una " + t
            else -> "La cámara acompaña con " + t
        }
    }

    private fun esCameraWith(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(con|mientras)\\b").containsMatchIn(t) -> t
            Regex("^(la cámara|la camara|el dron)\\b").containsMatchIn(t) -> "mientras " + t
            else -> "con " + t
        }
    }

    private fun esLighting(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(bajo|con|en)\\b").containsMatchIn(t) -> t
            else -> "bajo " + t
        }
    }

    private fun esStyle(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(4k|8k)$", RegexOption.IGNORE_CASE).matches(t) -> "en calidad " + t.uppercase()
            Regex("^(muy detallado|alto detalle|detallado|nítido|nitido)\\b").containsMatchIn(t) -> "con " + t.replaceFirst("muy detallado", "alto nivel de detalle")
            Regex("^(con|en|de)\\b").containsMatchIn(t) -> t
            Regex("^(estilo|estética|estetica|acabado|imagen|aspecto|calidad|textura)\\b").containsMatchIn(t) -> "con " + t
            else -> "con estilo " + t
        }
    }

    private fun esPace(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(a|en|con)\\b").containsMatchIn(t) -> t
            Regex("^(cámara lenta|camara lenta|time-lapse|timelapse)\\b").containsMatchIn(t) -> "en " + t
            Regex("^(ritmo|velocidad|duración|duracion)\\b").containsMatchIn(t) -> "con " + t
            else -> "a ritmo " + t
        }
    }

    // ---------- Normalizadores de frases en inglés ----------
    private fun enArticle(t: String): String {
        if (Regex("^(a|an|the|subtle|steady|handheld|natural|soft|warm|bright|ambient|balanced|crisp|realistic|cinematic|photorealistic)\\b").containsMatchIn(t)) return t
        val vowel = t.firstOrNull()?.lowercaseChar() in listOf('a', 'e', 'i', 'o', 'u')
        return (if (vowel) "an " else "a ") + t
    }

    private fun enSetting(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(in|on|at|with|under|by|near|amid|through|along|against|while)\\b").containsMatchIn(t) -> t
            Regex("^(a\\s+|an\\s+|the\\s+)?(city street|street|beach|road|avenue|bridge|rooftop)\\b").containsMatchIn(t) -> "on " + t
            Regex("^(a\\s+|an\\s+|the\\s+)?(city|park|forest|studio|room|kitchen|office|cafe|alley|downtown|interior)\\b").containsMatchIn(t) -> "in " + t
            else -> "with " + t
        }
    }

    private fun enShot(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(in|from|with|at|on)\\b").containsMatchIn(t) -> t
            Regex("^(aerial|bird|overhead|top|high angle|low angle)\\b").containsMatchIn(t) -> "from " + enArticle(t)
            Regex("^(eye-level|eye level)\\b").containsMatchIn(t) -> "at " + t
            Regex("^(shallow|depth of field|\\d+mm|anamorphic)\\b").containsMatchIn(t) -> "with " + enArticle(t)
            else -> "in " + enArticle(t)
        }
    }

    private fun enCameraClause(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^the camera\\b").containsMatchIn(t) -> upperFirst(t)
            Regex("^camera\\s+(pans|moves|follows|orbits|glides|tracks|pulls|pushes|tilts|slowly)\\b").containsMatchIn(t) ->
                "The " + t
            Regex("^(a|an|the)\\b").containsMatchIn(t) -> "Filmed with " + t
            t.contains("camera") -> "Filmed with " + t
            else -> "The camera moves with " + enArticle(t)
        }
    }

    private fun enCameraWith(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(with|as|while)\\b").containsMatchIn(t) -> t
            Regex("^the camera\\b").containsMatchIn(t) -> "as " + t
            Regex("^camera\\s+(pans|moves|follows|orbits|glides|tracks|pulls|pushes|tilts|slowly)\\b").containsMatchIn(t) ->
                "as the " + t
            else -> "with " + enArticle(t)
        }
    }

    private fun enLighting(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(under|in|with|lit by|bathed in)\\b").containsMatchIn(t) -> t
            else -> "under " + t
        }
    }

    private fun enStyle(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(4k|8k)$", RegexOption.IGNORE_CASE).matches(t) -> "in crisp " + t.uppercase() + " detail"
            Regex("^(highly detailed|high detail|detailed|sharp focus|sharp)\\b").containsMatchIn(t) -> "with rich detail"
            Regex("^(in|with)\\b").containsMatchIn(t) -> t
            Regex("^(realistic|natural|35mm|photorealistic|documentary|crisp)\\b").containsMatchIn(t) ->
                if (t.contains("style") || t.contains("aesthetic") || t.contains("look") || t.contains("imagery")) "with a " + t else "with a " + t + " look"
            t.contains("style") || t.contains("look") || t.contains("aesthetic") || t.contains("imagery") -> "with " + enArticle(t)
            else -> "with a " + t + " look"
        }
    }

    private fun enPace(s: String): String {
        val t = lowerFirst(s)
        if (t.isEmpty()) return ""
        return when {
            Regex("^(in|at|with)\\b").containsMatchIn(t) -> t
            Regex("^(slow motion|subtle slow motion|time-lapse|timelapse)\\b").containsMatchIn(t) -> "in " + t
            Regex("^(natural|slow|fast|calm)\\b").containsMatchIn(t) -> "at a " + t + (if (t.contains("pace") || t.contains("rhythm") || t.contains("take")) "" else " pace")
            else -> "at " + enArticle(t)
        }
    }

    // ---------- Limpieza gramatical final ----------
    fun polish(raw: String, lang: String): String {
        var s = raw.replace(Regex("\\s+"), " ").trim()
        if (s.isEmpty()) return ""
        // Quita preposiciones/palabras repetidas seguidas (ej. "en en", "con con", "plano plano", "in in", "with with")
        s = s.replace(Regex("(?i)\\b(en|con|de|el|la|un|una|a|in|on|with|the|an|plano|camera|cámara|camara|style|estilo|ritmo|pace|toma|shot)\\s+\\1\\b"), "$1")
        if (lang == "es") {
            s = s.replace(Regex("(?i)\\bde el\\b"), "del")
            s = s.replace(Regex("(?i)\\ba el\\b"), "al")
            s = s.replace(Regex("(?i)\\bun un\\b"), "un")
            s = s.replace(Regex("(?i)\\buna una\\b"), "una")
            s = s.replace(Regex("(?i)\\bcon estilo estilo\\b"), "con estilo")
            s = s.replace(Regex("(?i)\\bcon ritmo ritmo\\b"), "con ritmo")
            s = s.replace(Regex("(?i)\\ben plano plano\\b"), "en plano")
            s = s.replace(Regex("(?i)\\bun toma\\b"), "una toma")
        } else {
            s = s.replace(Regex("(?i)\\ba an\\b"), "an")
            s = s.replace(Regex("(?i)\\ban a\\b"), "a")
            s = s.replace(Regex("(?i)\\bwith a a\\b"), "with a")
            s = s.replace(Regex("(?i)\\bin a a\\b"), "in a")
            s = s.replace(Regex("(?i)\\bwith a an\\b"), "with an")
            s = s.replace(Regex("(?i)\\bin a an\\b"), "in an")
        }
        // Limpieza de puntuación
        s = s.replace(Regex("\\s+([,.;:])"), "$1")
        s = s.replace(Regex(",\\s*,"), ",")
        s = s.replace(Regex("\\.\\s*\\."), ".")
        s = s.replace(Regex(",\\s*\\."), ".")
        s = s.replace(Regex("\\.\\s*,"), ".")
        s = s.replace(Regex(":\\s*,"), ":")
        s = s.replace(Regex("\\s+"), " ").trim().trimEnd(',', ';', ':')
        // Mayúscula al inicio de cada oración
        s = s.replaceFirstChar { it.uppercase() }
        s = Regex("([.!?]\\s+)([a-záéíóúñ])").replace(s) { m -> m.groupValues[1] + m.groupValues[2].uppercase() }
        if (!s.endsWith(".") && !s.endsWith("!") && !s.endsWith("?")) s += "."
        return s
    }

    private fun joinNonEmpty(sep: String, vararg parts: String): String =
        parts.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(sep)

    private fun composeEs(spec: ShotSpec, templateIdx: Int): String {
        val subj = lowerFirst(spec.subject.es)
        val set = spec.setting?.es?.let { esSetting(it) } ?: ""
        val scene = joinNonEmpty(", ", subj, set)
        val shot = spec.shot?.es?.let { esShot(it) } ?: ""
        val camC = spec.camera?.es?.let { esCameraClause(it) } ?: ""
        val camW = spec.camera?.es?.let { esCameraWith(it) } ?: ""
        val light = spec.lighting?.es?.let { esLighting(it) } ?: ""
        val style = spec.style?.es?.let { esStyle(it) } ?: ""
        val pace = spec.pace?.es?.let { esPace(it) } ?: ""

        val tail = joinNonEmpty(", ", light, style, pace)
        val text = when (Math.floorMod(templateIdx, TEMPLATE_COUNT)) {
            0 -> {
                val s1 = if (shot.isNotEmpty()) "Toma de video " + shot + ": " + scene + "." else "Toma de video: " + scene + "."
                val s2 = joinNonEmpty(", ", camC, light)
                val s3 = joinNonEmpty(", ", style, pace)
                joinNonEmpty(" ", s1, if (s2.isNotEmpty()) s2 + "." else "", if (s3.isNotEmpty()) upperFirst(s3) + "." else "")
            }
            1 -> {
                val s1 = "La escena abre con " + scene + "."
                val s2 = joinNonEmpty(" ", "Se graba", shot, camW)
                val s3 = tail
                joinNonEmpty(" ", s1, if (shot.isNotEmpty() || camW.isNotEmpty()) s2 + "." else "", if (s3.isNotEmpty()) upperFirst(s3) + "." else "")
            }
            2 -> {
                val s1 = if (light.isNotEmpty()) upperFirst(light) + ", " + scene + "." else upperFirst(scene) + "."
                val s2 = joinNonEmpty(" ", if (shot.isNotEmpty()) "Encuadre " + shot else "La toma avanza", camW)
                val s3 = joinNonEmpty(", ", style, pace)
                joinNonEmpty(" ", s1, if (shot.isNotEmpty() || camW.isNotEmpty()) s2 + "." else "", if (s3.isNotEmpty()) upperFirst(s3) + "." else "")
            }
            3 -> {
                val s1 = joinNonEmpty(" ", "Plano secuencia", shot, "mostrando " + scene) + "."
                val s2 = joinNonEmpty(", ", camC, tail)
                joinNonEmpty(" ", s1, if (s2.isNotEmpty()) s2 + "." else "")
            }
            4 -> {
                val s1 = upperFirst(scene) + "."
                val s2 = if (shot.isNotEmpty() || camW.isNotEmpty()) joinNonEmpty(" ", "La toma se filma", shot, camW) + "." else ""
                val s3 = if (tail.isNotEmpty()) upperFirst(tail) + "." else ""
                joinNonEmpty(" ", s1, s2, s3)
            }
            5 -> {
                val s1 = joinNonEmpty(" ", "La toma comienza", shot, "sobre " + scene) + "."
                val s2 = if (camC.isNotEmpty()) camC + "." else ""
                val s3 = if (tail.isNotEmpty()) "Ambiente " + tail + "." else ""
                joinNonEmpty(" ", s1, s2, s3)
            }
            else -> {
                val lead = joinNonEmpty(" y ", shot, pace)
                val s1 = if (lead.isNotEmpty()) upperFirst(lead) + ", " + scene + "." else upperFirst(scene) + "."
                val s2 = joinNonEmpty(", ", camC, light, style)
                joinNonEmpty(" ", s1, if (s2.isNotEmpty()) s2 + "." else "")
            }
        }
        return polish(text, "es")
    }

    private fun composeEn(spec: ShotSpec, templateIdx: Int): String {
        val subj = lowerFirst(spec.subject.en)
        val set = spec.setting?.en?.let { enSetting(it) } ?: ""
        val scene = joinNonEmpty(", ", subj, set)
        val shot = spec.shot?.en?.let { enShot(it) } ?: ""
        val camC = spec.camera?.en?.let { enCameraClause(it) } ?: ""
        val camW = spec.camera?.en?.let { enCameraWith(it) } ?: ""
        val light = spec.lighting?.en?.let { enLighting(it) } ?: ""
        val style = spec.style?.en?.let { enStyle(it) } ?: ""
        val pace = spec.pace?.en?.let { enPace(it) } ?: ""

        val tail = joinNonEmpty(", ", light, style, pace)
        val text = when (Math.floorMod(templateIdx, TEMPLATE_COUNT)) {
            0 -> {
                val s1 = if (shot.isNotEmpty()) "Video shot " + shot + ": " + scene + "." else "Video shot: " + scene + "."
                val s2 = joinNonEmpty(", ", camC, light)
                val s3 = joinNonEmpty(", ", style, pace)
                joinNonEmpty(" ", s1, if (s2.isNotEmpty()) s2 + "." else "", if (s3.isNotEmpty()) upperFirst(s3) + "." else "")
            }
            1 -> {
                val s1 = "The scene opens on " + scene + "."
                val s2 = joinNonEmpty(" ", "Captured", shot, camW)
                val s3 = tail
                joinNonEmpty(" ", s1, if (shot.isNotEmpty() || camW.isNotEmpty()) s2 + "." else "", if (s3.isNotEmpty()) upperFirst(s3) + "." else "")
            }
            2 -> {
                val s1 = if (light.isNotEmpty()) upperFirst(light) + ", " + scene + "." else upperFirst(scene) + "."
                val s2 = joinNonEmpty(" ", if (shot.isNotEmpty()) "Framed " + shot else "The shot unfolds", camW)
                val s3 = joinNonEmpty(", ", style, pace)
                joinNonEmpty(" ", s1, if (shot.isNotEmpty() || camW.isNotEmpty()) s2 + "." else "", if (s3.isNotEmpty()) upperFirst(s3) + "." else "")
            }
            3 -> {
                val s1 = joinNonEmpty(" ", "A continuous take", shot, "showing " + scene) + "."
                val s2 = joinNonEmpty(", ", camC, tail)
                joinNonEmpty(" ", s1, if (s2.isNotEmpty()) s2 + "." else "")
            }
            4 -> {
                val s1 = upperFirst(scene) + "."
                val s2 = if (shot.isNotEmpty() || camW.isNotEmpty()) joinNonEmpty(" ", "The shot is filmed", shot, camW) + "." else ""
                val s3 = if (tail.isNotEmpty()) upperFirst(tail) + "." else ""
                joinNonEmpty(" ", s1, s2, s3)
            }
            5 -> {
                val s1 = joinNonEmpty(" ", "The shot begins", shot, "on " + scene) + "."
                val s2 = if (camC.isNotEmpty()) camC + "." else ""
                val s3 = if (tail.isNotEmpty()) "Set " + tail + "." else ""
                joinNonEmpty(" ", s1, s2, s3)
            }
            else -> {
                val lead = joinNonEmpty(" and ", shot, pace)
                val s1 = if (lead.isNotEmpty()) upperFirst(lead) + ", " + scene + "." else upperFirst(scene) + "."
                val s2 = joinNonEmpty(", ", camC, light, style)
                joinNonEmpty(" ", s1, if (s2.isNotEmpty()) s2 + "." else "")
            }
        }
        return polish(text, "en")
    }

    fun compose(spec: ShotSpec, templateIdx: Int): Bi = Bi(composeEs(spec, templateIdx), composeEn(spec, templateIdx))

    /** Extrae partes bilingües de un prompt (usa textEs y textEn si ambos existen, si no traduce con el glosario). */
    fun extractParts(p: Prompt): Map<Cat, List<ShotPart>> {
        val hasBoth = p.textEs.isNotBlank() && p.textEn.isNotBlank()
        val partsEs = if (hasBoth) Splitter.split(p.textEs) else emptyList()
        val partsEn = if (hasBoth) Splitter.split(p.textEn) else emptyList()
        val res = LinkedHashMap<Cat, MutableList<ShotPart>>()
        for (c in Cat.entries) res[c] = mutableListOf()

        if (hasBoth && partsEs.isNotEmpty() && partsEn.isNotEmpty()) {
            for (c in Cat.entries) {
                val esList = partsEs.filter { it.cat == c }.map { it.text.trim() }.filter { it.isNotEmpty() }
                val enList = partsEn.filter { it.cat == c }.map { it.text.trim() }.filter { it.isNotEmpty() }
                val n = maxOf(esList.size, enList.size)
                for (i in 0 until n) {
                    val es = esList.getOrNull(i) ?: Glossary.to("es", enList[i])
                    val en = enList.getOrNull(i) ?: Glossary.to("en", esList[i])
                    res[c]!!.add(ShotPart(es, en, SceneAnalyzer.analyze(es + " " + en)))
                }
            }
            return res
        }

        val src = if (p.parts.isNotEmpty()) p.parts else Splitter.split(p.text)
        for (part in src) {
            val t = part.text.trim()
            if (t.isEmpty()) continue
            val es = Glossary.to("es", t)
            val en = Glossary.to("en", t)
            res[part.cat]!!.add(ShotPart(es, en, SceneAnalyzer.analyze(es + " " + en)))
        }
        return res
    }

    /** Arma el pool bilingüe de partes de una lista de prompts, sin duplicados. */
    fun bilingualPool(prompts: List<Prompt>, tags: Set<String> = emptySet(), all: Boolean = false): Map<Cat, List<ShotPart>> {
        val res = LinkedHashMap<Cat, MutableList<ShotPart>>()
        val seen = HashMap<Cat, MutableSet<String>>()
        for (c in Cat.entries) { res[c] = mutableListOf(); seen[c] = mutableSetOf() }
        for (p in prompts) {
            if (!Generator.promptMatchesTags(p, tags, all)) continue
            if (tags.isEmpty() && p.isTemplate()) continue
            val ep = extractParts(p)
            for (c in Cat.entries) {
                for (sp in ep[c]!!) {
                    val k = TextUtil.key(sp.en + "|" + sp.es)
                    if (k.isNotEmpty() && seen[c]!!.add(k)) res[c]!!.add(sp)
                }
            }
        }
        return res
    }

    private fun pickBi(
        rule: CatRule,
        candidates: List<ShotPart>,
        fallback: List<ShotPart>,
        ctx: SceneContext,
        rnd: Random
    ): ShotPart? {
        if (rule.mode == Mode.EXCLUIR) return null
        if (rule.mode == Mode.FIJO && !rule.fixed.isNullOrBlank()) {
            val f = rule.fixed!!.trim()
            val match = candidates.firstOrNull { TextUtil.key(it.es) == TextUtil.key(f) || TextUtil.key(it.en) == TextUtil.key(f) }
            if (match != null) return match
            val es = Glossary.to("es", f); val en = Glossary.to("en", f)
            return ShotPart(es, en, SceneAnalyzer.analyze(es + " " + en))
        }
        val compat = candidates.filter { SceneAnalyzer.isCompatible(ctx, it.ctx) }
        val fbCompat = fallback.filter { SceneAnalyzer.isCompatible(ctx, it.ctx) }
        val merged = LinkedHashMap<String, ShotPart>()
        compat.forEach { merged[TextUtil.key(it.en)] = it }
        if (merged.size < 4) fbCompat.forEach { merged.putIfAbsent(TextUtil.key(it.en), it) }
        val list = merged.values.toList()
        return if (list.isEmpty()) null else list[rnd.nextInt(list.size)]
    }

    /** Genera tomas de video escritas coherentes (TOMA_FIEL o TOMA_COHERENTE). */
    fun generateShots(data: AppData, opts: GenOptions, rnd: Random = Random.Default): List<GenItem> {
        val eligible = data.prompts.filter { p ->
            Generator.promptMatchesTags(p, opts.tags, opts.matchAllTags) && (opts.tags.isNotEmpty() || !p.isTemplate())
        }
        if (eligible.isEmpty()) return emptyList()

        val fixedAnchor = opts.basePromptId?.let { id -> eligible.firstOrNull { it.id == id } ?: data.prompts.firstOrNull { it.id == id } }
        val pools = bilingualPool(data.prompts, opts.tags, opts.matchAllTags)
        val existing = HashSet<String>()
        data.prompts.forEach {
            existing.add(TextUtil.normalizePrompt(it.text))
            if (it.textEs.isNotBlank()) existing.add(TextUtil.normalizePrompt(it.textEs))
            if (it.textEn.isNotBlank()) existing.add(TextUtil.normalizePrompt(it.textEn))
        }
        data.history.forEach {
            existing.add(TextUtil.normalizePrompt(it.text) + "|" + TextUtil.normalizePrompt(it.negative))
        }

        val out = mutableListOf<GenItem>()
        val batch = HashSet<String>()
        val n = opts.count.coerceIn(1, 20)
        var attempts = 0
        val maxAttempts = n * 80 + 80
        val tplStart = rnd.nextInt(TEMPLATE_COUNT)

        while (out.size < n && attempts < maxAttempts) {
            attempts++
            val anchor = fixedAnchor ?: eligible[rnd.nextInt(eligible.size)]
            val anchorParts = extractParts(anchor)
            val anchorCtx = SceneAnalyzer.analyze(anchor.textEs + " " + anchor.textEn + " " + anchor.text)

            val subjRule = opts.rules[Cat.PERSONAJE] ?: CatRule()
            val actRule = opts.rules[Cat.ACCION] ?: CatRule()
            val placeRule = opts.rules[Cat.LUGAR] ?: CatRule()

            val anchorSubj = anchorParts[Cat.PERSONAJE]!!.firstOrNull()
                ?: anchorParts[Cat.ACCION]!!.firstOrNull()
                ?: anchorParts[Cat.LUGAR]!!.firstOrNull()
                ?: anchorParts[Cat.OTROS]!!.firstOrNull()
                ?: ShotPart(anchor.textOf("es"), anchor.textOf("en"), anchorCtx)

            var curCtx = anchorCtx

            val chosenSubj: ShotPart = if (opts.genMode == GenMode.TOMA_FIEL) {
                if (subjRule.mode == Mode.FIJO && !subjRule.fixed.isNullOrBlank()) {
                    pickBi(subjRule, pools[Cat.PERSONAJE]!!, emptyList(), curCtx, rnd) ?: anchorSubj
                } else anchorSubj
            } else {
                val compatSubjs = pools[Cat.PERSONAJE]!!.filter { SceneAnalyzer.isCompatible(curCtx, it.ctx) }
                if (subjRule.mode == Mode.FIJO && !subjRule.fixed.isNullOrBlank()) {
                    pickBi(subjRule, compatSubjs, emptyList(), curCtx, rnd) ?: anchorSubj
                } else if (compatSubjs.isNotEmpty() && (fixedAnchor == null || rnd.nextBoolean())) {
                    compatSubjs[rnd.nextInt(compatSubjs.size)]
                } else anchorSubj
            }
            curCtx = SceneAnalyzer.combine(curCtx, chosenSubj.ctx)

            val extraAction: ShotPart? = if (actRule.mode == Mode.EXCLUIR) null else if (opts.genMode == GenMode.TOMA_FIEL) {
                anchorParts[Cat.ACCION]!!.firstOrNull { TextUtil.key(it.en) != TextUtil.key(chosenSubj.en) }
            } else {
                val acts = pools[Cat.ACCION]!!.filter { SceneAnalyzer.isCompatible(curCtx, it.ctx) && TextUtil.key(it.en) != TextUtil.key(chosenSubj.en) }
                if (acts.isNotEmpty() && rnd.nextBoolean()) acts[rnd.nextInt(acts.size)]
                else anchorParts[Cat.ACCION]!!.firstOrNull { TextUtil.key(it.en) != TextUtil.key(chosenSubj.en) }
            }
            if (extraAction != null) curCtx = SceneAnalyzer.combine(curCtx, extraAction.ctx)

            val fullSubject = if (extraAction != null) {
                Bi(cleanRaw(chosenSubj.es) + ", " + lowerFirst(extraAction.es), cleanRaw(chosenSubj.en) + ", " + lowerFirst(extraAction.en))
            } else Bi(chosenSubj.es, chosenSubj.en)

            val chosenPlace: ShotPart? = if (placeRule.mode == Mode.EXCLUIR) null else if (opts.genMode == GenMode.TOMA_FIEL) {
                if (placeRule.mode == Mode.FIJO && !placeRule.fixed.isNullOrBlank()) {
                    pickBi(placeRule, pools[Cat.LUGAR]!!, emptyList(), curCtx, rnd)
                } else anchorParts[Cat.LUGAR]!!.firstOrNull { TextUtil.key(it.en) != TextUtil.key(chosenSubj.en) }
            } else {
                val places = pools[Cat.LUGAR]!!.filter { SceneAnalyzer.isCompatible(curCtx, it.ctx) && TextUtil.key(it.en) != TextUtil.key(chosenSubj.en) }
                if (placeRule.mode == Mode.FIJO && !placeRule.fixed.isNullOrBlank()) {
                    pickBi(placeRule, places, emptyList(), curCtx, rnd)
                } else if (places.isNotEmpty()) places[rnd.nextInt(places.size)]
                else anchorParts[Cat.LUGAR]!!.firstOrNull { TextUtil.key(it.en) != TextUtil.key(chosenSubj.en) }
            }
            if (chosenPlace != null) curCtx = SceneAnalyzer.combine(curCtx, chosenPlace.ctx)

            val shot = pickBi(opts.rules[Cat.PLANO] ?: CatRule(), pools[Cat.PLANO]!!, ShotBank.SHOTS, curCtx, rnd)
            val subjNorm = " " + TextUtil.norm(fullSubject.es + " " + fullSubject.en) + " "
            val foreignNouns = listOf("perro", "dog", "gato", "cat", "auto", "autos", "car", "cars", "chef", "corredor", "runner")
            val camPool = pools[Cat.CAMARA]!!.filter { cp ->
                val cn = " " + TextUtil.norm(cp.es + " " + cp.en) + " "
                foreignNouns.none { fn -> cn.contains(" " + fn + " ") && !subjNorm.contains(" " + fn + " ") }
            }
            val cam = pickBi(opts.rules[Cat.CAMARA] ?: CatRule(), camPool, ShotBank.CAMERAS, curCtx, rnd)
            val light = pickBi(opts.rules[Cat.LUZ] ?: CatRule(), pools[Cat.LUZ]!!, ShotBank.LIGHTINGS, curCtx, rnd)
            val style = pickBi(opts.rules[Cat.ESTILO] ?: CatRule(), pools[Cat.ESTILO]!!, ShotBank.STYLES, curCtx, rnd)
            val pace = pickBi(opts.rules[Cat.RITMO] ?: CatRule(), pools[Cat.RITMO]!!, ShotBank.PACES, curCtx, rnd)

            val negRule = opts.rules[Cat.NEGATIVO] ?: CatRule()
            val negParts = when (negRule.mode) {
                Mode.EXCLUIR -> emptyList()
                Mode.FIJO -> if (!negRule.fixed.isNullOrBlank()) listOf(ShotPart(Glossary.to("es", negRule.fixed!!), Glossary.to("en", negRule.fixed!!))) else anchorParts[Cat.NEGATIVO]!!
                Mode.ALEATORIO -> anchorParts[Cat.NEGATIVO]!!
            }
            val negBi = if (negParts.isEmpty()) null else Bi(
                negParts.map { it.es.trim().trimEnd(',', '.') }.distinctBy { TextUtil.norm(it) }.joinToString(", "),
                negParts.map { it.en.trim().trimEnd(',', '.') }.distinctBy { TextUtil.norm(it) }.joinToString(", ")
            )

            val spec = ShotSpec(
                subject = fullSubject,
                setting = chosenPlace?.let { Bi(it.es, it.en) },
                shot = shot?.let { Bi(it.es, it.en) },
                camera = cam?.let { Bi(it.es, it.en) },
                lighting = light?.let { Bi(it.es, it.en) },
                style = style?.let { Bi(it.es, it.en) },
                pace = pace?.let { Bi(it.es, it.en) },
                negative = negBi
            )

            val tplIdx = (tplStart + out.size + (attempts / 4)) % TEMPLATE_COUNT
            val bi = compose(spec, tplIdx)
            val item = GenItem(
                text = bi.es,
                negative = negBi?.es ?: "",
                textEs = bi.es,
                textEn = bi.en,
                negEs = negBi?.es ?: "",
                negEn = negBi?.en ?: ""
            )
            val sig = TextUtil.normalizePrompt(item.textEs) + "|" + TextUtil.normalizePrompt(item.textEn)
            if (sig in batch) continue
            if (TextUtil.normalizePrompt(item.textEs) in existing || TextUtil.normalizePrompt(item.textEn) in existing) continue
            batch.add(sig)
            out.add(item)
        }
        return out
    }
}
