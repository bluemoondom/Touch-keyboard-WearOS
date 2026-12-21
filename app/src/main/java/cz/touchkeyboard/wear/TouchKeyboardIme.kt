package cz.touchkeyboard.wear

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import cz.touchkeyboard.wear.recognizer.EmnistNet
import cz.touchkeyboard.wear.recognizer.HandwritingRecognizer
import cz.touchkeyboard.wear.ui.Key
import cz.touchkeyboard.wear.ui.KeyboardView

/**
 * TouchKeyboard: draw a letter with your finger, the EMNIST network from
 * micropython-touch-keyboard recognises it and types it into the focused text field.
 */
class TouchKeyboardIme : InputMethodService(), KeyboardView.Listener {

    private var view: KeyboardView? = null
    private var recognizer: HandwritingRecognizer? = null
    private var modelError: String? = null

    private var mode = InputMode.LETTERS
    private var caseMode = CaseMode.AUTO
    private var fieldKind = FieldKind.TEXT
    private var password = false
    private var multiLine = false

    /** Last character typed from ink, and what else it could have been. */
    private var lastTyped: String? = null
    private var alternatives: List<String> = emptyList()

    private val prefs by lazy { getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()
        try {
            val bytes = assets.open(MODEL_FILE).use { it.readBytes() }
            recognizer = HandwritingRecognizer(EmnistNet(bytes))
        } catch (e: Exception) {
            Log.e(TAG, "Model failed to load", e)
            modelError = getString(R.string.model_error)
        }
    }

    override fun onCreateInputView(): View {
        val v = KeyboardView(this, this)
        view = v
        refresh()
        return v
    }

    /** The keyboard draws its own preview of the text, no extracted-text box. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val type = info.inputType
        val cls = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        fieldKind = when {
            cls == InputType.TYPE_CLASS_PHONE -> FieldKind.PHONE
            cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_DATETIME -> FieldKind.NUMBER
            cls == InputType.TYPE_CLASS_TEXT && (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) -> FieldKind.EMAIL
            cls == InputType.TYPE_CLASS_TEXT && variation == InputType.TYPE_TEXT_VARIATION_URI -> FieldKind.URI
            else -> FieldKind.TEXT
        }
        password = (cls == InputType.TYPE_CLASS_TEXT && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        multiLine = cls == InputType.TYPE_CLASS_TEXT && (type and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

        if (!restarting) {
            mode = if (isNumeric()) InputMode.DIGITS else savedTextMode()
            caseMode = CaseMode.AUTO
        }
        clearAlternatives()
        view?.resetInk()
        view?.showSwitchKey = shouldOfferSwitchingToNextInputMethod()
        refresh()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        view?.resetInk()
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        refresh()
    }

    // ---- KeyboardView.Listener -----------------------------------------------------------

    override fun onInk(strokes: List<FloatArray>) {
        val rec = recognizer ?: return
        val result = rec.recognize(strokes) { mode.allows(it) } ?: return
        val ic = currentInputConnection ?: return
        val capital = capitalHere(ic)
        val typed = CharTools.applyCase(result.best, caseMode, capital).toString()
        ic.commitText(typed, 1)
        lastTyped = typed
        alternatives = CharTools.alternatives(
            typed, result.others, caseMode, capital, digitsOnly = isNumeric(), max = MAX_ALTERNATIVES,
        )
        refresh()
    }

    override fun onKey(key: Key) {
        val ic = currentInputConnection
        when (key) {
            Key.MODE -> {
                mode = mode.next()
                if (!isNumeric() && mode != InputMode.DIGITS) prefs.edit().putString(PREF_TEXT_MODE, mode.name).apply()
            }
            Key.CASE -> {
                caseMode = caseMode.next()
                recaseLastTyped(ic)
            }
            Key.ACCENT -> {
                accentBeforeCursor(ic)
                clearAlternatives()
            }
            Key.SPACE -> {
                ic?.commitText(" ", 1)
                clearAlternatives()
            }
            Key.DELETE -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                clearAlternatives()
            }
            Key.ENTER -> {
                enter(ic)
                clearAlternatives()
            }
            Key.SWITCH -> switchToClassicKeyboard()
        }
        refresh()
    }

    override fun onChip(index: Int) {
        val ic = currentInputConnection ?: return
        val last = lastTyped
        if (alternatives.isNotEmpty() && last != null) {
            val alt = alternatives.getOrNull(index) ?: return
            // Replace only if the cursor is still right after the recognised character.
            if (ic.getTextBeforeCursor(last.length, 0)?.toString() == last) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(last.length, 0)
                ic.commitText(alt, 1)
                ic.endBatchEdit()
                // Swap, so the first guess stays one tap away.
                alternatives = alternatives.toMutableList().also { it[index] = last }
                lastTyped = alt
            } else {
                clearAlternatives()
            }
        } else {
            val p = CharTools.punctuation(fieldKind).getOrNull(index) ?: return
            ic.commitText(p, 1)
        }
        refresh()
    }

    override fun onDismiss() {
        view?.resetInk()
        requestHideSelf(0)
    }

    // ---- actions -------------------------------------------------------------------------

    /** The case key also fixes the letter just typed (and the offered alternatives). */
    private fun recaseLastTyped(ic: InputConnection?) {
        val last = lastTyped ?: return
        if (ic == null || alternatives.isEmpty()) return
        if (ic.getTextBeforeCursor(last.length, 0)?.toString() != last) return
        ic.beginBatchEdit()
        ic.deleteSurroundingText(last.length, 0)
        val capital = capitalHere(ic)   // asked with the letter removed, so the field decides
        val changed = String(last.map { CharTools.applyCase(it, caseMode, capital) }.toCharArray())
        ic.commitText(changed, 1)
        ic.endBatchEdit()
        alternatives = alternatives
            .map { a -> String(a.map { CharTools.applyCase(it, caseMode, capital) }.toCharArray()) }
            .filter { it != changed }
            .distinct()
        lastTyped = changed
    }

