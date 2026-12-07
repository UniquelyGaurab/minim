package com.minim.music.ui

import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.minim.music.MinimApp
import com.minim.music.R
import com.minim.music.data.aux.AuxKeyInput
import com.minim.music.data.aux.AuxPreferences
import com.minim.music.data.aux.AuxWelcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 7.5 (82): Aux's first-launch welcome. Four short steps (hello, keys, voice, privacy), skippable
 * from any of them. Keys save inline, so the welcome never has to leave its own sheet.
 */
class AuxWelcomeController(
    private val app: MinimApp,
    private val scope: CoroutineScope,
    private val root: View,
    private val animate: Boolean,
    private val paint: (View) -> Unit,
    private val haptic: (View) -> Unit,
    private val openUrl: (String) -> Unit,
    private val hideKeyboard: () -> Unit,
    private val onFinish: () -> Unit
) {
    private val context = root.context
    private val dots: LinearLayout = root.findViewById(R.id.aux_welcome_dots)
    private val stepBox: LinearLayout = root.findViewById(R.id.aux_welcome_step)
    private val skip: TextView = root.findViewById(R.id.aux_welcome_skip)
    private val back: View = root.findViewById(R.id.aux_welcome_back)
    private val next: TextView = root.findViewById(R.id.aux_welcome_next)
    private var step = AuxWelcome.Step.HELLO
    private var finished = false

    fun bind() {
        skip.setOnClickListener { haptic(it); finish() }
        back.setOnClickListener { v ->
            AuxWelcome.previous(step)?.let { haptic(v); go(it, forward = false) }
        }
        next.setOnClickListener { v ->
            haptic(v)
            val n = AuxWelcome.next(step)
            if (n == null) finish() else go(n, forward = true)
        }
        render()
    }

    private fun finish() {
        if (finished) return
        finished = true
        hideKeyboard()
        val aux = app.auxPreferences
        aux.welcomeVersion = AuxWelcome.VERSION
        aux.onboarded = true
        aux.enabled = true
        onFinish()
    }

    private fun go(to: AuxWelcome.Step, forward: Boolean) {
        hideKeyboard()
        if (!animate) { step = to; render(); return }
        val shift = dp(24f) * if (forward) 1 else -1
        stepBox.animate().cancel()
        stepBox.animate().alpha(0f).translationX(-shift).setDuration(120L).withEndAction {
            step = to
            render()
            stepBox.translationX = shift
            stepBox.animate().alpha(1f).translationX(0f).setDuration(220L)
                .setInterpolator(DecelerateInterpolator(2f)).start()
        }.start()
    }

    private fun render() {
        renderDots()
        back.visibility = if (AuxWelcome.previous(step) == null) View.INVISIBLE else View.VISIBLE
        next.setText(if (AuxWelcome.isLast(step)) R.string.aux_welcome_start else R.string.aux_welcome_next)
        skip.visibility = if (AuxWelcome.isLast(step)) View.INVISIBLE else View.VISIBLE
        stepBox.removeAllViews()
        when (step) {
            AuxWelcome.Step.HELLO -> buildHello()
            AuxWelcome.Step.KEYS -> buildKeys()
            AuxWelcome.Step.VOICE -> buildVoice()
            AuxWelcome.Step.PRIVACY -> buildPrivacy()
        }
        PressScale.applyTree(root)
        paint(root)
    }

    private fun renderDots() {
        val idx = AuxWelcome.steps.indexOf(step)
        if (dots.childCount != AuxWelcome.steps.size) {
            dots.removeAllViews()
            repeat(AuxWelcome.steps.size) {
                dots.addView(View(context).apply {
                    setBackgroundResource(R.drawable.shape_pill)
                    tag = "fill:fg"
                    layoutParams = LinearLayout.LayoutParams(dp(6f).toInt(), dp(6f).toInt())
                        .apply { marginEnd = dp(6f).toInt() }
                })
            }
        }
        if (animate) android.transition.TransitionManager.beginDelayedTransition(
            dots, android.transition.ChangeBounds().setDuration(220L)
        )
        for (i in 0 until dots.childCount) {
            val d = dots.getChildAt(i)
            val on = i == idx
            val lp = d.layoutParams
            lp.width = dp(if (on) 22f else 6f).toInt()
            d.layoutParams = lp
            d.alpha = if (on) 1f else if (i < idx) 0.55f else 0.22f
        }
    }

    // ---- Steps ----

    private fun buildHello() {
        title(R.string.aux_welcome_hello_title)
        body(context.getString(R.string.aux_welcome_hello_body))
        space(14f)
        for (res in listOf(R.string.aux_welcome_hello_1, R.string.aux_welcome_hello_2, R.string.aux_welcome_hello_3)) {
            bullet(context.getString(res))
        }
    }

    private fun buildKeys() {
        title(R.string.aux_welcome_keys_title)
        body(context.getString(R.string.aux_welcome_keys_body))
        space(14f)
        keyCard(
            name = R.string.aux_welcome_gemini,
            sub = R.string.aux_welcome_gemini_sub,
            getLabel = R.string.aux_welcome_gemini_get,
            url = "https://aistudio.google.com/apikey",
            hasKey = { app.geminiSettings.hasApiKey },
            save = { raw -> app.geminiSettings.setApiKey(AuxKeyInput.clean(raw)) }
        )
        space(10f)
        keyCard(
            name = R.string.aux_welcome_deepgram,
            sub = R.string.aux_welcome_deepgram_sub,
            getLabel = R.string.aux_welcome_deepgram_get,
            url = "https://console.deepgram.com/",
            hasKey = { app.auxPreferences.hasDeepgramApiKey },
            save = { raw ->
                val ok = app.auxPreferences.saveDeepgramApiKey(AuxKeyInput.clean(raw))
                if (ok) app.auxPreferences.voiceProvider = AuxPreferences.VoiceProvider.DEEPGRAM
                ok
            }
        )
    }

    private fun buildVoice() {
        val aux = app.auxPreferences
        title(R.string.aux_welcome_voice_title)
        body(context.getString(R.string.aux_welcome_voice_body))
        space(12f)
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        stepBox.addView(list)
        fun fill() {
            list.removeAllViews()
            val cloud = aux.hasDeepgramApiKey
            val onPhone = !cloud || aux.voiceProvider != AuxPreferences.VoiceProvider.DEEPGRAM
            list.addView(option(
                context.getString(R.string.aux_welcome_voice_phone),
                context.getString(R.string.aux_welcome_voice_phone_sub), onPhone
            ) {
                aux.voiceProvider = AuxPreferences.VoiceProvider.SYSTEM
                aux.voiceName = null
                app.auxTts.stop()
                app.auxTts.speak(context.getString(R.string.aux_voice_preview_line))
                fill(); paint(list)
            })
            if (!cloud) {
                list.addView(text(context.getString(R.string.aux_welcome_voice_need_key), 13f, "text:muted").apply {
                    setPadding(dp(4f).toInt(), dp(10f).toInt(), dp(4f).toInt(), 0)
                })
                return
            }
            for ((id, label) in AuxPreferences.DEEPGRAM_VOICES) {
                val (name, sub) = voiceLabel(label)
                val on = !onPhone && aux.deepgramVoice == id
                list.addView(option(name, sub, on) {
                    aux.voiceProvider = AuxPreferences.VoiceProvider.DEEPGRAM
                    aux.deepgramVoice = id
                    app.auxTts.stop()
                    app.auxTts.previewCloudVoice(
                        AuxPreferences.VoiceProvider.DEEPGRAM, id,
                        context.getString(R.string.aux_voice_preview_line)
                    )
                    fill(); paint(list)
                })
            }
        }
        fill()
    }

    private fun buildPrivacy() {
        title(R.string.aux_welcome_privacy_title)
        space(6f)
        for (res in listOf(R.string.aux_welcome_privacy_1, R.string.aux_welcome_privacy_2, R.string.aux_welcome_privacy_3)) {
            bullet(context.getString(res))
        }
        space(10f)
        body(context.getString(R.string.aux_welcome_privacy_4), muted = true)
    }

    // ---- Pieces ----

    private fun keyCard(
        name: Int, sub: Int, getLabel: Int, url: String,
        hasKey: () -> Boolean, save: (String) -> Boolean
    ) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.shape_card)
            tag = "fill:soft"
            val p = dp(16f).toInt()
            setPadding(p, p, p, p)
        }
        val head = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(text(context.getString(name), 16f, "text:fg", semi = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val status = text("", 13f, "text:muted", semi = true)
        head.addView(status)
        card.addView(head)
        card.addView(text(context.getString(sub), 13f, "text:body").apply {
            setPadding(0, dp(4f).toInt(), 0, 0)
        })

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44f).toInt())
                .apply { topMargin = dp(12f).toInt() }
            setBackgroundResource(R.drawable.shape_pill)
            tag = "fill:soft"
            setPadding(dp(14f).toInt(), 0, dp(4f).toInt(), 0)
        }
        val input = EditText(context).apply {
            background = null
            setHint(R.string.aux_welcome_key_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_VARIATION_PASSWORD
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = 14f
            isSaveEnabled = false
            maxLines = 1
            imeOptions = EditorInfo.IME_ACTION_DONE
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            tag = "text:fg"
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        val saveBtn = text(context.getString(R.string.aux_welcome_key_save), 14f, "fill:fg text:bg", semi = true).apply {
            setBackgroundResource(R.drawable.shape_pill)
            gravity = Gravity.CENTER
            setPadding(dp(18f).toInt(), 0, dp(18f).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36f).toInt())
        }
        row.addView(input)
        row.addView(saveBtn)
        card.addView(row)

        val link = text(context.getString(getLabel) + "  ↗", 13f, "text:fg", semi = true).apply {
            setPadding(dp(2f).toInt(), dp(12f).toInt(), dp(2f).toInt(), dp(2f).toInt())
            setOnClickListener { haptic(it); openUrl(url) }
        }
        card.addView(link)

        fun setReady(on: Boolean) {
            saveBtn.isEnabled = on
            saveBtn.alpha = if (on) 1f else 0.35f
        }
        fun showState(editing: Boolean) {
            val saved = hasKey()
            status.text = if (saved) "✓ " + context.getString(R.string.aux_welcome_key_saved) else ""
            row.visibility = if (editing || !saved) View.VISIBLE else View.GONE
            link.text = if (saved && !editing) context.getString(R.string.aux_welcome_key_change)
            else context.getString(getLabel) + "  ↗"
            link.setOnClickListener {
                haptic(it)
                if (hasKey() && row.visibility != View.VISIBLE) showState(editing = true) else openUrl(url)
            }
        }
        setReady(false)
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) = setReady(AuxKeyInput.canSave(e?.toString().orEmpty()))
        })
        fun submit() {
            val raw = input.text?.toString().orEmpty()
            if (!AuxKeyInput.canSave(raw)) return
            setReady(false)
            scope.launch {
                val ok = withContext(Dispatchers.IO) { save(raw) }
                if (ok) {
                    input.setText("")
                    hideKeyboard()
                    showState(editing = false)
                    if (animate) {
                        status.alpha = 0f
                        status.animate().alpha(1f).setDuration(220L).start()
                    }
                } else {
                    setReady(true)
                    status.setText(R.string.set_gemini_key_failed)
                }
            }
        }
        saveBtn.setOnClickListener { haptic(it); if (saveBtn.isEnabled) submit() }
        input.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_DONE) { submit(); true } else false }
        showState(editing = false)
        stepBox.addView(card)
    }

    private fun option(name: String, sub: String, on: Boolean, click: () -> Unit): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(if (on) R.drawable.shape_card else R.drawable.shape_card_outline)
            tag = if (on) "fill:soft" else "fill:muted"
            minimumHeight = dp(56f).toInt()
            setPadding(dp(16f).toInt(), dp(10f).toInt(), dp(16f).toInt(), dp(10f).toInt())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8f).toInt() }
            setOnClickListener { haptic(it); click() }
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(text(name, 15f, "text:fg", semi = true))
        if (sub.isNotEmpty()) col.addView(text(sub, 12f, "text:muted"))
        row.addView(col)
        if (on) {
            row.addView(android.widget.ImageView(context).apply {
                setImageResource(R.drawable.ic_check)
                tag = "tint:fg"
                layoutParams = LinearLayout.LayoutParams(dp(22f).toInt(), dp(22f).toInt())
            })
        }
        return row
    }

    private fun title(res: Int) {
        stepBox.addView(text(context.getString(res), 26f, "text:fg", bold = true))
    }

    private fun body(s: String, muted: Boolean = false) {
        stepBox.addView(text(s, 15f, if (muted) "text:muted" else "text:body").apply {
            setPadding(0, dp(8f).toInt(), 0, 0)
            setLineSpacing(dp(3f), 1f)
        })
    }

    private fun bullet(s: String) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6f).toInt(), 0, dp(6f).toInt())
        }
        row.addView(View(context).apply {
            setBackgroundResource(R.drawable.shape_circle)
            tag = "fill:fg"
            layoutParams = LinearLayout.LayoutParams(dp(6f).toInt(), dp(6f).toInt()).apply {
                topMargin = dp(8f).toInt(); marginEnd = dp(12f).toInt()
            }
        })
        row.addView(text(s, 15f, "text:fg").apply {
            setLineSpacing(dp(3f), 1f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        stepBox.addView(row)
    }

    private fun space(h: Float) {
        stepBox.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(1, dp(h).toInt())
        })
    }

    private fun text(s: String, size: Float, tag: String, bold: Boolean = false, semi: Boolean = false) =
        TextView(context).apply {
            text = s
            textSize = size
            this.tag = tag
            val style = when {
                bold -> R.style.MinimText_Bold
                semi -> R.style.MinimText_Semi
                else -> R.style.MinimText
            }
            setTextAppearance(style)
            textSize = size
        }

    private fun dp(v: Float): Float = v * context.resources.displayMetrics.density

    companion object {
        /** "Asteria · Aura-1 (Budget 2×, Warm)" -> "Asteria", "Aura-1 · Warm". */
        fun voiceLabel(label: String): Pair<String, String> {
            val name = label.substringBefore(" · ").trim()
            val gen = label.substringAfter(" · ", "").substringBefore(" (").trim()
            val traits = label.substringAfter("(", "").removeSuffix(")")
                .split(",").map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("Budget") }
                .joinToString(", ")
            return name to listOf(gen, traits).filter { it.isNotEmpty() }.joinToString(" · ")
        }
    }
}
