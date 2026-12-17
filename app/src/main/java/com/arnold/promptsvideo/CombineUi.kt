package com.arnold.promptsvideo

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Estado compartido: idioma que se muestra y prompts elegidos para combinar. */
object CombineState {
    /** Idioma en que se muestran los prompts: "es" o "en". */
    var viewLang = "es"
    val items = mutableListOf<Combiner.Item>()
    var selectLib = false
    var selectTpl = false
    var open = false
    var editEs: String? = null
    var editEn: String? = null

    fun index(key: String) = items.indexOfFirst { it.key == key }
    fun toggle(item: Combiner.Item) {
        val i = index(item.key)
        if (i >= 0) items.removeAt(i) else items.add(item)
        editEs = null; editEn = null
    }
    fun clear() { items.clear(); editEs = null; editEn = null; open = false }
}

/** Número de orden con círculo para la insignia de selección. */
fun orderBadge(n: Int): String = if (n in 1..20) "①②③④⑤⑥⑦⑧⑨⑩⑪⑫⑬⑭⑮⑯⑰⑱⑲⑳"[n - 1].toString() else n.toString()

/** Marca visualmente una tarjeta seleccionada (borde morado). */
fun MainActivity.markSelected(card: LinearLayout, selected: Boolean) {
    if (!selected) return
    card.background = GradientDrawable().apply {
        setColor(Color.parseColor("#2A2340"))
        cornerRadius = dpv(16).toFloat()
        setStroke(dpv(2), MainActivity.ACCENT2)
    }
}

fun MainActivity.selectChip(on: Boolean, onToggle: () -> Unit): View =
    chipv(if (on) "☑ Elegir para combinar: activo" else "☐ Elegir varios para combinar", on) { onToggle() }

/** Barra flotante inferior: «N seleccionados · Armar prompt». */
fun MainActivity.selectionBar(): View {
    val n = CombineState.items.size
    val bar = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply { setColor(MainActivity.ACCENT2); cornerRadius = dpv(24).toFloat() }
        setPadding(dpv(16), dpv(6), dpv(6), dpv(6))
        elevation = dpv(6).toFloat()
    }
    val label = TextView(this).apply {
        text = "$n seleccionado" + (if (n == 1) "" else "s") + " · Armar prompt ▸"
        textSize = 15f
        setTextColor(Color.parseColor("#1B1030"))
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setOnClickListener { CombineState.open = true; rerender() }
    }
    bar.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    bar.addView(TextView(this).apply {
        text = "✕"
        textSize = 18f
        setTextColor(Color.parseColor("#1B1030"))
        setPadding(dpv(14), dpv(8), dpv(14), dpv(8))
        setOnClickListener { CombineState.clear(); rerender() }
    })
    bar.setOnClickListener { CombineState.open = true; rerender() }
    return bar
}

private fun MainActivity.editor(initial: String, onChange: (String) -> Unit) = EditText(this).apply {
    setText(initial)
    setTextColor(MainActivity.TEXT)
    textSize = 13f
    background = GradientDrawable().apply { setColor(MainActivity.CARD2); cornerRadius = dpv(10).toFloat() }
    setPadding(dpv(10), dpv(8), dpv(10), dpv(8))
    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    minLines = 4
    gravity = Gravity.TOP
    addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: android.text.Editable?) { onChange(s?.toString() ?: "") }
    })
}

/** Pantalla Combinador: une los prompts elegidos en español e inglés. */
fun MainActivity.buildCombiner(): View {
    val sv = android.widget.ScrollView(this)
    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dpv(12), dpv(4), dpv(12), dpv(24)) }
    sv.addView(root)
    val items = CombineState.items
    root.addView(rowv(btnv("← Volver") { CombineState.open = false; rerender() }, btnv("Vaciar selección", color = MainActivity.DANGER) { CombineState.clear(); rerender() }))
    root.addView(tvv("Combinador · " + items.size + " prompt" + (if (items.size == 1) "" else "s"), 17f, MainActivity.TEXT, true))
    root.addView(tvv("Se unen en el orden elegido. Los negativos repetidos se juntan en uno solo, sin repetir.", 13f, MainActivity.MUTED))
    if (items.isEmpty()) {
        root.addView(tvv("No hay prompts elegidos. En Plantillas o Biblioteca activa «Elegir varios para combinar» y toca los prompts.", 14f, MainActivity.MUTED))
        return sv
    }
    val list = cardv()
    list.addView(tvv("Orden", 15f, MainActivity.ACCENT, true))
    items.forEachIndexed { i, it ->
        val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        line.addView(tvv(orderBadge(i + 1) + "  " + it.title, 14f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        fun small(label: String, f: () -> Unit) = TextView(this).apply {
            text = label; textSize = 17f; setTextColor(MainActivity.ACCENT); setPadding(dpv(10), dpv(8), dpv(10), dpv(8))
            setOnClickListener { f(); CombineState.editEs = null; CombineState.editEn = null; rerender() }
        }
        if (i > 0) line.addView(small("↑") { java.util.Collections.swap(items, i, i - 1) })
        if (i < items.size - 1) line.addView(small("↓") { java.util.Collections.swap(items, i, i + 1) })
        line.addView(small("✕") { items.removeAt(i) }.apply { setTextColor(MainActivity.DANGER) })
        list.addView(line)
    }
    root.addView(list)

    val merged = Combiner.merge(items)
    val es = CombineState.editEs ?: merged.es
    val en = CombineState.editEn ?: merged.en
    val r = cardv()
    r.addView(tvv("Prompt combinado en español (puedes editarlo)", 14f, MainActivity.ACCENT2, true))
    r.addView(editor(es) { CombineState.editEs = it })
    r.addView(tvv("Combined prompt in English (editable)", 14f, MainActivity.ACCENT2, true).apply { setPadding(0, dpv(10), 0, 0) })
    r.addView(editor(en) { CombineState.editEn = it })
    fun curEs() = CombineState.editEs ?: merged.es
    fun curEn() = CombineState.editEn ?: merged.en
    r.addView(rowv(btnv("Copiar ES", primary = true) { copyv(curEs()) }, btnv("Copiar EN", primary = true) { copyv(curEn()) }))
    r.addView(rowv(
        btnv("Compartir") { sharev(if (CombineState.viewLang == "en") curEn() else curEs()) },
        btnv("Guardar en Biblioteca") {
            val e = curEn().trim(); val s = curEs().trim()
            if (e.isEmpty() && s.isEmpty()) { toastv("El prompt está vacío"); return@btnv }
            val d = dataRef()
            if (d.prompts.any { TextUtil.normalizePrompt(it.text) == TextUtil.normalizePrompt(e) }) { toastv("Ya está en la biblioteca"); return@btnv }
            val tpl = items.any { it.key.startsWith("tpl:") || it.key.startsWith("libt:") }
            val tags = if (tpl) mutableListOf("plantilla", "combinado") else mutableListOf("combinado")
            val parts = if (tpl) mutableListOf(Part(e, Cat.OTROS)) else Splitter.split(e)
            d.prompts.add(0, Prompt(text = e, tags = tags, parts = parts, textEs = s, textEn = e))
            savev(); toastv("Guardado en la biblioteca")
        }
    ))
    if (CombineState.editEs != null || CombineState.editEn != null)
        r.addView(btnv("Volver al texto unido automáticamente") { CombineState.editEs = null; CombineState.editEn = null; rerender() })
    root.addView(r)
    return sv
}