    private fun accentBeforeCursor(ic: InputConnection?) {
        if (ic == null) return
        val prev = ic.getTextBeforeCursor(1, 0)?.toString() ?: return
        if (prev.length != 1) return
        val next = CharTools.nextAccent(prev[0]) ?: return
        ic.beginBatchEdit()
        ic.deleteSurroundingText(1, 0)
        ic.commitText(next.toString(), 1)
        ic.endBatchEdit()
    }

    private fun enter(ic: InputConnection?) {
        if (ic == null) return
        val info = currentInputEditorInfo
        val options = info?.imeOptions ?: 0
        val action = options and EditorInfo.IME_MASK_ACTION
        val hasAction = (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 &&
            action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
        when {
            multiLine && !hasAction -> ic.commitText("\n", 1)
            hasAction -> ic.performEditorAction(action)
            else -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                requestHideSelf(0)
            }
        }
    }

    /** ⌨ key: back to the keyboard used before (normally the built-in one). */
    private fun switchToClassicKeyboard() {
        if (switchToPreviousInputMethod()) return
        if (switchToNextInputMethod(false)) return
        getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
    }

    // ---- state -------------------------------------------------------------------------

    private fun isNumeric() = fieldKind == FieldKind.NUMBER || fieldKind == FieldKind.PHONE

    private fun savedTextMode(): InputMode =
        runCatching { InputMode.valueOf(prefs.getString(PREF_TEXT_MODE, null) ?: "") }.getOrDefault(InputMode.LETTERS)

    private fun capitalHere(ic: InputConnection): Boolean {
        val type = currentInputEditorInfo?.inputType ?: return false
        return ic.getCursorCapsMode(type) != 0
    }

    private fun clearAlternatives() {
        lastTyped = null
        alternatives = emptyList()
    }

    /** Pushes the current state into the view. */
    private fun refresh() {
        val v = view ?: return
        val ic = currentInputConnection
        var text = ic?.getTextBeforeCursor(PREVIEW_CHARS, 0)?.toString() ?: ""
        text = text.substringAfterLast('\n')
        if (password) text = "•".repeat(text.length)
        v.preview = text
        v.hint = currentInputEditorInfo?.hintText?.toString()?.takeIf { it.isNotBlank() }
            ?: getString(R.string.hint_draw)
        v.errorText = modelError
        v.modeLabel = when (mode) {
            InputMode.ALL -> getString(R.string.mode_all)
            InputMode.LETTERS -> "ABC"
            InputMode.DIGITS -> "123"
        }
        v.caseLabel = caseMode.label
        v.caseDimmed = mode == InputMode.DIGITS
        if (alternatives.isNotEmpty()) {
            v.chips = alternatives
            v.chipsAreAlternatives = true
        } else {
            v.chips = CharTools.punctuation(fieldKind)
            v.chipsAreAlternatives = false
        }
        val options = currentInputEditorInfo?.imeOptions ?: 0
        val action = options and EditorInfo.IME_MASK_ACTION
        val newline = multiLine && ((options and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0 ||
            action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED)
        v.enterIcon = if (newline) KeyboardView.EnterIcon.RETURN else KeyboardView.EnterIcon.CHECK
        v.invalidate()
    }

    companion object {
        private const val TAG = "TouchKeyboard"
        private const val MODEL_FILE = "emnist_w.bin"
        const val PREFS = "touchkeyboard"
        private const val PREF_TEXT_MODE = "text_mode"
        private const val PREVIEW_CHARS = 40
        private const val MAX_ALTERNATIVES = 5
    }
}
