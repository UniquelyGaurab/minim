package com.minim.music.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Album-art palette extractor for Liquid Prism using androidx.palette.graphics.Palette.
 */
object LiquidPrismPalette {

    data class PrismColors(val bg: Int, val a: Int, val b: Int, val c: Int)

    fun fromBitmap(bmp: Bitmap?, fallback: LiquidPrismView.Mood): PrismColors {
        if (bmp == null) return fromMood(fallback)
        val p = Palette.from(bmp).maximumColorCount(12).generate()
        val dark = p.getDarkMutedColor(p.getDarkVibrantColor(fallback.bg))
        val bg = ColorUtils.blendARGB(dark, 0xFF090810.toInt(), 0.58f) or 0xFF000000.toInt()
        val a = p.getVibrantColor(p.getLightVibrantColor(fallback.a))
        val b = p.getLightVibrantColor(p.getDominantColor(fallback.b))
        val c = p.getMutedColor(fallback.c)
        return PrismColors(bg, a, b, c)
    }

    fun fromMood(m: LiquidPrismView.Mood): PrismColors = PrismColors(m.bg, m.a, m.b, m.c)
}

/**
 * Lightweight Liquid Prism ribbon backdrop + transition sweep & reveal burst engine.
 * Calm behind content; energetic during transitions. Safe on API 28+ (AGSL on 33+, gradient fallback below).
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

    private var colors = LiquidPrismPalette.fromMood(Mood.AWAKENING)
    private var phase = 0f
    private var intensity = 0.52f
    private var paused = false

    private val path1 = Path()
    private val path2 = Path()
    private val path3 = Path()

    private val ribbonPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ribbonPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ribbonPaint3 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    // Transition sweep state
    private var sweepProgress = -1f
    private var sweepAngle = 0.35f
    private var sweepSpread = 0.24f
    private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var sweepAnim: ValueAnimator? = null

    // Reveal burst state (near-black hold -> prism burst)
    private var burstAlpha = 0f
    private var burstRadius = 0f
    private val blackoutPaint = Paint().apply { color = 0xFF040308.toInt() }
    private val burstPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var burstAnim: ValueAnimator? = null

    private var agslShader: Any? = null
    private var anim: ValueAnimator? = null
    private var lastW = 0
    private var lastH = 0

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            agslShader = runCatching {
                RuntimeShader(
                    """
                    uniform float2 resolution;
                    uniform float progress;
                    uniform float angle;
                    half4 main(float2 fragCoord) {
                        float2 uv = fragCoord / max(resolution, float2(1.0));
                        float diag = uv.x * cos(angle) + uv.y * sin(angle);
                        float dist = abs(diag - progress * 1.4 + 0.2);
                        float band = smoothstep(0.22, 0.0, dist);
                        half3 spec = half3(
                            0.55 + 0.45 * sin(diag * 12.0),
                            0.55 + 0.45 * sin(diag * 12.0 + 2.1),
                            0.55 + 0.45 * sin(diag * 12.0 + 4.2)
                        );
                        return half4(spec * band, band * 0.55);
                    }
                    """.trimIndent()
                )
            }.getOrNull()
        }
    }

    fun setMood(m: Mood, intensityScale: Float = 0.52f) {
        setColors(LiquidPrismPalette.fromMood(m), intensityScale)
    }

    fun setColors(c: LiquidPrismPalette.PrismColors, intensityScale: Float = 0.52f) {
        colors = c
        intensity = intensityScale.coerceIn(0.18f, 1.25f)
        updateShaders()
        invalidate()
    }

    fun triggerSweep(actIndex: Int) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        sweepAngle = when (actIndex % 4) {
            0 -> 0.28f
            1 -> -0.35f
            2 -> 0.48f
            else -> -0.22f
        }
        sweepSpread = 0.20f + (actIndex % 3) * 0.05f
        sweepAnim?.cancel()
        sweepAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 450L
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener {
                sweepProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    sweepProgress = -1f
                    invalidate()
                }
            })
            start()
        }
    }

    fun triggerRevealBurst(onRevealMoment: () -> Unit) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            onRevealMoment()
            return
        }
        burstAnim?.cancel()
        var revealed = false
        burstAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1_150L
            addUpdateListener {
                val f = it.animatedValue as Float
                when {
                    f < 0.52f -> {
                        // Near-black suspense hold (~600ms)
                        burstAlpha = (f / 0.15f).coerceIn(0f, 0.94f)
                        burstRadius = 0f
                    }
                    else -> {
                        if (!revealed) {
                            revealed = true
                            onRevealMoment()
                        }
                        val b = (f - 0.52f) / 0.48f
                        burstAlpha = (1f - b) * 0.92f
                        burstRadius = b
                    }
                }
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    burstAlpha = 0f
                    burstRadius = 0f
                    invalidate()
                }
            })
            start()
        }
    }

    fun startMotion() {
        paused = false
        if (!ValueAnimator.areAnimatorsEnabled()) return
        if (anim?.isRunning == true) return
        anim = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
            duration = 20_000L // Calm, slow motion behind content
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
        sweepAnim?.cancel()
        burstAnim?.cancel()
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
        val a1 = (110 * intensity).toInt().coerceIn(22, 180)
        val a2 = (90 * intensity).toInt().coerceIn(18, 165)
        val a3 = (130 * intensity).toInt().coerceIn(30, 195)
        ribbonPaint1.shader = LinearGradient(
            0f, 0f, w, h * 0.85f,
            intArrayOf(
                ColorUtils.setAlphaComponent(colors.a, a1),
                ColorUtils.setAlphaComponent(colors.b, a1)
            ),
            null, Shader.TileMode.CLAMP
        )
        ribbonPaint2.shader = LinearGradient(
            w, h * 0.15f, 0f, h,
            intArrayOf(
                ColorUtils.setAlphaComponent(colors.b, a2),
                ColorUtils.setAlphaComponent(colors.c, a2)
            ),
            null, Shader.TileMode.CLAMP
        )
        ribbonPaint3.strokeWidth = (resources.displayMetrics.density * 2f).coerceAtLeast(2f)
        ribbonPaint3.shader = LinearGradient(
            0f, h * 0.3f, w, h * 0.7f,
            intArrayOf(
                ColorUtils.setAlphaComponent(colors.c, a3),
                ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), (85 * intensity).toInt().coerceIn(18, 130)),
                ColorUtils.setAlphaComponent(colors.a, a3)
            ),
            null, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        canvas.drawColor(colors.bg)

        val s1 = sin(phase)
        val c1 = cos(phase)
        val s2 = sin(phase + 1.9f)
        val c2 = cos(phase + 1.9f)

        path1.reset()
        path1.moveTo(-w * 0.2f, h * (0.18f + 0.04f * s1))
        path1.cubicTo(
            w * 0.28f, h * (0.04f + 0.06f * c1),
            w * 0.68f, h * (0.46f - 0.05f * s1),
            w * 1.2f, h * (0.28f + 0.04f * c1)
        )
        path1.lineTo(w * 1.2f, h * (0.58f + 0.03f * s1))
        path1.cubicTo(
            w * 0.72f, h * (0.72f - 0.05f * c1),
            w * 0.26f, h * (0.34f + 0.05f * s1),
            -w * 0.2f, h * (0.48f - 0.03f * c1)
        )
        path1.close()
        canvas.drawPath(path1, ribbonPaint1)

        path2.reset()
        path2.moveTo(-w * 0.15f, h * (0.64f + 0.04f * c2))
        path2.cubicTo(
            w * 0.35f, h * (0.48f + 0.05f * s2),
            w * 0.62f, h * (0.88f - 0.05f * c2),
            w * 1.15f, h * (0.68f + 0.04f * s2)
        )
        path2.lineTo(w * 1.15f, h * (0.98f + 0.02f * c2))
        path2.cubicTo(
            w * 0.65f, h * (1.08f - 0.04f * s2),
            w * 0.30f, h * (0.76f + 0.05f * c2),
            -w * 0.15f, h * (0.92f - 0.03f * s2)
        )
        path2.close()
        canvas.drawPath(path2, ribbonPaint2)

        path3.reset()
        path3.moveTo(-w * 0.1f, h * (0.42f + 0.03f * s2))
        path3.cubicTo(
            w * 0.32f, h * (0.22f + 0.05f * c1),
            w * 0.66f, h * (0.68f - 0.04f * s2),
            w * 1.1f, h * (0.46f + 0.03f * c1)
        )
        canvas.drawPath(path3, ribbonPaint3)

        // Transition sweep
        if (sweepProgress in 0f..1f) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader is RuntimeShader) {
                val sh = agslShader as RuntimeShader
                sh.setFloatUniform("resolution", w, h)
                sh.setFloatUniform("progress", sweepProgress)
                sh.setFloatUniform("angle", sweepAngle)
                sweepPaint.shader = sh
                canvas.drawRect(0f, 0f, w, h, sweepPaint)
            } else {
                val bandW = w * sweepSpread
                val cx = -bandW + (w + bandW * 2f) * sweepProgress
                sweepPaint.shader = LinearGradient(
                    cx - bandW, 0f, cx + bandW, h * sweepAngle,
                    intArrayOf(
                        0x00000000,
                        ColorUtils.setAlphaComponent(colors.a, 130),
                        ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), 170),
                        ColorUtils.setAlphaComponent(colors.b, 130),
                        0x00000000
                    ),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, sweepPaint)
            }
        }

        // Reveal blackout + prism burst
        if (burstAlpha > 0.01f) {
            blackoutPaint.alpha = (burstAlpha * 255).toInt().coerceIn(0, 255)
            canvas.drawRect(0f, 0f, w, h, blackoutPaint)
            if (burstRadius > 0.01f) {
                val r = maxOf(w, h) * (0.15f + burstRadius * 0.95f)
                burstPaint.shader = RadialGradient(
                    w / 2f, h / 2f, r,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), ((1f - burstRadius) * 200).toInt().coerceIn(0, 255)),
                        ColorUtils.setAlphaComponent(colors.b, ((1f - burstRadius) * 180).toInt().coerceIn(0, 255)),
                        ColorUtils.setAlphaComponent(colors.a, ((1f - burstRadius) * 140).toInt().coerceIn(0, 255)),
                        0x00000000
                    ),
                    null, Shader.TileMode.CLAMP
                )
                canvas.drawCircle(w / 2f, h / 2f, r, burstPaint)
            }
        }
    }
}

/**
 * Custom "2026" clear-glass digits with rainbow spectrum splitting through them,
 * "Your" above and "Reprised" below in thin typography. Drawn entirely in code.
 */
