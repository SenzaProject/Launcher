package com.senzaproject.launcher

import android.animation.TimeInterpolator
import android.app.Activity
import android.app.Dialog
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.BounceInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

typealias Item = Pair<String, () -> Unit>

fun item(label: String, f: () -> Unit): Item = Pair(label, f)

fun mix(a: Int, b: Int, t: Float): Int {
    val r = (Color.red(a) * (1 - t) + Color.red(b) * t).toInt()
    val g = (Color.green(a) * (1 - t) + Color.green(b) * t).toInt()
    val bl = (Color.blue(a) * (1 - t) + Color.blue(b) * t).toInt()
    return Color.rgb(r, g, bl)
}

fun withAlpha(c: Int, a: Int): Int = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

object Ui {
    fun dp(ctx: Context, v: Float): Float = v * ctx.resources.displayMetrics.density
    fun dpi(ctx: Context, v: Int): Int = dp(ctx, v.toFloat()).toInt()
    fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

    // ---------- Warna dinamis ----------
    fun accent(ctx: Context): Int = when (Prefs.colorMode) {
        "manual" -> Prefs.manualColor
        "system" -> if (Build.VERSION.SDK_INT >= 31) ctx.getColor(android.R.color.system_accent1_500) else wallpaperColor(ctx)
        else -> wallpaperColor(ctx)
    }

    fun accentLight(ctx: Context): Int = mix(accent(ctx), Color.WHITE, 0.45f)

    private fun wallpaperColor(ctx: Context): Int {
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                val wm = ctx.getSystemService(WallpaperManager::class.java)
                val c = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                if (c != null) return c.primaryColor.toArgb()
            }
        } catch (e: Exception) { }
        return 0xFF7C6CFF.toInt()
    }

    // ---------- Tema (terang/gelap) ----------
    fun isDark(ctx: Context): Boolean = when (Prefs.theme) {
        "dark" -> true
        "light" -> false
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
    fun bgColor(ctx: Context): Int = if (isDark(ctx)) 0xFF0E0E12.toInt() else 0xFFF2F3F7.toInt()
    fun cardColor(ctx: Context): Int = if (isDark(ctx)) 0xFF1C1C22.toInt() else Color.WHITE
    fun textColor(ctx: Context): Int = if (isDark(ctx)) Color.WHITE else 0xFF111111.toInt()
    fun subColor(ctx: Context): Int = if (isDark(ctx)) 0x99FFFFFF.toInt() else 0x99000000.toInt()

    /** Warna teks label di layar utama: otomatis mengikuti terang/gelapnya wallpaper. */
    fun labelColor(ctx: Context): Int = when (Prefs.textColor) {
        "white" -> Color.WHITE
        "black" -> Color.BLACK
        else -> if (wallpaperIsLight(ctx)) Color.BLACK else Color.WHITE
    }

    private fun wallpaperIsLight(ctx: Context): Boolean {
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                val c = ctx.getSystemService(WallpaperManager::class.java).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                if (c != null) {
                    if (Build.VERSION.SDK_INT >= 31) {
                        return (c.colorHints and android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
                    }
                    return Color.luminance(c.primaryColor.toArgb()) > 0.6f
                }
            }
        } catch (e: Exception) { }
        return false
    }

    // ---------- Kaca / Liquid Glass ----------
    private fun tint(ctx: Context): Int = mix(0xFF101018.toInt(), accent(ctx), 0.30f)

    fun glass(ctx: Context, radiusDp: Float, strong: Boolean = false): Drawable {
        val r = dp(ctx, radiusDp)
        val t = tint(ctx)
        if (!Prefs.glass) {
            return GradientDrawable().apply {
                setColor(withAlpha(t, 240)); cornerRadius = r
                setStroke(dpi(ctx, 1), withAlpha(Color.WHITE, 40))
            }
        }
        var a = (Prefs.glassAlpha * 2.55f).toInt()
        if (strong) a = a.coerceAtLeast(200)
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(withAlpha(mix(t, Color.WHITE, if (Prefs.sparkle) 0.18f else 0.10f), a), withAlpha(t, (a * 0.7f).toInt()))
        ).apply {
            cornerRadius = r
            setStroke(dpi(ctx, 1), withAlpha(Color.WHITE, if (Prefs.sparkle) 150 else 90))
        }
    }

    fun drawerBg(ctx: Context): Drawable {
        val base = mix(0xFF0B0B12.toInt(), accent(ctx), 0.15f)
        val a = if (Prefs.glass) (215 + Prefs.glassAlpha / 8).coerceAtMost(235) else 250
        return ColorDrawable(withAlpha(base, a))
    }

    fun blurWindow(w: Window, radiusPx: Int) {
        if (Build.VERSION.SDK_INT >= 31) {
            try { w.setBackgroundBlurRadius(radiusPx) } catch (e: Throwable) { }
        }
    }

    fun blurPx(ctx: Context): Int = if (Prefs.glass) dpi(ctx, Prefs.glassBlur) else 0

    // ---------- Teks ----------
    fun typeface(): Typeface = Typeface.create(Prefs.font, Typeface.NORMAL)

    fun styleLabel(tv: TextView) {
        tv.typeface = typeface()
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, Prefs.labelSize.toFloat())
        val lc = labelColor(tv.context)
        tv.setTextColor(lc)
        if (Prefs.labelShadow && lc == Color.WHITE) tv.setShadowLayer(6f, 0f, 2f, 0x99000000.toInt()) else tv.setShadowLayer(0f, 0f, 0f, 0)
    }

    // ---------- Animasi ----------
    fun interp(): TimeInterpolator = when (Prefs.animPreset) {
        "spring" -> OvershootInterpolator(1.1f)
        "fast" -> AccelerateDecelerateInterpolator()
        "smooth" -> PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
        "bounce" -> BounceInterpolator()
        else -> PathInterpolator(0.4f, 0f, 0.2f, 1f)
    }

    fun dur(): Long =
        if (Prefs.animPreset == "fast") (Prefs.animDuration * 0.6f).toLong() else Prefs.animDuration.toLong()
}

