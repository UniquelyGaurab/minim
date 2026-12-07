package com.minim.music.data.aux

import com.minim.music.data.ai.GeminiSettings

/**
 * 7.5 (82): small, testable rules behind the Aux key sheets, the welcome and starting Aux.
 */
object AuxKeyInput {
    /** A pasted key often carries a newline, spaces or quotes; none of them belong in a key. */
    fun clean(raw: String): String = GeminiSettings.cleanKey(raw)

    /** Save is tappable as soon as there's something that could be a key. The provider decides. */
    fun canSave(raw: String): Boolean = clean(raw).isNotEmpty()
}

object AuxWelcome {
    /** Bump to show a new welcome once to everyone. */
    const val VERSION = 2

    enum class Step { HELLO, KEYS, VOICE, PRIVACY }

    val steps: List<Step> = Step.values().toList()

    fun needsWelcome(seenVersion: Int): Boolean = seenVersion < VERSION

    fun next(step: Step): Step? = steps.getOrNull(steps.indexOf(step) + 1)
    fun previous(step: Step): Step? = steps.getOrNull(steps.indexOf(step) - 1)
    fun isLast(step: Step): Boolean = step == steps.last()
}

/**
 * Starting Aux means music: Drift starts (or keeps going) and the greeting plays over it, ducked.
 * Music never waits on the voice, so a missing key, no network or a muted Aux still plays songs.
 */
class AuxStarter(private val drift: DriftPort, private val voice: VoicePort) {

    interface DriftPort {
        val active: Boolean
        val playing: Boolean
        fun start(onResult: (Boolean) -> Unit)
    }

    interface VoicePort {
        fun greet(line: String)
    }

    enum class Outcome { KEPT_DRIFT, STARTED_DRIFT, KEPT_OTHER, FAILED }

    /**
     * @param fresh true when the user just started Aux (Start, the welcome's last step, or the first
     * open this session). Then Drift takes over even if something else plays. On a plain reopen,
     * music the user picked keeps playing.
     */
    fun start(greeting: String, failLine: String, fresh: Boolean, done: (Outcome) -> Unit = {}) {
        when {
            drift.active && drift.playing -> {
                voice.greet(greeting); done(Outcome.KEPT_DRIFT)
            }
            !fresh && drift.playing -> {
                voice.greet(greeting); done(Outcome.KEPT_OTHER)
            }
            else -> drift.start { ok ->
                voice.greet(if (ok) greeting else failLine)
                done(if (ok) Outcome.STARTED_DRIFT else Outcome.FAILED)
            }
        }
    }
}
