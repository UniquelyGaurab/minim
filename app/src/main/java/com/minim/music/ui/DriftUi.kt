package com.minim.music.ui

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.minim.music.R

/**
 * Pure Drift UI state formatting & classification helpers (unit-testable without Android views).
 */
object DriftUiLogic {

    enum class DialMode { COMFORT, BALANCED, EXPLORE }

    const val DIAL_COMFORT = 0.2f
    const val DIAL_BALANCED = 0.5f
    const val DIAL_EXPLORE = 0.85f

    /** Drift chrome only applies when Drift is active and the current item is a song (not a tape). */
    fun isDriftingSong(driftActive: Boolean, isStory: Boolean): Boolean = driftActive && !isStory

    /** Maps the 0..1 Comfort-to-Explore dial value to its display bucket (matches MainActivity). */
    fun dialMode(explore: Float): DialMode = when {
        explore < 0.45f -> DialMode.COMFORT
        explore > 0.55f -> DialMode.EXPLORE
        else -> DialMode.BALANCED
    }

    /** Preset explore ratio for each selectable Drift mode option. */
    fun dialValue(mode: DialMode): Float = when (mode) {
        DialMode.COMFORT -> DIAL_COMFORT
        DialMode.BALANCED -> DIAL_BALANCED
        DialMode.EXPLORE -> DIAL_EXPLORE
    }

    /** Formats the Now Playing Drifting badge text (e.g. "Drifting · Balanced"). */
    fun badgeLabel(format: String, dialLabel: String): String =
        String.format(format, dialLabel)
}

/**
 * Lightweight visual coordinator for Drift mode across Home and Now Playing:
 * - Home Drift pill smoothly toggles between outlined "Drift" and solid inverted "Drifting" + live dot.
 * - Home listening label switches between "You're listening" and "You're drifting".
 * - Now Playing shows a tappable "Drifting · <Mode>" badge pill with a hairline accent and a
 *   low-cost GPU alpha pulse (automatically halted off-screen, in onStop, or when animations are off).
 */
