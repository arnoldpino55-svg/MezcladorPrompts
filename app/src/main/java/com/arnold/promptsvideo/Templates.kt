package com.arnold.promptsvideo

import org.json.JSONObject

data class TplPrompt(
    val id: String,
    val cat: String,
    val order: Int,
    val title: String,
    val meta: String,
    val why: String,
    val text: String,
    val neg: String
) {
    /** Texto completo para copiar: el prompt y, si trae, su negativo. */
    fun fullText(): String = if (neg.isBlank()) text else text + "\n\nNegative prompt: " + neg
}

class TplCatalog(val categories: List<Pair<String, String>>, val prompts: List<TplPrompt>) {
    fun label(cat: String) = categories.firstOrNull { it.first == cat }?.second ?: cat
    fun byId(id: String) = prompts.firstOrNull { it.id == id }

    companion object {
        fun parse(json: String): TplCatalog {
            val root = JSONObject(json)
            val cats = mutableListOf<Pair<String, String>>()
            val ca = root.getJSONArray("categories")
            for (i in 0 until ca.length()) { val o = ca.getJSONObject(i); cats.add(o.getString("key") to o.getString("label")) }
            val list = mutableListOf<TplPrompt>()
            val pa = root.getJSONArray("prompts")
            for (i in 0 until pa.length()) {
                val o = pa.getJSONObject(i)
                list.add(TplPrompt(o.getString("id"), o.getString("cat"), o.optInt("order", i), o.getString("title"),
                    o.optString("meta"), o.optString("why"), o.getString("text"), o.optString("neg")))
            }
            return TplCatalog(cats, list)
        }
    }
}

/** Constructor de prompts de plantilla sin IA: arma el prompt con bloques textuales de los prompts de los documentos. */
object TemplateBuilder {

    data class TType(
        val key: String, val label: String, val baseId: String,
        /** Bloque SHEET SPEC de Claude para este tipo (vacío si no hay). */
        val spec: String,
        val formats: List<Pair<String, String>>,
        val panels: List<Pair<String, String>>,
        val defaultBody: Boolean, val defaultClothing: Boolean
    )

    data class Options(
        var type: String = "rostro",
        var format: Int = 0,
        var panels: Int = 0,
        var whiteBg: Boolean = true,
        var noText: Boolean = true,
        var identity: Boolean = true,
        var body: Boolean = false,
        var clothing: Boolean = false,
        var negative: Boolean = true
    )

    const val WHITE_BG = "Pure white seamless studio background #FFFFFF in every panel, soft even diffused lighting, no harsh shadows."
    const val NO_TEXT = "No text, labels, numbers, logos or watermarks anywhere."

    // Bloques de bloqueo, copiados literalmente de los prompts de los documentos.
    const val ID_FACE = "IDENTITY LOCK - FACE (highest priority): reproduce the face exactly as in the frames, change almost nothing. Same face shape, jawline, cheekbones, forehead and chin; same eyes (shape, size, spacing, color, eyelids); same eyebrows (shape, thickness, color); same nose (bridge, tip, nostrils); same lips (shape, fullness, color); same ears; same skin tone and undertone; same freckles, moles, scars, marks, wrinkles and natural texture; same hairline, hairstyle, hair length, hair color and parting. Same age and the same makeup level as in the frames. Keep the visible clothing at the neckline, jewelry and accessories identical to the frames. Do not create a new person or a lookalike."
    const val ID_BODY_SHEET = "IDENTITY LOCK - FACE: same face exactly as in the frames (face shape, eyes, eyebrows, nose, lips, skin tone, marks), same hairstyle, hair length and hair color."
    const val ID_CLAUDE = "IDENTITY: The exact same person, not a lookalike. Match face shape, jawline, eyes, eyebrows, nose, lips, ears, skin tone and texture (pores, moles, marks), hairline, hairstyle, hair color and length, apparent age, makeup level. Do not beautify, smooth, symmetrize, age or de-age."
    const val ID_EXPR = "IDENTITY LOCK: the face must stay exactly the same person from the frames in every panel; only the expression changes. The bone structure, face shape, jawline, cheekbones, eyes (shape, size, spacing, color), eyebrows, nose, lips, ears, skin tone and undertone, freckles, moles, marks, natural texture, hairline, hairstyle, hair length and color, age and makeup level stay unchanged. Keep the visible clothing at the neckline, jewelry and accessories identical to the frames. Do not beautify, smooth, retouch, age or de-age."
    const val ID_EDIT = "IDENTITY LOCK: the person in every panel must be the exact same person from the video, not a similar one. Copy 100% of face shape, jawline, cheekbones, eyes, eyebrows, nose, lips, skin tone and texture, marks, hairline and hairstyle."

