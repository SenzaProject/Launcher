package com.senzaproject.launcher

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import org.json.JSONArray

/** Pratinjau mini layar utama: kisi standar atau sarang lebah. */
class LayoutPreview(ctx: Context, private val honey: Boolean) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pastel = intArrayOf(0xFFFF9AA2.toInt(), 0xFFFFD27F.toInt(), 0xFFB5EAD7.toInt(), 0xFF9AD0FF.toInt(), 0xFFC7B8FF.toInt())

    override fun onMeasure(w: Int, h: Int) {
        val ww = MeasureSpec.getSize(w)
        setMeasuredDimension(ww, (ww * 1.45f).toInt())
    }

    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density
        p.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), 0xFFB9D7FF.toInt(), 0xFFF3C8E6.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 18 * d, 18 * d, p)
        p.shader = null
        val cols = 4; val rows = 5
        val cell = (width - 20 * d) / cols
        val s = cell * 0.62f
        var n = 0
        for (r in 0 until rows) {
            val off = honey && r % 2 == 1
            val cnt = if (off) cols - 1 else cols
            for (cc in 0 until cnt) {
                val cx = 10 * d + cell * (cc + 0.5f) + (if (off) cell / 2 else 0f)
                val cy = 20 * d + r * cell * 1.18f + cell * 0.5f
                p.color = pastel[n++ % pastel.size]
                c.drawRoundRect(RectF(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2), s * 0.28f, s * 0.28f, p)
            }
        }
    }
}

class SettingsActivity : Activity() {
    private lateinit var body: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var titleTv: TextView
    private val stack = ArrayList<String>()
    private var card: LinearLayout? = null

    private fun dpi(v: Int) = Ui.dpi(this, v)
    private val tc: Int get() = Ui.textColor(this)
    private val sc: Int get() = Ui.subColor(this)
    private val ac: Int get() = Ui.accent(this)

