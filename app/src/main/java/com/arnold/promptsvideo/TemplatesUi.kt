package com.arnold.promptsvideo

import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout

/** Pantalla «Plantillas»: guía, prompts precargados por categoría y constructor sin IA. */
private var tplCatalogCache: TplCatalog? = null

fun MainActivity.tplCatalog(): TplCatalog {
    tplCatalogCache?.let { return it }
    val c = try {
        TplCatalog.parse(assets.open("plantillas.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
    } catch (e: Exception) { TplCatalog(emptyList(), emptyList()) }
    tplCatalogCache = c
    return c
}

private var tplSection = 1 // 0 guía, 1 prompts, 2 constructor
private var tplCatFilter: String? = null
private val tplOpen = HashSet<String>()
private var tplCouple = false
private var tplOpts = TemplateBuilder.defaults("rostro")
private var coupleOpts = CoupleBuilder.Options()
private var tplBuilt: Bi? = null
private var tplBuiltLabel = ""

private fun MainActivity.check(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = CheckBox(this).apply {
    text = label
    setTextColor(MainActivity.TEXT)
    isChecked = checked
    setOnCheckedChangeListener { _, v -> onChange(v) }
}

private fun lang() = CombineState.viewLang

fun MainActivity.buildTemplates(): View {
    val cat = tplCatalog()
    val sv = android.widget.ScrollView(this)
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dpv(12), dpv(4), dpv(12), dpv(90))
    }
    sv.addView(root)
    root.addView(tvv("Plantillas de identidad", 17f, MainActivity.TEXT, true))
    root.addView(tvv("Prompts en español y en inglés para crear hojas de referencia de una persona o de una pareja a partir de fotos o de un video.", 13f, MainActivity.MUTED))
    root.addView(chipRowv(listOf(
        chipv("Prompts (" + cat.prompts.size + ")", tplSection == 1) { tplSection = 1; rerender() },
        chipv("Constructor", tplSection == 2) { tplSection = 2; rerender() },
        chipv("Guía", tplSection == 0) { tplSection = 0; rerender() }
    )))
    when (tplSection) {
        0 -> guide(root)
        1 -> promptList(root, cat)
        else -> builder(root, cat)
    }
    return sv
}

private fun MainActivity.guide(root: LinearLayout) {
    fun section(title: String, vararg lines: String) {
        val c = cardv()
        c.addView(tvv(title, 15f, MainActivity.ACCENT, true))
        lines.forEach { c.addView(tvv(it, 14f).apply { setPadding(0, dpv(4), 0, 0) }) }
        root.addView(c)
    }
    section("Español e inglés",
        "Cada prompt viene en los dos idiomas. Con el botón 🌐 de arriba cambias el idioma que se muestra.",
        "«Copiar ES» copia la versión en español y «Copiar EN» la versión en inglés. La mayoría de los generadores entienden mejor el inglés.")
    section("Combinar prompts",
        "Activa «Elegir varios para combinar» y toca los prompts en el orden que quieras (aparecen ①, ②, ③…).",
        "Abajo aparece la barra «N seleccionados · Armar prompt». Ahí puedes reordenar, quitar, editar y copiar el resultado en ES o EN.")
    section("1. Saca fotogramas del video",
        "No subas el video entero al generador de imágenes.",
        "Elige 4 a 6 fotogramas nítidos: 2 de cara, 2 de cuerpo completo, 1 de perfil y 1 de espalda (si aparecen).",
        "Evita los borrosos, los que tienen texto encima y los que tienen los ojos cerrados.")
    section("2. Adjunta los fotogramas por separado",
        "Súbelos como imágenes separadas, no como una hoja ya armada en cuadrícula.",
        "Orden sugerido: primero los de cara, después los de cuerpo completo, y al final perfil y espalda.")
    section("3. Genera una hoja a la vez",
        "Empieza por la hoja de rostro y apruébala.",
        "Después sigue con cuerpo y giros, luego expresiones, y deja la editorial para el final.",
        "Cuando una hoja salga bien, adjúntala como referencia extra en las siguientes, junto con los fotogramas originales.")
    section("4. Imagen de parejas",
        "Prepara primero una hoja o fotos de cada persona por separado (Persona A y Persona B).",
        "Adjunta primero las de la Persona A y después las de la Persona B, y usa un prompt de «Imagen de parejas» o el modo «Pareja (2 personas)» del constructor.",
        "Si las caras se parecen entre sí o se mezclan, regenera y agrega el «Negativo para imágenes de pareja».")
    section("5. Herramientas",
        "Usa Gemini (Nano Banana Pro) o ChatGPT Images.",
        "Si la herramienta tiene creatividad, strength o denoise, déjalo bajo (0,15–0,35).",
        "Gemini y ChatGPT no tienen campo negativo: pega el negativo al final como «Avoid: …».")
    section("6. Si la identidad se desvía",
        "Si sale otra cara o una parecida, regenera esa misma hoja antes de seguir. No agregues más texto.",
        "Vuelve a generar partiendo de los fotogramas originales, no de una hoja que ya salió mal.",
        "Ninguna herramienta garantiza la identidad al 100 %.")
    root.addView(btnv("Ver los prompts", primary = true) { tplSection = 1; rerender() })
    root.addView(btnv("Abrir el constructor") { tplSection = 2; rerender() })
}

private fun MainActivity.libraryEntry(t: TplPrompt): Prompt? =
    dataRef().prompts.firstOrNull { it.id == "tpl_" + t.id } ?: dataRef().prompts.firstOrNull { TextUtil.normalizePrompt(it.text) == TextUtil.normalizePrompt(t.text) }

private fun tplItem(t: TplPrompt) = Combiner.Item("tpl:" + t.id, t.title, t.textEs, t.text, t.negEs, t.neg)

private fun MainActivity.promptList(root: LinearLayout, cat: TplCatalog) {
    val chips = mutableListOf<View>()
    chips.add(chipv("Todas", tplCatFilter == null) { tplCatFilter = null; rerender() })
    cat.categories.forEachIndexed { i, (k, label) ->
        val n = cat.prompts.count { it.cat == k }
        if (n > 0) chips.add(chipv((i + 1).toString() + ". " + label + " (" + n + ")", tplCatFilter == k) { tplCatFilter = k; rerender() })
    }
    root.addView(chipRowv(chips))
    root.addView(chipRowv(listOf(selectChip(CombineState.selectTpl) { CombineState.selectTpl = !CombineState.selectTpl; rerender() })))
    if (CombineState.selectTpl) root.addView(tvv("Toca los prompts en el orden en que quieres unirlos.", 12f, MainActivity.GOLD))
    cat.categories.forEachIndexed { i, (k, label) ->
        if (tplCatFilter != null && tplCatFilter != k) return@forEachIndexed
        val list = cat.prompts.filter { it.cat == k }.sortedBy { it.order }
        if (list.isEmpty()) return@forEachIndexed
        root.addView(tvv((i + 1).toString() + ". " + label, 16f, MainActivity.ACCENT2, true).apply { setPadding(0, dpv(12), 0, dpv(2)) })
        for (t in list) root.addView(tplCard(t))
    }
}

private fun MainActivity.tplCard(t: TplPrompt): View {
    val c = cardv()
    val sel = CombineState.index("tpl:" + t.id)
    markSelected(c, sel >= 0)
    c.addView(tvv((if (sel >= 0) orderBadge(sel + 1) + "  " else "") + t.title, 15f, MainActivity.TEXT, true))
    if (t.why.isNotBlank()) c.addView(tvv("Para qué sirve: " + t.why, 13f, MainActivity.MUTED).apply { setPadding(0, dpv(2), 0, 0) })
    if (t.meta.isNotBlank()) c.addView(tvv(t.meta, 11f, MainActivity.GOLD))
    val open = t.id in tplOpen
    c.addView(tvv((if (open) "▾ Ocultar prompt" else "▸ Ver prompt completo") + " (" + lang().uppercase() + ")", 13f, MainActivity.ACCENT).apply {
        setPadding(0, dpv(6), 0, dpv(4))
        setOnClickListener { if (open) tplOpen.remove(t.id) else tplOpen.add(t.id); rerender() }
    })
    if (open) {
        c.addView(tvv(t.body(lang()), 13f).apply { setTextIsSelectable(true) })
        val n = t.negOf(lang())
        if (n.isNotBlank()) c.addView(tvv((if (lang() == "en") "Negative prompt: " else "Prompt negativo: ") + n, 12f, MainActivity.DANGER).apply { setPadding(0, dpv(4), 0, 0) })
    }
    if (CombineState.selectTpl) {
        c.setOnClickListener { CombineState.toggle(tplItem(t)); rerender() }
        c.addView(btnv(if (sel >= 0) "✓ Elegido " + orderBadge(sel + 1) + " · tocar para quitar" else "＋ Elegir para combinar", primary = sel < 0) {
            CombineState.toggle(tplItem(t)); rerender()
        })
    }
    c.addView(rowv(
        btnv("Copiar ES", primary = true) { copyv(t.fullTextEs()) },
        btnv("Copiar EN", primary = true) { copyv(t.fullText()) }
    ))
    val lib = libraryEntry(t)
    c.addView(rowv(
        btnv("Compartir") { sharev(t.full(lang())) },
        btnv(if (lib?.favorite == true) "★" else "☆", color = MainActivity.GOLD) {
            val p = libraryEntry(t)
            if (p != null) { p.favorite = !p.favorite; savev() }
            else addTemplateToLibrary(t, favorite = true)
            rerender()
        },
        btnv(if (lib != null) "✓ Biblioteca" else "Guardar") {
            if (libraryEntry(t) != null) toastv("Ya está en la biblioteca") else { addTemplateToLibrary(t, favorite = false); toastv("Guardado en la biblioteca") }
            rerender()
        }
    ))
    return c
}

private fun MainActivity.addTemplateToLibrary(t: TplPrompt, favorite: Boolean) {
    val p = Prompt(id = "tpl_" + t.id, text = t.text, favorite = favorite)
    if (dataRef().prompts.any { it.id == p.id }) p.id = java.util.UUID.randomUUID().toString()
    Store.syncTemplate(p, t, tplCatalog())
    dataRef().prompts.add(0, p)
    savev()
}

private fun MainActivity.builder(root: LinearLayout, cat: TplCatalog) {
    root.addView(chipRowv(listOf(
        chipv("Una persona", !tplCouple) { tplCouple = false; tplBuilt = null; rerender() },
        chipv("Pareja (2 personas)", tplCouple) { tplCouple = true; tplBuilt = null; rerender() }
    )))
    if (tplCouple) coupleBuilder(root) else singleBuilder(root, cat)
    val built = tplBuilt
    if (built != null && (built.en.isNotBlank() || built.es.isNotBlank())) {
        val r = cardv()
        r.addView(tvv("Prompt armado · " + tplBuiltLabel + " (" + lang().uppercase() + ")", 15f, MainActivity.TEXT, true))
        r.addView(tvv(built.get(lang()), 13f).apply { setTextIsSelectable(true); setPadding(0, dpv(6), 0, dpv(6)) })
        r.addView(rowv(btnv("Copiar ES", primary = true) { copyv(built.es) }, btnv("Copiar EN", primary = true) { copyv(built.en) }))
        fun saved() = dataRef().prompts.firstOrNull { TextUtil.normalizePrompt(it.text) == TextUtil.normalizePrompt(built.en) }
        fun save(fav: Boolean) {
            val tags = mutableListOf("plantilla", if (tplCouple) "Imagen de parejas" else tplBuiltLabel, "constructor")
            dataRef().prompts.add(0, Prompt(text = built.en, tags = tags, parts = mutableListOf(Part(built.en, Cat.OTROS)),
                favorite = fav, textEs = built.es, textEn = built.en))
        }
        val s = saved()
        r.addView(rowv(
            btnv("Compartir") { sharev(built.get(lang())) },
            btnv(if (s?.favorite == true) "★" else "☆", color = MainActivity.GOLD) {
                val p = saved()
                if (p != null) p.favorite = !p.favorite else save(true)
                savev(); rerender()
            },
            btnv(if (s != null) "✓ Biblioteca" else "Guardar") {
                if (saved() != null) toastv("Ya está en la biblioteca") else { save(false); savev(); toastv("Guardado en la biblioteca") }
                rerender()
            }
        ))
        val key = "build:" + TextUtil.key(built.en).hashCode()
        r.addView(btnv(if (CombineState.index(key) >= 0) "✓ En el combinador" else "＋ Agregar al combinador") {
            if (CombineState.index(key) < 0) CombineState.toggle(Combiner.Item(key, "Constructor · " + tplBuiltLabel, built.es, built.en))
            rerender()
        })
        root.addView(r)
    }
    root.addView(tvv("El constructor usa bloques de tus documentos y arma el mismo prompt en español y en inglés. Sin IA ni internet.", 12f, MainActivity.MUTED).apply { setPadding(0, dpv(8), 0, 0) })
}

private fun MainActivity.singleBuilder(root: LinearLayout, cat: TplCatalog) {
    val t = TemplateBuilder.typeOf(tplOpts.type)
    val c = cardv()
    c.addView(tvv("1. Tipo de plantilla", 15f, MainActivity.ACCENT, true))
    c.addView(chipRowv(TemplateBuilder.TYPES.map { ty ->
        chipv(ty.label, tplOpts.type == ty.key) { tplOpts = TemplateBuilder.defaults(ty.key); tplBuilt = null; rerender() }
    }))
    c.addView(tvv("2. Formato y resolución", 15f, MainActivity.ACCENT, true).apply { setPadding(0, dpv(8), 0, 0) })
    if (tplOpts.format !in t.formats.indices) tplOpts.format = 0
    c.addView(chipRowv(t.formats.mapIndexed { i, f -> chipv(f.first, tplOpts.format == i) { tplOpts.format = i; tplBuilt = null; rerender() } }))
    c.addView(tvv("3. Paneles", 15f, MainActivity.ACCENT, true).apply { setPadding(0, dpv(8), 0, 0) })
    if (tplOpts.panels !in t.panels.indices) tplOpts.panels = 0
    c.addView(chipRowv(t.panels.mapIndexed { i, f -> chipv(f.first, tplOpts.panels == i) { tplOpts.panels = i; tplBuilt = null; rerender() } }))
    c.addView(tvv("4. Opciones", 15f, MainActivity.ACCENT, true).apply { setPadding(0, dpv(8), 0, 0) })
    c.addView(check("Fondo blanco", tplOpts.whiteBg) { tplOpts.whiteBg = it })
    c.addView(check("Sin texto ni etiquetas", tplOpts.noText) { tplOpts.noText = it })
    c.addView(check("Bloqueo de identidad (rostro)", tplOpts.identity) { tplOpts.identity = it })
    c.addView(check("Bloqueo de cuerpo", tplOpts.body) { tplOpts.body = it })
    c.addView(check("Bloqueo de ropa", tplOpts.clothing) { tplOpts.clothing = it })
    c.addView(check("Incluir negativo", tplOpts.negative) { tplOpts.negative = it })
    root.addView(c)
    root.addView(btnv("Armar prompt (ES + EN)", primary = true) {
        tplBuilt = TemplateBuilder.buildBoth(cat, tplOpts); tplBuiltLabel = t.label; rerender()
    })
}

private fun MainActivity.coupleBuilder(root: LinearLayout) {
    val o = coupleOpts
    val c = cardv()
    c.addView(tvv("Pareja (2 personas)", 15f, MainActivity.ACCENT2, true))
    c.addView(tvv("Persona A y Persona B salen de hojas o fotos distintas. El prompt prohíbe mezclar las caras.", 12f, MainActivity.MUTED))
    fun group(title: String, opts: List<CoupleBuilder.Opt>, sel: Int, set: (Int) -> Unit) {
        c.addView(tvv(title, 15f, MainActivity.ACCENT, true).apply { setPadding(0, dpv(8), 0, 0) })
        c.addView(chipRowv(opts.mapIndexed { i, f -> chipv(f.label, sel == i) { set(i); tplBuilt = null; rerender() } }))
    }
    group("1. Encuadre", CoupleBuilder.FRAMINGS, o.framing) { o.framing = it }
    group("2. Lugar", CoupleBuilder.SETTINGS, o.setting) { o.setting = it }
    group("3. Luz", CoupleBuilder.LIGHTINGS, o.lighting) { o.lighting = it }
    group("4. Formato", CoupleBuilder.FORMATS, o.format) { o.format = it }
    c.addView(tvv("5. Opciones", 15f, MainActivity.ACCENT, true).apply { setPadding(0, dpv(8), 0, 0) })
    c.addView(check("Bloqueo de identidad Persona 1 (A)", o.lockA) { o.lockA = it })
    c.addView(check("Bloqueo de identidad Persona 2 (B)", o.lockB) { o.lockB = it })
    c.addView(check("Bloqueo de ropa de cada persona", o.clothing) { o.clothing = it })
    c.addView(check("Incluir negativo de pareja", o.negative) { o.negative = it })
    root.addView(c)
    root.addView(btnv("Armar prompt de pareja (ES + EN)", primary = true) {
        tplBuilt = CoupleBuilder.build(o); tplBuiltLabel = "Pareja"; rerender()
    })
}
