package com.senzaproject.launcher

import android.content.Context
import android.net.Uri
import org.json.JSONObject

/** Ekspor / impor seluruh pengaturan dan layout (layar utama + dock) ke satu file JSON. */
object Backup {
    fun export(ctx: Context, uri: Uri): Boolean = try {
        val prefs = JSONObject()
        for ((k, v) in Prefs.sp.all) {
            val o = JSONObject()
            when (v) {
                is String -> { o.put("t", "s"); o.put("v", v) }
                is Boolean -> { o.put("t", "b"); o.put("v", v) }
                is Int -> { o.put("t", "i"); o.put("v", v) }
                is Long -> { o.put("t", "l"); o.put("v", v) }
                is Float -> { o.put("t", "f"); o.put("v", v.toDouble()) }
                else -> continue
            }
            prefs.put(k, o)
        }
        val root = JSONObject().put("app", "SenzaLauncher").put("version", 1).put("prefs", prefs)
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(root.toString(2).toByteArray()) }
        true
    } catch (e: Exception) { false }

    fun import(ctx: Context, uri: Uri): Boolean = try {
        val txt = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        val root = JSONObject(txt)
        if (root.optString("app") != "SenzaLauncher") {
            false
        } else {
            val p = root.getJSONObject("prefs")
            val ed = Prefs.sp.edit()
            for (k in p.keys()) {
                val o = p.getJSONObject(k)
                when (o.getString("t")) {
                    "s" -> ed.putString(k, o.getString("v"))
                    "b" -> ed.putBoolean(k, o.getBoolean("v"))
                    "i" -> ed.putInt(k, o.getInt("v"))
                    "l" -> ed.putLong(k, o.getLong("v"))
                    "f" -> ed.putFloat(k, o.getDouble("v").toFloat())
                }
            }
            ed.apply()
            Prefs.dirty = true
            true
        }
    } catch (e: Exception) { false }
}
