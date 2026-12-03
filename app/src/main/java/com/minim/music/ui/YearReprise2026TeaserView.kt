package com.minim.music.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.minim.music.R
import com.minim.music.data.stats.Reprise2026Clock

/**
 * Animated Liquid Prism teaser card for "Your 2026 Reprised" inside the Stats tab.
 * Prism color fills progressively across December: plain clear glass on Dec 5 -> partial Dec 10 ->
 * nearly full Dec 15 -> full burst at Dive In.
 */
class YearReprise2026TeaserView(context: Context) : FrameLayout(context) {

    private val d = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * d).toInt()

    private val bold = LiquidPrismEmblem.font(context, R.font.poppins_bold, Typeface.DEFAULT_BOLD)
    private val thin = LiquidPrismEmblem.font(context, R.font.poppins_regular, Typeface.DEFAULT)
    private val semi = LiquidPrismEmblem.font(context, R.font.poppins_semibold, Typeface.DEFAULT_BOLD)

    private val prism = LiquidPrismView(context)
    private var emblemColorFill = 0.15f
    private val emblemBg = object : View(context) {
        override fun onDraw(canvas: Canvas) {
            LiquidPrismEmblem.drawHero(
                canvas,
                width - dp(76f).toFloat(),
                height / 2f,
                d * 0.54f,
                bold,
                thin,
                beamProgress = 1f,
                colorFill = emblemColorFill
            )
        }
    }

    private val badgePill = TextView(context)
    private val headlineView = TextView(context)
    private val countdownView = TextView(context)
    private val sublineView = TextView(context)
    private val diveBtn = TextView(context)
    private var lastPhase: Reprise2026Clock.Phase? = null

    var onDiveIn: (() -> Unit)? = null
    var onSnippetTap: (() -> Unit)? = null

    init {
        visibility = GONE
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(24f).toFloat())
            }
        }
        clipToOutline = true

        addView(prism, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        emblemBg.alpha = 0.38f
        addView(emblemBg, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20f), dp(20f), dp(20f), dp(20f))
        }

        badgePill.apply {
            typeface = semi
            textSize = 10f
            letterSpacing = 0.14f
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply {
                cornerRadius = 999f
                setColor(0x28FFFFFF)
                setStroke(dp(1f).coerceAtLeast(1), 0x55FFFFFF)
            }
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
        }
        content.addView(badgePill, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        headlineView.apply {
            typeface = bold
            textSize = 20f
            setTextColor(0xFFFFFFFF.toInt())
            setLineSpacing(0f, 1.08f)
        }
        content.addView(headlineView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10f)
        })

        countdownView.apply {
            typeface = bold
            textSize = 22f
            fontFeatureSettings = "tnum"
            setTextColor(0xFF22D3EE.toInt())
        }
        content.addView(countdownView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6f)
        })

        sublineView.apply {
            typeface = thin
            textSize = 12f
            setTextColor(0xCCFFFFFF.toInt())
        }
        content.addView(sublineView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6f)
        })

        diveBtn.apply {
            text = "Dive into 2026"
            typeface = semi
            textSize = 13f
            setTextColor(0xFF0B0A12.toInt())
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = 999f
                setColor(0xFFFFFFFF.toInt())
            }
            setPadding(dp(18f), dp(9f), dp(18f), dp(9f))
            visibility = GONE
            setOnClickListener { onDiveIn?.invoke() }
        }
        content.addView(diveBtn, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(14f)
        })

        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        setOnClickListener {
            if (lastPhase == Reprise2026Clock.Phase.DIVE_IN) onDiveIn?.invoke()
            else onSnippetTap?.invoke()
        }
    }

    fun render(state: Reprise2026Clock.TeaserState) {
        if (state.phase == Reprise2026Clock.Phase.HIDDEN) {
            visibility = GONE
            prism.pauseMotion()
            lastPhase = state.phase
            return
        }
        visibility = VISIBLE
        prism.startMotion()
        val mood = when (state.phase) {
            Reprise2026Clock.Phase.COMING_SOON -> LiquidPrismView.Mood.AWAKENING
            Reprise2026Clock.Phase.DATE_REVEAL -> LiquidPrismView.Mood.FLOW
            Reprise2026Clock.Phase.LIVE_TIMER -> LiquidPrismView.Mood.HEAT
            else -> LiquidPrismView.Mood.FINALE
        }
        val intensity = when (state.phase) {
            Reprise2026Clock.Phase.COMING_SOON -> 0.22f
            Reprise2026Clock.Phase.DATE_REVEAL -> 0.56f
            Reprise2026Clock.Phase.LIVE_TIMER -> 0.88f
            else -> 1.15f
        }
        emblemColorFill = when (state.phase) {
            Reprise2026Clock.Phase.COMING_SOON -> 0.10f
            Reprise2026Clock.Phase.DATE_REVEAL -> 0.52f
            Reprise2026Clock.Phase.LIVE_TIMER -> 0.88f
            else -> 1.0f
        }
        if (lastPhase != state.phase) {
            prism.setMood(mood, intensity)
            emblemBg.invalidate()
        }
        lastPhase = state.phase

        badgePill.text = state.badgeText
        headlineView.text = state.headline
        sublineView.text = state.subline
        countdownView.text = state.countdown
        countdownView.visibility = if (state.countdown.isEmpty()) GONE else VISIBLE
        diveBtn.visibility = if (state.phase == Reprise2026Clock.Phase.DIVE_IN) VISIBLE else GONE
    }
}
