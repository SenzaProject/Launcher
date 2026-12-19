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
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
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
        gravity = if (horizontal) Gravity.CENTER_VERTICAL else Gravity.CENTER_HORIZONTAL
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

class FolderView(
    ctx: Context,
    o: JSONObject,
    onClick: () -> Unit,
    onLong: () -> Unit
) : LinearLayout(ctx) {
    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        val p = Ui.dpi(ctx, 6); setPadding(p, p, p, p)
        val size = Ui.dpi(ctx, 56)
        val box = GridLayout(ctx).apply {
            columnCount = 2; rowCount = 2
            background = Ui.glass(ctx, 16f)
            val q = Ui.dpi(ctx, 4); setPadding(q, q, q, q)
        }
        val keys = o.optJSONArray("a") ?: JSONArray()
        var n = 0
        for (j in 0 until keys.length()) {
            if (n >= 4) break
            val app = AppRepo.find(keys.getString(j)) ?: continue
            val iv = ImageView(ctx)
            box.addView(iv, GridLayout.LayoutParams().apply {
                width = Ui.dpi(ctx, 22); height = Ui.dpi(ctx, 22)
                setMargins(Ui.dpi(ctx, 2), Ui.dpi(ctx, 2), Ui.dpi(ctx, 2), Ui.dpi(ctx, 2))
            })
            Icons.load(ctx, app, iv)
            n++
        }
        addView(box, LayoutParams(size, size))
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