/** Dialog kaca dengan blur di belakang (Android 12+) dan animasi sesuai preset pengguna. */
object GlassDialog {
    fun make(a: Activity, title: String?, content: View, widthFrac: Float = 0.86f): Dialog {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dpi(a, 18); setPadding(p, p, p, p)
            background = Ui.glass(a, 28f, true)
        }
        if (title != null) {
            box.addView(TextView(a).apply {
                text = title; setTextColor(Color.WHITE); textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, Ui.dpi(a, 10))
            })
        }
        box.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        d.setContentView(box)
        d.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val lp = w.attributes
            lp.width = (a.resources.displayMetrics.widthPixels * widthFrac).toInt()
            lp.dimAmount = 0.4f
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            if (Prefs.glass && Build.VERSION.SDK_INT >= 31) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                lp.blurBehindRadius = Ui.dpi(a, Prefs.glassBlur)
            }
            w.attributes = lp
        }
        box.alpha = 0f; box.scaleX = 0.92f; box.scaleY = 0.92f
        box.post {
            box.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(Ui.dur()).setInterpolator(Ui.interp()).start()
        }
        d.show()
        return d
    }

    fun menu(a: Activity, title: String?, items: List<Item>) {
        lateinit var dlg: Dialog
        val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        for (entry in items) {
            list.addView(TextView(a).apply {
                text = entry.first; setTextColor(Color.WHITE); textSize = 16f
                val p = Ui.dpi(a, 12); setPadding(Ui.dpi(a, 4), p, Ui.dpi(a, 4), p)
                setOnClickListener { dlg.dismiss(); entry.second() }
            })
        }
        dlg = make(a, title, ScrollView(a).apply { addView(list) })
    }

    fun prompt(a: Activity, title: String, initial: String, hint: String = "", onOk: (String) -> Unit) {
        lateinit var dlg: Dialog
        val et = EditText(a).apply {
            setText(initial); setTextColor(Color.WHITE)
            setHintTextColor(0x88FFFFFF.toInt()); this.hint = hint; setSingleLine()
        }
        val ok = TextView(a).apply {
            text = "Simpan"; setTextColor(Ui.accentLight(a)); textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = android.view.Gravity.END
            setPadding(0, Ui.dpi(a, 14), Ui.dpi(a, 4), Ui.dpi(a, 4))
            setOnClickListener { dlg.dismiss(); onOk(et.text.toString().trim()) }
        }
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(et); addView(ok) }
        dlg = make(a, title, box)
    }
}


/** Lembar dari bawah (bottom sheet) bergaya Transsion: kartu berujung bulat, mengikuti tema. */
object BottomSheet {
    fun show(a: Activity, content: View): Dialog {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val r = Ui.dp(a, 26f)
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dpi(a, 16)
            setPadding(p, Ui.dpi(a, 10), p, p + Ui.dpi(a, 10))
            background = GradientDrawable().apply {
                setColor(Ui.cardColor(a)); cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
        }
        box.addView(View(a).apply {
            background = GradientDrawable().apply { setColor(0x55888888); cornerRadius = Ui.dp(a, 2f) }
        }, LinearLayout.LayoutParams(Ui.dpi(a, 36), Ui.dpi(a, 4)).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL; bottomMargin = Ui.dpi(a, 12)
        })
        box.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        d.setContentView(box)
        d.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            w.setGravity(android.view.Gravity.BOTTOM)
            val lp = w.attributes
            lp.dimAmount = 0.35f
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.attributes = lp
        }
        box.translationY = a.resources.displayMetrics.heightPixels.toFloat()
        box.post { box.animate().translationY(0f).setDuration(Ui.dur()).setInterpolator(Ui.interp()).start() }
        d.show()
        return d
    }
}
