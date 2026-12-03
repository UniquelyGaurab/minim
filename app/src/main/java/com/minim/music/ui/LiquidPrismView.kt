package com.minim.music.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.minim.music.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight, low-end-friendly Liquid Prism ribbon backdrop for Your 2026 Reprised.
 * Zero per-frame allocations inside [onDraw]: reuses 3 pre-allocated Paths and Paints.
 */
class LiquidPrismView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Mood(val bg: Int, val a: Int, val b: Int, val c: Int) {
        AWAKENING(0xFF0B0A12.toInt(), 0xFF8B5CF6.toInt(), 0xFF22D3EE.toInt(), 0xFF6366F1.toInt()),
        HEAT(0xFF140915.toInt(), 0xFFFF5E7E.toInt(), 0xFFFFB84D.toInt(), 0xFFD946EF.toInt()),
        FLOW(0xFF071316.toInt(), 0xFF34D399.toInt(), 0xFF38BDF8.toInt(), 0xFF818CF8.toInt()),
        FINALE(0xFF0B0A14.toInt(), 0xFFFF5E7E.toInt(), 0xFF8B5CF6.toInt(), 0xFF22D3EE.toInt())
    }

    private var mood = Mood.AWAKENING
    private var phase = 0f
    private var intensity = 1f
    private var paused = false

    private val path1 = Path()
    private val path2 = Path()
    private val path3 = Path()

    private val ribbonPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ribbonPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ribbonPaint3 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private var anim: ValueAnimator? = null
    private var lastW = 0
    private var lastH = 0

    fun setMood(m: Mood, intensityScale: Float = 1f) {
        mood = m
        intensity = intensityScale.coerceIn(0.35f, 1.3f)
        updateShaders()
        invalidate()
    }

    fun startMotion() {
        paused = false
        if (!ValueAnimator.areAnimatorsEnabled()) return
        if (anim?.isRunning == true) return
        anim = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
            duration = 14_000L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = LinearInterpolator()
            addUpdateListener {
                if (!paused) {
                    phase = it.animatedValue as Float
                    invalidate()
                }
            }
            start()
        }
    }

    fun pauseMotion() {
        paused = true
    }

    fun stopMotion() {
        paused = true
        anim?.cancel()
        anim = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (visibility == VISIBLE) startMotion()
    }

    override fun onDetachedFromWindow() {
        stopMotion()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        lastW = w
        lastH = h
        updateShaders()
    }

    private fun updateShaders() {
        val w = lastW.toFloat().coerceAtLeast(1f)
        val h = lastH.toFloat().coerceAtLeast(1f)
        val a1 = (125 * intensity).toInt().coerceIn(30, 190)
        val a2 = (105 * intensity).toInt().coerceIn(25, 175)
        val a3 = (150 * intensity).toInt().coerceIn(40, 210)
        ribbonPaint1.shader = LinearGradient(
            0f, 0f, w, h * 0.85f,
            intArrayOf(
                ColorUtils.setAlphaComponent(mood.a, a1),
                ColorUtils.setAlphaComponent(mood.b, a1)
            ),
            null, Shader.TileMode.CLAMP
        )
        ribbonPaint2.shader = LinearGradient(
            w, h * 0.15f, 0f, h,
            intArrayOf(
                ColorUtils.setAlphaComponent(mood.b, a2),
                ColorUtils.setAlphaComponent(mood.c, a2)
            ),
            null, Shader.TileMode.CLAMP
        )
        ribbonPaint3.strokeWidth = (resources.displayMetrics.density * 2.2f).coerceAtLeast(2f)
        ribbonPaint3.shader = LinearGradient(
            0f, h * 0.3f, w, h * 0.7f,
            intArrayOf(
                ColorUtils.setAlphaComponent(mood.c, a3),
                ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), (95 * intensity).toInt().coerceIn(20, 140)),
                ColorUtils.setAlphaComponent(mood.a, a3)
            ),
            null, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        canvas.drawColor(mood.bg)

        val s1 = sin(phase)
        val c1 = cos(phase)
        val s2 = sin(phase + 1.9f)
        val c2 = cos(phase + 1.9f)

        // Ribbon 1: sweeping diagonal band
        path1.reset()
        path1.moveTo(-w * 0.2f, h * (0.18f + 0.05f * s1))
        path1.cubicTo(
            w * 0.28f, h * (0.04f + 0.08f * c1),
            w * 0.68f, h * (0.46f - 0.07f * s1),
            w * 1.2f, h * (0.28f + 0.05f * c1)
        )
        path1.lineTo(w * 1.2f, h * (0.58f + 0.04f * s1))
        path1.cubicTo(
            w * 0.72f, h * (0.72f - 0.06f * c1),
            w * 0.26f, h * (0.34f + 0.07f * s1),
            -w * 0.2f, h * (0.48f - 0.04f * c1)
        )
        path1.close()
        canvas.drawPath(path1, ribbonPaint1)

        // Ribbon 2: lower counter-ribbon
        path2.reset()
        path2.moveTo(-w * 0.15f, h * (0.64f + 0.05f * c2))
        path2.cubicTo(
            w * 0.35f, h * (0.48f + 0.07f * s2),
            w * 0.62f, h * (0.88f - 0.06f * c2),
            w * 1.15f, h * (0.68f + 0.05f * s2)
        )
        path2.lineTo(w * 1.15f, h * (0.98f + 0.03f * c2))
        path2.cubicTo(
            w * 0.65f, h * (1.08f - 0.05f * s2),
            w * 0.30f, h * (0.76f + 0.06f * c2),
            -w * 0.15f, h * (0.92f - 0.04f * s2)
        )
        path2.close()
        canvas.drawPath(path2, ribbonPaint2)

        // Ribbon 3: crisp prism highlight hairline
        path3.reset()
        path3.moveTo(-w * 0.1f, h * (0.42f + 0.04f * s2))
        path3.cubicTo(
            w * 0.32f, h * (0.22f + 0.06f * c1),
            w * 0.66f, h * (0.68f - 0.05f * s2),
            w * 1.1f, h * (0.46f + 0.04f * c1)
        )
        canvas.drawPath(path3, ribbonPaint3)
    }
}