    const val BODY_TURN = "BODY LOCK: same body and silhouette exactly as in the frames: height, proportions, build, weight, shoulder width, waist, hips, limb length and posture. Do not slim, do not add muscle, do not reshape, do not idealize. The back view must match the front and side views."
    const val BODY_V02 = "IDENTITY LOCK - BODY: same body and silhouette exactly as in the photos: same height, proportions, build, weight, shoulder width, waist, hips, curves, limb length and posture. Do not slim, do not add muscle, do not reshape, do not idealize."
    const val BODY_CLAUDE = "BODY: Same height-to-width proportions, build, shoulders, waist, hips, limb length, posture. Do not slim, add muscle or idealize."
    const val BODY_EDIT = "BODY LOCK: same body and silhouette: height, build, weight, proportions and posture. Do not slim, reshape or idealize."

    const val CLOTH_TURN = "CLOTHING LOCK: the outfit must be exactly the one worn in the frames: same garments, colors, prints and patterns, fabric, fit and length, details (buttons, seams, stitching, logos), shoes, jewelry and accessories, identical in every panel. Do not invent, remove, swap or redesign any piece. If a part of the outfit is not visible (for example the back), continue it in the plainest, most consistent way with what is visible; do not add new details, logos or patterns."
    const val CLOTH_V02 = "IDENTITY LOCK - CLOTHING: the outfit must be identical to the photos: same garments, same colors, same prints and patterns, same fabric, same fit and length, same details (buttons, seams, logos, rips), same shoes, same jewelry and accessories. Do not invent, remove, swap or redesign any piece of clothing. If a part of the outfit is not visible in the photos, continue it in the most consistent way with what is visible."
    const val CLOTH_CLAUDE = "OUTFIT: Same garments, colors, prints, fabric, fit, length, shoes, jewelry and accessories, identical in every panel. Do not add, remove or redesign anything. For parts not visible in the references (e.g. the back), continue the design in the plainest, most conservative way; do not add new details, logos or patterns."
    const val CLOTH_EDIT = "CLOTHING LOCK: keep the exact outfit worn in the video: same garments, colors, materials, prints, fit, length, accessories and shoes, identical in every panel. Do not invent, add, remove or redesign anything."

    // Bloques SHEET SPEC de Claude (OI-3), literales.
    const val SPEC_ROSTRO = "Landscape 4:3, 4x3 grid, 12 panels, head and shoulders, head fills ~80% of each panel, 85mm look. 1 front neutral · 2 front soft closed smile · 3 three-quarter facing image-left · 4 three-quarter facing image-right · 5 true profile facing image-left · 6 true profile facing image-right · 7 chin slightly up · 8 chin slightly down · 9 small head tilt · 10 three-quarter left soft smile · 11 three-quarter right soft smile · 12 open natural smile with teeth."
    const val SPEC_CUERPO = "Vertical 9:16, 2 columns x 3 rows, 6 panels, full body head to toe, same neutral standing pose, arms slightly away from torso, hands relaxed and empty, 50mm look. 1 front · 2 three-quarter facing image-left · 3 full side facing image-left · 4 full back · 5 three-quarter facing image-right · 6 full side facing image-right."
    const val SPEC_360 = "Landscape 4:2, 4x2 grid, 8 panels, full body, identical neutral standing pose. Rotation steps of 45°: front, 45°, 90°, 135°, back (180°), 225°, 270°, 315°."
    const val SPEC_COMBINADA = "Landscape 4:3, 4x3 grid. Rows 1–2: 8 full-body panels (front, three-quarter left, left side, back, right side, three-quarter right, relaxed pose, walking). Row 3: 4 head-and-shoulders close-ups (front neutral, three-quarter left, three-quarter right, front smile)."
    const val SPEC_EXPR = "Landscape 4:3, 4x3 grid, 12 panels, front view, identical head-and-shoulders framing and eye line, only the expression changes: neutral · soft smile · big smile with teeth · laughing · surprise · thoughtful · serious · sad · angry · curious · confident · relaxed with eyes closed."

