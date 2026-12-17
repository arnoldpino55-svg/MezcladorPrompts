package com.arnold.promptsvideo

import org.json.JSONObject

data class TplPrompt(
    val id: String,
    val cat: String,
    val order: Int,
    val title: String,
    val meta: String,
    val why: String,
    /** Texto en inglés (original de los documentos). */
    val text: String,
    val neg: String,
    val textEs: String = "",
    val negEs: String = ""
) {
    /** Texto completo para copiar: el prompt y, si trae, su negativo. */
    fun fullText(): String = if (neg.isBlank()) text else text + "\n\nNegative prompt: " + neg
    fun fullTextEs(): String = if (negEs.isBlank()) textEs else textEs + "\n\nPrompt negativo: " + negEs
    fun full(lang: String) = if (lang == "en") fullText() else fullTextEs()
    fun body(lang: String) = if (lang == "en") text else textEs
    fun negOf(lang: String) = if (lang == "en") neg else negEs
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
                    o.optString("meta"), o.optString("why"), o.optString("textEn").ifBlank { o.optString("text") },
                    o.optString("negEn").ifBlank { o.optString("neg") }, o.optString("textEs"), o.optString("negEs")))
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
    private val formatPhraseEs = Regex("(?i)\\b(horizontal|vertical|apaisado|retrato|landscape)\\s+\\d+\\s*[:x×]\\s*\\d+(\\s*\\([^)]*\\)|\\s+full hd\\s*\\([^)]*\\))?")
    private val bgSentence = Regex("(?i)\\b(pure |bright, clean, seamless |seamless )*(pure )?white seamless (studio )?(background|cyclorama)[^.]*\\.\\s*")
    private val bgSentenceEs = Regex("(?i)\\bfondo (de estudio )?blanco[^.]*\\.\\s*")
    private val noTextSentence = Regex("(?i)\\s*(No text,?( no)? labels,[^.]*\\.|Raw frames only:[^.]*\\.)")
    private val noTextSentenceEs = Regex("(?i)\\s*(Sin texto[^.]*\\.|Solo fotogramas[^.]*\\.)")

    // ---- Versiones en español de los bloques ----
    const val WHITE_BG_ES = "Fondo blanco puro de estudio sin costuras #FFFFFF en cada panel, iluminación suave, pareja y difusa, sin sombras duras."
    const val NO_TEXT_ES = "Sin texto, etiquetas, números, logos ni marcas de agua en ninguna parte."
    const val ID_FACE_ES = "BLOQUEO DE IDENTIDAD - ROSTRO (máxima prioridad): reproduce la cara exactamente como en los fotogramas, sin cambiar casi nada. Misma forma de cara, mandíbula, pómulos, frente y mentón; mismos ojos (forma, tamaño, separación, color, párpados); mismas cejas (forma, grosor, color); misma nariz (puente, punta, fosas nasales); mismos labios (forma, volumen, color); mismas orejas; mismo tono y subtono de piel; mismas pecas, lunares, cicatrices, marcas, arrugas y textura natural; mismo nacimiento del pelo, peinado, largo, color y partidura. Misma edad y mismo nivel de maquillaje que en los fotogramas. Mantén idéntica a los fotogramas la ropa visible en el cuello, las joyas y los accesorios. No crees una persona nueva ni una parecida."
    const val ID_BODY_SHEET_ES = "BLOQUEO DE IDENTIDAD - ROSTRO: la misma cara exactamente como en los fotogramas (forma de cara, ojos, cejas, nariz, labios, tono de piel, marcas), mismo peinado, largo y color de pelo."
    const val ID_CLAUDE_ES = "IDENTIDAD: exactamente la misma persona, no una parecida. Igual forma de cara, mandíbula, ojos, cejas, nariz, labios, orejas, tono y textura de piel (poros, lunares, marcas), nacimiento del pelo, peinado, color y largo del pelo, edad aparente y nivel de maquillaje. No embellezcas, suavices, simetrices, envejezcas ni rejuvenezcas."
    const val ID_EXPR_ES = "BLOQUEO DE IDENTIDAD: la cara debe seguir siendo exactamente la misma persona de los fotogramas en cada panel; solo cambia la expresión. La estructura ósea, forma de cara, mandíbula, pómulos, ojos (forma, tamaño, separación, color), cejas, nariz, labios, orejas, tono y subtono de piel, pecas, lunares, marcas, textura natural, nacimiento del pelo, peinado, largo y color del pelo, edad y nivel de maquillaje no cambian. Mantén idéntica a los fotogramas la ropa visible en el cuello, las joyas y los accesorios. No embellezcas, suavices, retoques, envejezcas ni rejuvenezcas."
    const val ID_EDIT_ES = "BLOQUEO DE IDENTIDAD: la persona de cada panel debe ser exactamente la misma del video, no una parecida. Copia al 100 % la forma de cara, mandíbula, pómulos, ojos, cejas, nariz, labios, tono y textura de piel, marcas, nacimiento del pelo y peinado."
    const val BODY_TURN_ES = "BLOQUEO DE CUERPO: mismo cuerpo y silueta exactamente como en los fotogramas: estatura, proporciones, contextura, peso, ancho de hombros, cintura, caderas, largo de extremidades y postura. No adelgaces, no agregues músculo, no cambies la forma, no idealices. La vista de espalda debe coincidir con las vistas de frente y de lado."
    const val BODY_V02_ES = "BLOQUEO DE IDENTIDAD - CUERPO: mismo cuerpo y silueta exactamente como en las fotos: misma estatura, proporciones, contextura, peso, ancho de hombros, cintura, caderas, curvas, largo de extremidades y postura. No adelgaces, no agregues músculo, no cambies la forma, no idealices."
    const val BODY_CLAUDE_ES = "CUERPO: mismas proporciones de alto y ancho, contextura, hombros, cintura, caderas, largo de extremidades y postura. No adelgaces, no agregues músculo ni idealices."
    const val BODY_EDIT_ES = "BLOQUEO DE CUERPO: mismo cuerpo y silueta: estatura, contextura, peso, proporciones y postura. No adelgaces, no cambies la forma ni idealices."
    const val CLOTH_TURN_ES = "BLOQUEO DE ROPA: la ropa debe ser exactamente la que se ve en los fotogramas: mismas prendas, colores, estampados y diseños, tela, calce y largo, detalles (botones, costuras, pespuntes, logos), zapatos, joyas y accesorios, idénticos en cada panel. No inventes, quites, cambies ni rediseñes ninguna prenda. Si una parte de la ropa no se ve (por ejemplo la espalda), continúala de la forma más simple y coherente con lo visible; no agregues detalles, logos ni diseños nuevos."
    const val CLOTH_V02_ES = "BLOQUEO DE IDENTIDAD - ROPA: la ropa debe ser idéntica a las fotos: mismas prendas, mismos colores, mismos estampados y diseños, misma tela, mismo calce y largo, mismos detalles (botones, costuras, logos, roturas), mismos zapatos, mismas joyas y accesorios. No inventes, quites, cambies ni rediseñes ninguna prenda. Si una parte de la ropa no se ve en las fotos, continúala de la forma más coherente con lo visible."
    const val CLOTH_CLAUDE_ES = "ROPA: mismas prendas, colores, estampados, tela, calce, largo, zapatos, joyas y accesorios, idénticos en cada panel. No agregues, quites ni rediseñes nada. Para las partes que no se ven en las referencias (por ejemplo la espalda), continúa el diseño de la forma más simple y conservadora; no agregues detalles, logos ni diseños nuevos."
    const val CLOTH_EDIT_ES = "BLOQUEO DE ROPA: mantén exactamente la ropa que se ve en el video: mismas prendas, colores, materiales, estampados, calce, largo, accesorios y zapatos, idénticos en cada panel. No inventes, agregues, quites ni rediseñes nada."
    const val SPEC_ROSTRO_ES = "Horizontal 4:3, cuadrícula 4x3, 12 paneles, cabeza y hombros, la cabeza ocupa ~80% de cada panel, aspecto 85mm. 1 frente neutral · 2 frente con sonrisa suave cerrada · 3 tres cuartos mirando hacia la izquierda de la imagen · 4 tres cuartos mirando hacia la derecha de la imagen · 5 perfil verdadero mirando hacia la izquierda de la imagen · 6 perfil verdadero mirando hacia la derecha de la imagen · 7 mentón levemente arriba · 8 mentón levemente abajo · 9 cabeza un poco inclinada · 10 tres cuartos izquierda con sonrisa suave · 11 tres cuartos derecha con sonrisa suave · 12 sonrisa abierta natural con dientes."
    const val SPEC_CUERPO_ES = "Vertical 9:16, 2 columnas x 3 filas, 6 paneles, cuerpo completo de la cabeza a los pies, misma pose neutra de pie, brazos un poco separados del torso, manos relajadas y vacías, aspecto 50mm. 1 frente · 2 tres cuartos mirando hacia la izquierda de la imagen · 3 de lado completo mirando hacia la izquierda de la imagen · 4 espalda completa · 5 tres cuartos mirando hacia la derecha de la imagen · 6 de lado completo mirando hacia la derecha de la imagen."
    const val SPEC_360_ES = "Horizontal 4:2, cuadrícula 4x2, 8 paneles, cuerpo completo, misma pose neutra de pie. Giros de 45°: frente, 45°, 90°, 135°, espalda (180°), 225°, 270°, 315°."
    const val SPEC_COMBINADA_ES = "Horizontal 4:3, cuadrícula 4x3. Filas 1–2: 8 paneles de cuerpo completo (frente, tres cuartos izquierda, lado izquierdo, espalda, lado derecho, tres cuartos derecha, pose relajada, caminando). Fila 3: 4 primeros planos de cabeza y hombros (frente neutral, tres cuartos izquierda, tres cuartos derecha, frente sonriendo)."
    const val SPEC_EXPR_ES = "Horizontal 4:3, cuadrícula 4x3, 12 paneles, vista de frente, mismo encuadre de cabeza y hombros y misma línea de ojos, solo cambia la expresión: neutral · sonrisa suave · sonrisa amplia con dientes · riendo · sorpresa · pensativo · serio · triste · enojado · curioso · seguro · relajado con los ojos cerrados."

    private val ES_OF: Map<String, String> = mapOf(
        WHITE_BG to WHITE_BG_ES, NO_TEXT to NO_TEXT_ES, ID_FACE to ID_FACE_ES, ID_BODY_SHEET to ID_BODY_SHEET_ES, ID_CLAUDE to ID_CLAUDE_ES,
        ID_EXPR to ID_EXPR_ES, ID_EDIT to ID_EDIT_ES, BODY_TURN to BODY_TURN_ES, BODY_V02 to BODY_V02_ES, BODY_CLAUDE to BODY_CLAUDE_ES,
        BODY_EDIT to BODY_EDIT_ES, CLOTH_TURN to CLOTH_TURN_ES, CLOTH_V02 to CLOTH_V02_ES, CLOTH_CLAUDE to CLOTH_CLAUDE_ES,
        CLOTH_EDIT to CLOTH_EDIT_ES, SPEC_ROSTRO to SPEC_ROSTRO_ES, SPEC_CUERPO to SPEC_CUERPO_ES, SPEC_360 to SPEC_360_ES,
        SPEC_COMBINADA to SPEC_COMBINADA_ES, SPEC_EXPR to SPEC_EXPR_ES,
        F43 to "horizontal 4:3 (alta resolución, p. ej. 2304x1728)", F916 to "VERTICAL 9:16 (1080x1920 o más)",
        F916B to "VERTICAL 9:16 FULL HD (1080x1920)", F169 to "horizontal 16:9 (3840x2160)", F43B to "horizontal 4:3"
    )
    fun es(en: String): String = ES_OF[en] ?: Glossary.toSpanish(en)

    /** Línea del prompt en los dos idiomas: las decisiones se toman con la línea en inglés. */
    private class LP(var en: String, var es: String)

    /** Arma el prompt final en inglés (texto base literal de los documentos). */
    fun build(cat: TplCatalog, o: Options): String = buildBoth(cat, o).en

    /**
     * Arma el prompt final en español e inglés. Parte del prompt base del tipo y:
     * - cambia el formato o los paneles solo si se elige otra opción,
     * - quita o agrega los bloques de bloqueo, fondo blanco, sin texto y negativo según las opciones.
     * La versión en español tiene las mismas líneas que la inglesa, así que se aplican los mismos cambios línea por línea.
     */
    fun buildBoth(cat: TplCatalog, o: Options): Bi {
        val t = typeOf(o.type)
        val base = cat.byId(t.baseId) ?: return Bi("", "")
        val enLines = base.text.split("\n")
        val esLines0 = base.textEs.split("\n")
        val esOk = base.textEs.isNotBlank() && esLines0.size == enLines.size
        val esLines = if (esOk) esLines0 else enLines.map { Glossary.toSpanish(it) }
        val lines = enLines.indices.map { LP(enLines[it], esLines[it]) }.toMutableList()

        // Formato
        val fmt = t.formats.getOrNull(o.format)?.second ?: ""
        if (fmt.isNotEmpty()) {
            var replaced = false
            for (lp in lines) {
                val m = formatPhrase.find(lp.en) ?: continue
                if (!containsNorm(m.value, fmt)) {
                    lp.en = lp.en.replaceRange(m.range, fmt)
                    val me = formatPhraseEs.find(lp.es)
                    if (me != null) lp.es = lp.es.replaceRange(me.range, es(fmt))
                }
                replaced = true
                break
            }
            if (!replaced) lines.add(0, LP("OUTPUT FORMAT: $fmt.", "FORMATO DE SALIDA: " + es(fmt) + "."))
        }
        // Paneles
        val pan = t.panels.getOrNull(o.panels)?.second ?: ""
        var specReplaced = false
        val ph = lines.indexOfFirst { it.en.trim() == "[PASTE ONE BLOCK BELOW]" }
        if (pan.isNotEmpty()) {
            if (ph >= 0) { lines[ph] = LP(pan, es(pan)); specReplaced = true }
            else if (!containsNorm(base.text, pan)) lines.add(1.coerceAtMost(lines.size), LP("PANELS / SHEET SPEC: $pan", "PANELES / ESPECIFICACIÓN: " + es(pan)))
        }
        if (!specReplaced) {
            val idx = lines.indexOfFirst { it.en.trim() == "[PASTE ONE BLOCK BELOW]" }
            if (idx >= 0) lines[idx] = LP(t.spec, es(t.spec))
        }

        val kept = mutableListOf<LP>()
        var section: Kind? = null
        for (lp in lines) {
            val l = lp.en
            val s = l.trim()
            if (s.isEmpty()) { section = null; kept.add(lp); continue }
            if (isAvoidLine(l)) { section = Kind.AVOID; if (o.negative) kept.add(lp); continue }
            val lk = lockKind(l)
            if (lk != null) {
                section = lk
                val keep = when (lk) { Kind.BODY -> o.body; Kind.CLOTH -> o.clothing; else -> o.identity }
                if (keep) kept.add(lp)
                continue
            }
            if (s.endsWith(":") && s.length < 40 && s == s.uppercase()) { section = null }
            if (section == Kind.AVOID) { if (o.negative) kept.add(lp); continue }
            if (section == Kind.ID && !o.identity) continue
            if (section == Kind.BODY && !o.body) continue
            if (section == Kind.CLOTH && !o.clothing) continue
            if (!o.whiteBg && isBgLine(lp.en)) {
                val stripped = lp.en.replace(bgSentence, "")
                if (stripped.trim().isEmpty() || stripped.trim() == lp.en.trim()) continue
                lp.en = stripped
                lp.es = lp.es.replace(bgSentenceEs, "")
            }
            if (!o.noText) {
                if (isNoTextLine(lp.en)) continue
                lp.en = lp.en.replace(noTextSentence, "")
                lp.es = lp.es.replace(noTextSentenceEs, "")
                if (lp.en.trim().isEmpty()) continue
            }
            kept.add(lp)
        }
        // Quita encabezados que quedaron sin contenido (p. ej. "BACKGROUND & LIGHTING:" solo)
        val cleaned = mutableListOf<LP>()
        for (i in kept.indices) {
            val s = kept[i].en.trim()
            if (s.endsWith(":") && s.length < 40 && s == s.uppercase()) {
                val next = kept.getOrNull(i + 1)
                if (next == null || next.en.trim().isEmpty()) continue
            }
            cleaned.add(kept[i])
        }
        fun join(f: (LP) -> String) = cleaned.joinToString("\n") { f(it) }.replace(Regex("\n{3,}"), "\n\n").trim()
        var en = join { it.en }
        var esT = join { it.es }

        // Bloques que el prompt base no trae y el usuario pidió
        val extra = mutableListOf<String>()
        if (o.identity && !Regex("(?m)^(IDENTITY|IDENTITY LOCK)").containsMatchIn(en)) extra.add(identityBlock(t))
        if (o.body && !Regex("(?m)^(BODY|IDENTITY LOCK - BODY)").containsMatchIn(en)) extra.add(bodyBlock(t))
        if (o.clothing && !Regex("(?m)^(CLOTHING|OUTFIT:|IDENTITY LOCK - CLOTHING)").containsMatchIn(en)) extra.add(clothingBlock(t))
        if (o.whiteBg && !en.contains("#FFFFFF")) extra.add(WHITE_BG)
        if (o.noText && !containsNorm(en, "no text")) extra.add(NO_TEXT)
        if (extra.isNotEmpty()) {
            en = en + "\n\n" + extra.joinToString("\n")
            esT = esT + "\n\n" + extra.joinToString("\n") { es(it) }
        }

        if (o.negative && !Regex("(?im)^(avoid:|negative)").containsMatchIn(en)) {
            val n = cat.byId("neg")
            if (n != null && n.text.isNotBlank()) {
                en = en + "\n\nNegative prompt: " + n.text
                esT = esT + "\n\nPrompt negativo: " + n.textEs.ifBlank { Glossary.toSpanish(n.text) }
            }
        }
        if (!o.negative) {
            en = en.replace(Regex("(?i)\\s*NEGATIVE:\\s*[^\n]*"), "")
            esT = esT.replace(Regex("(?i)\\s*NEGATIVO:\\s*[^\n]*"), "")
        }
        return Bi(esT.trim(), en.trim())
    }
}
