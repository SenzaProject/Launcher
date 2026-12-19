package com.senzaproject.launcher

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Satu halaman layar utama: menempatkan anak-anak di sel grid (atau sarang lebah) sesuai Placement. */
class PageGrid(ctx: Context) : ViewGroup(ctx) {
    private var pls: List<Placement> = emptyList()

    fun setItems(views: List<View>, placements: List<Placement>) {
        removeAllViews()
        pls = placements
        for (v in views) addView(v)
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec); val h = MeasureSpec.getSize(hSpec)
        setMeasuredDimension(w, h)
        val cw = w / Home.cols().toFloat(); val ch = h / Home.rows().toFloat()
        for (i in 0 until childCount) {
            val p = pls[i]
            getChildAt(i).measure(
                MeasureSpec.makeMeasureSpec((cw * p.sx).toInt(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((ch * p.sy).toInt(), MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val cw = (r - l) / Home.cols().toFloat(); val ch = (b - t) / Home.rows().toFloat()
        val honey = Home.honey()
        for (i in 0 until childCount) {
            val p = pls[i]; val v = getChildAt(i)
            val left = (p.col * cw + (if (honey && p.row % 2 == 1) cw / 2 else 0f)).toInt()
            val top = (p.row * ch).toInt()
            v.layout(left, top, left + v.measuredWidth, top + v.measuredHeight)
        }
    }
}

/** Pager horizontal dengan efek balik halaman: geser, kubus, kartu, zoom. */
class PagerView(ctx: Context) : FrameLayout(ctx) {
    var pos = 0f
        private set
    var onScroll: ((Float) -> Unit)? = null
    var onPageChanged: ((Int) -> Unit)? = null
    var swipeEnabled = true

    private var animator: ValueAnimator? = null
    private var vt: VelocityTracker? = null
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var startPos = 0f
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    fun count(): Int = childCount
    fun page(): Int = Math.round(pos).coerceIn(0, max(0, childCount - 1))

    fun setPages(pages: List<View>, current: Int) {
        animator?.cancel()
        removeAllViews()
        for (p in pages) addView(p, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        pos = current.coerceIn(0, max(0, childCount - 1)).toFloat()
        applyTransforms()
    }

    fun goTo(i: Int, animate: Boolean = true) {
        val t = i.coerceIn(0, max(0, childCount - 1)).toFloat()
        animator?.cancel()
        if (!animate || width == 0) { pos = t; applyTransforms(); onPageChanged?.invoke(page()); return }
        animator = ValueAnimator.ofFloat(pos, t).apply {
            duration = Ui.dur(); interpolator = Ui.interp()
            addUpdateListener { pos = it.animatedValue as Float; applyTransforms() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { onPageChanged?.invoke(page()) }
            })
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); applyTransforms() }

    private fun applyTransforms() {
        for (i in 0 until childCount) transform(getChildAt(i), i - pos)
        onScroll?.invoke(pos)
    }

    private fun transform(v: View, d: Float) {
        val w = width.toFloat()
        v.visibility = if (abs(d) >= 1.01f) View.INVISIBLE else View.VISIBLE
        v.pivotX = w / 2; v.pivotY = height / 2f
        v.rotationY = 0f; v.scaleX = 1f; v.scaleY = 1f; v.alpha = 1f
        v.translationX = d * w; v.translationZ = 0f
        when (Prefs.pageEffect) {
            "cube" -> {
                v.pivotX = if (d < 0f) w else 0f
                v.rotationY = 90f * d
            }
            "card" -> {
                if (d > 0f) {
                    val k = min(d, 1f)
                    v.translationX = 0f; v.scaleX = 0.9f + 0.1f * (1 - k); v.scaleY = v.scaleX; v.alpha = 1f - 0.6f * k
                } else v.translationZ = 1f
            }
            "zoom" -> {
                val k = min(abs(d), 1f)
                v.scaleX = 1f - 0.2f * k; v.scaleY = v.scaleX; v.alpha = 1f - 0.5f * k
            }
        }
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (!swipeEnabled) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; startPos = pos; animator?.cancel(); dragging = false }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(e.x - downX) > slop && abs(e.x - downX) > abs(e.y - downY) * 1.2f) {
                    dragging = true
                    vt = VelocityTracker.obtain()
                    startPos = pos; downX = e.x
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
        }
        return false
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) return swipeEnabled
        if (!dragging) return false
        vt?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                pos = (startPos - (e.x - downX) / max(1, width)).coerceIn(-0.2f, (childCount - 1) + 0.2f)
                applyTransforms()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                vt?.computeCurrentVelocity(1000)
                val vx = vt?.xVelocity ?: 0f
                vt?.recycle(); vt = null
                val target = when {
                    vx < -800f -> floor(pos).toInt() + 1
                    vx > 800f -> ceil(pos).toInt() - 1
                    else -> Math.round(pos)
                }
                goTo(target)
            }
        }
        return true
    }
}

/** Titik indikator halaman. */
class Dots(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var n = 1
        set(v) { if (v != field) { field = v; requestLayout(); invalidate() } }
    var pos = 0f
        set(v) { field = v; invalidate() }

    override fun onMeasure(w: Int, h: Int) {
        val d = resources.displayMetrics.density
        setMeasuredDimension((n * 12 * d).toInt(), (14 * d).toInt())
    }

    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density
        val sp = 12 * d
        var x = (width - n * sp) / 2 + sp / 2
        for (i in 0 until n) {
            val a = 1f - min(1f, abs(i - pos))
            p.color = Color.argb((90 + 165 * a).toInt(), 255, 255, 255)
            c.drawCircle(x, height / 2f, (3f + a) * d, p)
            x += sp
        }
    }
}
