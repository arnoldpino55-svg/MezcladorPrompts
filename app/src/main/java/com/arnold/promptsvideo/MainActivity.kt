package com.arnold.promptsvideo

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.bottomnavigation.BottomNavigationView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var data: AppData
    private lateinit var content: FrameLayout
    private lateinit var nav: BottomNavigationView
    private lateinit var backupBtn: Button
    private lateinit var langBtn: Button
    private var tab = R_LIB

    // Biblioteca
    private var libSearch = ""
    private var libTag: String? = null
    private val expanded = HashSet<String>()

    // Generador
    private val rules = mutableMapOf<Cat, CatRule>()
    private var genCount = 5
    private val genTags = mutableSetOf<String>()
    private var genMode = GenMode.TOMA_FIEL
    private var genBaseId: String? = null
    private var genShowAdvanced = false
    private var results = mutableListOf<GenItem>()
    private var generatedOnce = false

    // Historial
    private var histFavOnly = false

    private var pendingExport: String? = null

    companion object {
        const val R_LIB = 1
        const val R_GEN = 2
        const val R_FAV = 3
        const val R_HIST = 4
        const val R_BACKUP = 5
        const val R_TPL = 6
        const val REQ_IMPORT_PROMPTS = 10
        const val REQ_EXPORT = 11
        const val REQ_IMPORT_BACKUP = 12

        val BG = Color.parseColor("#0E0F13")
        val CARD = Color.parseColor("#1A1C23")
        val CARD2 = Color.parseColor("#242733")
        val ACCENT = Color.parseColor("#8AB4F8")
        val ACCENT2 = Color.parseColor("#C58AF9")
        val TEXT = Color.parseColor("#E8EAED")
        val MUTED = Color.parseColor("#9AA0A6")
        val DANGER = Color.parseColor("#F28B82")
        val GOLD = Color.parseColor("#FDD663")

        val CAT_COLORS = mapOf(
            Cat.PERSONAJE to "#8AB4F8", Cat.ACCION to "#81C995", Cat.LUGAR to "#78D9EC", Cat.PLANO to "#FDD663",
            Cat.CAMARA to "#FFB86B", Cat.LUZ to "#FFF475", Cat.ESTILO to "#C58AF9", Cat.RITMO to "#F6AEA9",
            Cat.NEGATIVO to "#F28B82", Cat.OTROS to "#9AA0A6"
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        data = Store.load(this)
        for (c in Cat.entries) rules[c] = CatRule()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
        }
        val header = TextView(this).apply {
            text = "Mezclador de Prompts"
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(TEXT)
            setPadding(dp(16), dp(8), dp(8), dp(8))
        }
        // Respaldo vive en la barra superior: la barra inferior admite como máximo 5 pestañas.
        backupBtn = btn("💾 Respaldo") {
            tab = R_BACKUP
            render()
        }
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), dp(10), 0)
        }
        headerRow.addView(header, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        langBtn = btn("🌐 " + CombineState.viewLang.uppercase()) {
            CombineState.viewLang = if (CombineState.viewLang == "es") "en" else "es"
            langBtn.text = "🌐 " + CombineState.viewLang.uppercase()
            toast(if (CombineState.viewLang == "es") "Mostrando en español" else "Mostrando en inglés (English)")
            render()
        }
        headerRow.addView(langBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, dp(6), 0) })
        headerRow.addView(backupBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(headerRow)
        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        nav = BottomNavigationView(this).apply {
            setBackgroundColor(CARD)
            inflateMenu(com.arnold.promptsvideo.R.menu.bottom_nav)
            itemIconTintList = ColorStateList.valueOf(ACCENT)
            itemTextColor = ColorStateList.valueOf(TEXT)
            labelVisibilityMode = BottomNavigationView.LABEL_VISIBILITY_LABELED
            setOnItemSelectedListener { item ->
                CombineState.open = false
                tab = when (item.itemId) {
                    com.arnold.promptsvideo.R.id.nav_lib -> R_LIB
                    com.arnold.promptsvideo.R.id.nav_gen -> R_GEN
                    com.arnold.promptsvideo.R.id.nav_fav -> R_FAV
                    com.arnold.promptsvideo.R.id.nav_hist -> R_HIST
                    com.arnold.promptsvideo.R.id.nav_tpl -> R_TPL
                    else -> R_HIST
                }
                render()
                true
            }
            // Si se está viendo Respaldo y se toca la pestaña que ya estaba marcada, vuelve a esa pestaña.
            setOnItemReselectedListener {
                if (tab == R_BACKUP || CombineState.open) {
                    CombineState.open = false
                    tab = tabForNavId(it.itemId)
                    render()
                }
            }
        }
        root.addView(nav, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(root)
        render()
    }

    // ---------- utilidades de UI ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun save() = Store.save(this, data)

    private fun tv(s: String, size: Float = 15f, color: Int = TEXT, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun rounded(color: Int, radius: Int = 14, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun btn(label: String, primary: Boolean = false, color: Int? = null, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        minHeight = dp(44)
        minimumHeight = dp(44)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        background = rounded(if (primary) ACCENT else CARD2, 12)
        setTextColor(if (primary) Color.parseColor("#0B1A33") else (color ?: TEXT))
        setOnClickListener { onClick() }
    }

    private fun row(vararg views: View, weights: Boolean = true) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        views.forEachIndexed { i, v ->
            val lp = if (weights) LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            else LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(if (i == 0) 0 else dp(4), dp(2), 0, dp(2))
            addView(v, lp)
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(CARD, 16)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, dp(6), 0, dp(6))
        }
    }

    private fun chip(label: String, selected: Boolean, color: Int = ACCENT, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 13f
        setPadding(dp(12), dp(7), dp(12), dp(7))
        background = rounded(if (selected) color else CARD2, 20, if (selected) null else Color.parseColor("#3A3D4A"))
        setTextColor(if (selected) Color.parseColor("#0B1A33") else TEXT)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, dp(3), dp(6), dp(3))
        }
    }

    private fun chipRow(chips: List<View>) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        val ll = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        chips.forEach { ll.addView(it) }
        addView(ll)
    }

    private fun edit(hint: String, initial: String = "", multi: Boolean = true) = EditText(this).apply {
        this.hint = hint
        setHintTextColor(MUTED)
        setText(initial)
        setTextColor(TEXT)
        textSize = 15f
        background = rounded(CARD2, 10)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        inputType = if (multi) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        else InputType.TYPE_CLASS_TEXT
        if (multi) { minLines = 2; gravity = Gravity.TOP }
    }

    private fun dialogBox(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(10), dp(20), dp(4))
        views.forEach {
            addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp(4), 0, dp(4))
            })
        }
    }

    private fun spinner(items: List<String>, selected: Int) = Spinner(this).apply {
        val ad = object : ArrayAdapter<String>(this@MainActivity, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(TEXT); v.textSize = 14f
                return v
            }
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.setTextColor(TEXT); v.setBackgroundColor(CARD2); v.setPadding(dp(12), dp(12), dp(12), dp(12))
                return v
            }
        }
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        adapter = ad
        background = rounded(CARD2, 10)
        setPopupBackgroundDrawable(rounded(CARD2, 10))
        if (selected in items.indices) setSelection(selected)
    }

    private fun parseTags(s: String): MutableList<String> =
        s.split(",", ";", "#").map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { TextUtil.norm(it) }.toMutableList()

    private fun fmtDate(t: Long) = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "CL")).format(Date(t))

    private fun scroll(build: LinearLayout.() -> Unit): ScrollView {
        val sv = ScrollView(this)
        val ll = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(90))
        }
        ll.build()
        sv.addView(ll)
        sv.isFillViewport = true
        return sv
    }

    private fun tabForNavId(id: Int): Int = when (id) {
        com.arnold.promptsvideo.R.id.nav_lib -> R_LIB
        com.arnold.promptsvideo.R.id.nav_gen -> R_GEN
        com.arnold.promptsvideo.R.id.nav_fav -> R_FAV
        com.arnold.promptsvideo.R.id.nav_tpl -> R_TPL
        else -> R_HIST
    }

    private fun render() {
        if (::backupBtn.isInitialized) backupBtn.background = rounded(if (tab == R_BACKUP) ACCENT else CARD2, 12)
        if (::backupBtn.isInitialized) backupBtn.setTextColor(if (tab == R_BACKUP) Color.parseColor("#0B1A33") else TEXT)
        content.removeAllViews()
        if (CombineState.open) {
            content.addView(buildCombiner())
            return
        }
        val v = when (tab) {
            R_LIB -> buildLibrary()
            R_GEN -> buildGenerator()
            R_FAV -> buildFavorites()
            R_HIST -> buildHistory()
            R_TPL -> buildTemplates()
            else -> buildBackup()
        }
        content.addView(v)
        if (CombineState.items.isNotEmpty() && (tab == R_LIB || tab == R_TPL)) {
            content.addView(selectionBar(), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
                setMargins(dp(12), 0, dp(12), dp(10))
            })
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (CombineState.open) { CombineState.open = false; render(); return }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    // ---------- Biblioteca ----------
    private fun addPrompts(items: List<Pair<String, List<String>>>, extraTags: List<String>): Int {
        var added = 0
        val existing = data.prompts.map { TextUtil.normalizePrompt(it.text) }.toMutableSet()
        for ((text, tags) in items) {
            val t = text.trim()
            if (t.isEmpty()) continue
            val k = TextUtil.normalizePrompt(t)
            if (k in existing) continue
            existing.add(k)
            val allTags = (tags + extraTags).distinctBy { TextUtil.norm(it) }.toMutableList()
            val parts = if (allTags.any { TextUtil.norm(it) == "plantilla" }) mutableListOf(Part(t, Cat.OTROS)) else Splitter.split(t)
            data.prompts.add(0, Prompt(text = t, tags = allTags, parts = parts).also { it.fillLangs() })
            added++
        }
        if (added > 0) save()
        return added
    }

    private fun buildLibrary(): View = scroll {
        addView(tv("Biblioteca · " + data.prompts.size + " prompts", 17f, TEXT, true))
        addView(tv("Guarda aquí los prompts que ya usaste. Pégalos en español o en inglés: el otro idioma se completa con el glosario y lo puedes corregir en «Editar».", 13f, MUTED))
        addView(row(
            btn("＋ Pegar prompts", primary = true) { showPasteDialog() },
            btn("Importar archivo") { openFile(REQ_IMPORT_PROMPTS, arrayOf("text/plain", "application/json", "application/octet-stream", "*/*")) }
        ))
        val search = edit("Buscar en la biblioteca…", libSearch, multi = false)
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                libSearch = s?.toString() ?: ""
                refreshList?.invoke()
            }
        })
        addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(6), 0, dp(4)) })

        val tags = Generator.allTags(data.prompts)
        if (libTag != null && tags.none { TextUtil.norm(it) == TextUtil.norm(libTag!!) }) libTag = null
        if (tags.isNotEmpty()) {
            val chips = mutableListOf<View>()
            chips.add(chip("Todas", libTag == null) { libTag = null; render() })
            tags.forEach { t -> chips.add(chip("#" + t, libTag != null && TextUtil.norm(libTag!!) == TextUtil.norm(t)) { libTag = t; render() }) }
            addView(chipRow(chips))
        }
        addView(chipRow(listOf(selectChip(CombineState.selectLib) { CombineState.selectLib = !CombineState.selectLib; render() })))
        if (CombineState.selectLib) addView(tv("Toca los prompts en el orden en que quieres unirlos.", 12f, GOLD))
        val listHolder = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
        addView(listHolder)
        refreshList = {
            listHolder.removeAllViews()
            val q = TextUtil.norm(libSearch)
            val shown = data.prompts.filter { p ->
                (q.isEmpty() || TextUtil.norm(p.text).contains(q) || TextUtil.norm(p.textEs).contains(q) || TextUtil.norm(p.textEn).contains(q) || p.tags.any { TextUtil.norm(it).contains(q) }) &&
                    (libTag == null || p.tags.any { TextUtil.norm(it) == TextUtil.norm(libTag!!) })
            }
            if (shown.isEmpty()) listHolder.addView(tv(if (data.prompts.isEmpty()) "Todavía no hay prompts. Toca «Pegar prompts» para empezar." else "No hay resultados.", 14f, MUTED).apply { setPadding(0, dp(16), 0, 0) })
            shown.forEach { listHolder.addView(promptCard(it)) }
        }
        refreshList?.invoke()
    }

    private var refreshList: (() -> Unit)? = null

    private fun promptCard(p: Prompt): View {
        val c = card()
        val lang = CombineState.viewLang
        val key = (if (p.isTemplate()) "libt:" else "lib:") + p.id
        val sel = CombineState.index(key)
        markSelected(c, sel >= 0)
        if (sel >= 0) c.addView(tv(orderBadge(sel + 1) + " elegido para combinar", 13f, ACCENT2, true))
        val shown = p.textOf(lang)
        c.addView(tv(if (p.isTemplate() && shown.length > 400 && p.id !in expanded) shown.take(400) + "…" else shown, 15f))
        if (p.isAuto(lang)) c.addView(tv("Traducción aproximada con el glosario · corrígela en «Editar»", 11f, GOLD))
        if (p.tags.isNotEmpty()) c.addView(tv(p.tags.joinToString("  ") { "#" + it }, 13f, ACCENT).apply { setPadding(0, dp(4), 0, 0) })
        val isOpen = p.id in expanded
        val partsToggle = tv((if (isOpen) "▾ " else "▸ ") + "Partes (" + p.parts.size + ") · toca una parte para cambiarla", 13f, ACCENT2)
        partsToggle.setPadding(0, dp(8), 0, dp(4))
        partsToggle.setOnClickListener {
            if (isOpen) expanded.remove(p.id) else expanded.add(p.id)
            render()
        }
        c.addView(partsToggle)
        if (isOpen) {
            if (p.parts.isEmpty()) c.addView(tv("Sin partes.", 13f, MUTED))
            p.parts.forEachIndexed { idx, part ->
                val col = Color.parseColor(CAT_COLORS[part.cat])
                val line = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(8), dp(6), dp(8), dp(6))
                    background = rounded(CARD2, 10)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, dp(2), 0, dp(2)) }
                }
                val catLabel = TextView(this).apply {
                    text = part.cat.label
                    textSize = 11f
                    setTextColor(Color.parseColor("#0B1A33"))
                    background = rounded(col, 8)
                    setPadding(dp(6), dp(3), dp(6), dp(3))
                }
                val txt = tv(part.text, 14f).apply { setPadding(dp(8), 0, 0, 0) }
                line.addView(catLabel)
                line.addView(txt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                line.setOnClickListener { editPartDialog(p, idx) }
                c.addView(line)
            }
            val add = tv("＋ Agregar parte", 13f, ACCENT).apply { setPadding(0, dp(6), 0, dp(4)); setOnClickListener { editPartDialog(p, -1) } }
            c.addView(add)
        }
        if (CombineState.selectLib) {
            c.setOnClickListener { CombineState.toggle(libItem(p)); render() }
            c.addView(btn(if (sel >= 0) "✓ Elegido " + orderBadge(sel + 1) + " · tocar para quitar" else "＋ Elegir para combinar", primary = sel < 0) {
                CombineState.toggle(libItem(p)); render()
            })
        }
        c.addView(row(
            btn("Copiar ES", primary = true) { copy(p.full("es")) },
            btn("Copiar EN", primary = true) { copy(p.full("en")) }
        ))
        if (!p.isTemplate()) {
            c.addView(row(
                btn("🎬 Crear tomas", primary = false, color = ACCENT2) {
                    genMode = GenMode.TOMA_FIEL
                    genBaseId = p.id
                    tab = R_GEN
                    nav.selectedItemId = com.arnold.promptsvideo.R.id.nav_gen
                    doGenerate()
                }
            ))
        }
        c.addView(row(
            btn(if (p.favorite) "★" else "☆", color = GOLD) { p.favorite = !p.favorite; save(); render() },
            btn("Compartir") { share(p.full(lang)) },
            btn("Editar") { editPromptDialog(p) },
            btn("Borrar", color = DANGER) { confirmDeletePrompt(p) },
            weights = true
        ))
        return c
    }

    private fun libItem(p: Prompt) = Combiner.Item((if (p.isTemplate()) "libt:" else "lib:") + p.id,
        p.textOf("es").replace("\n", " ").let { if (it.length > 60) it.take(60) + "…" else it },
        p.textOf("es"), p.textOf("en"), p.negOf("es"), p.negOf("en"))

    private fun showPasteDialog() {
        val text = edit("Pega uno o varios prompts, en español o en inglés.\nSepara varios prompts con una línea en blanco.")
        text.minLines = 6
        val tags = edit("Etiquetas (opcional), separadas por coma. Ej.: playa, noche", multi = false)
        AlertDialog.Builder(this)
            .setTitle("Agregar prompts")
            .setView(dialogBox(text, tags))
            .setPositiveButton("Guardar") { _, _ ->
                val items = Splitter.splitMultiPaste(text.text.toString()).map { it to emptyList<String>() }
                val n = addPrompts(items, parseTags(tags.text.toString()))
                val skipped = items.size - n
                toast(if (n == 0) "No se agregó nada" + (if (skipped > 0) " (ya existían)" else "") else "Se agregaron $n prompt(s)" + (if (skipped > 0) ", $skipped repetido(s) omitido(s)" else ""))
                render()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun editPromptDialog(p: Prompt) {
        val es = edit("Texto en español", p.textEs)
        es.minLines = 3
        val en = edit("Text in English", p.textEn)
        en.minLines = 3
        val fillEn = btn("Completar inglés desde el español (glosario)") {
            val s = es.text.toString().trim()
            if (s.isEmpty()) toast("Primero escribe el texto en español") else en.setText(Glossary.toEnglish(s))
        }
        val fillEs = btn("Completar español desde el inglés (glosario)") {
            val s = en.text.toString().trim()
            if (s.isEmpty()) toast("Primero escribe el texto en inglés") else es.setText(Glossary.toSpanish(s))
        }
        val tags = edit("Etiquetas, separadas por coma", p.tags.joinToString(", "), multi = false)
        val resplit = CheckBox(this).apply {
            this.text = "Volver a separar en partes automáticamente"
            setTextColor(TEXT)
            isChecked = false
        }
        AlertDialog.Builder(this)
            .setTitle("Editar prompt")
            .setView(ScrollView(this).apply { addView(dialogBox(tv("Español", 13f, MUTED), es, fillEs, tv("English", 13f, MUTED), en, fillEn, tags, resplit)) })
            .setPositiveButton("Guardar") { _, _ ->
                val newEs = es.text.toString().trim()
                val newEn = en.text.toString().trim()
                if (newEs.isEmpty() && newEn.isEmpty()) { toast("El prompt no puede quedar vacío"); return@setPositiveButton }
                val wasEn = Lang.detect(p.text) == "en" || p.isTemplate()
                val newText = if (wasEn) newEn.ifEmpty { newEs } else newEs.ifEmpty { newEn }
                p.textEs = newEs
                p.textEn = newEn
                val changed = newText != p.text
                p.text = newText
                p.tags = parseTags(tags.text.toString())
                if (changed || resplit.isChecked || p.parts.isEmpty()) {
                    p.parts = if (p.isTemplate()) mutableListOf(Part(newText, Cat.OTROS)) else Splitter.split(newText)
                }
                save(); render()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmDeletePrompt(p: Prompt) {
        AlertDialog.Builder(this)
            .setTitle("Borrar prompt")
            .setMessage("¿Seguro que quieres borrar este prompt de la biblioteca?")
            .setPositiveButton("Borrar") { _, _ -> data.prompts.remove(p); save(); render() }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun editPartDialog(p: Prompt, idx: Int) {
        val part = if (idx >= 0) p.parts[idx] else Part("", Cat.OTROS)
        val text = edit("Texto de la parte", part.text)
        val cats = Cat.entries.toList()
        val sp = spinner(cats.map { it.label }, cats.indexOf(part.cat))
        val b = AlertDialog.Builder(this)
            .setTitle(if (idx >= 0) "Revisar parte" else "Nueva parte")
            .setView(dialogBox(text, tv("Categoría", 13f, MUTED), sp))
            .setPositiveButton("Guardar") { _, _ ->
                val t = text.text.toString().trim()
                val c = cats[sp.selectedItemPosition.coerceIn(0, cats.size - 1)]
                if (t.isEmpty()) { toast("La parte está vacía"); return@setPositiveButton }
                if (idx >= 0) { part.text = t; part.cat = c } else p.parts.add(Part(t, c))
                save(); render()
            }
            .setNegativeButton("Cancelar", null)
        if (idx >= 0) b.setNeutralButton("Quitar parte") { _, _ -> p.parts.removeAt(idx); save(); render() }
        b.show()
    }

    // ---------- Generador ----------
    private fun pickBasePrompt(nonTemplates: List<Prompt>) {
        val lang = CombineState.viewLang
        val labels = mutableListOf("Cualquier prompt tuyo")
        nonTemplates.forEach { p ->
            val snippet = p.textOf(lang).replace("\n", " ").trim()
            labels.add(if (snippet.length > 72) snippet.take(72) + "…" else snippet)
        }
        val currentIdx = if (genBaseId == null) 0 else (nonTemplates.indexOfFirst { it.id == genBaseId } + 1).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Basado en:")
            .setSingleChoiceItems(labels.toTypedArray(), currentIdx) { d, which ->
                genBaseId = if (which == 0) null else nonTemplates[which - 1].id
                d.dismiss()
                render()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun buildGenerator(): View = scroll {
        addView(tv("Generar prompts nuevos", 17f, TEXT, true))
        val isShot = genMode != GenMode.MEZCLA_LIBRE
        addView(chipRow(listOf(
            chip("🎬 Toma de video escrita", isShot, ACCENT2) {
                if (genMode == GenMode.MEZCLA_LIBRE) { genMode = GenMode.TOMA_FIEL; render() }
            },
            chip("🧩 Mezcla libre", !isShot, ACCENT) {
                if (genMode != GenMode.MEZCLA_LIBRE) { genMode = GenMode.MEZCLA_LIBRE; render() }
            }
        )))

        val nonTemplates = data.prompts.filter { !it.isTemplate() }
        if (genBaseId != null && nonTemplates.none { it.id == genBaseId }) genBaseId = null

        if (isShot) {
            val shotCard = card()
            shotCard.addView(tv("Redacta tomas completas con sentido (en español e inglés) a partir de tus prompts.", 13f, MUTED))

            val lang = CombineState.viewLang
            val basePrompt = genBaseId?.let { id -> nonTemplates.firstOrNull { it.id == id } }
            val baseLabel = if (basePrompt == null) "Cualquier prompt tuyo"
            else basePrompt.textOf(lang).replace("\n", " ").trim().let { if (it.length > 64) it.take(64) + "…" else it }
            shotCard.addView(tv("Basado en:", 14f, ACCENT, true).apply { setPadding(0, dp(8), 0, dp(2)) })
            shotCard.addView(tv("$baseLabel  ▾", 14f, TEXT).apply {
                background = rounded(CARD2, 10)
                setPadding(dp(10), dp(9), dp(10), dp(9))
                setOnClickListener { pickBasePrompt(nonTemplates) }
            })

            shotCard.addView(tv("Coherencia:", 14f, ACCENT, true).apply { setPadding(0, dp(10), 0, dp(2)) })
            shotCard.addView(chipRow(listOf(
                chip("Fiel al original", genMode == GenMode.TOMA_FIEL, ACCENT2) { genMode = GenMode.TOMA_FIEL; render() },
                chip("Escena nueva coherente", genMode == GenMode.TOMA_COHERENTE, ACCENT2) { genMode = GenMode.TOMA_COHERENTE; render() }
            )))
            shotCard.addView(tv(
                if (genMode == GenMode.TOMA_FIEL) "Mantiene el sujeto y la escena del prompt elegido y varía plano, cámara, luz compatible, estilo y ritmo."
                else "Combina escenas de tus prompts solo cuando coinciden en hora del día y entorno (sin mezclar día/noche ni interior/exterior).",
                12f, MUTED
            ).apply { setPadding(0, dp(2), 0, 0) })
            addView(shotCard)

            addView(tv((if (genShowAdvanced) "▾ " else "▸ ") + "Ajustes avanzados por categoría (opcional)", 13f, ACCENT).apply {
                setPadding(dp(4), dp(8), dp(4), dp(4))
                setOnClickListener { genShowAdvanced = !genShowAdvanced; render() }
            })
        } else {
            addView(tv("Elige para cada categoría: Aleatorio, Fijo (una parte concreta) o Excluir.", 13f, MUTED))
        }

        val pools = Generator.pool(data.prompts, genTags, false)
        if (!isShot || genShowAdvanced) for (c in Cat.UI_ORDER) {
            val rule = rules[c]!!
            val pool = pools[c] ?: emptyList()
            val c0 = card()
            val col = Color.parseColor(CAT_COLORS[c])
            c0.addView(row(tv(c.label, 15f, col, true), tv(pool.size.toString() + " partes", 12f, MUTED), weights = false).apply {
                (getChildAt(1).layoutParams as LinearLayout.LayoutParams).weight = 0f
            })
            val modes = listOf(Mode.ALEATORIO to "Aleatorio", Mode.FIJO to "Fijo", Mode.EXCLUIR to "Excluir")
            c0.addView(chipRow(modes.map { (m, label) ->
                chip(label, rule.mode == m, col) {
                    rule.mode = m
                    if (m == Mode.FIJO && rule.fixed == null) pickFixed(c, pool) else render()
                }
            }))
            if (rule.mode == Mode.FIJO) {
                val label = rule.fixed?.let { "Fijo: $it  ✎" } ?: "Toca para elegir una parte"
                c0.addView(tv(label, 14f, TEXT).apply {
                    background = rounded(CARD2, 10)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    setOnClickListener { pickFixed(c, pool) }
                })
            }
            if (rule.mode == Mode.ALEATORIO && pool.isEmpty()) c0.addView(tv("No hay partes en esta categoría; se omitirá.", 12f, MUTED))
            addView(c0)
        }

        val opt = card()
        val countLabel = tv("Variaciones: $genCount", 15f, TEXT, true)
        opt.addView(countLabel)
        opt.addView(SeekBar(this@MainActivity).apply {
            max = 19
            progress = genCount - 1
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    genCount = progress + 1
                    countLabel.text = "Variaciones: $genCount"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        val tags = Generator.allTags(data.prompts)
        if (tags.isNotEmpty()) {
            opt.addView(tv("Usar solo prompts con estas etiquetas (opcional):", 13f, MUTED).apply { setPadding(0, dp(6), 0, 0) })
            opt.addView(chipRow(tags.map { t ->
                val sel = genTags.any { TextUtil.norm(it) == TextUtil.norm(t) }
                chip("#" + t, sel) {
                    if (sel) genTags.removeAll { TextUtil.norm(it) == TextUtil.norm(t) } else genTags.add(t)
                    render()
                }
            }))
        }
        addView(opt)

        addView(row(
            btn(if (generatedOnce) "Regenerar" else "Generar", primary = true) { doGenerate() }
        ))

        if (generatedOnce) {
            addView(tv("Resultados (" + results.size + ")", 16f, TEXT, true).apply { setPadding(0, dp(10), 0, 0) })
            if (results.isEmpty()) addView(tv("No se pudo generar nada. Revisa que haya prompts en la biblioteca, que alguna categoría no esté excluida o cambia el filtro de etiquetas.", 14f, MUTED))
            results.forEach { addView(resultCard(it)) }
        }
    }

    private fun pickFixed(c: Cat, pool: List<String>) {
        val rule = rules[c]!!
        if (pool.isEmpty()) {
            toast("No hay partes en «" + c.label + "» con el filtro actual")
            rule.mode = Mode.ALEATORIO
            render()
            return
        }
        val checked = pool.indexOf(rule.fixed).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Elegir parte fija: " + c.label)
            .setSingleChoiceItems(pool.toTypedArray(), checked) { d, which ->
                rule.fixed = pool[which]
                rule.mode = Mode.FIJO
                d.dismiss()
                render()
            }
            .setNegativeButton("Cancelar") { _, _ -> if (rule.fixed == null) rule.mode = Mode.ALEATORIO; render() }
            .show()
    }

    private fun doGenerate() {
        val opts = GenOptions(count = genCount, rules = rules, tags = genTags, genMode = genMode, basePromptId = genBaseId)
        results = Generator.generate(data, opts).toMutableList()
        generatedOnce = true
        if (results.isNotEmpty()) {
            data.history.addAll(0, results.map { it.copy() })
            while (data.history.size > 500) data.history.removeAt(data.history.size - 1)
            save()
        }
        render()
    }

    private fun findHistory(item: GenItem): GenItem? = data.history.firstOrNull { it.id == item.id }

    private fun inLibrary(text: String) = data.prompts.any { TextUtil.normalizePrompt(it.text) == TextUtil.normalizePrompt(text) }

    private fun resultCard(item: GenItem): View {
        val c = card()
        val lang = CombineState.viewLang
        c.addView(tv(item.textOf(lang), 15f))
        if (item.negative.isNotBlank()) c.addView(tv((if (lang == "en") "Negative prompt: " else "Prompt negativo: ") + item.negOf(lang), 13f, DANGER).apply { setPadding(0, dp(4), 0, 0) })
        val fav = findHistory(item)?.favorite ?: item.favorite
        val saved = inLibrary(item.text)
        c.addView(row(
            btn("Copiar ES", primary = true) { copy(item.full("es")) },
            btn("Copiar EN", primary = true) { copy(item.full("en")) }
        ))
        c.addView(row(
            btn("Compartir") { share(item.full(lang)) },
            btn(if (fav) "★" else "☆", color = GOLD) {
                val h = findHistory(item)
                if (h != null) h.favorite = !h.favorite else { item.favorite = !item.favorite; data.history.add(0, item) }
                save(); render()
            },
            weights = false
        ).apply { (0 until childCount).forEach { (getChildAt(it).layoutParams as LinearLayout.LayoutParams).weight = 1f } })
        c.addView(row(btn(if (saved) "✓ En la biblioteca" else "Guardar en biblioteca") {
            if (saved) { toast("Ya está en la biblioteca"); return@btn }
            val n = addPrompts(listOf(item.text to emptyList()), emptyList())
            // conservar negativo como parte
            val sp = if (n > 0) data.prompts.firstOrNull { TextUtil.normalizePrompt(it.text) == TextUtil.normalizePrompt(item.text) } else null
            if (sp != null) {
                sp.textEs = item.textOf("es"); sp.textEn = item.textOf("en")
                if (item.negative.isNotBlank()) {
                    sp.parts.add(Part(item.negative, Cat.NEGATIVO))
                    sp.negEs = item.negOf("es"); sp.negEn = item.negOf("en")
                }
                save()
            }
            toast(if (n > 0) "Guardado en la biblioteca" else "Ya estaba en la biblioteca")
            render()
        }))
        return c
    }

    // ---------- Favoritos / Historial ----------
    private fun buildFavorites(): View = scroll {
        val favPrompts = data.prompts.filter { it.favorite }
        val favGen = data.history.filter { it.favorite }
        addView(tv("Favoritos", 17f, TEXT, true))
        if (favPrompts.isEmpty() && favGen.isEmpty()) addView(tv("Todavía no tienes favoritos. Toca ☆ en un prompt o en un resultado.", 14f, MUTED).apply { setPadding(0, dp(12), 0, 0) })
        if (favGen.isNotEmpty()) {
            addView(tv("Prompts generados favoritos (" + favGen.size + ")", 15f, ACCENT2, true).apply { setPadding(0, dp(8), 0, 0) })
            favGen.forEach { addView(resultCard(it)) }
        }
        if (favPrompts.isNotEmpty()) {
            addView(tv("Prompts de la biblioteca favoritos (" + favPrompts.size + ")", 15f, ACCENT2, true).apply { setPadding(0, dp(8), 0, 0) })
            favPrompts.forEach { addView(promptCard(it)) }
        }
    }

    private fun buildHistory(): View = scroll {
        addView(tv("Historial de generados (" + data.history.size + ")", 17f, TEXT, true))
        addView(row(
            chip(if (histFavOnly) "Mostrando solo favoritos" else "Mostrar solo favoritos", histFavOnly, GOLD) { histFavOnly = !histFavOnly; render() },
            btn("Vaciar historial", color = DANGER) {
                if (data.history.isEmpty()) return@btn
                AlertDialog.Builder(this@MainActivity).setTitle("Vaciar historial")
                    .setMessage("Se borrará el historial. Los favoritos del historial también se borrarán. La biblioteca no cambia.")
                    .setPositiveButton("Vaciar") { _, _ -> data.history.clear(); save(); render() }
                    .setNegativeButton("Cancelar", null).show()
            },
            weights = false
        ))
        val list = if (histFavOnly) data.history.filter { it.favorite } else data.history
        if (list.isEmpty()) addView(tv("Aún no hay prompts generados.", 14f, MUTED).apply { setPadding(0, dp(12), 0, 0) })
        list.forEach { h ->
            val c = resultCard(h) as LinearLayout
            c.addView(tv(fmtDate(h.created), 11f, MUTED), 0)
            addView(c)
        }
    }

    // ---------- Respaldo ----------
    private fun buildBackup(): View = scroll {
        addView(tv("Respaldo", 17f, TEXT, true))
        addView(tv("Exporta todos tus datos (biblioteca, partes, etiquetas, favoritos e historial) a un archivo JSON, o recupéralos desde un respaldo.", 14f, MUTED))
        val c = card()
        c.addView(tv("Prompts en biblioteca: " + data.prompts.size, 14f))
        c.addView(tv("Prompts generados en historial: " + data.history.size, 14f))
        c.addView(tv("Favoritos: " + (data.prompts.count { it.favorite } + data.history.count { it.favorite }), 14f))
        addView(c)
        addView(btn("Exportar respaldo (JSON)", primary = true) {
            pendingExport = Store.toJson(data)
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "MezcladorPrompts_respaldo_" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json")
            }
            startActivityForResult(i, REQ_EXPORT)
        })
        addView(btn("Importar respaldo (JSON)") {
            AlertDialog.Builder(this@MainActivity).setTitle("Importar respaldo")
                .setMessage("«Reemplazar» borra los datos actuales y pone los del respaldo.\n«Combinar» agrega lo que falte sin borrar nada.")
                .setPositiveButton("Reemplazar") { _, _ -> backupReplace = true; openFile(REQ_IMPORT_BACKUP, arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }
                .setNeutralButton("Combinar") { _, _ -> backupReplace = false; openFile(REQ_IMPORT_BACKUP, arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }
                .setNegativeButton("Cancelar", null).show()
        })
        addView(tv("La app funciona sin internet y no usa inteligencia artificial. Nada sale de tu teléfono salvo lo que tú copies, compartas o exportes.", 12f, MUTED).apply { setPadding(0, dp(16), 0, 0) })
        addView(tv("Mezclador de Prompts 1.4", 12f, MUTED))
    }

    private var backupReplace = false

    private fun openFile(req: Int, types: Array<String>) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, types)
        }
        startActivityForResult(i, req)
    }

    private fun readUri(uri: Uri): String = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""

    private fun fileName(uri: Uri): String? {
        try {
            contentResolver.query(uri, null, null, null, null)?.use { cur ->
                val idx = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cur.moveToFirst()) return cur.getString(idx)
            }
        } catch (e: Exception) {}
        return uri.lastPathSegment
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, dataIntent: Intent?) {
        super.onActivityResult(requestCode, resultCode, dataIntent)
        if (resultCode != RESULT_OK) return
        val uri = dataIntent?.data ?: return
        try {
            when (requestCode) {
                REQ_IMPORT_PROMPTS -> {
                    val items = Store.parseImport(readUri(uri), fileName(uri))
                    if (items.isEmpty()) { toast("No se encontraron prompts en el archivo"); return }
                    val n = addPrompts(items, emptyList())
                    toast("Se importaron $n prompt(s)" + (if (items.size - n > 0) ", " + (items.size - n) + " repetido(s) omitido(s)" else ""))
                    tab = R_LIB; nav.selectedItemId = com.arnold.promptsvideo.R.id.nav_lib
                    render()
                }
                REQ_EXPORT -> {
                    val json = pendingExport ?: Store.toJson(data)
                    contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    pendingExport = null
                    toast("Respaldo exportado")
                }
                REQ_IMPORT_BACKUP -> {
                    val imported = Store.fromJson(readUri(uri))
                    if (backupReplace) {
                        data.prompts = imported.prompts
                        data.history = imported.history
                        data.seeded = true
                    } else {
                        val ids = data.prompts.map { it.id }.toMutableSet()
                        val texts = data.prompts.map { TextUtil.normalizePrompt(it.text) }.toMutableSet()
                        for (p in imported.prompts) {
                            val k = TextUtil.normalizePrompt(p.text)
                            if (k in texts) continue
                            if (p.id in ids) p.id = java.util.UUID.randomUUID().toString()
                            ids.add(p.id); texts.add(k)
                            data.prompts.add(p)
                        }
                        val hids = data.history.map { it.id }.toSet()
                        imported.history.filter { it.id !in hids }.forEach { data.history.add(it) }
                        data.history.sortByDescending { it.created }
                    }
                    // Los prompts de plantilla precargados se vuelven a agregar si el respaldo no los traía.
                    try { Store.addTemplates(data, tplCatalog()) } catch (e: Exception) {}
                    save()
                    toast("Respaldo importado: " + data.prompts.size + " prompts")
                    render()
                }
            }
        } catch (e: Exception) {
            toast("No se pudo leer o guardar el archivo: " + (e.message ?: "error"))
        }
    }

    private fun copy(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("prompt", text))
        toast("Copiado")
    }

    private fun share(text: String) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(i, "Compartir prompt"))
    }

    // Acceso para la pantalla de plantillas (TemplatesUi.kt)
    internal fun dpv(v: Int) = dp(v)
    internal fun tvv(s: String, size: Float = 15f, color: Int = TEXT, bold: Boolean = false) = tv(s, size, color, bold)
    internal fun btnv(label: String, primary: Boolean = false, color: Int? = null, onClick: () -> Unit) = btn(label, primary, color, onClick)
    internal fun rowv(vararg views: View) = row(*views)
    internal fun cardv() = card()
    internal fun chipv(label: String, selected: Boolean, onClick: () -> Unit) = chip(label, selected, ACCENT, onClick)
    internal fun chipRowv(chips: List<View>) = chipRow(chips)
    internal fun toastv(s: String) = toast(s)
    internal fun savev() = save()
    internal fun copyv(s: String) = copy(s)
    internal fun sharev(s: String) = share(s)
    internal fun dataRef() = data
    internal fun rerender() = render()
}
