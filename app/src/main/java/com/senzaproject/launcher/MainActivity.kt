package com.senzaproject.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.app.Dialog
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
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
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

@Suppress("DEPRECATION")
class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var homeCol: LinearLayout
    private lateinit var homeGrid: GridLayout
    private lateinit var dock: LinearLayout
    private lateinit var widgets: WidgetPanel
    lateinit var drawer: DrawerView
    private var topInset = 0
    private var bottomInset = 0
    private val handler = Handler(Looper.getMainLooper())

    // state gestur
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
    private val longPress = Runnable { showHomeMenu() }
    private lateinit var scaleDetector: ScaleGestureDetector

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            AppRepo.load(this@MainActivity); Icons.reload(this@MainActivity); refreshAll()
        }
    }

    private fun dpi(v: Int) = Ui.dpi(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        AppRepo.load(this)
        Icons.reload(this)
        if (!Prefs.initDone) { fillDefaults(); Prefs.initDone = true; Prefs.dirty = false }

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
                if (pinchAcc < 0.8f && !drawer.isOpen) Actions.run(this@MainActivity, Prefs.gPinch)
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
                        runOnUiThread { if (Prefs.colorMode == "wallpaper") buildUi() }
                    }, handler
                )
            } catch (e: Exception) { }
        }
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.dirty) { Prefs.dirty = false; Icons.reload(this); buildUi() }
        widgets.refresh()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (::drawer.isInitialized) drawer.close()
    }

    override fun onBackPressed() {
        if (::drawer.isInitialized && drawer.isOpen) drawer.close()
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(pkgReceiver) } catch (e: Exception) { }
    }

    // ---------- UI ----------
    private fun applyInsets() {
        if (!::homeCol.isInitialized) return
        homeCol.setPadding(dpi(12), topInset + dpi(8), dpi(12), bottomInset + dpi(8))
        drawer.setInsets(topInset, bottomInset)
    }

    private fun buildUi() {
        root.removeAllViews()
        Live.items.clear()
        homeCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        widgets = WidgetPanel(this)
        homeCol.addView(widgets, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dpi(8) })

        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER }
        homeGrid = GridLayout(this).apply { columnCount = 4 }
        sv.addView(homeGrid)
        homeCol.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))

        val pill = TextView(this).apply {
            text = "🔍  Cari aplikasi, kontak, web"
            setTextColor(0xCCFFFFFF.toInt()); textSize = 14f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(18), 0, dpi(18), 0)
            background = Ui.glass(this@MainActivity, 26f)
            setOnClickListener { openDrawer(true) }
        }
        homeCol.addView(pill, LinearLayout.LayoutParams(-1, dpi(48)).apply { topMargin = dpi(8); bottomMargin = dpi(8) })

        dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = Ui.glass(this@MainActivity, 28f)
            val p = dpi(6); setPadding(p, p, p, p)
        }
        homeCol.addView(dock, LinearLayout.LayoutParams(-1, -2))
        root.addView(homeCol, FrameLayout.LayoutParams(-1, -1))

        drawer = DrawerView(this)
        drawer.visibility = View.GONE
        root.addView(drawer, FrameLayout.LayoutParams(-1, -1))
        applyInsets()
        root.requestApplyInsets()
        refreshHome()
        widgets.refresh()
    }

    fun refreshAll() {
        refreshHome()
        if (::drawer.isInitialized) drawer.rebuild()
    }

    fun openDrawer(focus: Boolean) = drawer.open(focus)

    // ---------- Data layout ----------
    private fun homeList(): MutableList<JSONObject> {
        val a = try { JSONArray(Prefs.homeItems) } catch (e: Exception) { JSONArray() }
        return MutableList(a.length()) { a.getJSONObject(it) }
    }

    private fun saveHome(l: List<JSONObject>) {
        val a = JSONArray(); l.forEach { a.put(it) }
        Prefs.homeItems = a.toString(); Prefs.dirty = false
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

    private fun fillDefaults() {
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

    // ---------- Render layar utama + dock ----------
    fun refreshHome() {
        homeGrid.removeAllViews()
        val w = (resources.displayMetrics.widthPixels - dpi(24)) / 4
        homeList().forEachIndexed { idx, o ->
            val v: View? = if (o.optString("t") == "folder") {
                FolderView(this, o, { showFolder(idx) }, {
                    GlassDialog.menu(this, o.optString("n", "Folder"), listOf(
                        item("Ganti nama") { renameFolder(idx) },
                        item("Hapus folder") { val l = homeList(); l.removeAt(idx); saveHome(l) }
                    ))
                })
            } else {
                AppRepo.find(o.optString("c"))?.let { app -> appView(app, 56, true, homeExtras(idx)) }
            }
            if (v != null) homeGrid.addView(v, GridLayout.LayoutParams().apply { width = w; height = ViewGroup.LayoutParams.WRAP_CONTENT })
        }
        dock.removeAllViews()
        dockList().forEachIndexed { i, k ->
            val app = AppRepo.find(k) ?: return@forEachIndexed
            dock.addView(appView(app, 52, false, dockExtras(i)), LinearLayout.LayoutParams(0, -2, 1f))
        }
        dock.visibility = if (dock.childCount == 0) View.GONE else View.VISIBLE
    }

    private fun appView(app: AppInfo, iconDp: Int, label: Boolean, extras: List<Item>): View {
        val v = AppIconView(this, app, false, iconDp, label && Prefs.showLabels)
        v.setOnClickListener { launch(app, v) }
        v.setOnLongClickListener { appMenu(app, extras); true }
        return v
    }

    private fun homeExtras(idx: Int): List<Item> = listOf(
        item("Pindah ke kiri") { moveHome(idx, -1) },
        item("Pindah ke kanan") { moveHome(idx, 1) },
        item("Jadikan folder") { makeFolder(idx) },
        item("Hapus dari layar utama") { val l = homeList(); l.removeAt(idx); saveHome(l) }
    )

    private fun dockExtras(idx: Int): List<Item> = listOf(
        item("Pindah ke kiri") { moveDock(idx, -1) },
        item("Pindah ke kanan") { moveDock(idx, 1) },
        item("Hapus dari dock") { val l = dockList(); l.removeAt(idx); saveDock(l) }
    )

    private fun moveHome(idx: Int, d: Int) {
        val l = homeList(); val n = idx + d
        if (n < 0 || n >= l.size) return
        val t = l[idx]; l[idx] = l[n]; l[n] = t; saveHome(l)
    }

    private fun moveDock(idx: Int, d: Int) {
        val l = dockList(); val n = idx + d
        if (n < 0 || n >= l.size) return
        val t = l[idx]; l[idx] = l[n]; l[n] = t; saveDock(l)
    }

    fun addToHome(app: AppInfo) {
        val l = homeList()
        if (l.any { it.optString("c") == app.key }) { Ui.toast(this, "Sudah ada di layar utama"); return }
        l.add(JSONObject().put("t", "app").put("c", app.key))
        saveHome(l); Ui.toast(this, "Ditambahkan ke layar utama")
    }

    fun addToDock(app: AppInfo) {
        val l = dockList()
        if (l.contains(app.key)) { Ui.toast(this, "Sudah ada di dock"); return }
        if (l.size >= 5) { Ui.toast(this, "Dock penuh (maks 5)"); return }
        l.add(app.key); saveDock(l)
    }

    private fun makeFolder(idx: Int) {
        val l = homeList(); val o = l[idx]
        if (o.optString("t") != "app") return
        l[idx] = JSONObject().put("t", "folder").put("n", "Folder").put("a", JSONArray().put(o.getString("c")))
        saveHome(l)
    }

    fun addToFolder(app: AppInfo) {
        val l = homeList()
        val folders = l.withIndex().filter { it.value.optString("t") == "folder" }
        if (folders.isEmpty()) { Ui.toast(this, "Belum ada folder. Buat dari ikon di layar utama."); return }
        GlassDialog.menu(this, "Pilih folder", folders.map { fv ->
            item(fv.value.optString("n", "Folder")) { fv.value.getJSONArray("a").put(app.key); saveHome(l) }
        })
    }

    private fun renameFolder(idx: Int) {
        val l = homeList(); val f = l.getOrNull(idx) ?: return
        GlassDialog.prompt(this, "Nama folder", f.optString("n", "Folder")) { n ->
            if (n.isNotEmpty()) { f.put("n", n); saveHome(l) }
        }
    }

    private fun removeFromFolder(idx: Int, key: String) {
        val l = homeList(); val f = l.getOrNull(idx) ?: return
        val old = f.getJSONArray("a"); val na = JSONArray()
        for (i in 0 until old.length()) if (old.getString(i) != key) na.put(old.getString(i))
        if (na.length() == 0) l.removeAt(idx) else f.put("a", na)
        saveHome(l)
    }

    private fun showFolder(idx: Int) {
        val f = homeList().getOrNull(idx) ?: return
        val keys = f.getJSONArray("a")
        lateinit var dlg: Dialog
        val grid = GridLayout(this).apply { columnCount = 4 }
        for (j in 0 until keys.length()) {
            val app = AppRepo.find(keys.getString(j)) ?: continue
            val v = AppIconView(this, app, false, 48)
            v.setOnClickListener { dlg.dismiss(); launch(app, v) }
            v.setOnLongClickListener {
                dlg.dismiss()
                appMenu(app, listOf(item("Keluarkan dari folder") { removeFromFolder(idx, app.key) }))
                true
            }
            grid.addView(v, GridLayout.LayoutParams().apply {
                width = 0; columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            })
        }
        val rename = TextView(this).apply {
            text = "Ganti nama folder"; setTextColor(Ui.accentLight(this@MainActivity)); textSize = 14f
            setPadding(0, dpi(12), 0, 0)
            setOnClickListener { dlg.dismiss(); renameFolder(idx) }
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(grid); addView(rename) }
        dlg = GlassDialog.make(this, f.optString("n", "Folder"), box)
    }

    // ---------- Aksi aplikasi ----------
    fun launch(app: AppInfo, v: View?) {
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
                item("Tambah ke folder…") { addToFolder(app) }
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
        if (pack.isEmpty()) { Ui.toast(this, "Pilih icon pack dulu di Pengaturan > Ikon"); return }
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

    private fun showHomeMenu() {
        GlassDialog.menu(this, "Senza Launcher", listOf(
            item("Pengaturan") { startActivity(Intent(this, SettingsActivity::class.java)) },
            item("Ganti wallpaper") {
                try { startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) } catch (e: Exception) { Ui.toast(this, "Tidak tersedia") }
            },
            item("Buka laci aplikasi") { openDrawer(false) }
        ))
    }

    // ---------- Gestur ----------
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!::drawer.isInitialized || drawer.isOpen) return super.dispatchTouchEvent(ev)
        scaleDetector.onTouchEvent(ev)
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x; downY = ev.y; downT = ev.eventTime
                multi = false; twoActive = false; pinchAcc = 1f
                downOnItem = Live.hit(ev.rawX, ev.rawY)
                handler.removeCallbacks(longPress)
                if (!downOnItem) handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong() + 100)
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
        if (twoLastY - twoStartY > dpi(100) && pinchAcc in 0.85f..1.15f) Actions.run(this, Prefs.gTwoFinger)
    }

    private fun singleUp(ev: MotionEvent, slop: Int) {
        val dx = ev.x - downX; val dy = ev.y - downY; val dt = ev.eventTime - downT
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