object LiquidPrismEmblem {

    fun drawHero(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        scale: Float,
        bold: Typeface,
        thin: Typeface,
        beamProgress: Float = 1f,
        colorFill: Float = 1f
    ) {
        val yourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = thin
            textAlign = Paint.Align.CENTER
            textSize = 15f * scale
            letterSpacing = 0.28f
            color = 0xD8FFFFFF.toInt()
        }
        val reprisedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = thin
            textAlign = Paint.Align.CENTER
            textSize = 14f * scale
            letterSpacing = 0.34f
            color = 0xCCFFFFFF.toInt()
        }

        // Clear glass fill for "2026"
        val glassFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textAlign = Paint.Align.CENTER
            textSize = 78f * scale
            letterSpacing = -0.04f
            style = Paint.Style.FILL
            color = 0x26FFFFFF
        }
        // Specular glass rim
        val glassRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textAlign = Paint.Align.CENTER
            textSize = 78f * scale
            letterSpacing = -0.04f
            style = Paint.Style.STROKE
            strokeWidth = (1.6f * scale).coerceAtLeast(1f)
            color = 0xCCFFFFFF.toInt()
        }

        // Incoming white light beam (0..0.45) splitting into rainbow spectrum (0.35..1.0)
        val split = ((beamProgress - 0.3f) / 0.55f).coerceIn(0f, 1f) * colorFill
        if (beamProgress < 0.9f) {
            val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 4f * scale
                strokeCap = Paint.Cap.ROUND
                color = ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), ((1f - beamProgress) * 210).toInt().coerceIn(0, 255))
            }
            val bx = cx - 140f * scale + (beamProgress * 140f * scale)
            canvas.drawLine(bx - 70f * scale, cy - 30f * scale, bx, cy + 4f * scale, beamPaint)
        }

        // Rainbow spectrum splitting through the glass digits
        if (split > 0.02f) {
            val alpha = (split * 215).toInt().coerceIn(0, 255)
            val spectrumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = bold
                textAlign = Paint.Align.CENTER
                textSize = 78f * scale
                letterSpacing = -0.04f
                shader = LinearGradient(
                    cx - 105f * scale, cy - 35f * scale,
                    cx + 105f * scale, cy + 35f * scale,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(0xFFFF5E7E.toInt(), alpha),
                        ColorUtils.setAlphaComponent(0xFFFFB84D.toInt(), alpha),
                        ColorUtils.setAlphaComponent(0xFF34D399.toInt(), alpha),
                        ColorUtils.setAlphaComponent(0xFF22D3EE.toInt(), alpha),
                        ColorUtils.setAlphaComponent(0xFF8B5CF6.toInt(), alpha)
                    ),
                    null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawText("2026", cx, cy + 20f * scale, spectrumPaint)
        }

        canvas.drawText("2026", cx, cy + 20f * scale, glassFill)
        canvas.drawText("2026", cx, cy + 20f * scale, glassRim)
        canvas.drawText("YOUR", cx, cy - 50f * scale, yourPaint)
        canvas.drawText("REPRISED", cx, cy + 52f * scale, reprisedPaint)
    }

    /** Compact glass-spectrum mark for slide corners, share cards, and teasers. */
    fun drawCompactMark(
        canvas: Canvas,
        x: Float,
        y: Float,
        scale: Float,
        bold: Typeface,
        thin: Typeface
    ) {
        val digits = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = 30f * scale
            letterSpacing = -0.04f
            shader = LinearGradient(
                x, y - 24f * scale, x + 88f * scale, y + 6f * scale,
                intArrayOf(0xFFFFFFFF.toInt(), 0xFF22D3EE.toInt(), 0xFFFF5E7E.toInt(), 0xFF8B5CF6.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            textSize = 30f * scale
            letterSpacing = -0.04f
            style = Paint.Style.STROKE
            strokeWidth = (1f * scale).coerceAtLeast(1f)
            color = 0xAAFFFFFF.toInt()
        }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = thin
            textSize = 11f * scale
            letterSpacing = 0.22f
            color = 0xCCFFFFFF.toInt()
        }
        canvas.drawText("2026", x, y, digits)
        canvas.drawText("2026", x, y, rim)
        canvas.drawText("REPRISED", x + 82f * scale, y - 4f * scale, label)
    }

    fun font(context: Context, resId: Int, fallback: Typeface): Typeface =
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: fallback
}