    private const val F43 = "landscape 4:3 (high resolution, e.g. 2304x1728)"
    private const val F916 = "VERTICAL 9:16 (1080x1920 or higher)"
    private const val F916B = "VERTICAL 9:16 FULL HD (1080x1920)"
    private const val F169 = "horizontal 16:9 (3840x2160)"
    private const val F43B = "landscape 4:3"

    val TYPES = listOf(
        TType("rostro", "Rostro 4×3", "face", SPEC_ROSTRO,
            listOf("Original (4:3, 2304x1728)" to "", "4:3" to F43, "9:16 vertical" to F916B, "16:9 horizontal" to F169),
            listOf("Original (12 paneles, 4×3)" to "", "12 paneles (bloque de Claude)" to SPEC_ROSTRO), true.not(), false),
        TType("giro", "Giro cuerpo 9:16", "body", SPEC_CUERPO,
            listOf("Original (9:16, 1080x1920 o más)" to "", "9:16 vertical" to F916, "4:3" to F43B, "16:9 horizontal" to F169),
            listOf("Original (6 posiciones)" to "", "6 paneles (bloque de Claude)" to SPEC_CUERPO), true, true),
        TType("expresiones", "Expresiones", "expr", SPEC_EXPR,
            listOf("Original (4:3, 2304x1728)" to "", "4:3" to F43B, "9:16 vertical" to F916B, "16:9 horizontal" to F169),
            listOf("Original (12 expresiones)" to "", "12 paneles (bloque de Claude)" to SPEC_EXPR), false, false),
        TType("editorial", "Editorial 16:9", "edit", "",
            listOf("Original (16:9, 3840x2160)" to "", "16:9 horizontal" to F169, "4:3" to F43B, "9:16 vertical" to F916B),
            listOf("Original (3 bandas de 4 paneles)" to ""), true, true),
        TType("360", "Giro 360°", "claude_reutilizable", SPEC_360,
            listOf("Original (4x2)" to "", "4:3" to F43B, "16:9 horizontal" to F169, "9:16 vertical" to F916B),
            listOf("Original (8 paneles, cada 45°)" to ""), true, true),
        TType("combinada", "Combinada 4×3 (cuerpo + rostro)", "v03", SPEC_COMBINADA,
            listOf("Original (4:3)" to "", "4:3" to F43B, "16:9 horizontal" to F169, "9:16 vertical" to F916B),
            listOf("Original (12 paneles)" to "", "Bloque de Claude" to SPEC_COMBINADA), true, true),
        TType("cabeza", "Giro de cabeza 9:16", "head", "",
            listOf("Original (9:16, 1080x1920)" to "", "9:16 vertical" to F916B, "4:3" to F43B, "16:9 horizontal" to F169),
            listOf("Original (6 paneles)" to ""), false, true)
    )

    fun typeOf(key: String) = TYPES.firstOrNull { it.key == key } ?: TYPES[0]

    fun defaults(key: String): Options {
        val t = typeOf(key)
        return Options(type = t.key, body = t.defaultBody, clothing = t.defaultClothing)
    }

