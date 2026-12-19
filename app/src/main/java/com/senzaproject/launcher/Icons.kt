package com.senzaproject.launcher

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.Executors

/** Icon pack engine: membaca appfilter.xml (standar ADW/Nova/Apex), override per aplikasi, cache bitmap. */
object Icons {
    private val cache = LruCache<String, Bitmap>(500)
    private val exec = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())
    private var packPkg = ""
    private var map: Map<String, String> = emptyMap()
    private var overrides = JSONObject()
    @Volatile private var version = 0

    fun reload(ctx: Context) {
        cache.evictAll(); version++
        overrides = try { JSONObject(Prefs.iconOverrides) } catch (e: Exception) { JSONObject() }
        packPkg = Prefs.iconPack
        map = emptyMap()
        if (packPkg.isNotEmpty()) {
            try { map = parseFilter(ctx, packPkg) } catch (e: Exception) { packPkg = "" }
        }
    }

    fun packs(ctx: Context): List<Pair<String, String>> {
        val pm = ctx.packageManager
        val actions = listOf(
            "org.adw.launcher.THEMES", "com.novalauncher.THEME",
            "com.gau.go.launcherex.theme", "com.anddoes.launcher.THEME"
        )
        val seen = LinkedHashMap<String, String>()
        for (a in actions) for (ri in pm.queryIntentActivities(Intent(a), 0)) {
            seen[ri.activityInfo.packageName] = ri.loadLabel(pm).toString()
        }
        return seen.map { it.key to it.value }
    }

    fun packNames(ctx: Context, pkg: String): List<String> =
        try { parseFilter(ctx, pkg).values.distinct().sorted() } catch (e: Exception) { emptyList() }

    fun packDrawable(ctx: Context, pkg: String, name: String): Drawable? = try {
        val res: Resources = ctx.packageManager.getResourcesForApplication(pkg)
        val id = res.getIdentifier(name, "drawable", pkg)
        if (id == 0) null else res.getDrawable(id, null)
    } catch (e: Exception) { null }

    fun setOverride(ctx: Context, key: String, value: String?) {
        if (value == null) overrides.remove(key) else overrides.put(key, value)
        Prefs.iconOverrides = overrides.toString()
        Prefs.dirty = false
        cache.evictAll(); version++
    }

    fun bitmap(ctx: Context, app: AppInfo): Bitmap {
        val key = app.key + "#" + version
        cache.get(key)?.let { return it }
        var d: Drawable? = null
        val ov = overrides.optString(app.key, "")
        if (ov.isNotEmpty()) d = packDrawable(ctx, ov.substringBefore('/'), ov.substringAfter('/'))
        if (d == null && packPkg.isNotEmpty()) {
            map[app.key]?.let { d = packDrawable(ctx, packPkg, it) }
        }
        if (d == null) {
            d = try { ctx.packageManager.getActivityIcon(app.component) }
            catch (e: Exception) { ctx.packageManager.defaultActivityIcon }
        }
        val bmp = shaped(d!!, 192, Prefs.iconShape)
        cache.put(key, bmp)
        return bmp
    }

    fun load(ctx: Context, app: AppInfo, view: ImageView) {
        view.tag = app.key
        val c = cache.get(app.key + "#" + version)
        if (c != null) { view.setImageBitmap(c); return }
        view.setImageDrawable(null)
        exec.execute {
            val b = bitmap(ctx, app)
            main.post { if (view.tag == app.key) view.setImageBitmap(b) }
        }
    }

    /** Pratinjau ikon bawaan aplikasi dengan bentuk tertentu (untuk sheet Gaya Ikon). */
    fun preview(ctx: Context, app: AppInfo, shape: String): Bitmap {
        val d = try { ctx.packageManager.getActivityIcon(app.component) } catch (e: Exception) { ctx.packageManager.defaultActivityIcon }
        return shaped(d, 144, shape)
    }

    private fun shaped(d: Drawable, size: Int, shape: String): Bitmap {
        if (shape == "orig") return toBitmap(d, size)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val s = size.toFloat()
        val path = Path()
        when (shape) {
            "circle" -> path.addCircle(s / 2, s / 2, s / 2, Path.Direction.CW)
            "squircle" -> path.addRoundRect(RectF(0f, 0f, s, s), s * 0.36f, s * 0.36f, Path.Direction.CW)
            else -> path.addRoundRect(RectF(0f, 0f, s, s), s * 0.2f, s * 0.2f, Path.Direction.CW)
        }
        c.clipPath(path)
        if (Build.VERSION.SDK_INT >= 26 && d is AdaptiveIconDrawable) {
            val o = (s * 0.25f).toInt(); val e = (s * 1.25f).toInt()
            d.background?.let { it.setBounds(-o, -o, e, e); it.draw(c) }
            d.foreground?.let { it.setBounds(-o, -o, e, e); it.draw(c) }
        } else {
            c.drawColor(0xFFF4F4F6.toInt())
            val inset = (s * 0.14f).toInt()
            d.setBounds(inset, inset, size - inset, size - inset)
            d.draw(c)
        }
        return out
    }

    private fun toBitmap(d: Drawable, size: Int): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        d.setBounds(0, 0, size, size)
        d.draw(c)
        return b
    }

    private fun parseFilter(ctx: Context, pkg: String): Map<String, String> {
        val res = ctx.packageManager.getResourcesForApplication(pkg)
        val out = HashMap<String, String>()
        var parser: XmlPullParser? = null
        val id = res.getIdentifier("appfilter", "xml", pkg)
        if (id != 0) {
            parser = res.getXml(id)
        } else {
            try {
                val ins = ctx.createPackageContext(pkg, 0).assets.open("appfilter.xml")
                parser = XmlPullParserFactory.newInstance().newPullParser().apply { setInput(ins, null) }
            } catch (e: Exception) { }
        }
        if (parser == null) return out
        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && parser.name == "item") {
                val comp = parser.getAttributeValue(null, "component")
                val dr = parser.getAttributeValue(null, "drawable")
                if (comp != null && dr != null) {
                    val cn = android.content.ComponentName.unflattenFromString(
                        comp.removePrefix("ComponentInfo{").removeSuffix("}")
                    )
                    if (cn != null) out[cn.flattenToString()] = dr
                }
            }
            ev = parser.next()
        }
        return out
    }
}
