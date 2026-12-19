package com.senzaproject.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.app.Dialog
import android.app.WallpaperManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

@Suppress("DEPRECATION")
class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var homeCol: LinearLayout
    private lateinit var pageArea: FrameLayout
    private lateinit var pager: PagerView
    private lateinit var dots: Dots
    private lateinit var dock: LinearLayout
    private lateinit var pill: TextView
    private lateinit var editTop: LinearLayout
    private lateinit var editBottom: LinearLayout
    private lateinit var tGroup: TextView
    private lateinit var tDelete: TextView
    private lateinit var tUninstall: TextView
    lateinit var drawer: DrawerView

    private var pages: MutableList<MutableList<JSONObject>> = ArrayList()
    private var currentPage = 0
    private val panels = ArrayList<WidgetPanel>()
    private var topInset = 0
    private var bottomInset = 0
    private var editMode = false
    private val handler = Handler(Looper.getMainLooper())

    // drag & drop
    private var dragItem: JSONObject? = null
    private var ghost: ImageView? = null
    private var ghostW = 0
    private var ghostH = 0
    private var dragMoved = false
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var curX = 0f
    private var curY = 0f
    private var edgeDir = 0
    private val edgeRun = object : Runnable {
        override fun run() { if (edgeDir != 0 && dragItem != null) { flipPage(edgeDir); handler.postDelayed(this, 800) } }
    }

    // gestur
    private var downX = 0f
    private var downY = 0f
    private var downT = 0L
    private var multi = false
    private var downOnItem = false
    private var lastTapT = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var twoStartY = 0f
    private var twoLastY = 0f
    private var twoActive = false
    private var pinchAcc = 1f
    private val longPress = Runnable { enterEdit() }
    private lateinit var scaleDetector: ScaleGestureDetector

    // widget Android
    private lateinit var widgetHost: AppWidgetHost
    private lateinit var awm: AppWidgetManager
    private var pendingId = -1
    private var pendingInfo: AppWidgetProviderInfo? = null
    private val reqBind = 41
    private val reqConfig = 42

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val before = AppRepo.apps.map { it.key }.toSet()
            AppRepo.load(this@MainActivity); Icons.reload(this@MainActivity)
            if (Prefs.autoAdd && i.action == Intent.ACTION_PACKAGE_ADDED && !i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
                for (a in AppRepo.apps.filter { it.key !in before }) {
                    pages.last().add(JSONObject().put("t", "app").put("c", a.key))
                }
                savePages(true)
                if (::drawer.isInitialized) drawer.rebuild()
            } else refreshAll()
        }
    }

    private fun dpi(v: Int) = Ui.dpi(this, v)

    // ================= Siklus hidup =================
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        AppRepo.load(this)
        Icons.reload(this)
        awm = AppWidgetManager.getInstance(this)
        widgetHost = AppWidgetHost(this, 1024)
        if (!Prefs.initDone) { fillDockDefaults(); Prefs.initDone = true }
        if (Prefs.homePages == "[]") Home.save(Home.defaults(dockList()))
        pages = Home.load()
        Home.normalize(pages, true); Home.save(pages)
        Prefs.dirty = false

        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false)
        else window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        root = FrameLayout(this)
        setContentView(root)
        root.setOnApplyWindowInsetsListener { _, ins ->
            topInset = ins.systemWindowInsetTop
            bottomInset = ins.systemWindowInsetBottom
            applyInsets()
            ins
        }

        scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean { pinchAcc = 1f; return true }
            override fun onScale(detector: ScaleGestureDetector): Boolean { pinchAcc *= detector.scaleFactor; return true }
            override fun onScaleEnd(detector: ScaleGestureDetector) {
                if (pinchAcc < 0.8f && !drawer.isOpen && !editMode && dragItem == null) Actions.run(this@MainActivity, Prefs.gPinch)
            }
        })

        buildUi()

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package")
        }
        registerReceiver(pkgReceiver, f)

        if (Build.VERSION.SDK_INT >= 27) {
            try {
                getSystemService(WallpaperManager::class.java).addOnColorsChangedListener(
                    WallpaperManager.OnColorsChangedListener { _, _ ->
                        runOnUiThread { if (Prefs.colorMode == "wallpaper" || Prefs.textColor == "auto") buildUi() }
                    }, handler
                )
            } catch (e: Exception) { }
        }
    }

    override fun onStart() {
        super.onStart()
        try { widgetHost.startListening() } catch (e: Exception) { }
    }

    override fun onStop() {
        super.onStop()
        try { widgetHost.stopListening() } catch (e: Exception) { }
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.dirty) {
            Prefs.dirty = false; Icons.reload(this)
            if (Prefs.homePages == "[]") Home.save(Home.defaults(dockList()))
            pages = Home.load(); Home.normalize(pages, true); Home.save(pages)
            buildUi()
        }
        panels.forEach { it.refresh() }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (::drawer.isInitialized) drawer.close()
        if (editMode && dragItem == null) exitEdit()
    }

    override fun onBackPressed() {
        when {
            ::drawer.isInitialized && drawer.isOpen -> drawer.close()
            editMode && dragItem == null -> exitEdit()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(pkgReceiver) } catch (e: Exception) { }
    }

    // ================= UI =================
    private fun applyInsets() {
        if (!::homeCol.isInitialized) return
        homeCol.setPadding(dpi(8), topInset + dpi(8), dpi(8), bottomInset + dpi(8))
        editTop.setPadding(dpi(10), topInset + dpi(8), dpi(10), 0)
        editBottom.setPadding(dpi(10), 0, dpi(10), bottomInset + dpi(14))
        drawer.setInsets(topInset, bottomInset)
    }

    private fun glassTile(label: String, glyph: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = "$glyph\n$label"
        setTextColor(Color.WHITE); textSize = 12f; gravity = Gravity.CENTER
        typeface = Ui.typeface()
        background = Ui.glass(this@MainActivity, 18f, true)
        setOnClickListener { onClick() }
    }

    private fun buildUi() {
        root.removeAllViews()
        Live.items.clear()
        editMode = false; dragItem = null; ghost = null

        homeCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pageArea = FrameLayout(this)
        pager = PagerView(this)
        pageArea.addView(pager, FrameLayout.LayoutParams(-1, -1))
        homeCol.addView(pageArea, LinearLayout.LayoutParams(-1, 0, 1f))

        dots = Dots(this)
        homeCol.addView(dots, LinearLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.CENTER_HORIZONTAL; topMargin = dpi(4); bottomMargin = dpi(8)
        })
        pager.onScroll = { p -> dots.pos = p }
        pager.onPageChanged = { currentPage = it }

        pill = TextView(this).apply {
            text = "🔍  Cari aplikasi, kontak, web"
            setTextColor(0xCCFFFFFF.toInt()); textSize = 14f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(18), 0, dpi(18), 0)
            background = Ui.glass(this@MainActivity, 26f)
            setOnClickListener { openDrawer(true) }
            visibility = if (Prefs.showSearch) View.VISIBLE else View.GONE
        }
        homeCol.addView(pill, LinearLayout.LayoutParams(-1, dpi(48)).apply { bottomMargin = dpi(8) })

        dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = Ui.glass(this@MainActivity, 30f)
            val p = dpi(6); setPadding(p, p, p, p)
        }
        homeCol.addView(dock, LinearLayout.LayoutParams(-1, -2).apply { leftMargin = dpi(6); rightMargin = dpi(6) })
        root.addView(homeCol, FrameLayout.LayoutParams(-1, -1))

        // ---- Mode edit: bilah atas (target drop) dan panel bawah ----
        editTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; visibility = View.GONE }
        fun target(t: String) = TextView(this).apply {
            text = t; setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.CENTER
            typeface = Ui.typeface()
            background = Ui.glass(this@MainActivity, 22f, true)
        }
        tGroup = target("🗂  Kelompokkan"); tDelete = target("🗑  Hapus"); tUninstall = target("📦  Uninstal")
        for (t in listOf(tGroup, tDelete, tUninstall)) {
            editTop.addView(t, LinearLayout.LayoutParams(0, dpi(44), 1f).apply { leftMargin = dpi(4); rightMargin = dpi(4) })
        }
        root.addView(editTop, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        editBottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; visibility = View.GONE }
        val tiles = listOf(
            glassTile("Wallpaper", "🖼") {
                exitEdit(); try { startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) } catch (e: Exception) { Ui.toast(this, "Tidak tersedia") }
            },
            glassTile("Widget", "🧩") { showWidgetPicker() },
            glassTile("Ikon", "🎨") { showIconStyle() },
            glassTile("Pengaturan", "⚙️") { startActivity(Intent(this, SettingsActivity::class.java)) }
        )
        for (t in tiles) editBottom.addView(t, LinearLayout.LayoutParams(0, dpi(78), 1f).apply { leftMargin = dpi(4); rightMargin = dpi(4) })
        root.addView(editBottom, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))

        drawer = DrawerView(this)
        drawer.visibility = View.GONE
        root.addView(drawer, FrameLayout.LayoutParams(-1, -1))
        applyInsets()
        root.requestApplyInsets()
        refreshHome()
    }

    fun refreshAll() {
        refreshHome()
        if (::drawer.isInitialized) drawer.rebuild()
    }

    fun openDrawer(focus: Boolean) {
        if (editMode && dragItem == null) exitEdit()
        drawer.open(focus)
    }

    /** Sembunyikan layar utama saat laci terbuka agar tidak menumpuk di belakangnya. */
    fun setHomeHidden(hide: Boolean) {
        if (!::homeCol.isInitialized) return
        val k = if (hide) 0.94f else 1f
        homeCol.animate().alpha(if (hide) 0f else 1f).scaleX(k).scaleY(k)
            .setDuration(Ui.dur()).setInterpolator(Ui.interp()).start()
    }

    // ================= Data =================
    fun savePages(dropEmpty: Boolean) {
        Home.normalize(pages, dropEmpty)
        Home.save(pages)
        currentPage = currentPage.coerceIn(0, pages.size - 1)
        refreshHome()
    }

    private fun dockList(): MutableList<String> {
        val a = try { JSONArray(Prefs.dockItems) } catch (e: Exception) { JSONArray() }
        return MutableList(a.length()) { a.getString(it) }
    }

    private fun saveDock(l: List<String>) {
        Prefs.dockItems = JSONArray(l).toString(); Prefs.dirty = false
        refreshHome()
    }

    private fun fillDockDefaults() {
        val pm = packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        )
        val keys = ArrayList<String>()
        for (i in intents) {
            val ai = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo ?: continue
            if (ai.packageName == "android") continue
            val app = AppRepo.apps.firstOrNull { it.pkg == ai.packageName } ?: continue
            if (!keys.contains(app.key)) keys.add(app.key)
        }
        Prefs.dockItems = JSONArray(keys).toString()
    }

    // ================= Render =================
    fun refreshHome() {
        panels.clear()
        val views = ArrayList<View>()
        for (pi in pages.indices) views.add(buildPage(pi))
        pager.setPages(views, currentPage.coerceIn(0, pages.size - 1))
        dots.n = pages.size; dots.pos = pager.pos

        dock.removeAllViews()
        dockList().forEachIndexed { i, k ->
            val app = AppRepo.find(k) ?: return@forEachIndexed
            val v = AppIconView(this, app, false, (Prefs.iconSize * 0.92f).toInt(), false)
            v.setOnClickListener { launch(app, v) }
            v.setOnLongClickListener { appMenu(app, dockExtras(i)); true }
            dock.addView(v, LinearLayout.LayoutParams(0, -2, 1f))
        }
        dock.visibility = if (editMode) View.INVISIBLE else if (dock.childCount == 0) View.GONE else View.VISIBLE
        hideDragged()
    }

    private fun buildPage(pi: Int): View {
        val items = pages[pi]
        val res = Home.place(items)
        val views = ArrayList<View>(); val pls = ArrayList<Placement>()
        for (pl in res.placed) {
            val o = items[pl.index]
            val v = itemView(o, pl) ?: continue
            v.tag = o
            views.add(v); pls.add(pl)
        }
        return PageGrid(this).apply { setItems(views, pls) }
    }

    private fun hideDragged() {
        val d = dragItem ?: return
        for (i in 0 until pager.childCount) {
            val g = pager.getChildAt(i) as? PageGrid ?: continue
            for (j in 0 until g.childCount) if (g.getChildAt(j).tag === d) g.getChildAt(j).visibility = View.INVISIBLE
        }
    }

    private fun itemView(o: JSONObject, pl: Placement): View? {
        when (o.optString("t")) {
            "app" -> {
                val app = AppRepo.find(o.optString("c")) ?: return null
                val v = AppIconView(this, app, false, Prefs.iconSize, Prefs.showLabels)
                v.setOnClickListener { if (editMode) itemMenu(o) else launch(app, v) }
                v.setOnLongClickListener { onItemLong(o, v); true }
                return v
            }
            "folder" -> {
                val v = FolderView(this, o, pl.sx >= 2, {}, {})
                v.setOnClickListener { if (editMode) itemMenu(o) else showFolder(o) }
                v.setOnLongClickListener { onItemLong(o, v); true }
                return v
            }
            "bw" -> {
                val f = HostFrame(this)
                if (o.optString("w") == "xclock") {
                    f.addView(XClock(this), FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL))
                } else {
                    val p = WidgetPanel(this); panels.add(p)
                    f.addView(p, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL))
                }
                f.setOnLongClickListener { onItemLong(o, f); true }
                return f
            }
            "widget" -> {
                val id = o.optInt("id", -1)
                val info = awm.getAppWidgetInfo(id) ?: return null
                val hv = try { widgetHost.createView(this, id, info) } catch (e: Exception) { return null }
                val f = HostFrame(this)
                val pd = dpi(4)
                f.setPadding(pd, pd, pd, pd)
                f.addView(hv, FrameLayout.LayoutParams(-1, -1))
                f.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
                    val d = resources.displayMetrics.density
                    val wd = ((r - l - 2 * pd) / d).toInt(); val hd = ((b - t - 2 * pd) / d).toInt()
                    if (wd > 0 && hd > 0) hv.updateAppWidgetSize(null, wd, hd, wd, hd)
                }
                hv.setOnLongClickListener { onItemLong(o, f); true }
                f.setOnLongClickListener { onItemLong(o, f); true }
                return f
            }
        }
        return null
    }

    private fun dockExtras(idx: Int): List<Item> = listOf(
        item("Pindah ke kiri") { moveDock(idx, -1) },
        item("Pindah ke kanan") { moveDock(idx, 1) },
        item("Hapus dari dock") { val l = dockList(); l.removeAt(idx); saveDock(l) }
    )

    private fun moveDock(idx: Int, d: Int) {
        val l = dockList(); val n = idx + d
        if (n < 0 || n >= l.size) return
        val t = l[idx]; l[idx] = l[n]; l[n] = t; saveDock(l)
    }

    fun addToDock(app: AppInfo) {
        val l = dockList()
        if (l.contains(app.key)) { Ui.toast(this, "Sudah ada di dock"); return }
        if (l.size >= 5) { Ui.toast(this, "Dock penuh (maks 5)"); return }
        l.add(app.key); saveDock(l)
    }

    fun addToHome(app: AppInfo) {
        if (pages.any { p -> p.any { it.optString("c") == app.key } }) { Ui.toast(this, "Sudah ada di layar utama"); return }
        pages[currentPage.coerceIn(0, pages.size - 1)].add(JSONObject().put("t", "app").put("c", app.key))
        savePages(true); Ui.toast(this, "Ditambahkan ke layar utama")
    }

    fun addToFolder(app: AppInfo) {
        val folders = pages.flatten().filter { it.optString("t") == "folder" }
        if (folders.isEmpty()) { Ui.toast(this, "Belum ada folder. Seret ikon ke ikon lain untuk membuatnya."); return }
        GlassDialog.menu(this, "Pilih folder", folders.map { f ->
            item(f.optString("n", "Folder")) { f.getJSONArray("a").put(app.key); savePages(true) }
        })
    }

    // ================= Item: menu & operasi =================
    private fun onItemLong(o: JSONObject, v: View) {
        if (Prefs.lockLayout) { itemMenu(o); return }
        startDrag(o, v)
    }

    private fun itemMenu(o: JSONObject) {
        when (o.optString("t")) {
            "app" -> {
                val app = AppRepo.find(o.optString("c")) ?: return
                appMenu(app, listOf(
                    item("Pasang di dock") { addToDock(app) },
                    item("Hapus dari layar utama") { removeItem(o) }
                ))
            }
            "folder" -> {
                val l = ArrayList<Item>()
                l.add(item("Ganti nama") { renameFolder(o) })
                if (!Home.honey()) l.add(item(if (o.optInt("sz", 2) == 2) "Ukuran folder: kecil" else "Ukuran folder: besar") {
                    o.put("sz", if (o.optInt("sz", 2) == 2) 1 else 2); savePages(true)
                })
                l.add(item("Bubarkan folder") { dissolveFolder(o) })
                GlassDialog.menu(this, o.optString("n", "Folder"), l)
            }
            else -> GlassDialog.menu(this, "Widget", listOf(item("Hapus widget") { removeItem(o) }))
        }
    }

    private fun removeItem(o: JSONObject) {
        if (o.optString("t") == "widget") try { widgetHost.deleteAppWidgetId(o.optInt("id", -1)) } catch (e: Exception) { }
        pages.forEach { it.remove(o) }
        savePages(true)
    }

    private fun renameFolder(f: JSONObject) {
        GlassDialog.prompt(this, "Nama folder", f.optString("n", "Folder")) { n ->
            if (n.isNotEmpty()) { f.put("n", n); savePages(false) }
        }
    }

    private fun dissolveFolder(f: JSONObject) {
        for (p in pages) {
            val i = p.indexOf(f)
            if (i >= 0) {
                p.removeAt(i)
                val a = f.getJSONArray("a")
                for (j in 0 until a.length()) p.add(i + j, JSONObject().put("t", "app").put("c", a.getString(j)))
                break
            }
        }
        savePages(true)
    }

    private fun newFolder(keys: List<String>): JSONObject =
        JSONObject().put("t", "folder").put("n", "Folder").put("a", JSONArray(keys)).put("sz", if (Home.honey()) 1 else 2)

    private fun showFolder(f: JSONObject) {
        val keys = f.getJSONArray("a")
        lateinit var dlg: Dialog
        val grid = GridLayout(this).apply { columnCount = 4 }
        for (j in 0 until keys.length()) {
            val app = AppRepo.find(keys.getString(j)) ?: continue
            val v = AppIconView(this, app, false, 48)
            v.setOnClickListener { dlg.dismiss(); launch(app, v) }
            v.setOnLongClickListener {
                dlg.dismiss()
                appMenu(app, listOf(item("Keluarkan dari folder") { removeFromFolder(f, app.key) }))
                true
            }
            grid.addView(v, GridLayout.LayoutParams().apply {
                width = 0; columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            })
        }
        val rename = TextView(this).apply {
            text = "Ganti nama folder"; setTextColor(Ui.accentLight(this@MainActivity)); textSize = 14f
            setPadding(0, dpi(12), 0, 0)
            setOnClickListener { dlg.dismiss(); renameFolder(f) }
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(grid); addView(rename) }
        dlg = GlassDialog.make(this, f.optString("n", "Folder"), box)
    }

    private fun removeFromFolder(f: JSONObject, key: String) {
        val old = f.getJSONArray("a"); val na = JSONArray()
        for (i in 0 until old.length()) if (old.getString(i) != key) na.put(old.getString(i))
        for (p in pages) {
            val i = p.indexOf(f)
            if (i >= 0) {
                p.add(i + 1, JSONObject().put("t", "app").put("c", key))
                if (na.length() == 0) p.removeAt(i) else f.put("a", na)
                break
            }
        }
        savePages(true)
    }

    // ================= Aksi aplikasi =================
    fun launch(app: AppInfo, v: View?) {
        Home.bump(app.key)
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            val opts = if (v != null && Prefs.launchScale)
                ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width, v.height).toBundle() else null
            startActivity(i, opts)
        } catch (e: Exception) { Ui.toast(this, "Tidak bisa membuka ${app.label}") }
    }

    fun bindDrawerApp(v: View, app: AppInfo) {
        v.setOnClickListener { drawer.close(); launch(app, v) }
        v.setOnLongClickListener {
            appMenu(app, listOf(
                item("Tambah ke layar utama") { addToHome(app) },
                item("Pasang di dock") { addToDock(app) },
                item("Tambah ke folder…") { addToFolder(app) },
                item("Sembunyikan (XHide)") {
                    val a = try { JSONArray(Prefs.hiddenApps) } catch (e: Exception) { JSONArray() }
                    a.put(app.key); Prefs.hiddenApps = a.toString(); Prefs.dirty = false; drawer.rebuild()
                }
            ))
            true
        }
    }

    private fun appMenu(app: AppInfo, extra: List<Item>) {
        val items = ArrayList<Item>(extra)
        items.add(item("Ganti ikon") { pickIcon(app) })
        items.add(item("Info aplikasi") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")))
        })
        items.add(item("Copot pemasangan") {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}")))
        })
        GlassDialog.menu(this, app.label, items)
    }

    private fun pickIcon(app: AppInfo) {
        val pack = Prefs.iconPack
        if (pack.isEmpty()) { Ui.toast(this, "Pilih icon pack dulu di Pengaturan > Gaya Ikon"); return }
        val names = Icons.packNames(this, pack)
        if (names.isEmpty()) { Ui.toast(this, "Icon pack ini tidak punya appfilter.xml"); return }
        lateinit var dlg: Dialog
        val gv = GridView(this).apply {
            numColumns = 5; verticalSpacing = dpi(8)
            adapter = object : BaseAdapter() {
                override fun getCount() = names.size
                override fun getItem(position: Int): Any = names[position]
                override fun getItemId(position: Int) = position.toLong()
                override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                    val iv = (convertView as? ImageView) ?: ImageView(this@MainActivity).apply {
                        layoutParams = AbsListView.LayoutParams(dpi(52), dpi(52))
                        setPadding(dpi(6), dpi(6), dpi(6), dpi(6))
                    }
                    iv.setImageDrawable(Icons.packDrawable(this@MainActivity, pack, names[position]))
                    return iv
                }
            }
            setOnItemClickListener { _, _, p, _ ->
                Icons.setOverride(this@MainActivity, app.key, "$pack/${names[p]}")
                dlg.dismiss(); refreshAll()
            }
        }
        val reset = TextView(this).apply {
            text = "Pakai ikon default"; setTextColor(Ui.accentLight(this@MainActivity)); textSize = 14f
            setPadding(0, dpi(12), 0, 0)
            setOnClickListener { Icons.setOverride(this@MainActivity, app.key, null); dlg.dismiss(); refreshAll() }
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(gv, LinearLayout.LayoutParams(-1, dpi(360)))
            addView(reset)
        }
        dlg = GlassDialog.make(this, "Ganti ikon: ${app.label}", box)
    }

    // ================= Mode edit =================
    private fun enterEdit() {
        if (editMode || drawer.isOpen) return
        if (Prefs.lockLayout) { Ui.toast(this, "Tata letak terkunci"); return }
        editMode = true
        val d = Ui.dur(); val ip = Ui.interp()
        editTop.visibility = View.VISIBLE; editBottom.visibility = View.VISIBLE
        editTop.alpha = 0f; editTop.translationY = -dpi(30).toFloat()
        editBottom.alpha = 0f; editBottom.translationY = dpi(40).toFloat()
        editTop.animate().alpha(1f).translationY(0f).setDuration(d).setInterpolator(ip).start()
        editBottom.animate().alpha(1f).translationY(0f).setDuration(d).setInterpolator(ip).start()
        dock.animate().alpha(0f).setDuration(d).withEndAction { if (editMode) dock.visibility = View.INVISIBLE }.start()
        pageArea.animate().scaleX(0.9f).scaleY(0.9f).translationY(dpi(34).toFloat()).setDuration(d).setInterpolator(ip).start()
    }

    private fun exitEdit() {
        if (!editMode) return
        editMode = false
        val d = Ui.dur(); val ip = Ui.interp()
        editTop.animate().alpha(0f).setDuration(d).withEndAction { if (!editMode) editTop.visibility = View.GONE }.start()
        editBottom.animate().alpha(0f).setDuration(d).withEndAction { if (!editMode) editBottom.visibility = View.GONE }.start()
        dock.visibility = if (dock.childCount == 0) View.GONE else View.VISIBLE
        dock.animate().alpha(1f).setDuration(d).start()
        pageArea.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(d).setInterpolator(ip).start()
        savePages(true)
    }

    // ================= Drag & drop =================
    private fun startDrag(o: JSONObject, v: View) {
        if (dragItem != null) return
        enterEdit()
        dragItem = o; dragMoved = false; dragStartX = curX; dragStartY = curY
        ghostW = max(1, v.width); ghostH = max(1, v.height)
        val bmp = Bitmap.createBitmap(ghostW, ghostH, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val g = ImageView(this)
        g.setImageBitmap(bmp); g.scaleX = 1.08f; g.scaleY = 1.08f; g.alpha = 0.92f
        root.addView(g, FrameLayout.LayoutParams(ghostW, ghostH))
        ghost = g
        moveGhost(curX, curY)
        v.visibility = View.INVISIBLE
        pager.swipeEnabled = false
    }

    private fun moveGhost(x: Float, y: Float) {
        ghost?.let { it.translationX = x - ghostW / 2f; it.translationY = y - ghostH / 2f }
    }

    private fun inView(v: View, x: Float, y: Float): Boolean {
        if (v.visibility != View.VISIBLE) return false
        val loc = IntArray(2); v.getLocationOnScreen(loc)
        return x >= loc[0] && x <= loc[0] + v.width && y >= loc[1] && y <= loc[1] + v.height
    }

    private fun dragMove(x: Float, y: Float) {
        moveGhost(x, y)
        if (!dragMoved && hypot(x - dragStartX, y - dragStartY) > ViewConfiguration.get(this).scaledTouchSlop * 2) dragMoved = true
        for (t in listOf(tGroup, tDelete, tUninstall)) t.alpha = if (inView(t, x, y)) 1f else 0.7f
        val dir = when {
            x < dpi(36) -> -1
            x > root.width - dpi(36) -> 1
            else -> 0
        }
        if (dir != edgeDir) {
            edgeDir = dir
            handler.removeCallbacks(edgeRun)
            if (dir != 0) handler.postDelayed(edgeRun, 650)
        }
    }

    private fun flipPage(dir: Int) {
        val target = pager.page() + dir
        if (target < 0) return
        if (target >= pages.size) {
            if (pages.last().isEmpty()) return
            pages.add(ArrayList())
            currentPage = target
            refreshHome()
        } else {
            currentPage = target
            pager.goTo(target)
        }
    }

    private fun dragEnd(x: Float, y: Float, commit: Boolean) {
        val item = dragItem ?: return
        handler.removeCallbacks(edgeRun); edgeDir = 0
        ghost?.let { root.removeView(it) }; ghost = null
        dragItem = null
        pager.swipeEnabled = true
        for (t in listOf(tGroup, tDelete, tUninstall)) t.alpha = 1f
        if (!commit) { savePages(true); return }
        if (!dragMoved) { refreshHome(); itemMenu(item); return }
        when {
            inView(tUninstall, x, y) -> {
                if (item.optString("t") == "app") {
                    AppRepo.find(item.optString("c"))?.let { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${it.pkg}"))) }
                }
                savePages(true)
            }
            inView(tDelete, x, y) -> removeItem(item)
            inView(tGroup, x, y) -> groupItem(item)
            else -> dropOnPage(item, x, y)
        }
    }

    private fun groupItem(item: JSONObject) {
        if (item.optString("t") != "app") { Ui.toast(this, "Hanya aplikasi yang bisa dikelompokkan"); savePages(true); return }
        for (p in pages) {
            val i = p.indexOf(item)
            if (i >= 0) { p[i] = newFolder(listOf(item.getString("c"))); break }
        }
        savePages(true)
    }

    private fun dropOnPage(item: JSONObject, x: Float, y: Float) {
        val pg = pager.page().coerceIn(0, pages.size - 1)
        val grid = pager.getChildAt(pg) as? PageGrid
        var target: View? = null
        var best = Float.MAX_VALUE
        val loc = IntArray(2)
        if (grid != null) {
            for (i in 0 until grid.childCount) {
                val c = grid.getChildAt(i)
                if (c.tag === item) continue
                c.getLocationOnScreen(loc)
                val d = hypot(x - (loc[0] + c.width / 2f), y - (loc[1] + c.height / 2f))
                if (d < best) { best = d; target = c }
            }
        }
        val tItem = target?.tag as? JSONObject
        pages.forEach { it.remove(item) }
        val list = pages[pg]
        if (target != null && tItem != null && list.contains(tItem)) {
            target.getLocationOnScreen(loc)
            val inside = x > loc[0] + target.width * 0.25f && x < loc[0] + target.width * 0.75f &&
                y > loc[1] + target.height * 0.2f && y < loc[1] + target.height * 0.8f
            val ti = list.indexOf(tItem)
            if (inside && item.optString("t") == "app") {
                if (tItem.optString("t") == "app") {
                    list[ti] = newFolder(listOf(tItem.getString("c"), item.getString("c")))
                    savePages(true); return
                }
                if (tItem.optString("t") == "folder") {
                    tItem.getJSONArray("a").put(item.getString("c"))
                    savePages(true); return
                }
            }
            val before = x < loc[0] + target.width / 2f
            list.add((if (before) ti else ti + 1).coerceIn(0, list.size), item)
        } else list.add(item)
        savePages(true)
    }

    // ================= Widget picker =================
    private fun showWidgetPicker() {
        val pm = packageManager
        val tc = Ui.textColor(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply {
            text = "Tambahkan Widget"; setTextColor(tc); textSize = 18f
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setPadding(0, 0, 0, dpi(10))
        })
        val seg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply { setColor(if (Ui.isDark(this@MainActivity)) 0xFF2A2A32.toInt() else 0xFFE8E9EE.toInt()); cornerRadius = Ui.dp(this@MainActivity, 18f) }
            setPadding(dpi(3), dpi(3), dpi(3), dpi(3))
        }
        val t1 = TextView(this).apply { text = "Unggulan"; gravity = Gravity.CENTER; textSize = 14f }
        val t2 = TextView(this).apply { text = "Semua"; gravity = Gravity.CENTER; textSize = 14f }
        seg.addView(t1, LinearLayout.LayoutParams(0, dpi(34), 1f)); seg.addView(t2, LinearLayout.LayoutParams(0, dpi(34), 1f))
        col.addView(seg, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpi(10) })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(ScrollView(this).apply { addView(list) },
            LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * 0.55f).toInt()))
        lateinit var dlg: Dialog

        val providers = try {
            awm.installedProviders.filter { (it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) != 0 }
        } catch (e: Exception) { emptyList() }

        fun darkBox(child: View): View = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF3B2A57.toInt(), 0xFF1D2B4F.toInt())).apply { cornerRadius = Ui.dp(this@MainActivity, 18f) }
            setPadding(dpi(10), dpi(10), dpi(10), dpi(10))
            addView(child)
        }

        fun row(title: String, sub: String, preview: View, onClick: () -> Unit) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dpi(8), 0, dpi(8))
                setOnClickListener { dlg.dismiss(); onClick() }
            }
            r.addView(preview, LinearLayout.LayoutParams(-1, -2))
            r.addView(TextView(this).apply { text = title; setTextColor(tc); textSize = 14f; setPadding(0, dpi(6), 0, 0) })
            r.addView(TextView(this).apply { text = sub; setTextColor(Ui.subColor(this@MainActivity)); textSize = 12f })
            list.addView(r)
        }

        fun providerPreview(info: AppWidgetProviderInfo): View {
            val dr: Drawable? = try { info.loadPreviewImage(this, 0) ?: info.loadIcon(this, 0) } catch (e: Exception) { null }
            return ImageView(this).apply {
                setImageDrawable(dr); adjustViewBounds = true; maxHeight = dpi(120)
                background = GradientDrawable().apply { setColor(if (Ui.isDark(this@MainActivity)) 0xFF2A2A32.toInt() else 0xFFF0F1F5.toInt()); cornerRadius = Ui.dp(this@MainActivity, 16f) }
                setPadding(dpi(8), dpi(8), dpi(8), dpi(8))
            }
        }

        fun sizeText(info: AppWidgetProviderInfo): String {
            val d = resources.displayMetrics
            val cw = d.widthPixels / Home.cols().toFloat()
            val sx = ceil(info.minWidth / cw).toInt().coerceIn(1, Home.cols())
            val sy = ceil(info.minHeight / (cw * 1.15f)).toInt().coerceIn(1, Home.rows())
            return "$sx×$sy"
        }

        fun fill(sel: Int) {
            for ((i, t) in listOf(t1, t2).withIndex()) {
                t.setTextColor(if (i == sel) tc else Ui.subColor(this))
                t.background = if (i == sel) GradientDrawable().apply {
                    setColor(Ui.cardColor(this@MainActivity)); cornerRadius = Ui.dp(this@MainActivity, 15f)
                } else null
            }
            list.removeAllViews()
            if (sel == 0) {
                row("Jam XOS", "2×2 · jam raksasa tembus pandang", darkBox(XClock(this))) { addBuiltin("xclock") }
                row("Panel jam & info", "4×2 · jam, baterai, cuaca", darkBox(WidgetPanel(this))) { addBuiltin("panel") }
                val seen = HashSet<String>()
                for (info in providers) {
                    if (seen.size >= 6) break
                    if (!seen.add(info.provider.packageName)) continue
                    val app = try { pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString() } catch (e: Exception) { info.provider.packageName }
                    row(info.loadLabel(pm), "$app · ${sizeText(info)}", providerPreview(info)) { addProviderWidget(info) }
                }
            } else {
                val byPkg = providers.groupBy { it.provider.packageName }
                val ordered = byPkg.entries.sortedBy { e ->
                    try { pm.getApplicationLabel(pm.getApplicationInfo(e.key, 0)).toString().lowercase() } catch (ex: Exception) { e.key }
                }
                for (e in ordered) {
                    val app = try { pm.getApplicationLabel(pm.getApplicationInfo(e.key, 0)).toString() } catch (ex: Exception) { e.key }
                    list.addView(TextView(this).apply {
                        text = app; setTextColor(Ui.accentLight(this@MainActivity)); textSize = 13f
                        typeface = Typeface.DEFAULT_BOLD; setPadding(0, dpi(12), 0, dpi(2))
                    })
                    for (info in e.value) row(info.loadLabel(pm), sizeText(info), providerPreview(info)) { addProviderWidget(info) }
                }
            }
        }
        t1.setOnClickListener { fill(0) }
        t2.setOnClickListener { fill(1) }
        fill(0)
        dlg = BottomSheet.show(this, col)
    }

    private fun addBuiltin(w: String) {
        pages[currentPage.coerceIn(0, pages.size - 1)].add(JSONObject().put("t", "bw").put("w", w))
        savePages(true)
    }

    private fun addProviderWidget(info: AppWidgetProviderInfo) {
        val id = widgetHost.allocateAppWidgetId()
        pendingId = id; pendingInfo = info
        val ok = try { awm.bindAppWidgetIdIfAllowed(id, info.provider) } catch (e: Exception) { false }
        if (ok) afterBind(id, info) else {
            try {
                startActivityForResult(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), reqBind
                )
            } catch (e: Exception) { widgetHost.deleteAppWidgetId(id); Ui.toast(this, "Widget tidak bisa ditambahkan") }
        }
    }

    private fun afterBind(id: Int, info: AppWidgetProviderInfo) {
        if (info.configure != null) {
            try { widgetHost.startAppWidgetConfigureActivityForResult(this, id, 0, reqConfig, null) }
            catch (e: Exception) { finishAddWidget(id, info) }
        } else finishAddWidget(id, info)
    }

    private fun finishAddWidget(id: Int, info: AppWidgetProviderInfo) {
        val d = resources.displayMetrics
        val cw = d.widthPixels / Home.cols().toFloat()
        val ch = (if (pager.height > 0) pager.height else (d.heightPixels * 0.6f).toInt()) / Home.rows().toFloat()
        val sx = ceil(info.minWidth / cw).toInt().coerceIn(1, Home.cols())
        val sy = ceil(info.minHeight / ch).toInt().coerceIn(1, Home.rows())
        pages[currentPage.coerceIn(0, pages.size - 1)].add(JSONObject().put("t", "widget").put("id", id).put("sx", sx).put("sy", sy))
        pendingId = -1; pendingInfo = null
        savePages(true)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val info = pendingInfo
        if (requestCode == reqBind) {
            if (resultCode == RESULT_OK && info != null) afterBind(pendingId, info)
            else { try { widgetHost.deleteAppWidgetId(pendingId) } catch (e: Exception) { }; pendingId = -1 }
        } else if (requestCode == reqConfig) {
            if (resultCode == RESULT_OK && info != null) finishAddWidget(pendingId, info)
            else { try { widgetHost.deleteAppWidgetId(pendingId) } catch (e: Exception) { }; pendingId = -1 }
        }
    }

    // ================= Sheet Gaya Ikon =================
    private fun showIconStyle() {
        val sample = AppRepo.apps.firstOrNull() ?: return
        val tc = Ui.textColor(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply {
            text = "Gaya Ikon"; setTextColor(tc); textSize = 18f
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setPadding(0, 0, 0, dpi(12))
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val tiles = ArrayList<Pair<String, LinearLayout>>()
        fun mark() {
            for ((code, t) in tiles) t.background = GradientDrawable().apply {
                cornerRadius = Ui.dp(this@MainActivity, 16f)
                if (code == Prefs.iconShape) setStroke(dpi(2), Ui.accent(this@MainActivity))
            }
        }
        for ((code, label) in listOf("orig" to "Asli", "circle" to "Bulat", "squircle" to "Squircle", "rounded" to "Kotak bulat")) {
            val t = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(dpi(4), dpi(10), dpi(4), dpi(8))
                addView(ImageView(this@MainActivity).apply { setImageBitmap(Icons.preview(this@MainActivity, sample, code)) },
                    LinearLayout.LayoutParams(dpi(52), dpi(52)))
                addView(TextView(this@MainActivity).apply { text = label; setTextColor(tc); textSize = 12f; setPadding(0, dpi(6), 0, 0) })
                setOnClickListener {
                    Prefs.iconShape = code; Prefs.dirty = false
                    Icons.reload(this@MainActivity); refreshAll(); mark()
                }
            }
            tiles.add(code to t)
            row.addView(t, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dpi(3); rightMargin = dpi(3) })
        }
        mark()
        col.addView(row)
        val sizeLabel = TextView(this).apply { setTextColor(tc); textSize = 14f; setPadding(0, dpi(16), 0, dpi(4)) }
        fun upd() { sizeLabel.text = "Ukuran ikon: ${Prefs.iconSize} dp" }
        upd()
        col.addView(sizeLabel)
        col.addView(SeekBar(this).apply {
            max = 32; progress = Prefs.iconSize.coerceIn(40, 72) - 40
            progressTintList = android.content.res.ColorStateList.valueOf(Ui.accent(this@MainActivity))
            thumbTintList = android.content.res.ColorStateList.valueOf(Ui.accent(this@MainActivity))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) { Prefs.iconSize = 40 + p; upd() }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) { Prefs.dirty = false; refreshAll() }
            })
        })
        col.addView(TextView(this).apply {
            text = "Icon pack & pengaturan lain…"; setTextColor(Ui.accent(this@MainActivity)); textSize = 14f
            setPadding(0, dpi(16), 0, 0)
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        })
        BottomSheet.show(this, col)
    }

    // ================= Gestur =================
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        curX = ev.rawX; curY = ev.rawY
        if (!::drawer.isInitialized) return super.dispatchTouchEvent(ev)
        if (dragItem != null) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> dragMove(ev.rawX, ev.rawY)
                MotionEvent.ACTION_UP -> dragEnd(ev.rawX, ev.rawY, true)
                MotionEvent.ACTION_CANCEL -> dragEnd(ev.rawX, ev.rawY, false)
            }
            return true
        }
        if (drawer.isOpen) return super.dispatchTouchEvent(ev)
        scaleDetector.onTouchEvent(ev)
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; downT = ev.eventTime
                multi = false; twoActive = false; pinchAcc = 1f
                downOnItem = Live.hit(ev.rawX, ev.rawY)
                handler.removeCallbacks(longPress)
                if (!downOnItem && !editMode) {
                    handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong() + 100)
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                multi = true; handler.removeCallbacks(longPress)
                if (ev.pointerCount == 2) {
                    twoStartY = (ev.getY(0) + ev.getY(1)) / 2; twoLastY = twoStartY; twoActive = true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (twoActive && ev.pointerCount >= 2) twoLastY = (ev.getY(0) + ev.getY(1)) / 2
                if (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop) handler.removeCallbacks(longPress)
            }
            MotionEvent.ACTION_POINTER_UP -> if (twoActive) finishTwo()
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                if (twoActive) finishTwo() else if (!multi) singleUp(ev, slop)
            }
            MotionEvent.ACTION_CANCEL -> { handler.removeCallbacks(longPress); twoActive = false }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun finishTwo() {
        twoActive = false
        if (editMode) return
        if (twoLastY - twoStartY > dpi(100) && pinchAcc in 0.85f..1.15f) Actions.run(this, Prefs.gTwoFinger)
    }

    private fun singleUp(ev: MotionEvent, slop: Int) {
        val dx = ev.x - downX; val dy = ev.y - downY; val dt = ev.eventTime - downT
        if (editMode) {
            // ketuk area kosong di antara bilah atas dan panel bawah -> keluar mode edit
            if (dt < 250 && abs(dx) < slop && abs(dy) < slop && !downOnItem &&
                !inView(editTop, ev.rawX, ev.rawY) && !inView(editBottom, ev.rawX, ev.rawY)) exitEdit()
            return
        }
        if (dt < 700 && abs(dy) > dpi(90) && abs(dy) > 2 * abs(dx)) {
            lastTapT = 0
            Actions.run(this, if (dy < 0) Prefs.gSwipeUp else Prefs.gSwipeDown)
            return
        }
        if (dt < 220 && abs(dx) < slop && abs(dy) < slop && !downOnItem) {
            if (ev.eventTime - lastTapT < 320 && abs(ev.x - lastTapX) < dpi(48) && abs(ev.y - lastTapY) < dpi(48)) {
                lastTapT = 0
                Actions.run(this, Prefs.gDoubleTap)
            } else {
                lastTapT = ev.eventTime; lastTapX = ev.x; lastTapY = ev.y
            }
        }
    }
}
