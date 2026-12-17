package com.arnold.promptsvideo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Store {
    private const val FILE = "promptsvideo_data.json"

    fun load(ctx: Context): AppData {
        val catalog = try {
            TplCatalog.parse(ctx.assets.open("plantillas.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
        } catch (e: Exception) { null }
        val f = File(ctx.filesDir, FILE)
        val data = if (f.exists()) {
            try { fromJson(f.readText()) } catch (e: Exception) { AppData() }
        } else AppData()
        if (!data.seeded) {
            data.prompts.addAll(Generator.seeds())
            data.seeded = true
            save(ctx, data)
        }
        if (catalog != null && addTemplates(data, catalog)) save(ctx, data)
        return data
    }

    /**
     * Agrega a la biblioteca los prompts de plantilla que todavía no se agregaron, sin tocar lo que ya existe.
     * Los prompts de plantilla no se separan en partes (quedan como una sola parte en «Otros»),
     * así los prompts largos no llenan el generador con fragmentos.
     */
    /** Nombres de categoría de las versiones 1.1 y 1.2 (se reemplazan por los nuevos al actualizar). */
    val OLD_CAT_LABELS = setOf("Rostro 4×3", "Giro cuerpo 9:16", "Expresiones", "Editorial 16:9", "360°",
        "Afinar rostro/cuerpo/ropa", "Nitidez", "Negativo", "Otras hojas y guía")

    /** Deja un prompt de plantilla con el texto ES/EN y la categoría del catálogo actual. Devuelve true si cambió algo. */
    fun syncTemplate(p: Prompt, t: TplPrompt, catalog: TplCatalog): Boolean {
        val labels = OLD_CAT_LABELS.map { TextUtil.norm(it) }.toSet() + catalog.categories.map { TextUtil.norm(it.second) }
        val keepTags = p.tags.filter { TextUtil.norm(it) != "plantilla" && TextUtil.norm(it) !in labels }
        val tags = (listOf("plantilla", catalog.label(t.cat)) + keepTags).toMutableList()
        val parts = mutableListOf(Part(t.text, Cat.OTROS))
        if (t.neg.isNotBlank()) parts.add(Part(t.neg, Cat.NEGATIVO))
        val same = p.text == t.text && p.textEn == t.text && p.textEs == t.textEs && p.negEn == t.neg && p.negEs == t.negEs &&
            p.tags == tags && p.parts == parts
        if (same) return false
        p.text = t.text; p.textEn = t.text; p.textEs = t.textEs; p.negEn = t.neg; p.negEs = t.negEs
        p.tags = tags; p.parts = parts
        return true
    }

    fun addTemplates(data: AppData, catalog: TplCatalog): Boolean {
        var changed = false
        val texts = data.prompts.map { TextUtil.normalizePrompt(it.text) }.toMutableSet()
        for (t in catalog.prompts) {
            val k = TextUtil.normalizePrompt(t.text)
            // Plantillas ya guardadas (de versiones anteriores): se actualizan con ES/EN y la nueva categoría, sin perder favoritos.
            val existing = data.prompts.firstOrNull { it.id == "tpl_" + t.id }
                ?: data.prompts.firstOrNull { it.isTemplate() && TextUtil.normalizePrompt(it.text) == k }
            if (existing != null) {
                if (syncTemplate(existing, t, catalog)) changed = true
                if (data.templatesAdded.add(t.id)) changed = true
                continue
            }
            if (t.id in data.templatesAdded) continue
            data.templatesAdded.add(t.id)
            changed = true
            if (k in texts) continue
            texts.add(k)
            val p = Prompt(id = "tpl_" + t.id, text = t.text)
            syncTemplate(p, t, catalog)
            data.prompts.add(p)
        }
        if (!data.templatesSeeded) { data.templatesSeeded = true; changed = true }
        return changed
    }

    fun save(ctx: Context, data: AppData) {
        val f = File(ctx.filesDir, FILE)
        val tmp = File(ctx.filesDir, FILE + ".tmp")
        tmp.writeText(toJson(data))
        if (f.exists()) f.delete()
        tmp.renameTo(f)
    }

    fun toJson(d: AppData): String {
        val root = JSONObject()
        root.put("app", "MezcladorPrompts")
        root.put("version", 2)
        root.put("seeded", d.seeded)
        root.put("templatesSeeded", d.templatesSeeded)
        root.put("templatesAdded", JSONArray(d.templatesAdded.toList()))
        val pa = JSONArray()
        for (p in d.prompts) {
            val o = JSONObject()
            o.put("id", p.id); o.put("text", p.text); o.put("created", p.created); o.put("favorite", p.favorite)
            o.put("tags", JSONArray(p.tags))
            o.put("textEs", p.textEs); o.put("textEn", p.textEn)
            if (p.negEs.isNotBlank()) o.put("negEs", p.negEs)
            if (p.negEn.isNotBlank()) o.put("negEn", p.negEn)
            val parts = JSONArray()
            for (pt in p.parts) parts.put(JSONObject().put("text", pt.text).put("cat", pt.cat.key))
            o.put("parts", parts)
            pa.put(o)
        }
        root.put("prompts", pa)
        val ha = JSONArray()
        for (h in d.history) {
            ha.put(JSONObject().put("id", h.id).put("text", h.text).put("negative", h.negative)
                .put("created", h.created).put("favorite", h.favorite)
                .put("textEs", h.textEs).put("textEn", h.textEn).put("negEs", h.negEs).put("negEn", h.negEn))
        }
        root.put("history", ha)
        return root.toString(2)
    }

    private fun partsOf(o: JSONObject, text: String): MutableList<Part> {
        val arr = o.optJSONArray("parts") ?: return Splitter.split(text)
        val out = mutableListOf<Part>()
        for (i in 0 until arr.length()) {
            val po = arr.optJSONObject(i) ?: continue
            out.add(Part(po.optString("text"), Cat.fromKey(po.optString("cat"))))
        }
        return out
    }

    private fun tagsOf(o: JSONObject): MutableList<String> {
        val out = mutableListOf<String>()
        val arr = o.optJSONArray("tags")
        if (arr != null) for (i in 0 until arr.length()) arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { out.add(it) }
        else o.optString("tags").split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { out.add(it) }
        return out
    }

    /** Lee un respaldo completo. */
    fun fromJson(json: String): AppData {
        val root = JSONObject(json)
        val d = AppData()
        d.seeded = root.optBoolean("seeded", true)
        d.templatesSeeded = root.optBoolean("templatesSeeded", false)
        val ta = root.optJSONArray("templatesAdded")
        if (ta != null) for (i in 0 until ta.length()) d.templatesAdded.add(ta.optString(i))
        val pa = root.optJSONArray("prompts") ?: JSONArray()
        for (i in 0 until pa.length()) {
            val o = pa.optJSONObject(i) ?: continue
            val text = o.optString("text").ifBlank { o.optString("prompt") }
            if (text.isBlank()) continue
            d.prompts.add(Prompt(
                id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                text = text, tags = tagsOf(o), parts = partsOf(o, text),
                created = o.optLong("created", System.currentTimeMillis()),
                favorite = o.optBoolean("favorite", false),
                textEs = o.optString("textEs"), textEn = o.optString("textEn"),
                negEs = o.optString("negEs"), negEn = o.optString("negEn")).also { it.fillLangs() })
        }
        val ha = root.optJSONArray("history") ?: JSONArray()
        for (i in 0 until ha.length()) {
            val o = ha.optJSONObject(i) ?: continue
            val text = o.optString("text"); val neg = o.optString("negative")
            val g = GenItem(o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                text, neg, o.optLong("created", System.currentTimeMillis()),
                o.optBoolean("favorite", false),
                o.optString("textEs"), o.optString("textEn"), o.optString("negEs"), o.optString("negEn"))
            // Datos de v1.0–v1.2: se guarda el texto en su idioma; el otro se completa con el glosario al mostrarlo.
            if (g.textEs.isBlank() && g.textEn.isBlank() && text.isNotBlank()) { if (Lang.detect(text) == "es") g.textEs = text else g.textEn = text }
            if (g.negEs.isBlank() && g.negEn.isBlank() && neg.isNotBlank()) { if (Lang.detect(neg) == "es") g.negEs = neg else g.negEn = neg }
            d.history.add(g)
        }
        return d
    }

    /**
     * Lee prompts desde un archivo importado (.txt o .json).
     * Devuelve lista de pares (texto, etiquetas).
     */
    fun parseImport(content: String, fileName: String?): List<Pair<String, List<String>>> {
        val t = content.trim().removePrefix("\uFEFF")
        val looksJson = t.startsWith("{") || t.startsWith("[") || fileName?.lowercase()?.endsWith(".json") == true
        if (looksJson) {
            try {
                val out = mutableListOf<Pair<String, List<String>>>()
                if (t.startsWith("[")) readArray(JSONArray(t), out)
                else {
                    val o = JSONObject(t)
                    val arr = o.optJSONArray("prompts")
                    if (arr != null) readArray(arr, out)
                    else {
                        val text = o.optString("text").ifBlank { o.optString("prompt") }
                        if (text.isNotBlank()) out.add(text to tagsOf(o))
                    }
                }
                if (out.isNotEmpty()) return out
            } catch (e: Exception) { /* se trata como texto */ }
        }
        return Splitter.splitMultiPaste(t).map { it to emptyList() }
    }

    private fun readArray(arr: JSONArray, out: MutableList<Pair<String, List<String>>>) {
        for (i in 0 until arr.length()) {
            val s = arr.opt(i)
            if (s is String) { if (s.isNotBlank()) out.add(s.trim() to emptyList()) }
            else if (s is JSONObject) {
                val text = s.optString("text").ifBlank { s.optString("prompt") }
                if (text.isNotBlank()) out.add(text to tagsOf(s))
            }
        }
    }
}
