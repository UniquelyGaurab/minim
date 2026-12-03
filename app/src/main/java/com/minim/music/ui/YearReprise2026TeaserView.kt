package com.minim.music.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.minim.music.R
import com.minim.music.data.stats.Reprise2026Clock
import kotlin.math.PI
import kotlin.math.sin

/**
 * Centered Minim-themed teaser card for "Your 2026 Reprised" inside Stats.
 * Eye-catching animated cover marquee + soft breathing rings behind a clean scrim (no 2x2 mosaic,
 * no Liquid Prism). Respects ValueAnimator.areAnimatorsEnabled() and API 28+.
 */
class YearReprise2026TeaserView(context: Context) : FrameLayout(context) {

    private val d = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * d).toInt()

    private val bold = font(R.font.poppins_bold, Typeface.DEFAULT_BOLD)
    private val semi = font(R.font.poppins_semibold, Typeface.DEFAULT_BOLD)
    private val regular = font(R.font.poppins_regular, Typeface.DEFAULT)

    private var pal: Pal = Pal.build(0, true)
    private var covers: List<Bitmap> = emptyList()
    private var driftPhase = 0f
    private var driftAnim: ValueAnimator? = null
    private var lastPhase: Reprise2026Clock.Phase? = null

    private val backdrop = object : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val tileFallback = Paint(Paint.ANTI_ALIAS_FLAG)
        private val clipPath = Path()
        private val rect = RectF()
        private val srcRect = Rect()

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            // Base Minim tone
            val base = ColorUtils.blendARGB(pal.bg, pal.fg, 0.12f) or 0xFF000000.toInt()
            canvas.drawColor(base)

            // Gently drifting tilted cover cards across the background
            val tileSize = 68f * d
            val gap = 14f * d
            val step = tileSize + gap
            val count = maxOf(6, (w / step).toInt() + 3)
            val offset = (driftPhase * step) % step

            canvas.save()
            canvas.rotate(-9f, w / 2f, h / 2f)
            for (row in 0..1) {
                val y = if (row == 0) h * 0.08f else h * 0.56f
                val dir = if (row == 0) -1f else 1f
                val rowOff = if (dir < 0f) -offset else offset - step
                for (i in -1 until count) {
                    val x = i * step + rowOff
                    rect.set(x, y, x + tileSize, y + tileSize)
                    val idx = ((i + row * 3) and 0x7fffffff)
                    val bmp = if (covers.isNotEmpty()) covers[idx % covers.size] else null
                    val save = canvas.save()
                    clipPath.reset()
                    clipPath.addRoundRect(rect, 12f * d, 12f * d, Path.Direction.CW)
                    canvas.clipPath(clipPath)
                    if (bmp != null) {
                        val side = minOf(bmp.width, bmp.height)
                        srcRect.set((bmp.width - side) / 2, (bmp.height - side) / 2, (bmp.width + side) / 2, (bmp.height + side) / 2)
                        tilePaint.alpha = if (lastPhase == Reprise2026Clock.Phase.DIVE_IN) 170 else 95
                        canvas.drawBitmap(bmp, srcRect, rect, tilePaint)
                    } else {
                        tileFallback.color = ColorUtils.setAlphaComponent(pal.fg, if ((i + row) % 2 == 0) 24 else 14)
                        canvas.drawRect(rect, tileFallback)
                    }
                    canvas.restoreToCount(save)
                }
            }
            canvas.restore()

            // Soft breathing concentric pulse ring
            val pulse = 0.5f + 0.5f * sin(driftPhase * 2f * PI.toFloat())
            ringPaint.strokeWidth = 1.5f * d
            ringPaint.color = ColorUtils.setAlphaComponent(pal.fg, (28 + 30 * pulse).toInt())
            canvas.drawCircle(w / 2f, h / 2f, minOf(w, h) * (0.42f + 0.06f * pulse), ringPaint)

            // Clean scrim so centered white/ink typography always reads sharply
            bgPaint.color = ColorUtils.setAlphaComponent(pal.bg, 185)
            canvas.drawRect(0f, 0f, w, h, bgPaint)
        }
    }

    private val badgePill = TextView(context)
    private val headlineView = TextView(context)
    private val countdownView = TextView(context)
    private val sublineView = TextView(context)
    private val diveBtn = TextView(context)

    var onDiveIn: (() -> Unit)? = null
    var onSnippetTap: (() -> Unit)? = null

    init {
        visibility = GONE
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(22f).toFloat())
            }
        }
        clipToOutline = true
        minimumHeight = dp(164f)

        addView(backdrop, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22f), dp(22f), dp(22f), dp(22f))
        }

        badgePill.apply {
            typeface = semi
            textSize = 10f
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(12f), dp(5f), dp(12f), dp(5f))
        }
        content.addView(badgePill, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        headlineView.apply {
            typeface = bold
            textSize = 20f
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.08f)
        }
        content.addView(headlineView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10f)
        })

        countdownView.apply {
            typeface = bold
            textSize = 20f
            gravity = Gravity.CENTER
            fontFeatureSettings = "tnum"
        }
        content.addView(countdownView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6f)
        })

        sublineView.apply {
            typeface = regular
            textSize = 12f
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.18f)
        }
        content.addView(sublineView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6f)
        })

        diveBtn.apply {
            text = "Dive in"
            typeface = semi
            textSize = 13f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(22f), dp(10f), dp(22f), dp(10f))
            visibility = GONE
            setOnClickListener { onDiveIn?.invoke() }
        }
        content.addView(diveBtn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(14f)
        })

        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        setOnClickListener {
            if (lastPhase == Reprise2026Clock.Phase.DIVE_IN) onDiveIn?.invoke()
            else onSnippetTap?.invoke()
        }
        applyPalette(pal)
    }

    fun applyPalette(p: Pal) {
        pal = p
        val fg = RecapInk.text(p.bg, p.fg)
        val muted = RecapInk.readable(p.bg, p.muted, fg)
        badgePill.setTextColor(fg)
        badgePill.background = GradientDrawable().apply {
            cornerRadius = 999f
            setColor(ColorUtils.setAlphaComponent(fg, 28))
            setStroke(dp(1f).coerceAtLeast(1), ColorUtils.setAlphaComponent(fg, 55))
        }
        headlineView.setTextColor(fg)
        countdownView.setTextColor(fg)
        sublineView.setTextColor(muted)
        diveBtn.setTextColor(p.bg)
        diveBtn.background = GradientDrawable().apply {
            cornerRadius = 999f
            setColor(fg)
        }
        backdrop.invalidate()
    }

    fun setCovers(bmps: List<Bitmap>) {
        covers = bmps
        backdrop.invalidate()
    }

    fun render(state: Reprise2026Clock.TeaserState) {
        if (state.phase == Reprise2026Clock.Phase.HIDDEN) {
            visibility = GONE
            stopDrift()
            lastPhase = state.phase
            return
        }
        visibility = VISIBLE
        lastPhase = state.phase
        startDrift()

        badgePill.text = state.badgeText
        headlineView.text = state.headline
        sublineView.text = state.subline
        countdownView.text = state.countdown
        countdownView.visibility = if (state.countdown.isEmpty()) GONE else VISIBLE
        diveBtn.visibility = if (state.phase == Reprise2026Clock.Phase.DIVE_IN) VISIBLE else GONE
        backdrop.invalidate()
    }

    private fun startDrift() {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        if (driftAnim?.isRunning == true) return
        driftAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 9_000L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = LinearInterpolator()
            addUpdateListener {
                driftPhase = it.animatedValue as Float
                backdrop.invalidate()
            }
            start()
        }
    }

    private fun stopDrift() {
        driftAnim?.cancel()
        driftAnim = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (visibility == VISIBLE) startDrift()
    }

    override fun onDetachedFromWindow() {
        stopDrift()
        super.onDetachedFromWindow()
    }

    private fun font(resId: Int, fallback: Typeface): Typeface =
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: fallback
}
