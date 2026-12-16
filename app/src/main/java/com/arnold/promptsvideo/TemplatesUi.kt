package com.arnold.promptsvideo

import android.app.AlertDialog
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView

/** Pantalla «Plantillas desde video»: guía, prompts precargados y constructor sin IA. */
private var tplCatalogCache: TplCatalog? = null

fun MainActivity.tplCatalog(): TplCatalog {
    tplCatalogCache?.let { return it }
    val c = try {
        TplCatalog.parse(assets.open("plantillas.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
    } catch (e: Exception) { TplCatalog(emptyList(), emptyList()) }
    tplCatalogCache = c
    return c
}

private var tplSection = 0 // 0 guía, 1 prompts, 2 constructor
private var tplCatFilter: String? = null
private val tplOpen = HashSet<String>()
private var tplOpts = TemplateBuilder.defaults("rostro")
private var tplBuilt: String = ""
private var tplBuiltFav = false

private fun MainActivity.check(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = CheckBox(this).apply {
    text = label
    setTextColor(MainActivity.TEXT)
    isChecked = checked
    setOnCheckedChangeListener { _, v -> onChange(v) }
}

fun MainActivity.buildTemplates(): View {
    val cat = tplCatalog()
    val sv = android.widget.ScrollView(this)
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dpv(12), dpv(4), dpv(12), dpv(16))
    }
    sv.addView(root)
    root.addView(tvv("Plantillas desde video", 17f, MainActivity.TEXT, true))
    root.addView(tvv("Prompts para crear hojas de referencia de una persona (identidad fija) a partir de un video.", 13f, MainActivity.MUTED))
    root.addView(chipRowv(listOf(
        chipv("Guía", tplSection == 0) { tplSection = 0; rerender() },
        chipv("Prompts (" + cat.prompts.size + ")", tplSection == 1) { tplSection = 1; rerender() },
        chipv("Constructor", tplSection == 2) { tplSection = 2; rerender() }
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
    section("1. Saca fotogramas del video",
        "No subas el video entero al generador de imágenes.",
        "Elige 4 a 6 fotogramas nítidos: 2 de cara, 2 de cuerpo completo, 1 de perfil y 1 de espalda (si aparecen).",
        "Evita los borrosos, los que tienen texto encima y los que tienen los ojos cerrados.",
        "Puedes sacarlos con una captura de pantalla, VLC, CapCut o tu app Plantillas de Identidad.")
    section("2. Adjunta los fotogramas por separado",
        "Súbelos como imágenes separadas, no como una hoja ya armada en cuadrícula.",
        "Orden sugerido: primero los de cara, después los de cuerpo completo, y al final perfil y espalda.")
    section("3. Genera una hoja a la vez",
        "Empieza por la hoja de rostro y apruébala.",
        "Después sigue con cuerpo / giro 9:16 y 360°, luego combinada y expresiones, y deja la editorial 16:9 para el final.",
        "Cuando una hoja salga bien, puedes adjuntarla como referencia extra en las siguientes, junto con los fotogramas originales.")
    section("4. Herramientas",
        "Usa Gemini (Nano Banana Pro) o ChatGPT Images.",
        "Si la herramienta tiene creatividad, strength o denoise, déjalo bajo (0,15–0,35).",
        "Gemini y ChatGPT no tienen campo negativo: usa los prompts que traen la línea «AVOID: …», o pega el negativo al final como «Avoid: …».")
    section("5. Si la identidad se desvía",
        "Si sale otra cara o una parecida, regenera esa misma hoja antes de seguir. No agregues más texto.",
        "Vuelve a generar partiendo de los fotogramas originales, no de una hoja que ya salió mal.",
        "Revisa los ángulos que no aparecen en el video (por ejemplo la espalda), porque el modelo los reconstruye.",
        "Si necesitas más resolución, amplía de 2x en 2x. Ninguna herramienta garantiza la identidad al 100 %.")
    root.addView(btnv("Ver los prompts", primary = true) { tplSection = 1; rerender() })
    root.addView(btnv("Abrir el constructor") { tplSection = 2; rerender() })
}

private fun MainActivity.libraryEntry(t: TplPrompt): Prompt? =
    dataRef().prompts.firstOrNull { TextUtil.normalizePrompt(it.text) == TextUtil.normalizePrompt(t.text) }

private fun MainActivity.promptList(root: LinearLayout, cat: TplCatalog) {
    val chips = mutableListOf<View>()
    chips.add(chipv("Todas", tplCatFilter == null) { tplCatFilter = null; rerender() })
    cat.categories.forEach { (k, label) ->
        val n = cat.prompts.count { it.cat == k }
        if (n > 0) chips.add(chipv(label + " (" + n + ")", tplCatFilter == k) { tplCatFilter = k; rerender() })
    }
    root.addView(chipRowv(chips))
    root.addView(tvv("Texto literal de tus documentos, en su idioma original. Dentro de cada grupo van primero los mejor votados por las IAs.", 12f, MainActivity.MUTED))
    for ((k, label) in cat.categories) {
        if (tplCatFilter != null && tplCatFilter != k) continue
        val list = cat.prompts.filter { it.cat == k }.sortedBy { it.order }
        if (list.isEmpty()) continue
        root.addView(tvv(label, 16f, MainActivity.ACCENT2, true).apply { setPadding(0, dpv(12), 0, dpv(2)) })
        for (t in list) root.addView(tplCard(t))
    }
}

private fun MainActivity.tplCard(t: TplPrompt): View {
    val c = cardv()
    c.addView(tvv(t.title, 15f, MainActivity.TEXT, true))
    if (t.meta.isNotBlank()) c.addView(tvv(t.meta, 12f, MainActivity.GOLD))
    if (t.why.isNotBlank()) c.addView(tvv(t.why, 13f, MainActivity.MUTED).apply { setPadding(0, dpv(2), 0, 0) })
    val open = t.id in tplOpen
    c.addView(tvv(if (open) "▾ Ocultar prompt" else "▸ Ver prompt completo", 13f, MainActivity.ACCENT).apply {
        setPadding(0, dpv(6), 0, dpv(4))
        setOnClickListener { if (open) tplOpen.remove(t.id) else tplOpen.add(t.id); rerender() }
    })
    if (open) {
        c.addView(tvv(t.text, 13f).apply { setTextIsSelectable(true) })
        if (t.neg.isNotBlank()) c.addView(tvv("Negative prompt: " + t.neg, 12f, MainActivity.DANGER).apply { setPadding(0, dpv(4), 0, 0) })
    }
    val lib = libraryEntry(t)
    c.addView(rowv(
        btnv("Copiar", primary = true) { copyv(t.fullText()) },
        btnv("Compartir") { sharev(t.fullText()) },
        btnv(if (lib?.favorite == true) "★" else "☆", color = MainActivity.GOLD) {
            val p = libraryEntry(t)
            if (p != null) { p.favorite = !p.favorite; savev() }
            else addTemplateToLibrary(t, favorite = true)
            rerender()
        }
    ))
    c.addView(rowv(btnv(if (lib != null) "✓ En la biblioteca" else "Guardar en biblioteca") {
        if (libraryEntry(t) != null) toastv("Ya está en la biblioteca") else { addTemplateToLibrary(t, favorite = false); toastv("Guardado en la biblioteca") }
        rerender()
    }))
    return c
}

private fun MainActivity.addTemplateToLibrary(t: TplPrompt, favorite: Boolean) {
    val parts = mutableListOf(Part(t.text, Cat.OTROS))
    if (t.neg.isNotBlank()) parts.add(Part(t.neg, Cat.NEGATIVO))
    dataRef().prompts.add(0, Prompt(text = t.text, tags = mutableListOf("plantilla", tplCatalog().label(t.cat)), parts = parts, favorite = favorite))
    savev()
}

private fun MainActivity.builder(root: LinearLayout, cat: TplCatalog) {
    val t = TemplateBuilder.typeOf(tplOpts.type)
    val c = cardv()
    c.addView(tvv("1. Tipo de plantilla", 15f, MainActivity.ACCENT, true))
    c.addView(chipRowv(TemplateBuilder.TYPES.map { ty ->
        chipv(ty.label, tplOpts.type == ty.key) { tplOpts = TemplateBuilder.defaults(ty.key); tplBuilt = ""; rerender() }
    }))
    c.addView(tvv("2. Formato y resolución", 15f, MainActivity.ACCENT, true).apply { setPadding(0, dpv(8), 0, 0) })
    if (tplOpts.format !in t.formats.indices) tplOpts.format = 0
    c.addView(chipRowv(t.formats.mapIndexed { i, f -> chipv(f.first, tplOpts.format == i) { tplOpts.format = i; tplBuilt = ""; rerender() } }))
    c.addView(tvv("3. Paneles", 15f, MainActivity.ACCENT, true).apply { setPadding(0, dpv(8), 0, 0) })
    if (tplOpts.panels !in t.panels.indices) tplOpts.panels = 0
    c.addView(chipRowv(t.panels.mapIndexed { i, f -> chipv(f.first, tplOpts.panels == i) { tplOpts.panels = i; tplBuilt = ""; rerender() } }))
    c.addView(tvv("4. Opciones", 15f, MainActivity.ACCENT, true).apply { setPadding(0, dpv(8), 0, 0) })
    c.addView(check("Fondo blanco", tplOpts.whiteBg) { tplOpts.whiteBg = it; tplBuilt = "" })
    c.addView(check("Sin texto ni etiquetas", tplOpts.noText) { tplOpts.noText = it; tplBuilt = "" })
    c.addView(check("Bloqueo de identidad (rostro)", tplOpts.identity) { tplOpts.identity = it; tplBuilt = "" })
    c.addView(check("Bloqueo de cuerpo", tplOpts.body) { tplOpts.body = it; tplBuilt = "" })
    c.addView(check("Bloqueo de ropa", tplOpts.clothing) { tplOpts.clothing = it; tplBuilt = "" })
    c.addView(check("Incluir negativo", tplOpts.negative) { tplOpts.negative = it; tplBuilt = "" })
    root.addView(c)
    root.addView(btnv("Armar prompt", primary = true) { tplBuilt = TemplateBuilder.build(cat, tplOpts); tplBuiltFav = false; rerender() })
    if (tplBuilt.isNotBlank()) {
        val r = cardv()
        r.addView(tvv("Prompt armado · " + t.label, 15f, MainActivity.TEXT, true))
        r.addView(tvv(tplBuilt, 13f).apply { setTextIsSelectable(true); setPadding(0, dpv(6), 0, dpv(6)) })
        val saved = dataRef().prompts.firstOrNull { TextUtil.normalizePrompt(it.text) == TextUtil.normalizePrompt(tplBuilt) }
        r.addView(rowv(
            btnv("Copiar", primary = true) { copyv(tplBuilt) },
            btnv("Compartir") { sharev(tplBuilt) },
            btnv(if (saved?.favorite == true) "★" else "☆", color = MainActivity.GOLD) {
                val p = dataRef().prompts.firstOrNull { TextUtil.normalizePrompt(it.text) == TextUtil.normalizePrompt(tplBuilt) }
                if (p != null) p.favorite = !p.favorite
                else dataRef().prompts.add(0, Prompt(text = tplBuilt, tags = mutableListOf("plantilla", t.label, "constructor"), parts = mutableListOf(Part(tplBuilt, Cat.OTROS)), favorite = true))
                savev(); rerender()
            }
        ))
        r.addView(rowv(btnv(if (saved != null) "✓ En la biblioteca" else "Guardar en biblioteca") {
            if (saved != null) toastv("Ya está en la biblioteca")
            else {
                dataRef().prompts.add(0, Prompt(text = tplBuilt, tags = mutableListOf("plantilla", t.label, "constructor"), parts = mutableListOf(Part(tplBuilt, Cat.OTROS))))
                savev(); toastv("Guardado en la biblioteca")
            }
            rerender()
        }))
        root.addView(r)
    }
    root.addView(tvv("El constructor parte del prompt base de cada tipo y usa bloques textuales de tus documentos. Sin IA.", 12f, MainActivity.MUTED).apply { setPadding(0, dpv(8), 0, 0) })
}
