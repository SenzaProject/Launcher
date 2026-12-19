package com.senzaproject.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Rect
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/** Daftar view item (ikon app / folder) yang sedang tampil; dipakai untuk hit-test dan refresh badge. */
object Live {
    val items = HashSet<View>()

    fun refreshBadges() { for (v in items) if (v is AppIconView) v.invalidate() }

    fun hit(x: Float, y: Float): Boolean {
        val r = Rect()
        for (v in items) {
            if (v.isShown && v.getGlobalVisibleRect(r) && r.contains(x.toInt(), y.toInt())) return true
        }
        return false
    }
}

class AppIconView(
    ctx: Context,
    val app: AppInfo,
    horizontal: Boolean = false,
    iconDp: Int = 56,
    labelOn: Boolean = Prefs.showLabels
) : LinearLayout(ctx) {

    private val icon = ImageView(ctx)
    private val label = TextView(ctx)
    private val bp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }

    init {
        orientation = if (horizontal) HORIZONTAL else VERTICAL
        gravity = if (horizontal) Gravity.CENTER_VERTICAL else Gravity.CENTER
        val p = Ui.dpi(ctx, 6); setPadding(p, p, p, p)
        addView(icon, LayoutParams(Ui.dpi(ctx, iconDp), Ui.dpi(ctx, iconDp)))
        label.text = app.label
        Ui.styleLabel(label)
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        if (horizontal) {
            label.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            addView(label, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = Ui.dpi(ctx, 14) })
        } else if (labelOn) {
            label.gravity = Gravity.CENTER
            addView(label, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dpi(ctx, 4) })
        }
        Icons.load(ctx, app, icon)
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Live.items.add(this) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); Live.items.remove(this) }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        drawBadge(canvas)
    }

    private fun drawBadge(c: Canvas) {
        val n = NotifService.counts[app.pkg] ?: 0
        if (n <= 0 || Prefs.badgeStyle == "off") return
        val d = resources.displayMetrics.density
        val dot = Prefs.badgeStyle == "dot"
        val rr = if (dot) 5 * d else 9 * d
        val pad = 2 * d
        val cx = if (Prefs.badgePos == "tl") icon.left + rr - pad else icon.right - rr + pad
        val cy = if (Prefs.badgePos == "br") icon.bottom - rr + pad else icon.top + rr - pad
        bp.color = Prefs.badgeColor
        if (dot) {
            c.drawCircle(cx, cy, rr, bp)
        } else {
            val text = if (n > 99) "99+" else n.toString()
            tp.textSize = 10 * d
            val w = maxOf(2 * rr, tp.measureText(text) + 8 * d)
            c.drawRoundRect(RectF(cx - w / 2, cy - rr, cx + w / 2, cy + rr), rr, rr, bp)
            c.drawText(text, cx, cy - (tp.ascent() + tp.descent()) / 2, tp)
        }
    }
}

/** Grid mini n×n untuk pratinjau isi folder. */
class MiniGrid(ctx: Context, private val n: Int) : ViewGroup(ctx) {
    private fun metrics(w: Int, h: Int): IntArray {
        val m = minOf(w, h)
        val pad = (m * 0.09f).toInt()
        val cell = (m - 2 * pad) / n
        return intArrayOf(pad, cell, (cell * 0.82f).toInt(), (w - m) / 2, (h - m) / 2)
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec); val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        val ic = metrics(w, h)[2]
        for (i in 0 until childCount) getChildAt(i).measure(
            MeasureSpec.makeMeasureSpec(ic, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ic, MeasureSpec.EXACTLY)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val m = metrics(r - l, b - t)
        for (i in 0 until childCount) {
            val row = i / n; val col = i % n
            val left = m[3] + m[0] + col * m[1] + (m[1] - m[2]) / 2
            val top = m[4] + m[0] + row * m[1] + (m[1] - m[2]) / 2
            getChildAt(i).layout(left, top, left + m[2], top + m[2])
        }
    }
}

/** Folder: 1×1 (2×2 ikon mini) atau besar 2×2 sel (3×3 ikon mini) seperti XOS Launcher. */
class FolderView(
    ctx: Context,
    o: JSONObject,
    big: Boolean,
    onClick: () -> Unit,
    onLong: () -> Unit
) : LinearLayout(ctx) {
    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val p = Ui.dpi(ctx, 6); setPadding(p, p, p, p)
        val n = if (big) 3 else 2
        val grid = MiniGrid(ctx, n)
        val keys = o.optJSONArray("a") ?: JSONArray()
        var shown = 0
        for (j in 0 until keys.length()) {
            if (shown >= n * n) break
            val app = AppRepo.find(keys.getString(j)) ?: continue
            val iv = ImageView(ctx)
            grid.addView(iv)
            Icons.load(ctx, app, iv)
            shown++
        }
        val box = FrameLayout(ctx).apply { background = Ui.glass(ctx, if (big) 26f else 16f) }
        box.addView(grid, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        if (big) {
            addView(box, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        } else {
            val s = Ui.dpi(ctx, Prefs.iconSize)
            addView(box, LayoutParams(s, s))
        }
        if (Prefs.showLabels) {
            val l = TextView(ctx)
            l.text = o.optString("n", "Folder")
            Ui.styleLabel(l)
            l.maxLines = 1; l.gravity = Gravity.CENTER
            l.ellipsize = TextUtils.TruncateAt.END
            addView(l, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dpi(ctx, 4) })
        }
        setOnClickListener { onClick() }
        setOnLongClickListener { onLong(); true }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Live.items.add(this) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); Live.items.remove(this) }
}

/** Jam raksasa tembus pandang bergaya XOS: jam di atas, menit di bawah, tanggal kecil. */
class XClock(ctx: Context) : LinearLayout(ctx) {
    init {
        orientation = VERTICAL
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        val p = Ui.dpi(ctx, 10); setPadding(p, p, p, p)
        val col = Ui.labelColor(ctx)
        fun big(fmt: String) = TextClock(ctx).apply {
            format12Hour = fmt; format24Hour = fmt
            setTextColor(withAlpha(col, 150))
            textSize = 76f
            includeFontPadding = false
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setShadowLayer(14f, 0f, 4f, 0x33000000)
        }
        val h = if (Prefs.clock24) "HH" else "hh"
        addView(big(h))
        addView(big("mm"), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = -Ui.dpi(ctx, 16) })
        addView(TextClock(ctx).apply {
            format12Hour = "EEE, d MMM"; format24Hour = "EEE, d MMM"
            setTextColor(withAlpha(col, 210)); textSize = 12f
            typeface = Ui.typeface()
        })
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Live.items.add(this) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); Live.items.remove(this) }
}

/** Pembungkus widget Android / widget bawaan agar ikut hit-test (tahan lama di area kosong). */
class HostFrame(ctx: Context) : FrameLayout(ctx) {
    override fun onAttachedToWindow() { super.onAttachedToWindow(); Live.items.add(this) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); Live.items.remove(this) }
}
