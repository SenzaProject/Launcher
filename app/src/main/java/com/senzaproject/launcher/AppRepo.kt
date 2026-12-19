package com.senzaproject.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo

data class AppInfo(val component: ComponentName, val label: String, val category: String) {
    val pkg: String get() = component.packageName
    val key: String get() = component.flattenToString()
}

object AppRepo {
    @Volatile var apps: List<AppInfo> = emptyList()

    val categoryOrder = listOf(
        "Game", "Sosial", "Internet", "Foto", "Video", "Musik", "Produktivitas",
        "Peta & Navigasi", "Berita", "Keuangan", "Sistem", "Lainnya"
    )

    fun load(ctx: Context) {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = pm.queryIntentActivities(i, 0).map { ri ->
            val ai = ri.activityInfo
            AppInfo(ComponentName(ai.packageName, ai.name), ri.loadLabel(pm).toString(), categoryOf(ai.applicationInfo))
        }.sortedBy { it.label.lowercase() }
    }

    fun find(key: String): AppInfo? = apps.firstOrNull { it.key == key }

    private var hiddenRaw = ""
    private var hiddenSet: Set<String> = emptySet()

    fun hidden(): Set<String> {
        val raw = Prefs.hiddenApps
        if (raw != hiddenRaw) {
            hiddenRaw = raw
            hiddenSet = try {
                val a = org.json.JSONArray(raw)
                (0 until a.length()).map { a.getString(it) }.toSet()
            } catch (e: Exception) { emptySet() }
        }
        return hiddenSet
    }

    /** Aplikasi yang tampil di laci (tanpa yang disembunyikan lewat XHide). */
    fun visible(): List<AppInfo> { val h = hidden(); return apps.filter { it.key !in h } }

    @Suppress("DEPRECATION")
    private fun categoryOf(i: ApplicationInfo): String {
        if ((i.flags and ApplicationInfo.FLAG_IS_GAME) != 0) return "Game"
        val c = when (i.category) {
            0 -> "Game"
            1 -> "Musik"
            2 -> "Video"
            3 -> "Foto"
            4 -> "Sosial"
            5 -> "Berita"
            6 -> "Peta & Navigasi"
            7 -> "Produktivitas"
            else -> ""
        }
        if (c.isNotEmpty()) return c
        val p = i.packageName.lowercase()
        return when {
            listOf("whatsapp", "telegram", "facebook", "instagram", "twitter", "tiktok", "discord").any { p.contains(it) } -> "Sosial"
            listOf("chrome", "browser", "firefox", "opera", "brave").any { p.contains(it) } -> "Internet"
            listOf("camera", "gallery", "photo").any { p.contains(it) } -> "Foto"
            listOf("bank", "pay", "wallet", "dana", "ovo").any { p.contains(it) } -> "Keuangan"
            listOf("settings", "systemui", "dialer", "contacts", "installer", "calculator", "clock", "mms").any { p.contains(it) } -> "Sistem"
            else -> "Lainnya"
        }
    }
}
