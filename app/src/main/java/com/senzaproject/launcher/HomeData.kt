package com.senzaproject.launcher

import org.json.JSONArray
import org.json.JSONObject

data class Placement(val index: Int, val col: Int, val row: Int, val sx: Int, val sy: Int)
class PlaceResult(val placed: List<Placement>, val overflow: Set<Int>)

/**
 * Model layar utama: daftar halaman, tiap halaman berisi item berurutan.
 * Item: {"t":"app","c":key} | {"t":"folder","n":nama,"a":[key],"sz":1|2}
 *       {"t":"bw","w":"xclock"|"panel"} (widget bawaan) | {"t":"widget","id":n,"sx":n,"sy":n} (widget Android)
 * Posisi dihitung otomatis (first-fit) sehingga item mengalir rapi di grid atau sarang lebah.
 */
object Home {
    fun honey() = Prefs.layoutStyle == "honey"
    fun cols() = Prefs.gridCols.coerceIn(3, 6)
    fun rows() = Prefs.gridRows.coerceIn(3, 8)

    fun load(): MutableList<MutableList<JSONObject>> {
        val out = ArrayList<MutableList<JSONObject>>()
        try {
            val a = JSONArray(Prefs.homePages)
            for (i in 0 until a.length()) {
                val pa = a.getJSONArray(i)
                val l = ArrayList<JSONObject>()
                for (j in 0 until pa.length()) l.add(pa.getJSONObject(j))
                out.add(l)
            }
        } catch (e: Exception) { }
        if (out.isEmpty()) out.add(ArrayList())
        return out
    }

    fun save(pages: List<List<JSONObject>>) {
        val a = JSONArray()
        for (p in pages) { val pa = JSONArray(); p.forEach { pa.put(it) }; a.put(pa) }
        Prefs.homePages = a.toString()
        Prefs.dirty = false
    }

    fun isWidgetLike(o: JSONObject): Boolean { val t = o.optString("t"); return t == "widget" || t == "bw" }

    fun span(o: JSONObject): Pair<Int, Int> {
        val c = cols(); val r = rows()
        return when (o.optString("t")) {
            "folder" -> if (!honey() && o.optInt("sz", 2) == 2) Pair(2, 2) else Pair(1, 1)
            "widget" -> if (honey()) Pair(1, 1) else Pair(o.optInt("sx", 2).coerceIn(1, c), o.optInt("sy", 2).coerceIn(1, r))
            "bw" -> if (o.optString("w") == "xclock") Pair(2, 2) else Pair(c, 2)
            else -> Pair(1, 1)
        }
    }

    fun place(items: List<JSONObject>): PlaceResult {
        val c = cols(); val r = rows()
        val placed = ArrayList<Placement>()
        val over = HashSet<Int>()
        if (honey()) {
            var row = 0; var col = 0
            for ((i, o) in items.withIndex()) {
                if (isWidgetLike(o)) continue
                if (col >= c - (row % 2)) { row++; col = 0 }
                if (row >= r) { over.add(i); continue }
                placed.add(Placement(i, col, row, 1, 1)); col++
            }
            return PlaceResult(placed, over)
        }
        val occ = Array(r) { BooleanArray(c) }
        for ((i, o) in items.withIndex()) {
            val sp = span(o)
            val sx = sp.first; val sy = sp.second
            var done = false
            loop@ for (row in 0..(r - sy)) {
                for (col in 0..(c - sx)) {
                    var free = true
                    for (y in row until row + sy) for (x in col until col + sx) if (occ[y][x]) free = false
                    if (free) {
                        for (y in row until row + sy) for (x in col until col + sx) occ[y][x] = true
                        placed.add(Placement(i, col, row, sx, sy)); done = true
                        break@loop
                    }
                }
            }
            if (!done) over.add(i)
        }
        return PlaceResult(placed, over)
    }

    /** Pindahkan item yang tidak muat ke halaman berikutnya dan buang halaman kosong. */
    fun normalize(pages: MutableList<MutableList<JSONObject>>, dropEmpty: Boolean) {
        var p = 0
        var guard = 0
        while (p < pages.size && guard++ < 200) {
            val items = pages[p]
            val res = place(items)
            if (res.overflow.isNotEmpty()) {
                val keep = ArrayList<JSONObject>(); val over = ArrayList<JSONObject>()
                items.forEachIndexed { i, o -> if (i in res.overflow) over.add(o) else keep.add(o) }
                pages[p] = keep
                if (p + 1 >= pages.size) pages.add(ArrayList())
                pages[p + 1].addAll(0, over)
            }
            p++
        }
        if (dropEmpty) {
            val it = pages.iterator()
            while (it.hasNext()) if (it.next().isEmpty() && pages.size > 1) it.remove()
        }
        if (pages.isEmpty()) pages.add(ArrayList())
    }

    fun defaults(dockKeys: List<String>): MutableList<MutableList<JSONObject>> {
        val p0 = ArrayList<JSONObject>()
        p0.add(JSONObject().put("t", "bw").put("w", "xclock"))
        for (a in AppRepo.apps.filter { it.key !in dockKeys }.take(18)) {
            p0.add(JSONObject().put("t", "app").put("c", a.key))
        }
        val pages = ArrayList<MutableList<JSONObject>>()
        pages.add(p0)
        normalize(pages, true)
        return pages
    }

    // ---------- Hitungan peluncuran untuk "Sering digunakan" ----------
    fun bump(key: String) {
        try {
            val o = JSONObject(Prefs.sp.getString("lc", "{}") ?: "{}")
            o.put(key, o.optInt(key, 0) + 1)
            Prefs.sp.edit().putString("lc", o.toString()).apply()
        } catch (e: Exception) { }
    }

    fun top(n: Int): List<String> {
        return try {
            val o = JSONObject(Prefs.sp.getString("lc", "{}") ?: "{}")
            o.keys().asSequence().map { it to o.optInt(it, 0) }.sortedByDescending { it.second }.take(n).map { it.first }.toList()
        } catch (e: Exception) { emptyList() }
    }
}
