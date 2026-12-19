package com.senzaproject.launcher

import android.Manifest
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.provider.ContactsContract
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Laci aplikasi: A-Z atau kategori, grid atau list, sidebar huruf, pencarian app/kontak/web. */
class DrawerView(private val act: MainActivity) : FrameLayout(act) {
    var isOpen = false
    private val col = LinearLayout(act)
    private val search = EditText(act)
    private val scroll = ScrollView(act)
    private val content = LinearLayout(act)
    private val sidebar = LinearLayout(act)
    private val chipMode = TextView(act)
    private val chipView = TextView(act)
    private val headers = LinkedHashMap<String, View>()
    private var suppress = false
    private var downY0 = 0f
    private var downScroll = 0

    private fun dpi(v: Int) = Ui.dpi(act, v)

    init {
        background = Ui.drawerBg(act)
        isClickable = true   // jangan teruskan sentuhan ke layar utama di belakang
        col.orientation = LinearLayout.VERTICAL

        val bar = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        search.apply {
            hint = "Cari aplikasi, kontak, web"
            setHintTextColor(0x99FFFFFF.toInt()); setTextColor(Color.WHITE); textSize = 15f
            setSingleLine(); imeOptions = EditorInfo.IME_ACTION_SEARCH
            background = Ui.glass(act, 26f, true)
            setPadding(dpi(16), 0, dpi(16), 0)
        }
        bar.addView(search, LinearLayout.LayoutParams(0, dpi(48), 1f))
        for (c in listOf(chipMode, chipView)) {
            c.setTextColor(Ui.accentLight(act)); c.textSize = 12f; c.gravity = Gravity.CENTER
            c.typeface = Typeface.DEFAULT_BOLD
            c.background = Ui.glass(act, 20f)
            c.setPadding(dpi(12), 0, dpi(12), 0)
            bar.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dpi(40)).apply { leftMargin = dpi(6) })
        }
        chipMode.setOnClickListener {
            Prefs.drawerMode = if (Prefs.drawerMode == "az") "category" else "az"; Prefs.dirty = false; updateChips(); rebuild()
        }
        chipView.setOnClickListener {
            Prefs.drawerView = if (Prefs.drawerView == "grid") "list" else "grid"; Prefs.dirty = false; updateChips(); rebuild()
        }
        col.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dpi(12), dpi(8), dpi(12), dpi(8))
        })

        content.orientation = LinearLayout.VERTICAL
        scroll.addView(content)
        scroll.isVerticalScrollBarEnabled = false
        val holder = FrameLayout(act)
        holder.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        sidebar.orientation = LinearLayout.VERTICAL
        holder.addView(sidebar, LayoutParams(dpi(26), LayoutParams.MATCH_PARENT, Gravity.END).apply {
            topMargin = dpi(16); bottomMargin = dpi(16)
        })
        col.addView(holder, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(col, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { if (!suppress) rebuild() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        search.setOnEditorActionListener { _, _, _ ->
            val q = search.text.toString().trim()
            if (q.isNotEmpty()) {
                val m = filtered(q)
                if (m.size == 1) { close(); act.launch(m[0], null) } else webSearch(q)
            }
            true
        }
        sidebar.setOnTouchListener { v, e ->
            val n = sidebar.childCount
            if (n > 0 && v.height > 0) {
                val idx = (e.y / v.height * n).toInt().coerceIn(0, n - 1)
                val l = (sidebar.getChildAt(idx) as TextView).text.toString()
                headers[l]?.let { scroll.scrollTo(0, it.top) }
            }
            true
        }
        updateChips()
    }

    fun setInsets(top: Int, bottom: Int) { col.setPadding(0, top, 0, bottom) }

    private fun updateChips() {
        chipMode.text = if (Prefs.drawerMode == "az") "A-Z" else "Kategori"
        chipView.text = if (Prefs.drawerView == "grid") "Grid" else "List"
    }

    private fun filtered(q: String) = AppRepo.visible().filter { it.label.contains(q, true) }

    fun rebuild() {
        content.removeAllViews(); headers.clear()
        val q = search.text.toString().trim()
        val letters = ArrayList<String>()
        if (q.isNotEmpty()) {
            val m = filtered(q)
            if (m.isNotEmpty()) addSection("Aplikasi", m)
            val cs = contacts(q)
            if (cs.isNotEmpty()) {
                addHeader("Kontak")
                for (c in cs) content.addView(textRow(c.first) {
                    close(); act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.second)))
                })
            }
            addHeader("Web")
            content.addView(textRow("Cari \"$q\" di ${providerName()}") { webSearch(q) })
        } else if (Prefs.drawerMode == "category") {
            addFrequent()
            val g = AppRepo.visible().groupBy { it.category }
            val order = AppRepo.categoryOrder.filter { g.containsKey(it) } + g.keys.filter { it !in AppRepo.categoryOrder }.sorted()
            for (c in order) addSection(c, g[c] ?: emptyList())
        } else {
            addFrequent()
            val g = AppRepo.visible().groupBy { a ->
                val ch = a.label.trim().firstOrNull()?.uppercaseChar()
                if (ch != null && ch.isLetter()) ch.toString() else "#"
            }
            for (k in g.keys.sorted()) { letters.add(k); addSection(k, g[k] ?: emptyList()) }
        }
        sidebar.removeAllViews()
        if (Prefs.sidebar && q.isEmpty() && Prefs.drawerMode == "az" && letters.isNotEmpty()) {
            sidebar.visibility = VISIBLE
            for (l in letters) sidebar.addView(TextView(act).apply {
                text = l; setTextColor(Ui.accentLight(act)); textSize = 10f; gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        } else sidebar.visibility = GONE
    }

    private fun addFrequent() {
        if (!Prefs.frequent) return
        val hidden = AppRepo.hidden()
        val top = Home.top(8).filter { it !in hidden }.mapNotNull { AppRepo.find(it) }.take(4)
        if (top.isNotEmpty()) addSection("Sering digunakan", top)
    }

    private fun addHeader(t: String) {
        val h = TextView(act).apply {
            text = t; setTextColor(Ui.accentLight(act)); textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpi(14), dpi(14), 0, dpi(4))
        }
        content.addView(h); headers[t] = h
    }

    private fun addSection(title: String, apps: List<AppInfo>) {
        addHeader(title)
        if (Prefs.drawerView == "list") {
            for (a in apps) {
                val v = AppIconView(act, a, true, 40, true)
                act.bindDrawerApp(v, a)
                content.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    leftMargin = dpi(8); rightMargin = dpi(28)
                })
            }
        } else {
            val grid = GridLayout(act).apply { columnCount = 4 }
            for (a in apps) {
                val v = AppIconView(act, a, false, 54)
                act.bindDrawerApp(v, a)
                grid.addView(v, GridLayout.LayoutParams().apply {
                    width = 0; columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                })
            }
            content.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dpi(6); rightMargin = dpi(28)
            })
        }
    }

    private fun textRow(t: String, onClick: () -> Unit): View = TextView(act).apply {
        text = t; setTextColor(Color.WHITE); textSize = 16f
        setPadding(dpi(18), dpi(12), dpi(18), dpi(12))
        setOnClickListener { onClick() }
    }

    private fun providerName() = when (Prefs.searchProvider) {
        "ddg" -> "DuckDuckGo"; "bing" -> "Bing"; "brave" -> "Brave"; else -> "Google"
    }

    private fun webSearch(q: String) {
        val base = when (Prefs.searchProvider) {
            "ddg" -> "https://duckduckgo.com/?q="
            "bing" -> "https://www.bing.com/search?q="
            "brave" -> "https://search.brave.com/search?q="
            else -> "https://www.google.com/search?q="
        }
        close()
        try { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(base + Uri.encode(q)))) } catch (e: Exception) { Ui.toast(act, "Tidak ada browser") }
    }

    private fun contacts(q: String): List<Pair<String, String>> {
        if (!Prefs.searchContacts) return emptyList()
        if (act.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val out = ArrayList<Pair<String, String>>()
        try {
            val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(q))
            act.contentResolver.query(
                uri,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                null, null, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
            )?.use { c ->
                var n = 0
                while (c.moveToNext() && n < 8) {
                    out.add(c.getString(2) to ContactsContract.Contacts.getLookupUri(c.getLong(0), c.getString(1)).toString())
                    n++
                }
            }
        } catch (e: Exception) { }
        return out
    }

    // ---------- Buka / tutup dengan animasi dan blur ----------
    fun open(focusSearch: Boolean) {
        if (isOpen) return
        isOpen = true
        act.setHomeHidden(true)
        suppress = true; search.setText(""); suppress = false
        updateChips(); rebuild()
        scroll.scrollTo(0, 0)
        visibility = VISIBLE
        val h = (if (height > 0) height else resources.displayMetrics.heightPixels).toFloat()
        translationY = h; alpha = 0.6f
        animate().translationY(0f).alpha(1f).setDuration(Ui.dur()).setInterpolator(Ui.interp()).start()
        animateBlur(0, Ui.blurPx(act))
        if (focusSearch) {
            search.requestFocus()
            (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(search, 0)
        }
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        act.setHomeHidden(false)
        (act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0)
        search.clearFocus()
        val h = (if (height > 0) height else resources.displayMetrics.heightPixels).toFloat()
        animate().translationY(h).alpha(0.6f).setDuration(Ui.dur()).setInterpolator(Ui.interp())
            .withEndAction { if (!isOpen) visibility = GONE }.start()
        animateBlur(Ui.blurPx(act), 0)
    }

    private fun animateBlur(from: Int, to: Int) {
        if (from == to) { Ui.blurWindow(act.window, to); return }
        ValueAnimator.ofInt(from, to).apply {
            duration = Ui.dur()
            addUpdateListener { Ui.blurWindow(act.window, (it.animatedValue as Int).coerceAtLeast(0)) }
            start()
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) { downY0 = ev.y; downScroll = scroll.scrollY }
        else if (ev.actionMasked == MotionEvent.ACTION_UP && isOpen && downScroll == 0 && scroll.scrollY == 0 &&
            ev.y - downY0 > dpi(140)) close()
        return super.dispatchTouchEvent(ev)
    }
}