class DriftUiController(
    root: View,
    private val animationsOn: () -> Boolean,
    private val onBadgeTap: (View) -> Unit,
    private val onStateChanged: ((Boolean, String) -> Unit)? = null
) {
    private val context = root.context
    private val density = context.resources.displayMetrics.density

    // Home views
    private val homePill: View? = root.findViewById(R.id.home_drift)
    private val homeDot: View? = root.findViewById(R.id.home_drift_dot)
    private val homeIcon: ImageView? = root.findViewById(R.id.home_drift_icon)
    private val homeText: TextView? = root.findViewById(R.id.home_drift_text)
    private val homeListening: TextView? = root.findViewById(R.id.home_listening)

    // Up Next (Queue) header Drift pill
    private val queuePill: View? = root.findViewById(R.id.queue_drift)
    private val queueDot: View? = root.findViewById(R.id.queue_drift_dot)
    private val queueIcon: ImageView? = root.findViewById(R.id.queue_drift_icon)
    private val queueText: TextView? = root.findViewById(R.id.queue_drift_text)

    // Now Playing views
    private val npVibing: TextView? = root.findViewById(R.id.np_vibing)
    private val npBadge: View? = root.findViewById(R.id.np_drift_badge)
    private val npDot: View? = root.findViewById(R.id.np_drift_dot)
    private val npIcon: ImageView? = root.findViewById(R.id.np_drift_icon)
    private val npLabel: TextView? = root.findViewById(R.id.np_drift_label)

    private var driftActive = false
    private var isStory = false
    private var explore = 0.5f
    private var hostVisible = true
    private var npVisible = false
    private var homeVisible = true

    private var lastPal: Pal = Pal(Pal.DESIGN_LIGHT, Pal.DESIGN_DARK, Pal.DESIGN_MUTED)
    private var homeOverridePal: Pal? = null

    // Reusable mutable drawable for the Now Playing badge so palette updates allocate zero objects
    private val badgeBg = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = 999f * density
    }

    private var npPulseAnim: ObjectAnimator? = null
    private var homePulseAnim: ObjectAnimator? = null

    init {
        npBadge?.let { badge ->
            badge.background = badgeBg
            PressScale.apply(badge)
            badge.setOnClickListener { onBadgeTap(it) }
        }
    }

    /** Updates Drift state (active flag, current track story flag, and dial value). */
    fun update(active: Boolean, currentTrackIsStory: Boolean, driftExplore: Float) {
        driftActive = active
        isStory = currentTrackIsStory
        explore = driftExplore
        renderHome()
        renderQueuePill()
        renderNowPlaying()
        syncPulses()
        onStateChanged?.invoke(DriftUiLogic.isDriftingSong(active, currentTrackIsStory), dialLabel(driftExplore))
    }

    /** Updates just the dial value (e.g. while scrubbing in the Drift sheet). */
    fun updateDial(driftExplore: Float) {
        if (explore == driftExplore) return
        explore = driftExplore
        renderNowPlayingBadgeText()
        onStateChanged?.invoke(DriftUiLogic.isDriftingSong(driftActive, isStory), dialLabel(explore))
    }

    /** Lifecycle visibility hooks so zero frames run in background or behind other screens. */
    fun setHostVisible(visible: Boolean) {
        if (hostVisible == visible) return
        hostVisible = visible
        syncPulses()
    }

    fun setScreenVisibility(homeShown: Boolean, nowPlayingShown: Boolean) {
        if (homeVisible == homeShown && npVisible == nowPlayingShown) return
        homeVisible = homeShown
        npVisible = nowPlayingShown
        syncPulses()
    }

    /** Repaints Drift surfaces using Minim's active palette (and optional Home theme override). */
    fun applyPalette(pal: Pal, homePal: Pal? = null) {
        lastPal = pal
        homeOverridePal = homePal
        paintHomePill(homePal ?: pal)
        paintQueuePill(pal)
        paintNowPlayingBadge(pal)
    }

    /** Formats the current dial mode name ("Comfort", "Balanced", or "Explore"). */
    fun dialLabel(value: Float = explore): String = when (DriftUiLogic.dialMode(value)) {
        DriftUiLogic.DialMode.COMFORT -> context.getString(R.string.drift_comfort)
        DriftUiLogic.DialMode.BALANCED -> context.getString(R.string.drift_dial_mid)
        DriftUiLogic.DialMode.EXPLORE -> context.getString(R.string.drift_explore)
    }

    private fun renderHome() {
        val active = driftActive
        homeText?.text = context.getString(if (active) R.string.drift_drifting else R.string.drift_pill)
        homePill?.contentDescription = context.getString(
            if (active) R.string.drift_drifting_desc else R.string.drift_open_desc
        )
        homeDot?.visibility = if (active) View.VISIBLE else View.GONE
        homePill?.setBackgroundResource(if (active) R.drawable.shape_pill else R.drawable.shape_pill_outline)
        // Update Painter tags so global Painter.paint(root, pal) keeps the active pill inverted
        homeIcon?.tag = if (active) "tint:bg" else "tint:fg"
        homeText?.tag = if (active) "text:bg" else "text:fg"
        homeDot?.tag = if (active) "fill:bg" else "fill:fg"

        homeListening?.text = context.getString(
            if (DriftUiLogic.isDriftingSong(active, isStory)) R.string.drift_home_listening
            else R.string.youre_listening
        )
        paintHomePill(homeOverridePal ?: lastPal)
    }

    private fun renderQueuePill() {
        val active = driftActive
        queueText?.text = context.getString(if (active) R.string.drift_drifting else R.string.drift_pill)
        queuePill?.contentDescription = context.getString(
            if (active) R.string.drift_drifting_desc else R.string.drift_open_desc
        )
        queueDot?.visibility = if (active) View.VISIBLE else View.GONE
        queuePill?.setBackgroundResource(if (active) R.drawable.shape_pill else R.drawable.shape_pill_outline)
        queueIcon?.tag = if (active) "tint:bg" else "tint:fg"
        queueText?.tag = if (active) "text:bg" else "text:fg"
        queueDot?.tag = if (active) "fill:bg" else "fill:fg"
        paintQueuePill(lastPal)
    }

    private fun paintQueuePill(p: Pal) {
        val pill = queuePill ?: return
        pill.backgroundTintList = ColorStateList.valueOf(p.fg)
        val contentColor = if (driftActive) p.bg else p.fg
        queueIcon?.imageTintList = ColorStateList.valueOf(contentColor)
        queueText?.setTextColor(contentColor)
        queueDot?.backgroundTintList = ColorStateList.valueOf(contentColor)
    }

    private fun renderNowPlaying() {
        val showBadge = DriftUiLogic.isDriftingSong(driftActive, isStory)
        npVibing?.visibility = if (showBadge) View.GONE else View.VISIBLE
        npBadge?.visibility = if (showBadge) View.VISIBLE else View.GONE
        renderNowPlayingBadgeText()
        paintNowPlayingBadge(lastPal)
    }

    private fun renderNowPlayingBadgeText() {
        val text = DriftUiLogic.badgeLabel(
            context.getString(R.string.drift_badge_format),
            dialLabel(explore)
        )
        npLabel?.text = text
        npBadge?.contentDescription = "$text. ${context.getString(R.string.drift_drifting_desc)}"
    }

    private fun paintHomePill(p: Pal) {
        val pill = homePill ?: return
        pill.backgroundTintList = ColorStateList.valueOf(p.fg)
        val contentColor = if (driftActive) p.bg else p.fg
        homeIcon?.imageTintList = ColorStateList.valueOf(contentColor)
        homeText?.setTextColor(contentColor)
        homeDot?.backgroundTintList = ColorStateList.valueOf(contentColor)
    }

    private fun paintNowPlayingBadge(p: Pal) {
        val fillColor = ColorUtils.setAlphaComponent(p.fg, 0x1A)
        val strokeColor = ColorUtils.setAlphaComponent(p.fg, 0x42)
        badgeBg.setColor(fillColor)
        badgeBg.setStroke((1f * density).toInt().coerceAtLeast(1), strokeColor)
        npDot?.backgroundTintList = ColorStateList.valueOf(p.fg)
        npIcon?.imageTintList = ColorStateList.valueOf(p.fg)
        npLabel?.setTextColor(p.fg)
    }

    private fun syncPulses() {
        val allowMotion = hostVisible && animationsOn()
        val pulseNp = allowMotion && npVisible && DriftUiLogic.isDriftingSong(driftActive, isStory)
        val pulseHome = allowMotion && homeVisible && driftActive

        if (pulseNp) {
            if (npPulseAnim == null) {
                val target = npDot ?: npIcon
                if (target != null) {
                    npPulseAnim = startPulse(target)
                }
            }
        } else {
            npPulseAnim?.cancel()
            npPulseAnim = null
            npDot?.alpha = 1f
            npIcon?.alpha = 1f
        }

        if (pulseHome) {
            if (homePulseAnim == null) {
                homeDot?.let { homePulseAnim = startPulse(it) }
            }
        } else {
            homePulseAnim?.cancel()
            homePulseAnim = null
            homeDot?.alpha = 1f
        }
    }

    private fun startPulse(target: View): ObjectAnimator {
        val alpha = PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.35f)
        return ObjectAnimator.ofPropertyValuesHolder(target, alpha).apply {
            duration = PULSE_HALF_CYCLE_MS
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    companion object {
        private const val PULSE_HALF_CYCLE_MS = 1400L
    }
}
