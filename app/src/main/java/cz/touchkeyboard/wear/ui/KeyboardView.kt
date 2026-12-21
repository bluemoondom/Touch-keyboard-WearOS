package cz.touchkeyboard.wear.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import cz.touchkeyboard.wear.recognizer.InkRasterizer

/**
 * The whole keyboard is one View drawn on a Canvas (no AndroidX needed inside the IME).
 * It owns the ink and the idle timer; everything that touches the text field is done
 * by the [Listener] (the input method service).
 */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val listener: Listener) : View(context) {

    interface Listener {
        /** Strokes in board units, after the finger has been lifted for [IDLE_MS]. */
        fun onInk(strokes: List<FloatArray>)
        fun onKey(key: Key)
        fun onChip(index: Int)
        /** Swipe from the left edge to the right, the Wear OS "back" gesture. */
        fun onDismiss()
    }

    enum class EnterIcon { CHECK, RETURN }

    // ---- state shown, set by the input method service -------------------------------
    var preview: String = ""
    var hint: String = ""
    var errorText: String? = null
    var modeLabel: String = "ABC"
    var caseLabel: String = "Aa"
    var caseDimmed = false
    var chips: List<String> = emptyList()
    var chipsAreAlternatives = false
    var enterIcon = EnterIcon.CHECK
    var showSwitchKey = true
        set(value) {
            if (field != value) {
                field = value
                relayout(width, height)
            }
        }

    // ---- geometry ------------------------------------------------------------------
    private var layout: KeyboardLayout? = null
    private val keyRects = LinkedHashMap<Key, RectF>()
    private val canvasRect = RectF()
    private val tmpRect = RectF()

    // ---- ink -------------------------------------------------------------------------
    private class Stroke {
        var pts = FloatArray(64)
        var n = 0
        fun add(x: Float, y: Float) {
            if (n + 2 > pts.size) pts = pts.copyOf(pts.size * 2)
            pts[n++] = x
            pts[n++] = y
        }
    }

    private val strokes = ArrayList<Stroke>()
    private var drawing = false
    private var activePointer = -1
    private var pressedKey: Key? = null
    private var pressedChip = -1
    private var deleteOnlyInk = false
    private var edgeSwipe = false
    private var downX = 0f
    private var downY = 0f

    private val recognizeRunnable = Runnable { flushInk() }
    private val repeatRunnable = object : Runnable {
        override fun run() {
            if (pressedKey == Key.DELETE) {
                deleteOnce()
                postDelayed(this, REPEAT_MS)
            }
        }
    }

    // ---- paints (colours follow the RP2350 version) -----------------------------------
    private val path = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = C_INK
    }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    init {
        isHapticFeedbackEnabled = true
    }

    // ---- public API ------------------------------------------------------------------

    /** Forget any ink that has not been recognised yet. */
    fun resetInk() {
        removeCallbacks(recognizeRunnable)
        removeCallbacks(repeatRunnable)
        strokes.clear()
        drawing = false
        pressedKey = null
        pressedChip = -1
        invalidate()
    }

    val hasInk: Boolean get() = strokes.isNotEmpty()

    /** Recognise the pending ink now (also called by the idle timer). */
    fun flushInk() {
        removeCallbacks(recognizeRunnable)
        val lay = layout
        if (strokes.isEmpty() || lay == null) return
        val k = InkRasterizer.BOARD_SIZE / lay.size
        val board = strokes.map { s ->
            FloatArray(s.n) { i -> if (i % 2 == 0) (s.pts[i] - lay.originX) * k else (s.pts[i] - lay.originY) * k }
        }
        strokes.clear()
        invalidate()
        listener.onInk(board)
    }

    // ---- measuring -------------------------------------------------------------------

    /** The keyboard covers the whole (round) screen, like the built-in one. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val dm = resources.displayMetrics
        setMeasuredDimension(
            resolveSize(dm.widthPixels, widthMeasureSpec),
            resolveSize(dm.heightPixels, heightMeasureSpec),
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        relayout(w, h)
    }

    private fun relayout(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val lay = KeyboardLayout(w, h, showSwitchKey)
        layout = lay
        keyRects.clear()
        for ((key, b) in lay.keys) keyRects[key] = RectF(b.left, b.top, b.right, b.bottom)
        canvasRect.set(lay.canvas.left, lay.canvas.top, lay.canvas.right, lay.canvas.bottom)
        inkPaint.strokeWidth = 2f * InkRasterizer.PEN_RADIUS * lay.size / InkRasterizer.BOARD_SIZE
        icon.strokeWidth = lay.size * 0.011f
        outline.strokeWidth = lay.size * 0.005f
        invalidate()
    }

    // ---- touch -----------------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val lay = layout ?: return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointer = e.getPointerId(0)
                val x = e.x
                val y = e.y
                downX = x
                downY = y
                // Wear OS "back": a swipe that starts at the very left edge of the round screen.
                edgeSwipe = x - lay.originX < lay.size * EDGE
                if (errorText == null && lay.canvas.contains(x, y)) {
                    removeCallbacks(recognizeRunnable)
                    drawing = true
                    strokes.add(Stroke().apply { add(x, y) })
                    invalidate()
                    return true
                }
                val key = lay.keyAt(x, y)
                if (key != null) {
                    pressedKey = key
                    haptic()
                    if (key == Key.DELETE) {
                        deleteOnlyInk = strokes.isNotEmpty()
                        deleteOnce()
                        postDelayed(repeatRunnable, REPEAT_DELAY_MS)
                    }
                    invalidate()
                } else if (strokes.isEmpty()) {
                    val c = lay.chipAt(x, y, chips.size)
                    if (c >= 0) {
                        pressedChip = c
                        haptic()
                        invalidate()
                    }
                }
            }

            MotionEvent.ACTION_MOVE -> {
                val i = e.findPointerIndex(activePointer)
                if (i < 0) return true
                if (edgeSwipe) {
                    val dx = e.getX(i) - downX
                    val dy = Math.abs(e.getY(i) - downY)
                    if (dx > lay.size * 0.25f && dy < dx * 0.6f) {
                        edgeSwipe = false
                        if (drawing) {
                            drawing = false
                            strokes.removeAt(strokes.size - 1)
                        }
                        cancelPress()
                        listener.onDismiss()
                        return true
                    }
                    if (dx < -lay.size * 0.02f || dy > lay.size * 0.15f) edgeSwipe = false
                }
                if (drawing) {
                    val s = strokes.last()
                    for (h in 0 until e.historySize) s.add(e.getHistoricalX(i, h), e.getHistoricalY(i, h))
                    s.add(e.getX(i), e.getY(i))
                    invalidate()
                } else {
                    val slop = lay.size * 0.03f
                    val k = pressedKey
                    if (k != null && lay.keys[k]?.contains(e.getX(i), e.getY(i), slop) != true) cancelPress()
                    if (pressedChip >= 0 &&
                        lay.chipBoxes(chips.size).getOrNull(pressedChip)?.contains(e.getX(i), e.getY(i), slop) != true
                    ) cancelPress()
                }
            }

            MotionEvent.ACTION_UP -> {
                if (drawing) {
                    drawing = false
                    postDelayed(recognizeRunnable, IDLE_MS)
                } else {
                    val k = pressedKey
                    val c = pressedChip
                    cancelPress()
                    if (k != null && k != Key.DELETE) onKeyUp(k)
                    if (c >= 0) listener.onChip(c)
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                if (drawing) {
                    drawing = false
                    postDelayed(recognizeRunnable, IDLE_MS)
                }
                cancelPress()
            }
        }
        return true
    }

    private fun cancelPress() {
        removeCallbacks(repeatRunnable)
        pressedKey = null
        pressedChip = -1
        invalidate()
    }

    private fun onKeyUp(key: Key) {
        when (key) {
            // A new mode applies to the letter still on the canvas: just restart the timer.
            Key.MODE -> {
                listener.onKey(key)
                if (strokes.isNotEmpty()) {
                    removeCallbacks(recognizeRunnable)
                    postDelayed(recognizeRunnable, IDLE_MS)
                }
            }
            Key.SWITCH -> {
                resetInk()
                listener.onKey(key)
            }
            // Space, enter, accent and case first type the letter that is still drawn.
            else -> {
                flushInk()
                listener.onKey(key)
            }
        }
    }

    /** ⌫ removes the last stroke while drawing, otherwise deletes text (with auto-repeat). */
    private fun deleteOnce() {
        if (strokes.isNotEmpty()) {
            strokes.removeAt(strokes.size - 1)
            removeCallbacks(recognizeRunnable)
            if (strokes.isNotEmpty()) postDelayed(recognizeRunnable, IDLE_MS)
            invalidate()
        } else if (!deleteOnlyInk) {
            listener.onKey(Key.DELETE)
        }
    }

    private fun haptic() {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(recognizeRunnable)
        removeCallbacks(repeatRunnable)
        super.onDetachedFromWindow()
    }

    // ---- drawing -----------------------------------------------------------------------

    override fun onDraw(c: Canvas) {
        val lay = layout ?: return
        val s = lay.size
        c.drawColor(Color.BLACK)

        // drawing area
        fill.color = C_BG
        c.drawRoundRect(canvasRect, s * 0.06f, s * 0.06f, fill)

        // ink
        for (st in strokes) {
            if (st.n == 2) {
                c.drawPoint(st.pts[0], st.pts[1], inkPaint)
                continue
            }
            path.reset()
            path.moveTo(st.pts[0], st.pts[1])
            var i = 2
            while (i + 1 < st.n) {
                path.lineTo(st.pts[i], st.pts[i + 1])
                i += 2
            }
            c.drawPath(path, inkPaint)
        }

        drawTextLine(c, lay)
        if (strokes.isEmpty()) drawChips(c, lay)
        for ((key, r) in keyRects) drawKey(c, lay, key, r)
    }

    private fun drawTextLine(c: Canvas, lay: KeyboardLayout) {
        val b = lay.text
        val s = lay.size
        val err = errorText
        textPaint.textAlign = Paint.Align.LEFT
        if (err != null) {
            textPaint.textSize = s * 0.045f
            textPaint.color = C_WARN
            drawCentered(c, err, b.centerX, b.centerY)
            return
        }
        if (preview.isEmpty()) {
            textPaint.textSize = s * 0.05f
            textPaint.color = C_HINT
            drawCentered(c, hint, b.centerX, b.centerY, b.width)
            return
        }
        textPaint.textSize = s * 0.068f
        textPaint.color = C_TEXT
        val caretW = s * 0.008f
        val max = b.width - caretW * 3
        val n = textPaint.breakText(preview, false, max, null)
        val shown = preview.substring(preview.length - n)
        val w = textPaint.measureText(shown)
        val x = b.centerX - (w + caretW * 2) / 2f
        val baseline = baselineFor(b.centerY)
        c.drawText(shown, x, baseline, textPaint)
        fill.color = C_BTN_LIGHT
        val fm = textPaint.fontMetrics
        tmpRect.set(x + w + caretW, baseline + fm.ascent * 0.8f, x + w + caretW * 2, baseline + fm.descent * 0.6f)
        c.drawRect(tmpRect, fill)
    }

    private fun drawChips(c: Canvas, lay: KeyboardLayout) {
        if (chips.isEmpty()) return
        val boxes = lay.chipBoxes(chips.size)
        textPaint.textSize = lay.size * 0.058f
        for ((i, b) in boxes.withIndex()) {
            tmpRect.set(b.left, b.top, b.right, b.bottom)
            val r = b.height / 2f
            if (i == pressedChip) {
                fill.color = C_BTN_PRESSED
                c.drawRoundRect(tmpRect, r, r, fill)
            }
            outline.color = if (chipsAreAlternatives) C_BTN_LIGHT else C_DIS_LINE
            c.drawRoundRect(tmpRect, r, r, outline)
            textPaint.color = if (chipsAreAlternatives) Color.WHITE else C_PUNCT
            drawCentered(c, chips[i], b.centerX, b.centerY)
        }
    }

    private fun drawKey(c: Canvas, lay: KeyboardLayout, key: Key, r: RectF) {
        val pressed = key == pressedKey
        fill.color = when {
            pressed -> C_BTN_PRESSED
            key == Key.ENTER -> C_OK
            key == Key.SWITCH -> C_DIS
            else -> C_BTN
        }
        val rad = r.height() / 2f
        c.drawRoundRect(r, rad, rad, fill)

        val cx = r.centerX()
        val cy = r.centerY()
        val h = r.height()
        val fg = if (key == Key.ENTER && !pressed) C_OK_DARK else C_BTNTX
        icon.color = fg
        textPaint.color = fg
        textPaint.textSize = lay.size * 0.05f
        when (key) {
            Key.MODE -> drawCentered(c, modeLabel, cx, cy, r.width() * 0.9f)
            Key.CASE -> {
                if (caseDimmed) textPaint.color = C_BTNTX_DIM
                drawCentered(c, caseLabel, cx, cy)
            }
            Key.ACCENT -> {
                textPaint.textSize = lay.size * 0.058f
                drawCentered(c, "á", cx, cy)
            }
            Key.SPACE -> {
                val w = r.width() * 0.34f
                val hh = h * 0.2f
                path.reset()
                path.moveTo(cx - w / 2, cy - hh / 2)
                path.lineTo(cx - w / 2, cy + hh / 2)
                path.lineTo(cx + w / 2, cy + hh / 2)
                path.lineTo(cx + w / 2, cy - hh / 2)
                c.drawPath(path, icon)
            }
            Key.DELETE -> {
                val w = h * 0.66f
                val hh = h * 0.42f
                val l = cx - w / 2
                path.reset()
                path.moveTo(l, cy)
                path.lineTo(l + hh / 2, cy - hh / 2)
                path.lineTo(cx + w / 2, cy - hh / 2)
                path.lineTo(cx + w / 2, cy + hh / 2)
                path.lineTo(l + hh / 2, cy + hh / 2)
                path.close()
                val xc = cx + hh * 0.22f
                val xs = hh * 0.2f
                path.moveTo(xc - xs, cy - xs)
                path.lineTo(xc + xs, cy + xs)
                path.moveTo(xc + xs, cy - xs)
                path.lineTo(xc - xs, cy + xs)
                c.drawPath(path, icon)
            }
            Key.SWITCH -> {
                val w = h * 0.74f
                val hh = h * 0.48f
                tmpRect.set(cx - w / 2, cy - hh / 2, cx + w / 2, cy + hh / 2)
                c.drawRoundRect(tmpRect, hh * 0.18f, hh * 0.18f, icon)
                fill.color = fg
                val dot = h * 0.035f
                for (row in 0..1) for (col in 0..3) {
                    val dx = cx - w * 0.3f + col * w * 0.2f
                    val dy = cy - hh * 0.2f + row * hh * 0.24f
                    c.drawCircle(dx, dy, dot, fill)
                }
                path.reset()
                path.moveTo(cx - w * 0.2f, cy + hh * 0.27f)
                path.lineTo(cx + w * 0.2f, cy + hh * 0.27f)
                c.drawPath(path, icon)
            }
            Key.ENTER -> {
                val sz = h * 0.5f
                path.reset()
                if (enterIcon == EnterIcon.CHECK) {
                    path.moveTo(cx - sz * 0.45f, cy + sz * 0.02f)
                    path.lineTo(cx - sz * 0.12f, cy + sz * 0.33f)
                    path.lineTo(cx + sz * 0.48f, cy - sz * 0.3f)
                } else {
                    path.moveTo(cx + sz * 0.45f, cy - sz * 0.35f)
                    path.lineTo(cx + sz * 0.45f, cy + sz * 0.1f)
                    path.lineTo(cx - sz * 0.4f, cy + sz * 0.1f)
                    path.moveTo(cx - sz * 0.15f, cy - sz * 0.13f)
                    path.lineTo(cx - sz * 0.4f, cy + sz * 0.1f)
                    path.lineTo(cx - sz * 0.15f, cy + sz * 0.33f)
                }
                c.drawPath(path, icon)
            }
        }
    }

    /** Draws [text] centred on (cx, cy); shrinks it if it is wider than [maxWidth]. */
    private fun drawCentered(c: Canvas, text: String, cx: Float, cy: Float, maxWidth: Float = Float.MAX_VALUE) {
        val old = textPaint.textSize
        val w = textPaint.measureText(text)
        if (w > maxWidth) textPaint.textSize = old * maxWidth / w
        val align = textPaint.textAlign
        textPaint.textAlign = Paint.Align.CENTER
        c.drawText(text, cx, baselineFor(cy), textPaint)
        textPaint.textAlign = align
        textPaint.textSize = old
    }

    private fun baselineFor(cy: Float): Float {
        val fm = textPaint.fontMetrics
        return cy - (fm.ascent + fm.descent) / 2f
    }

    companion object {
        /** Same pause as IDLE_MS on the RP2350. */
        const val IDLE_MS = 700L
        const val REPEAT_DELAY_MS = 450L
        const val REPEAT_MS = 70L
        /** Width of the left edge where a swipe hides the keyboard (fraction of the screen). */
        private const val EDGE = 0.07f

        private val C_BG = Color.rgb(8, 10, 15)
        private val C_INK = Color.rgb(240, 240, 245)
        private val C_TEXT = Color.rgb(220, 210, 120)
        private val C_BTN = Color.rgb(0, 120, 115)
        private val C_BTN_LIGHT = Color.rgb(0, 190, 180)
        private val C_BTN_PRESSED = Color.rgb(0, 170, 160)
        private val C_BTNTX = Color.rgb(200, 255, 250)
        private val C_BTNTX_DIM = Color.rgb(110, 170, 165)
        private val C_HINT = Color.rgb(120, 130, 140)
        private val C_PUNCT = Color.rgb(190, 195, 205)
        private val C_DIS = Color.rgb(40, 44, 54)
        private val C_DIS_LINE = Color.rgb(70, 76, 90)
        private val C_OK = Color.rgb(80, 220, 120)
        private val C_OK_DARK = Color.rgb(10, 50, 25)
        private val C_WARN = Color.rgb(230, 120, 80)
    }
}
