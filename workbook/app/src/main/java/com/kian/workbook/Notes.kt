package com.kian.workbook

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class TextItem(val id: String, val x: Float, val y: Float, val text: String)

/** type: 0 = circle, 1 = tick */
data class MarkItem(val id: String, val type: Int, val x: Float, val y: Float)

/** pts = x0,y0,x1,y1,... (all normalized 0..1 relative to page size) */
data class StrokeItem(val id: String, val pts: List<Float>)

data class PageNotes(
    val texts: List<TextItem> = emptyList(),
    val marks: List<MarkItem> = emptyList(),
    val strokes: List<StrokeItem> = emptyList()
) {
    fun isEmpty() = texts.isEmpty() && marks.isEmpty() && strokes.isEmpty()
}

fun newId(): String = UUID.randomUUID().toString().take(8)

fun PageNotes.toJson(): JSONObject {
    val o = JSONObject()
    val ta = JSONArray()
    for (t in texts) {
        ta.put(
            JSONObject()
                .put("id", t.id)
                .put("x", t.x.toDouble())
                .put("y", t.y.toDouble())
                .put("t", t.text)
        )
    }
    val ma = JSONArray()
    for (m in marks) {
        ma.put(
            JSONObject()
                .put("id", m.id)
                .put("k", m.type)
                .put("x", m.x.toDouble())
                .put("y", m.y.toDouble())
        )
    }
    val sa = JSONArray()
    for (s in strokes) {
        val pa = JSONArray()
        for (v in s.pts) pa.put(v.toDouble())
        sa.put(JSONObject().put("id", s.id).put("p", pa))
    }
    o.put("texts", ta)
    o.put("marks", ma)
    o.put("strokes", sa)
    return o
}

fun pageNotesFromJson(o: JSONObject): PageNotes {
    val texts = ArrayList<TextItem>()
    val marks = ArrayList<MarkItem>()
    val strokes = ArrayList<StrokeItem>()
    val ta = o.optJSONArray("texts")
    if (ta != null) {
        for (i in 0 until ta.length()) {
            val j = ta.getJSONObject(i)
            texts.add(
                TextItem(
                    j.optString("id", newId()),
                    j.getDouble("x").toFloat(),
                    j.getDouble("y").toFloat(),
                    j.optString("t", "")
                )
            )
        }
    }
    val ma = o.optJSONArray("marks")
    if (ma != null) {
        for (i in 0 until ma.length()) {
            val j = ma.getJSONObject(i)
            marks.add(
                MarkItem(
                    j.optString("id", newId()),
                    j.optInt("k", 0),
                    j.getDouble("x").toFloat(),
                    j.getDouble("y").toFloat()
                )
            )
        }
    }
    val sa = o.optJSONArray("strokes")
    if (sa != null) {
        for (i in 0 until sa.length()) {
            val j = sa.getJSONObject(i)
            val pa = j.getJSONArray("p")
            val pts = ArrayList<Float>(pa.length())
            for (k in 0 until pa.length()) pts.add(pa.getDouble(k).toFloat())
            strokes.add(StrokeItem(j.optString("id", newId()), pts))
        }
    }
    return PageNotes(texts, marks, strokes)
}

/** One small JSON file per PDF page: notes/p12.json */
class NotesStore(private val dir: File) {
    init {
        dir.mkdirs()
    }

    private fun file(p: Int) = File(dir, "p$p.json")

    @Synchronized
    fun load(p: Int): PageNotes {
        return try {
            val f = file(p)
            if (!f.exists()) PageNotes() else pageNotesFromJson(JSONObject(f.readText()))
        } catch (e: Exception) {
            PageNotes()
        }
    }

    @Synchronized
    fun save(p: Int, n: PageNotes) {
        try {
            val f = file(p)
            if (n.isEmpty()) {
                f.delete()
                return
            }
            val tmp = File(dir, "p$p.tmp")
            tmp.writeText(n.toJson().toString())
            if (!tmp.renameTo(f)) {
                f.delete()
                tmp.renameTo(f)
            }
        } catch (e: Exception) {
            // ignore: best effort
        }
    }

    fun pagesWithNotes(): Set<Int> {
        val out = HashSet<Int>()
        val files = dir.listFiles() ?: return out
        for (f in files) {
            val n = f.name
            if (n.startsWith("p") && n.endsWith(".json")) {
                val num = n.removePrefix("p").removeSuffix(".json").toIntOrNull()
                if (num != null) out.add(num)
            }
        }
        return out
    }

    fun exportAll(): String {
        val root = JSONObject()
        val pages = JSONObject()
        for (p in pagesWithNotes()) pages.put(p.toString(), load(p).toJson())
        root.put("version", 1)
        root.put("pages", pages)
        return root.toString()
    }

    /** returns number of imported pages */
    fun importAll(text: String): Int {
        val root = JSONObject(text)
        val pages = root.getJSONObject("pages")
        var count = 0
        val keys = pages.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val p = k.toIntOrNull() ?: continue
            save(p, pageNotesFromJson(pages.getJSONObject(k)))
            count++
        }
        return count
    }

    fun clearAll() {
        for (p in pagesWithNotes()) file(p).delete()
    }
}

/**
 * Holds the notes of all pages as Compose state. Every change is written to disk
 * immediately on a single IO thread (so writes stay in order and nothing is lost).
 */
class NotesModel(
    val store: NotesStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher
) {
    val pages = mutableStateMapOf<Int, PageNotes>()
    var focusId by mutableStateOf<String?>(null)
    private val undoStack = HashMap<Int, ArrayList<PageNotes>>()

    fun get(p: Int): PageNotes = pages[p] ?: PageNotes()

    fun ensureLoaded(p: Int) {
        if (!pages.containsKey(p)) pages[p] = store.load(p)
    }

    fun update(p: Int, pushUndo: Boolean = true, f: (PageNotes) -> PageNotes) {
        val cur = pages[p] ?: store.load(p)
        val n = f(cur)
        if (n == cur) return
        if (pushUndo) {
            val st = undoStack.getOrPut(p) { ArrayList() }
            st.add(cur)
            if (st.size > 50) st.removeAt(0)
        }
        pages[p] = n
        scope.launch(io) { store.save(p, n) }
    }

    fun undo(p: Int): Boolean {
        val st = undoStack[p] ?: return false
        if (st.isEmpty()) return false
        val prev = st.removeAt(st.size - 1)
        pages[p] = prev
        scope.launch(io) { store.save(p, prev) }
        return true
    }

    fun reloadAll() {
        pages.clear()
        undoStack.clear()
    }
}