/**
 * Custom "minim × 2026 REPRISED" Liquid Prism emblem drawn directly onto Canvas
 * (used on the Teaser Card, Slide 1 Intro, and every Shareable 2026 Reprised Card).
 */
object LiquidPrismEmblem {

    fun drawHero(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        scale: Float,
        bold: Typeface,
        semi: Typeface
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textAlign = Paint.Align.CENTER
            textSize = 72f * scale
            letterSpacing = -0.04f
            shader = LinearGradient(
                cx - 110f * scale, cy - 40f * scale,
                cx + 110f * scale, cy + 40f * scale,
                intArrayOf(0xFFFFFFFF.toInt(), 0xFF22D3EE.toInt(), 0xFFFF5E7E.toInt(), 0xFF8B5CF6.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        val minimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = semi
            textAlign = Paint.Align.CENTER
            textSize = 13f * scale
            letterSpacing = 0.22f
            color = 0xCCFFFFFF.toInt()
        }
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (1.4f * scale).coerceAtLeast(1f)
            shader = LinearGradient(
                cx - 72f * scale, cy, cx + 72f * scale, cy,
                intArrayOf(0xAA8B5CF6.toInt(), 0xAA22D3EE.toInt(), 0xAAFF5E7E.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        val pillFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0x22FFFFFF
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = semi
            textAlign = Paint.Align.CENTER
            textSize = 11f * scale
            letterSpacing = 0.26f
            color = 0xFFFFFFFF.toInt()
        }

        // Flowing prism loop behind "2026"
        val loopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f * scale
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(
                cx - 120f * scale, cy - 20f * scale,
                cx + 120f * scale, cy + 20f * scale,
                intArrayOf(0x66FF5E7E, 0x9922D3EE.toInt(), 0x668B5CF6),
                null, Shader.TileMode.CLAMP
            )
        }
        val loop = Path().apply {
            moveTo(cx - 108f * scale, cy + 8f * scale)
            cubicTo(
                cx - 40f * scale, cy - 52f * scale,
                cx + 40f * scale, cy + 44f * scale,
                cx + 108f * scale, cy - 12f * scale
            )
        }
        canvas.drawPath(loop, loopPaint)

        canvas.drawText("minim", cx, cy - 54f * scale, minimPaint)
        canvas.drawText("2026", cx, cy + 16f * scale, textPaint)

        val pillRect = RectF(cx - 64f * scale, cy + 30f * scale, cx + 64f * scale, cy + 56f * scale)
        canvas.drawRoundRect(pillRect, 999f, 999f, pillFill)
        canvas.drawRoundRect(pillRect, 999f, 999f, pillPaint)
        canvas.drawText("REPRISED", cx, cy + 47f * scale, tagPaint)
    }

    /** Compact lockup for the top/bottom of 1080x1920 shareable cards. */
    fun drawBadgeLockup(
        canvas: Canvas,
        x: Float,
        y: Float,
        scale: Float,
        bold: Typeface,
        semi: Typeface
    ) {
        val yearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = 36f * scale
            letterSpacing = -0.03f
            shader = LinearGradient(
                x, y - 30f * scale, x + 130f * scale, y + 6f * scale,
                intArrayOf(0xFFFFFFFF.toInt(), 0xFF22D3EE.toInt(), 0xFFFF5E7E.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = semi
            textSize = 14f * scale
            letterSpacing = 0.18f
            color = 0xCCFFFFFF.toInt()
        }
        canvas.drawText("2026", x, y, yearPaint)
        canvas.drawText("MINIM REPRISED", x + 106f * scale, y - 6f * scale, subPaint)
    }

    fun font(context: Context, resId: Int, fallback: Typeface): Typeface =
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: fallback
}