    private fun identityBlock(t: TType) = when (t.key) {
        "rostro" -> ID_FACE
        "giro" -> ID_BODY_SHEET
        "expresiones" -> ID_EXPR
        "editorial" -> ID_EDIT
        else -> ID_CLAUDE
    }
    private fun bodyBlock(t: TType) = when (t.key) {
        "giro" -> BODY_TURN
        "editorial" -> BODY_EDIT
        "combinada" -> BODY_V02
        else -> BODY_CLAUDE
    }
    private fun clothingBlock(t: TType) = when (t.key) {
        "giro" -> CLOTH_TURN
        "editorial" -> CLOTH_EDIT
        "combinada" -> CLOTH_V02
        else -> CLOTH_CLAUDE
    }

    private fun containsNorm(hay: String, needle: String): Boolean {
        fun n(s: String) = s.lowercase().replace(Regex("\\s+"), " ")
        return n(hay).contains(n(needle))
    }

    private enum class Kind { ID, BODY, CLOTH, BG, NOTEXT, AVOID }

    private fun lockKind(s: String): Kind? {
        val u = s.trim()
        return when {
            u.startsWith("IDENTITY LOCK - BODY") || u.startsWith("BODY LOCK") || u.startsWith("BODY:") -> Kind.BODY
            u.startsWith("IDENTITY LOCK - CLOTHING") || u.startsWith("CLOTHING LOCK") || u.startsWith("OUTFIT:") -> Kind.CLOTH
            u.startsWith("IDENTITY LOCK") || u.startsWith("IDENTITY:") -> Kind.ID
            else -> null
        }
    }

    private fun isBgLine(l: String): Boolean {
        val s = l.lowercase()
        return (s.contains("#ffffff") || s.contains("white seamless") || s.contains("white studio background")) &&
            !s.trimStart().startsWith("avoid") && !s.trimStart().startsWith("negative")
    }
    private fun isNoTextLine(l: String): Boolean {
        val s = l.trim().lowercase()
        return s.startsWith("no text") || s.startsWith("raw frames only")
    }
    private fun isAvoidLine(l: String): Boolean {
        val s = l.trim().lowercase()
        return s.startsWith("avoid:") || s.startsWith("negative:") || s.startsWith("negative (") || s == "negative:"
    }

    private val formatPhrase = Regex("(?i)\\b(landscape|vertical|horizontal|portrait)\\s+\\d+\\s*[:x×]\\s*\\d+(\\s*\\([^)]*\\)|\\s+full hd\\s*\\([^)]*\\))?")
    private val bgSentence = Regex("(?i)\\b(pure |bright, clean, seamless |seamless )*(pure )?white seamless (studio )?(background|cyclorama)[^.]*\\.\\s*")
    private val noTextSentence = Regex("(?i)\\s*(No text,?( no)? labels,[^.]*\\.|Raw frames only:[^.]*\\.)")