    private val titles = mapOf(
        "main" to "Pengaturan Layar Utama", "icons" to "Gaya Ikon", "searchbar" to "Bilah Pencarian Cepat",
        "search" to "Pencarian Global", "xhide" to "XHide", "color" to "Warna dinamis", "glass" to "Kaca & blur",
        "text" to "Font & label", "drawer" to "Laci aplikasi", "gesture" to "Gestur", "anim" to "Animasi transisi",
        "badge" to "Badge notifikasi", "widget" to "Widget bawaan", "backup" to "Cadangan layout"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        AppRepo.load(this)
        val bg = Ui.bgColor(this)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (!Ui.isDark(this) && Build.VERSION.SDK_INT >= 23) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        val frame = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(8), dpi(10), dpi(16), dpi(6))
        }
        bar.addView(TextView(this).apply {
            text = "‹"; textSize = 34f; setTextColor(tc); setPadding(dpi(12), 0, dpi(12), dpi(4))
            setOnClickListener { onBackPressed() }
        })
        titleTv = TextView(this).apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; setTextColor(tc) }
        bar.addView(titleTv)
        frame.addView(bar)
        scroll = ScrollView(this)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dpi(14), dpi(6), dpi(14), dpi(40)) }
        scroll.addView(body)
        frame.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(frame)
        stack.add("main")
        render()
    }

    override fun onBackPressed() {
        if (stack.size > 1) { stack.removeAt(stack.size - 1); render() } else finish()
    }

    private fun push(page: String) { stack.add(page); render() }

    private fun render() {
        val page = stack.last()
        titleTv.text = titles[page] ?: page
        val y = scroll.scrollY
        body.removeAllViews(); card = null
        when (page) {
            "main" -> pageMain()
            "icons" -> pageIcons()
            "searchbar" -> pageSearchBar()
            "search" -> pageSearch()
            "xhide" -> pageXHide()
            "color" -> pageColor()
            "glass" -> pageGlass()
            "text" -> pageText()
            "drawer" -> pageDrawer()
            "gesture" -> pageGesture()
            "anim" -> pageAnim()
            "badge" -> pageBadge()
            "widget" -> pageWidget()
            "backup" -> pageBackup()
        }
        scroll.post { scroll.scrollTo(0, y) }
    }

    // ================= Halaman =================
    private fun pageMain() {
        newCard()
        val prev = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dpi(10), dpi(14), dpi(10), dpi(6)) }
        for ((code, label) in listOf("standard" to "Kisi Standar", "honey" to "Kisi Sarang Lebah")) {
            val t = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dpi(14), 0, dpi(14), 0)
                setOnClickListener { Prefs.layoutStyle = code; render() }
            }
            t.addView(LayoutPreview(this, code == "honey"), LinearLayout.LayoutParams(-1, -2))
            t.addView(TextView(this).apply {
                text = (if (Prefs.layoutStyle == code) "◉  " else "○  ") + label
                setTextColor(if (Prefs.layoutStyle == code) ac else tc); textSize = 13f
                setPadding(0, dpi(8), 0, 0)
            })
            prev.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        }
        card!!.addView(prev)
        val honey = Prefs.layoutStyle == "honey"
        choice(if (honey) "Kisi Sarang Lebah" else "Kisi Standar",
            listOf("4x5" to "4×5", "4x6" to "4×6", "5x5" to "5×5", "5x6" to "5×6"),
            { "${Prefs.gridCols}x${Prefs.gridRows}" }) {
            Prefs.gridCols = it.substringBefore('x').toInt(); Prefs.gridRows = it.substringAfter('x').toInt()
        }
        choice("Mode Layar Utama", listOf("az" to "Mode A-Z", "category" to "Mode Kategori"), { Prefs.drawerMode }) { Prefs.drawerMode = it }
        switch("Kunci Tata Letak", "Fitur seperti Pengaturan Otomatis Aplikasi tidak akan tersedia.", { Prefs.lockLayout }) { Prefs.lockLayout = it }
        switch("Pengaturan Otomatis Aplikasi", "Aplikasi yang baru dipasang otomatis ditambahkan ke layar utama.", { Prefs.autoAdd }) { Prefs.autoAdd = it }
        nav("Bilah Pencarian Cepat", if (Prefs.showSearch) "Tampil" else "Tersembunyi", "searchbar")

        newCard()
        switch("Efek Berkilau", "Ketika diaktifkan, ikon, folder, dan widget akan menampilkan gaya superfluiditas.", { Prefs.sparkle }) { Prefs.sparkle = it }
        switch("Jangan Tampilkan Teks", null, { !Prefs.showLabels }) { Prefs.showLabels = !it }
        choice("Pengaturan tema gelap", listOf("system" to "Ikuti sistem", "light" to "Terang", "dark" to "Gelap"), { Prefs.theme }) {
            Prefs.theme = it; recreate()
        }
        nav("Gaya Ikon", null, "icons")
        choice("Efek Membalik Halaman", listOf("slide" to "Geser", "cube" to "Kubus", "card" to "Kartu", "zoom" to "Zoom"), { Prefs.pageEffect }) { Prefs.pageEffect = it }
        choice("Warna Teks", listOf("auto" to "Otomatis", "white" to "Putih", "black" to "Hitam"), { Prefs.textColor }) { Prefs.textColor = it }

        header("Pengaturan Fitur")
        newCard()
        switch("Aplikasi yang Sering Digunakan", "Menampilkan rekomendasi aplikasi di laci aplikasi.", { Prefs.frequent }) { Prefs.frequent = it }
        gesture("Geser ke Bawah di Layar Utama", { Prefs.gSwipeDown }) { Prefs.gSwipeDown = it }
        nav("Pencarian Global", null, "search")
        nav("XHide", "Sembunyikan aplikasi dari laci", "xhide")
        action("Pulihkan Tata Letak Layar Utama", null) {
            GlassDialog.menu(this, "Pulihkan tata letak?", listOf(
                item("Pulihkan ke bawaan") { Prefs.homePages = "[]"; Prefs.dirty = true; Ui.toast(this, "Tata letak dipulihkan") },
                item("Batal") { }
            ))
        }

        header("Senza Mod")
        newCard()
        nav("Warna dinamis", colorModeLabel(), "color")
        nav("Kaca & blur", if (Prefs.glass) "Aktif" else "Mati", "glass")
        nav("Font & label", null, "text")
        nav("Laci aplikasi", null, "drawer")
        nav("Gestur", null, "gesture")
        nav("Animasi transisi", null, "anim")
        nav("Badge notifikasi", null, "badge")
        nav("Widget bawaan", null, "widget")
        nav("Cadangan layout", null, "backup")

        body.addView(TextView(this).apply {
            text = "MOD by SenzaProject"; setTextColor(sc); textSize = 13f; gravity = Gravity.CENTER
            setPadding(0, dpi(22), 0, 0)
        })
    }

    private fun colorModeLabel() = when (Prefs.colorMode) { "manual" -> "Manual"; "system" -> "Aksen sistem"; else -> "Wallpaper" }

    private fun pageIcons() {
        newCard()
        choice("Bentuk ikon", listOf("orig" to "Asli", "circle" to "Bulat", "squircle" to "Squircle", "rounded" to "Kotak bulat"), { Prefs.iconShape }) { Prefs.iconShape = it }
        slider("Ukuran ikon", 40, 72, "dp", { Prefs.iconSize }) { Prefs.iconSize = it }
        choice("Icon pack", listOf("" to "Bawaan sistem") + Icons.packs(this), { Prefs.iconPack }) { Prefs.iconPack = it }
        action("Reset semua ikon kustom", "Tahan ikon lalu pilih Ganti ikon untuk override per aplikasi") {
            Prefs.iconOverrides = "{}"; Ui.toast(this, "Ikon kustom direset")
        }
    }

    private fun pageSearchBar() {
        newCard()
        switch("Tampilkan bilah pencarian di layar utama", "Geser ke bawah di layar utama tetap bisa membuka pencarian.", { Prefs.showSearch }) { Prefs.showSearch = it }
    }

    private fun pageSearch() {
        newCard()
        choice("Mesin pencari web", listOf("google" to "Google", "ddg" to "DuckDuckGo", "bing" to "Bing", "brave" to "Brave"), { Prefs.searchProvider }) { Prefs.searchProvider = it }
        switch("Cari di kontak", null, { Prefs.searchContacts }) {
            Prefs.searchContacts = it
            if (it && checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 10)
            }
        }
    }

    private fun pageXHide() {
        newCard()
        for (a in AppRepo.apps) {
            switch(a.label, null, { a.key in AppRepo.hidden() }) { on ->
                val arr = try { JSONArray(Prefs.hiddenApps) } catch (e: Exception) { JSONArray() }
                val l = (0 until arr.length()).map { arr.getString(it) }.toMutableList()
                if (on) { if (!l.contains(a.key)) l.add(a.key) } else l.remove(a.key)
                Prefs.hiddenApps = JSONArray(l).toString()
            }
        }
    }

    private fun pageColor() {
        newCard()
        choice("Sumber warna", listOf("wallpaper" to "Ikuti wallpaper", "system" to "Aksen sistem (Android 12+)", "manual" to "Manual"), { Prefs.colorMode }) { Prefs.colorMode = it }
        if (Prefs.colorMode == "manual") colorRow("Warna aksen", { Prefs.manualColor }) { Prefs.manualColor = it }
    }

    private fun pageGlass() {
        newCard()
        switch("Efek kaca (Liquid Glass)", null, { Prefs.glass }) { Prefs.glass = it }
        slider("Kekuatan blur", 0, 80, "dp", { Prefs.glassBlur }) { Prefs.glassBlur = it }
        slider("Opasitas kaca", 0, 100, "%", { Prefs.glassAlpha }) { Prefs.glassAlpha = it }
    }

    private fun pageText() {
        newCard()
        choice("Font", listOf(
            "sans-serif" to "Sans (default)", "sans-serif-light" to "Sans tipis", "sans-serif-medium" to "Sans medium",
            "sans-serif-condensed" to "Sans sempit", "serif" to "Serif", "monospace" to "Monospace",
            "casual" to "Casual", "cursive" to "Cursive"
        ), { Prefs.font }) { Prefs.font = it }
        slider("Ukuran label", 9, 16, "sp", { Prefs.labelSize }) { Prefs.labelSize = it }
        switch("Bayangan teks", null, { Prefs.labelShadow }) { Prefs.labelShadow = it }
    }

    private fun pageDrawer() {
        newCard()
        choice("Pengelompokan", listOf("az" to "A-Z", "category" to "Kategori otomatis"), { Prefs.drawerMode }) { Prefs.drawerMode = it }
        choice("Tampilan", listOf("grid" to "Grid", "list" to "List"), { Prefs.drawerView }) { Prefs.drawerView = it }
        switch("Sidebar huruf (mode A-Z)", null, { Prefs.sidebar }) { Prefs.sidebar = it }
    }

    private fun pageGesture() {
        newCard()
        gesture("Geser ke atas", { Prefs.gSwipeUp }) { Prefs.gSwipeUp = it }
        gesture("Geser ke bawah", { Prefs.gSwipeDown }) { Prefs.gSwipeDown = it }
        gesture("Ketuk dua kali", { Prefs.gDoubleTap }) { Prefs.gDoubleTap = it }
        gesture("Cubit (pinch in)", { Prefs.gPinch }) { Prefs.gPinch = it }
        gesture("Geser bawah dua jari", { Prefs.gTwoFinger }) { Prefs.gTwoFinger = it }
        action("Aktifkan layanan aksesibilitas Senza", "Dibutuhkan untuk kunci layar dan panel notifikasi") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    private fun pageAnim() {
        newCard()
        choice("Preset kurva", listOf("standard" to "Standar", "spring" to "Pegas", "fast" to "Cepat", "smooth" to "Halus", "bounce" to "Memantul"), { Prefs.animPreset }) { Prefs.animPreset = it }
        slider("Durasi", 100, 800, "ms", { Prefs.animDuration }) { Prefs.animDuration = it }
        switch("Animasi zoom saat membuka aplikasi", null, { Prefs.launchScale }) { Prefs.launchScale = it }
    }

    private fun pageBadge() {
        newCard()
        choice("Gaya", listOf("number" to "Angka", "dot" to "Titik", "off" to "Mati"), { Prefs.badgeStyle }) { Prefs.badgeStyle = it }
        choice("Posisi", listOf("tr" to "Kanan atas", "tl" to "Kiri atas", "br" to "Kanan bawah"), { Prefs.badgePos }) { Prefs.badgePos = it }
        colorRow("Warna badge", { Prefs.badgeColor }) { Prefs.badgeColor = it }
        action("Beri izin akses notifikasi", "Dibutuhkan agar badge muncul") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    private fun pageWidget() {
        newCard()
        switch("Jam", null, { Prefs.wClock }) { Prefs.wClock = it }
        switch("Baterai", null, { Prefs.wBattery }) { Prefs.wBattery = it }
        switch("Cuaca (Open-Meteo)", null, { Prefs.wWeather }) { Prefs.wWeather = it }
        choice("Gaya panel", listOf("glass" to "Kartu kaca", "minimal" to "Minimal", "big" to "Besar"), { Prefs.wStyle }) { Prefs.wStyle = it }
        switch("Jam 24 jam", null, { Prefs.clock24 }) { Prefs.clock24 = it }
        textInput("Lintang lokasi cuaca", "contoh: 3.5952", { Prefs.weatherLat }) { Prefs.weatherLat = it; Prefs.sp.edit().remove("w_ts").apply() }
        textInput("Bujur lokasi cuaca", "contoh: 98.6722", { Prefs.weatherLon }) { Prefs.weatherLon = it; Prefs.sp.edit().remove("w_ts").apply() }
    }

    private fun pageBackup() {
        newCard()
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
            if (ok) render()
        }
    }

    // ================= Pembangun baris (gaya kartu) =================
    private fun newCard(): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(Ui.cardColor(this@SettingsActivity)); cornerRadius = Ui.dp(this@SettingsActivity, 20f) }
            setPadding(dpi(16), dpi(4), dpi(16), dpi(4))
        }
        body.addView(c, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpi(12) })
        card = c
        return c
    }

    private fun header(t: String) {
        body.addView(TextView(this).apply {
            text = t; setTextColor(sc); textSize = 13f
            setPadding(dpi(8), dpi(10), 0, dpi(8))
        })
        card = null
    }

    private fun row(title: String, sub: String?, value: String?, chevron: Boolean, onClick: (() -> Unit)?): LinearLayout {
        val c = card ?: newCard()
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpi(13), 0, dpi(13))
            if (onClick != null) setOnClickListener { onClick() }
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(TextView(this).apply { text = title; setTextColor(tc); textSize = 16f })
        if (sub != null) left.addView(TextView(this).apply { text = sub; setTextColor(sc); textSize = 12.5f; setPadding(0, dpi(2), 0, 0) })
        r.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        if (value != null) r.addView(TextView(this).apply { text = value; setTextColor(sc); textSize = 14f; setPadding(dpi(8), 0, 0, 0) })
        if (chevron) r.addView(TextView(this).apply { text = "›"; setTextColor(sc); textSize = 22f; setPadding(dpi(6), 0, 0, 0) })
        c.addView(r)
        return r
    }

    private fun nav(title: String, value: String?, page: String) { row(title, null, value, true) { push(page) } }
    private fun action(title: String, sub: String?, f: () -> Unit) { row(title, sub, null, false, f) }

    private fun choice(title: String, opts: List<Pair<String, String>>, get: () -> String, set: (String) -> Unit) {
        val cur = opts.firstOrNull { it.first == get() }?.second ?: opts.first().second
        row(title, null, cur, true) {
            GlassDialog.menu(this, title, opts.map { o -> item(o.second) { set(o.first); render() } })
        }
    }

    private fun gesture(title: String, get: () -> String, set: (String) -> Unit) {
        row(title, null, Actions.label(get()), true) {
            val opts = ArrayList<Item>()
            for (o in Actions.options) opts.add(item(o.second) { set(o.first); render() })
            opts.add(item("Buka aplikasi…") {
                GlassDialog.menu(this, "Pilih aplikasi", AppRepo.apps.map { a -> item(a.label) { set("app:" + a.pkg); render() } })
            })
            GlassDialog.menu(this, title, opts)
        }
    }

    private fun switch(title: String, sub: String?, get: () -> Boolean, set: (Boolean) -> Unit) {
        val r = row(title, sub, null, false, null)
        val sw = Switch(this).apply {
            isChecked = get()
            setOnCheckedChangeListener { _, c -> set(c) }
        }
        r.addView(sw)
        r.setOnClickListener { sw.toggle() }
    }

    private fun slider(title: String, min: Int, max: Int, unit: String, get: () -> Int, set: (Int) -> Unit) {
        val c = card ?: newCard()
        val label = TextView(this).apply { setTextColor(tc); textSize = 16f }
        fun upd(v: Int) { label.text = "$title: $v $unit" }
        upd(get())
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = get().coerceIn(min, max) - min
            progressTintList = ColorStateList.valueOf(ac)
            thumbTintList = ColorStateList.valueOf(ac)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) { upd(progress + min); set(progress + min) }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dpi(13), 0, dpi(8)) }
        r.addView(label); r.addView(sb)
        c.addView(r)
    }

    private fun colorRow(title: String, get: () -> Int, set: (Int) -> Unit) {
        val c = card ?: newCard()
        val colors = listOf(
            0xFF7C6CFF, 0xFF2196F3, 0xFF00BFA5, 0xFF4CAF50, 0xFFFFC107,
            0xFFFF7043, 0xFFFF3B30, 0xFFE91E63, 0xFFAB47BC, 0xFFFFFFFF
        ).map { it.toInt() }
        val r = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dpi(13), 0, dpi(10)) }
        r.addView(TextView(this).apply { text = title; setTextColor(tc); textSize = 16f })
        val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dpi(8), 0, 0) }
        for (col in colors) {
            val sw = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(col)
                    if (col == get()) setStroke(dpi(3), tc) else setStroke(dpi(1), 0x55888888)
                }
                setOnClickListener { set(col); render() }
            }
            line.addView(sw, LinearLayout.LayoutParams(dpi(28), dpi(28)).apply { rightMargin = dpi(8) })
        }
        r.addView(line)
        c.addView(r)
    }

    private fun textInput(title: String, hint: String, get: () -> String, set: (String) -> Unit) {
        row(title, get().ifEmpty { hint }, null, true) {
            GlassDialog.prompt(this, title, get(), hint) { set(it); render() }
        }
    }
}
