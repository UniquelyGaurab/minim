package com.minim.music.ui

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.minim.music.MinimApp
import com.minim.music.R
import com.minim.music.data.ai.MinimActions
import com.minim.music.data.aux.AuxBucket
import com.minim.music.data.aux.AuxGeminiClient
import com.minim.music.data.aux.AuxIntent
import com.minim.music.data.aux.AuxLineFormatter
import com.minim.music.data.aux.AuxLinesSync
import com.minim.music.data.aux.AuxLocalParser
import com.minim.music.data.aux.AuxPlaceholderContext
import com.minim.music.data.aux.AuxStarter
import com.minim.music.data.model.Track
import com.minim.music.playback.TrackFadeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * V8 Aux Phase 4: Unified Aux Console UI (Portrait + 60/40 Landscape Split).
 * - Headless inline SpeechRecognizer (never opens Android's blue mic overlay dialog).
 * - Live Host Card with Tap-to-Hush, queued-song chips with 1-tap Undo, quick-action chips,
 *   Stop Aux / Mute / Tune Aux controls, and Hybrid 2-Stage Router (0ms local + Gemini Flash-Lite).
 */
class AuxConsoleController(
    private val context: Context,
    private val app: MinimApp,
    private val scope: CoroutineScope,
    private val actions: MinimActions,
    private val rootView: View,
    private val onOpenTuneAux: () -> Unit,
    private val onRequestMicPermission: (() -> Unit) -> Unit,
    private val onCloseSheet: () -> Unit,
    private val onShowNote: (String) -> Unit,
    /** 7.5 (82): paints views added after the sheet opened (chips, queued songs) in the theme. */
    private val paint: (View) -> Unit = {},
    private val animate: Boolean = true
) {
    private val statusChip: TextView = rootView.findViewById(R.id.aux_status_chip)
    private val muteBtn: ImageView = rootView.findViewById(R.id.aux_mute_btn)
    private val tuneBtn: ImageView = rootView.findViewById(R.id.aux_tune_btn)
    private val stopBtn: TextView = rootView.findViewById(R.id.aux_stop_btn)
    private val hostCard: View = rootView.findViewById(R.id.aux_host_card)
    private val hostQuote: TextView = rootView.findViewById(R.id.aux_host_quote)
    private val micPartial: TextView = rootView.findViewById(R.id.aux_mic_partial)
    private val queuedScroll: HorizontalScrollView = rootView.findViewById(R.id.aux_queued_scroll)
    private val queuedRow: LinearLayout = rootView.findViewById(R.id.aux_queued_row)
    private val quickChips: LinearLayout = rootView.findViewById(R.id.aux_quick_chips)
    private val micPulse: View = rootView.findViewById(R.id.aux_mic_pulse)
    private val micBtn: ImageView = rootView.findViewById(R.id.aux_mic_btn)
    private val textInput: EditText = rootView.findViewById(R.id.aux_text_input)
    private val sendBtn: ImageView = rootView.findViewById(R.id.aux_send_btn)
    private val statusDot: View = rootView.findViewById(R.id.aux_status_dot)
    private var dotAnim: ObjectAnimator? = null
    private var speakingNow = false
    private var released = false

    private val geminiClient = AuxGeminiClient(app.okHttpClient, app.geminiSettings)
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var pulseAnim: ObjectAnimator? = null

    /**
     * @param fresh true when the user is starting Aux now (first open this session, Start, or the
     * end of the welcome): Drift starts even if something else is playing.
     */
    fun bind(initialSong: Track? = null, fresh: Boolean = false) {
        updateStatusUi()
        buildQuickChips()

        hostCard.setOnClickListener {
            if (app.auxTts.isSpeaking()) {
                app.auxTts.stop()
            }
        }

        muteBtn.setOnClickListener {
            val aux = app.auxPreferences
            aux.muted = !aux.muted
            if (aux.muted) app.auxTts.stop()
            updateStatusUi()
        }

        tuneBtn.setOnClickListener {
            onCloseSheet()
            onOpenTuneAux()
        }

        stopBtn.setOnClickListener {
            val aux = app.auxPreferences
            if (aux.enabled) {
                aux.enabled = false
                if (!aux.muted) {
                    val signOff = pickLine(AuxBucket.SIGN_OFF, initialSong ?: actions.currentTrack())
                    if (signOff != null) {
                        setHostText(signOff)
                        app.auxTts.speak(signOff)
                    }
                } else {
                    app.auxTts.stop()
                }
                onShowNote(context.getString(R.string.set_aux_stopped_toast))
                onCloseSheet()
            } else {
                aux.enabled = true
                updateStatusUi()
                startAux(initialSong, fresh = true)
            }
        }

        micBtn.setOnClickListener {
            if (listening) stopListening() else startListeningFlow()
        }

        sendBtn.setOnClickListener { submitTextInput() }
        textInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: android.text.Editable?) {
                val on = !e?.toString()?.trim().isNullOrEmpty()
                val target = if (on) 1f else 0.35f
                if (sendBtn.alpha != target) {
                    if (animate) sendBtn.animate().alpha(target).setDuration(150L).start() else sendBtn.alpha = target
                }
            }
        })
        textInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_SEND ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                submitTextInput()
                true
            } else {
                false
            }
        }

        if (animate) revealIn()
        if (app.auxPreferences.enabled) {
            startAux(initialSong, fresh)
        } else {
            setHostText(context.getString(R.string.set_aux_status_off))
        }
    }

    /**
     * 7.5 (82): starting Aux plays music. Drift starts (or keeps going) through [AuxStarter], then
     * the greeting plays over it, ducked. Before this, Aux only greeted and nothing ever played.
     */
    private fun startAux(initialSong: Track?, fresh: Boolean) {
        val pc = app.playbackController
        val needsDrift = !(pc.driftActive.value && actions.isPlaying()) && (fresh || !actions.isPlaying())
        if (needsDrift) setHostText(context.getString(R.string.aux_starting_drift))
        val starter = AuxStarter(
            drift = object : AuxStarter.DriftPort {
                override val active: Boolean get() = pc.driftActive.value
                override val playing: Boolean get() = actions.isPlaying()
                override fun start(onResult: (Boolean) -> Unit) = pc.startDrift(onResult)
            },
            voice = object : AuxStarter.VoicePort {
                override fun greet(line: String) {
                    if (released) return
                    say(line)
                }
            }
        )
        val failLine = context.getString(R.string.aux_drift_failed)
        starter.start(greetingLine(initialSong), failLine, fresh) {
            if (released) return@start
            updateStatusUi()
            buildQuickChips()
        }
    }

    private fun greetingLine(initialSong: Track?): String =
        pickLine(AuxBucket.OPEN_GREETINGS, initialSong ?: actions.currentTrack())
            ?: context.getString(R.string.aux_open_fallback)

    /** The sheet's parts settle in one after another: header, reply, chips, input. */
    private fun revealIn() {
        val group = rootView as? android.view.ViewGroup ?: return
        val shift = 14f * context.resources.displayMetrics.density
        for (i in 0 until group.childCount) {
            val c = group.getChildAt(i)
            c.alpha = 0f
            c.translationY = shift
            c.animate().alpha(1f).translationY(0f).setStartDelay(40L * i).setDuration(260L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(2f)).start()
        }
    }

    fun release() {
        released = true
        dotAnim?.cancel()
        stopListening()
        try {
            recognizer?.destroy()
        } catch (_: Throwable) {
        }
        recognizer = null
    }

    private fun updateStatusUi() {
        val aux = app.auxPreferences
        val driftActive = app.playbackController.driftActive.value
        statusChip.text = when {
            listening -> context.getString(R.string.aux_status_listening)
            !aux.enabled -> context.getString(R.string.set_aux_status_off)
            aux.muted -> context.getString(R.string.set_aux_status_muted)
            driftActive -> context.getString(R.string.aux_status_drift)
            else -> context.getString(R.string.aux_status_ready)
        }
        if (speakingNow && !listening && aux.enabled) statusChip.setText(R.string.aux_status_speaking)
        muteBtn.setImageResource(if (aux.muted) R.drawable.ic_sound_off else R.drawable.ic_sound_on)
        stopBtn.setText(if (aux.enabled) R.string.set_aux_stop else R.string.set_aux_start)
        statusDot.alpha = if (aux.enabled) 1f else 0.3f
        updateDot()
    }

    private fun buildQuickChips() {
        quickChips.removeAllViews()
        val chips = mutableListOf(
            context.getString(R.string.aux_chip_roast) to "Roast my queue",
            context.getString(R.string.aux_chip_more) to "More like this",
            context.getString(R.string.aux_chip_switch) to "Switch the vibe",
            context.getString(R.string.aux_chip_late) to "Late night mode"
        )
        if (!app.playbackController.driftActive.value) {
            chips.add(context.getString(R.string.aux_chip_drift) to "Start Drift")
        }
        for ((label, command) in chips) {
            val tv = TextView(context).apply {
                text = label
                setTextAppearance(R.style.MinimText_Semi)
                textSize = 13f
                gravity = android.view.Gravity.CENTER
                setBackgroundResource(R.drawable.shape_pill_outline)
                tag = "fill:muted text:fg"
                setPadding(dp(16), 0, dp(16), 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(38)
                ).apply { marginEnd = dp(8) }
                setOnClickListener { handleUserInput(command) }
            }
            quickChips.addView(tv)
        }
        PressScale.applyTree(quickChips)
        paint(quickChips)
        if (animate) {
            for (i in 0 until quickChips.childCount) {
                val c = quickChips.getChildAt(i)
                c.alpha = 0f
                c.translationX = dp(16).toFloat()
                c.animate().alpha(1f).translationX(0f).setStartDelay(120L + 35L * i).setDuration(240L)
                    .setInterpolator(android.view.animation.DecelerateInterpolator(2f)).start()
            }
        }
    }

    private fun submitTextInput() {
        val raw = textInput.text?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) return
        textInput.setText("")
        handleUserInput(raw)
    }

    private fun handleUserInput(raw: String) {
        when (val intent = AuxLocalParser.parse(raw)) {
            is AuxIntent.SkipNext -> {
                app.playbackController.skipNext()
                sayConfirmation(actions.currentTrack())
            }
            is AuxIntent.Pause -> {
                if (actions.isPlaying()) app.playbackController.togglePlayPause()
                sayConfirmation(actions.currentTrack())
            }
            is AuxIntent.Resume -> {
                if (!actions.isPlaying()) app.playbackController.togglePlayPause()
                sayConfirmation(actions.currentTrack())
            }
            is AuxIntent.StartDrift -> {
                app.playbackController.startDrift { ok ->
                    if (ok) {
                        updateStatusUi()
                        buildQuickChips()
                        say(context.getString(R.string.aux_drift_started))
                    } else {
                        say(context.getString(R.string.aux_drift_failed))
                    }
                }
            }
            is AuxIntent.MoreLikeThis -> {
                app.playbackController.driftExplore = 0.2f
                val seed = actions.currentTrack()
                if (seed != null) {
                    scope.launch {
                        val picks = try {
                            withContext(Dispatchers.IO) { actions.similar(seed).take(3) }
                        } catch (_: Throwable) {
                            emptyList()
                        }
                        if (picks.isNotEmpty()) {
                            actions.addToQueue(picks, playNext = true)
                            showQueuedChips(picks)
                            sayConfirmation(picks.first())
                        } else {
                            say(context.getString(R.string.aux_steering_closer))
                        }
                    }
                } else {
                    say(context.getString(R.string.aux_steering_closer))
                }
            }
            is AuxIntent.SwitchVibe -> {
                app.playbackController.driftExplore = 0.85f
                if (app.playbackController.driftActive.value) {
                    app.playbackController.skipNext()
                    say(context.getString(R.string.aux_vibe_switched))
                } else {
                    app.playbackController.startDrift { ok ->
                        say(if (ok) context.getString(R.string.aux_vibe_switched) else context.getString(R.string.aux_drift_failed))
                    }
                }
            }
            is AuxIntent.LateNightMode -> {
                app.playbackController.driftExplore = 0.2f
                say(context.getString(R.string.aux_late_night_on))
            }
            is AuxIntent.PlayNow -> resolveAndAct(intent.query, playNow = true, playNext = false)
            is AuxIntent.PlayNext -> resolveAndAct(intent.query, playNow = false, playNext = true)
            is AuxIntent.Queue -> resolveAndAct(intent.query, playNow = false, playNext = false)
            is AuxIntent.AskGemini -> handleGeminiPrompt(intent.prompt)
        }
    }

    private fun resolveAndAct(query: String, playNow: Boolean, playNext: Boolean) {
        setHostText(context.getString(R.string.aux_finding_song, query))
        scope.launch {
            val found = try {
                withContext(Dispatchers.IO) { actions.search(query) }
            } catch (_: Throwable) {
                emptyList()
            }
            val top = found.firstOrNull()
            if (top == null) {
                say(context.getString(R.string.aux_not_found, query))
                return@launch
            }
            if (playNow) {
                actions.play(listOf(top))
            } else {
                actions.addToQueue(listOf(top), playNext = playNext)
                showQueuedChips(listOf(top))
            }
            sayConfirmation(top)
        }
    }

    private fun handleGeminiPrompt(prompt: String) {
        if (!geminiClient.hasKey()) {
            say(context.getString(R.string.aux_no_gemini_key))
            return
        }
        setHostText(context.getString(R.string.aux_thinking))
        scope.launch {
            val current = actions.currentTrack()
            val recent = try {
                withContext(Dispatchers.IO) { actions.recentTracks(5) }
            } catch (_: Throwable) {
                emptyList()
            }
            val reply = withContext(Dispatchers.IO) {
                geminiClient.ask(prompt, current, recent, topArtist = "")
            }
            if (reply == null) {
                say(context.getString(R.string.aux_gemini_failed))
                return@launch
            }
            when (reply.driftMoodTag?.lowercase()) {
                "comfort" -> app.playbackController.driftExplore = 0.2f
                "balanced" -> app.playbackController.driftExplore = 0.5f
                "explore" -> app.playbackController.driftExplore = 0.85f
            }
            say(reply.djReply)
            if (reply.queueQueries.isNotEmpty()) {
                val tracks = withContext(Dispatchers.IO) {
                    reply.queueQueries.take(4).mapNotNull { q ->
                        try {
                            actions.search(q).firstOrNull()
                        } catch (_: Throwable) {
                            null
                        }
                    }
                }
                if (tracks.isNotEmpty()) {
                    actions.addToQueue(tracks, playNext = true)
                    showQueuedChips(tracks)
                }
            }
        }
    }

    private fun showQueuedChips(tracks: List<Track>) {
        queuedRow.removeAllViews()
        queuedScroll.visibility = if (tracks.isEmpty()) View.GONE else View.VISIBLE
        for (track in tracks) {
            val chip = TextView(context).apply {
                text = context.getString(R.string.aux_queued_undo, track.title)
                setTextAppearance(R.style.MinimText)
                textSize = 12f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                maxWidth = dp(220)
                setBackgroundResource(R.drawable.shape_pill)
                tag = "fill:soft text:fg"
                setPadding(dp(12), dp(7), dp(12), dp(7))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(8) }
                setOnClickListener { v ->
                    val idx = actions.upNext().indexOfFirst { it.id == track.id }
                    if (idx >= 0) {
                        // Queue index in PlaybackController includes current item offset; upNext starts after current
                        val curIdx = app.playbackController.uiState.value.currentIndex
                        if (curIdx >= 0) app.playbackController.removeQueueItem(curIdx + 1 + idx)
                    }
                    queuedRow.removeView(v)
                    if (queuedRow.childCount == 0) queuedScroll.visibility = View.GONE
                }
            }
            queuedRow.addView(chip)
            paint(chip)
            if (animate) {
                chip.alpha = 0f
                chip.scaleX = 0.9f; chip.scaleY = 0.9f
                chip.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200L).start()
            }
        }
    }

    // ---- Headless Inline SpeechRecognizer (never opens Android's blue mic dialog) ----

    private fun startListeningFlow() {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            onRequestMicPermission { startListeningInternal() }
            return
        }
        startListeningInternal()
    }

    private fun startListeningInternal() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onShowNote(context.getString(R.string.aux_mic_unavailable))
            textInput.requestFocus()
            return
        }
        app.auxTts.stop()
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        listening = true
                        TrackFadeController.active?.setAuxDuck(true)
                        updateStatusUi()
                        startPulse()
                        micPartial.text = context.getString(R.string.aux_status_listening)
                        micPartial.visibility = View.VISIBLE
                    }

                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty().trim()
                        if (text.isNotEmpty()) {
                            micPartial.text = text
                            micPartial.visibility = View.VISIBLE
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        stopListeningUiOnly()
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty().trim()
                        if (text.isNotEmpty()) handleUserInput(text)
                    }

                    override fun onEndOfSpeech() {
                        stopListeningUiOnly()
                    }

                    override fun onError(error: Int) {
                        stopListeningUiOnly()
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            recognizer?.startListening(intent)
        } catch (_: Throwable) {
            stopListeningUiOnly()
            onShowNote(context.getString(R.string.aux_mic_unavailable))
        }
    }

    private fun stopListening() {
        try {
            recognizer?.stopListening()
        } catch (_: Throwable) {
        }
        stopListeningUiOnly()
    }

    private fun stopListeningUiOnly() {
        listening = false
        TrackFadeController.active?.setAuxDuck(false)
        stopPulse()
        micPartial.visibility = View.GONE
        updateStatusUi()
    }

    private fun startPulse() {
        pulseAnim?.cancel()
        micPulse.alpha = 0.25f
        pulseAnim = ObjectAnimator.ofPropertyValuesHolder(
            micPulse,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.32f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.32f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.28f, 0f)
        ).apply {
            duration = 850L
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun stopPulse() {
        pulseAnim?.cancel()
        pulseAnim = null
        micPulse.alpha = 0f
        micPulse.scaleX = 1f
        micPulse.scaleY = 1f
    }

    private fun sayConfirmation(track: Track?) {
        val line = pickLine(AuxBucket.COMMAND_CONFIRMATIONS, track) ?: context.getString(R.string.aux_done_fallback)
        say(line)
    }

    private fun say(text: String) {
        setHostText(text)
        if (app.auxPreferences.enabled && !app.auxPreferences.muted) {
            app.auxTts.speak(
                text,
                onStart = { rootView.post { setSpeaking(true) } },
                onDone = { setSpeaking(false) }
            )
        }
    }

    private fun setSpeaking(on: Boolean) {
        if (released || speakingNow == on) return
        speakingNow = on
        updateStatusUi()
    }

    /** The status dot breathes while Aux speaks or listens, and sits still otherwise. */
    private fun updateDot() {
        val live = (speakingNow || listening) && app.auxPreferences.enabled && animate
        if (live && dotAnim == null) {
            dotAnim = ObjectAnimator.ofPropertyValuesHolder(
                statusDot,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.45f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.45f),
                PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.45f)
            ).apply {
                duration = 620L
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        } else if (!live && dotAnim != null) {
            dotAnim?.cancel()
            dotAnim = null
            statusDot.scaleX = 1f; statusDot.scaleY = 1f
            statusDot.alpha = if (app.auxPreferences.enabled) 1f else 0.3f
        }
    }

    /** New replies rise in softly; the card eases to its new height. */
    private fun setHostText(text: String) {
        if (released) return
        if (hostQuote.text?.toString() == text) return
        if (!animate) { hostQuote.text = text; return }
        (hostCard as? android.view.ViewGroup)?.let {
            android.transition.TransitionManager.beginDelayedTransition(
                it, android.transition.ChangeBounds().setDuration(200L)
            )
        }
        hostQuote.animate().cancel()
        hostQuote.alpha = 0f
        hostQuote.translationY = dp(6).toFloat()
        hostQuote.text = text
        hostQuote.animate().alpha(1f).translationY(0f).setDuration(240L)
            .setInterpolator(android.view.animation.DecelerateInterpolator(2f)).start()
    }

    private fun pickLine(bucket: AuxBucket, track: Track?): String? {
        val ctx = AuxPlaceholderContext(
            song = track?.title.orEmpty(),
            artist = track?.artist.orEmpty()
        )
        val picked = AuxLineFormatter.pick(
            file = AuxLinesSync.current,
            bucket = bucket,
            ctx = ctx,
            recentIds = app.auxPreferences.recentLineIds().toSet()
        ) ?: return null
        app.auxPreferences.recordLineId(picked.id)
        return picked.text
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()
}