    /**
     * Arma el prompt final. Parte del prompt base del tipo (literal) y:
     * - cambia el formato o los paneles solo si se elige otra opción,
     * - quita o agrega los bloques de bloqueo, fondo blanco, sin texto y negativo según las opciones.
     */
    fun build(cat: TplCatalog, o: Options): String {
        val t = typeOf(o.type)
        val base = cat.byId(t.baseId) ?: return ""
        val lines = base.text.split("\n").toMutableList()

        // Formato
        val fmt = t.formats.getOrNull(o.format)?.second ?: ""
        if (fmt.isNotEmpty()) {
            // Reemplaza la frase de formato del prompt base; si no la encuentra, la agrega al inicio.
            var replaced = false
            for (i in lines.indices) {
                val m = formatPhrase.find(lines[i]) ?: continue
                if (!containsNorm(m.value, fmt)) lines[i] = lines[i].replaceRange(m.range, fmt)
                replaced = true
                break
            }
            if (!replaced) lines.add(0, "OUTPUT FORMAT: " + fmt + ".")
        }
        // Paneles
        val pan = t.panels.getOrNull(o.panels)?.second ?: ""
        var specReplaced = false
        if (pan.isNotEmpty()) {
            val idx = lines.indexOfFirst { it.trim() == "[PASTE ONE BLOCK BELOW]" }
            if (idx >= 0) { lines[idx] = pan; specReplaced = true }
            else if (!containsNorm(base.text, pan)) lines.add(1.coerceAtMost(lines.size), "PANELS / SHEET SPEC: " + pan)
        }
        if (!specReplaced) {
            val idx = lines.indexOfFirst { it.trim() == "[PASTE ONE BLOCK BELOW]" }
            if (idx >= 0) lines[idx] = t.spec
        }

        val kept = mutableListOf<String>()
        var section: Kind? = null
        for (l in lines) {
            val s = l.trim()
            if (s.isEmpty()) { section = null; kept.add(l); continue }
            if (isAvoidLine(l)) { section = Kind.AVOID; if (o.negative) kept.add(l); continue }
            val lk = lockKind(l)
            if (lk != null) {
                section = lk
                val keep = when (lk) { Kind.BODY -> o.body; Kind.CLOTH -> o.clothing; else -> o.identity }
                if (keep) kept.add(l)
                continue
            }
            if (s.endsWith(":") && s.length < 40 && s == s.uppercase()) { section = null }
            if (section == Kind.AVOID) { if (o.negative) kept.add(l); continue }
            if (section == Kind.ID && !o.identity) continue
            if (section == Kind.BODY && !o.body) continue
            if (section == Kind.CLOTH && !o.clothing) continue
            var line = l
            if (!o.whiteBg && isBgLine(line)) {
                val stripped = line.replace(bgSentence, "")
                if (stripped.trim().isEmpty() || stripped.trim().uppercase().let { it == "BACKGROUND & LIGHTING:" }) continue
                line = stripped
            }
            if (!o.noText) {
                if (isNoTextLine(line)) continue
                line = line.replace(noTextSentence, "")
                if (line.trim().isEmpty()) continue
            }
            kept.add(line)
        }
        // Quita encabezados que quedaron sin contenido (p. ej. "BACKGROUND & LIGHTING:" solo)
        val cleaned = mutableListOf<String>()
        for (i in kept.indices) {
            val s = kept[i].trim()
            if (s.endsWith(":") && s.length < 40 && s == s.uppercase()) {
                val next = kept.getOrNull(i + 1)
                if (next == null || next.trim().isEmpty()) continue
            }
            cleaned.add(kept[i])
        }
        var text = cleaned.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()

        // Bloques que el prompt base no trae y el usuario pidió
        val extra = mutableListOf<String>()
        if (o.identity && !Regex("(?m)^(IDENTITY|IDENTITY LOCK)").containsMatchIn(text)) extra.add(identityBlock(t))
        if (o.body && !Regex("(?m)^(BODY|IDENTITY LOCK - BODY)").containsMatchIn(text)) extra.add(bodyBlock(t))
        if (o.clothing && !Regex("(?m)^(CLOTHING|OUTFIT:|IDENTITY LOCK - CLOTHING)").containsMatchIn(text)) extra.add(clothingBlock(t))
        if (o.whiteBg && !text.contains("#FFFFFF")) extra.add(WHITE_BG)
        if (o.noText && !containsNorm(text, "no text")) extra.add(NO_TEXT)
        if (extra.isNotEmpty()) text = text + "\n\n" + extra.joinToString("\n")

        if (o.negative && !Regex("(?im)^(avoid:|negative)").containsMatchIn(text)) {
            val neg = cat.byId("neg")?.text ?: ""
            if (neg.isNotBlank()) text = text + "\n\nNegative prompt: " + neg
        }
        if (!o.negative) {
            // negativos dentro de una línea (p. ej. "... NEGATIVE: ...")
            text = text.replace(Regex("(?i)\\s*NEGATIVE:\\s*[^\n]*"), "")
        }
        return text.trim()
    }
}
