package com.senzaproject.launcher

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class SettingsActivity : Activity() {
    private lateinit var col: LinearLayout

    private fun dpi(v: Int) = Ui.dpi(this, v)
    private val accent: Int get() = Ui.accentLight(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        AppRepo.load(this)
        val sv = ScrollView(this)
        sv.setBackgroundColor(0xFF111118.toInt())
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(16), dpi(32), dpi(16), dpi(40))
        }
        sv.addView(col)
        setContentView(sv)
        build()
    }

    private fun build() {
        col.removeAllViews()
        col.addView(TextView(this).apply {
            text = "Senza Launcher"; setTextColor(Color.WHITE); textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
        })

        header("Ikon")
        val packs = listOf("" to "Bawaan sistem") + Icons.packs(this)
        choice("Icon pack", packs, { Prefs.iconPack }) { Prefs.iconPack = it }
        action("Reset semua ikon kustom", "Tahan ikon di laci/layar utama > Ganti ikon untuk override per aplikasi") {
            Prefs.iconOverrides = "{}"; Ui.toast(this, "Ikon kustom direset")
        }

        header("Warna dinamis")
        choice("Sumber warna", listOf(
            "wallpaper" to "Ikuti wallpaper",
            "system" to "Aksen sistem (Android 12+)",
            "manual" to "Manual"
        ), { Prefs.colorMode }) { Prefs.colorMode = it }
        if (Prefs.colorMode == "manual") colorRow("Warna aksen", { Prefs.manualColor }) { Prefs.manualColor = it }

        header("Kaca & blur")
        switch("Efek kaca (Liquid Glass)", { Prefs.glass }) { Prefs.glass = it }
        slider("Kekuatan blur", 0, 80, "dp", { Prefs.glassBlur }) { Prefs.glassBlur = it }
        slider("Opasitas kaca", 0, 100, "%", { Prefs.glassAlpha }) { Prefs.glassAlpha = it }

        header("Teks label")
        choice("Font", listOf(
            "sans-serif" to "Sans (default)", "sans-serif-light" to "Sans tipis",
            "sans-serif-medium" to "Sans medium", "sans-serif-condensed" to "Sans sempit",
            "serif" to "Serif", "monospace" to "Monospace", "casual" to "Casual", "cursive" to "Cursive"
        ), { Prefs.font }) { Prefs.font = it }
        slider("Ukuran label", 9, 16, "sp", { Prefs.labelSize }) { Prefs.labelSize = it }
        switch("Bayangan teks", { Prefs.labelShadow }) { Prefs.labelShadow = it }
        switch("Tampilkan label ikon", { Prefs.showLabels }) { Prefs.showLabels = it }

        header("Laci aplikasi")
        choice("Pengelompokan", listOf("az" to "A-Z", "category" to "Kategori otomatis"), { Prefs.drawerMode }) { Prefs.drawerMode = it }
        choice("Tampilan", listOf("grid" to "Grid", "list" to "List"), { Prefs.drawerView }) { Prefs.drawerView = it }
        switch("Sidebar huruf (mode A-Z)", { Prefs.sidebar }) { Prefs.sidebar = it }

        header("Gestur")
        gesture("Geser ke atas", { Prefs.gSwipeUp }) { Prefs.gSwipeUp = it }
        gesture("Geser ke bawah", { Prefs.gSwipeDown }) { Prefs.gSwipeDown = it }
        gesture("Ketuk dua kali", { Prefs.gDoubleTap }) { Prefs.gDoubleTap = it }
        gesture("Cubit (pinch in)", { Prefs.gPinch }) { Prefs.gPinch = it }
        gesture("Geser bawah dua jari", { Prefs.gTwoFinger }) { Prefs.gTwoFinger = it }
        action("Aktifkan layanan aksesibilitas Senza", "Dibutuhkan untuk kunci layar dan panel notifikasi") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        header("Animasi transisi")
        choice("Preset kurva", listOf(
            "standard" to "Standar", "spring" to "Pegas", "fast" to "Cepat",
            "smooth" to "Halus", "bounce" to "Memantul"
        ), { Prefs.animPreset }) { Prefs.animPreset = it }
        slider("Durasi", 100, 800, "ms", { Prefs.animDuration }) { Prefs.animDuration = it }
        switch("Animasi zoom saat membuka aplikasi", { Prefs.launchScale }) { Prefs.launchScale = it }

        header("Badge notifikasi")
        choice("Gaya", listOf("number" to "Angka", "dot" to "Titik", "off" to "Mati"), { Prefs.badgeStyle }) { Prefs.badgeStyle = it }
        choice("Posisi", listOf("tr" to "Kanan atas", "tl" to "Kiri atas", "br" to "Kanan bawah"), { Prefs.badgePos }) { Prefs.badgePos = it }
        colorRow("Warna badge", { Prefs.badgeColor }) { Prefs.badgeColor = it }
        action("Beri izin akses notifikasi", "Dibutuhkan agar badge muncul") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        header("Widget bawaan")
        switch("Jam", { Prefs.wClock }) { Prefs.wClock = it }
        switch("Baterai", { Prefs.wBattery }) { Prefs.wBattery = it }
        switch("Cuaca (Open-Meteo)", { Prefs.wWeather }) { Prefs.wWeather = it }
        choice("Gaya widget", listOf("glass" to "Kartu kaca", "minimal" to "Minimal", "big" to "Besar"), { Prefs.wStyle }) { Prefs.wStyle = it }
        switch("Jam 24 jam", { Prefs.clock24 }) { Prefs.clock24 = it }
        textInput("Lintang lokasi cuaca", "contoh: 3.5952", { Prefs.weatherLat }) { Prefs.weatherLat = it; Prefs.sp.edit().remove("w_ts").apply() }
        textInput("Bujur lokasi cuaca", "contoh: 98.6722", { Prefs.weatherLon }) { Prefs.weatherLon = it; Prefs.sp.edit().remove("w_ts").apply() }

        header("Pencarian")
        choice("Mesin pencari web", listOf(
            "google" to "Google", "ddg" to "DuckDuckGo", "bing" to "Bing", "brave" to "Brave"
        ), { Prefs.searchProvider }) { Prefs.searchProvider = it }
        switch("Cari di kontak", { Prefs.searchContacts }) {
            Prefs.searchContacts = it
            if (it && checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 10)
            }
        }

        header("Cadangan layout")
        action("Ekspor pengaturan & layout", "Simpan ke file JSON") {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "senza-launcher-backup.json")
            }, 1)
        }
        action("Impor pengaturan & layout", "Pulihkan dari file JSON") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
            }, 2)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        if (requestCode == 1) Ui.toast(this, if (Backup.export(this, uri)) "Berhasil diekspor" else "Gagal mengekspor")
        if (requestCode == 2) {
            val ok = Backup.import(this, uri)
            Ui.toast(this, if (ok) "Berhasil diimpor" else "File cadangan tidak valid")
            if (ok) build()
        }
    }

    // ---------- Pembangun baris ----------
    private fun header(t: String) {
        col.addView(TextView(this).apply {
            text = t.uppercase(); setTextColor(accent); textSize = 12f
            typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.08f
            setPadding(0, dpi(26), 0, dpi(6))
        })
    }

    private fun row(title: String, sub: String?, onClick: (() -> Unit)?): LinearLayout {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dpi(10), 0, dpi(10))
            if (onClick != null) setOnClickListener { onClick() }
        }
        r.addView(TextView(this).apply { text = title; setTextColor(Color.WHITE); textSize = 16f })
        if (sub != null) r.addView(TextView(this).apply { text = sub; setTextColor(0x99FFFFFF.toInt()); textSize = 13f })
        col.addView(r)
        return r
    }

    private fun action(title: String, sub: String?, f: () -> Unit) { row(title, sub, f) }

    private fun choice(title: String, opts: List<Pair<String, String>>, get: () -> String, set: (String) -> Unit) {
        val cur = opts.firstOrNull { it.first == get() }?.second ?: opts.first().second
        row(title, cur) {
            GlassDialog.menu(this, title, opts.map { o -> item(o.second) { set(o.first); build() } })
        }
    }

    private fun gesture(title: String, get: () -> String, set: (String) -> Unit) {
        row(title, Actions.label(get())) {
            val opts = ArrayList<Item>()
            for (o in Actions.options) opts.add(item(o.second) { set(o.first); build() })
            opts.add(item("Buka aplikasi…") {
                GlassDialog.menu(this, "Pilih aplikasi", AppRepo.apps.map { a ->
                    item(a.label) { set("app:" + a.pkg); build() }
                })
            })
            GlassDialog.menu(this, title, opts)
        }
    }

    private fun switch(title: String, get: () -> Boolean, set: (Boolean) -> Unit) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpi(10), 0, dpi(10))
        }
        r.addView(TextView(this).apply { text = title; setTextColor(Color.WHITE); textSize = 16f },
            LinearLayout.LayoutParams(0, -2, 1f))
        val sw = Switch(this).apply {
            isChecked = get()
            setOnCheckedChangeListener { _, c -> set(c) }
        }
        r.addView(sw)
        r.setOnClickListener { sw.toggle() }
        col.addView(r)
    }

    private fun slider(title: String, min: Int, max: Int, unit: String, get: () -> Int, set: (Int) -> Unit) {
        val label = TextView(this).apply { setTextColor(Color.WHITE); textSize = 16f }
        fun upd(v: Int) { label.text = "$title: $v $unit" }
        upd(get())
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = get().coerceIn(min, max) - min
            progressTintList = android.content.res.ColorStateList.valueOf(accent)
            thumbTintList = android.content.res.ColorStateList.valueOf(accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) { upd(progress + min); set(progress + min) }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dpi(10), 0, dpi(6)) }
        r.addView(label); r.addView(sb)
        col.addView(r)
    }

    private fun colorRow(title: String, get: () -> Int, set: (Int) -> Unit) {
        val colors = listOf(
            0xFF7C6CFF, 0xFF2196F3, 0xFF00BFA5, 0xFF4CAF50, 0xFFFFC107,
            0xFFFF7043, 0xFFFF3B30, 0xFFE91E63, 0xFFAB47BC, 0xFFFFFFFF
        ).map { it.toInt() }
        val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dpi(10), 0, dpi(6)) }
        r.addView(TextView(this).apply { text = title; setTextColor(Color.WHITE); textSize = 16f })
        val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dpi(8), 0, 0) }
        for (c in colors) {
            val sw = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(c)
                    if (c == get()) setStroke(dpi(3), Color.WHITE) else setStroke(dpi(1), 0x55FFFFFF)
                }
                setOnClickListener { set(c); build() }
            }
            line.addView(sw, LinearLayout.LayoutParams(dpi(28), dpi(28)).apply { rightMargin = dpi(8) })
        }
        r.addView(line)
        col.addView(r)
    }

    private fun textInput(title: String, hint: String, get: () -> String, set: (String) -> Unit) {
        row(title, get().ifEmpty { hint }) {
            GlassDialog.prompt(this, title, get(), hint) { set(it); build() }
        }
    }
}
