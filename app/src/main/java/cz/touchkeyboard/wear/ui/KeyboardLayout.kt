package cz.touchkeyboard.wear.ui

import kotlin.math.min
import kotlin.math.sqrt

enum class Key { MODE, ACCENT, SPACE, DELETE, SWITCH, CASE, ENTER }

class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2f
    val centerY get() = (top + bottom) / 2f
    fun contains(x: Float, y: Float, slop: Float = 0f) =
        x >= left - slop && x <= right + slop && y >= top - slop && y <= bottom + slop
}

/**
 * Geometry for a round screen, like the RP2350 version: text at the top, drawing area
 * in the middle, keys along the bottom arc. Everything is a fraction of the screen size,
 * so it fits any round watch. Pure Kotlin (no Android classes).
 */
class KeyboardLayout(width: Int, height: Int, val showSwitchKey: Boolean) {

    /** Side of the square the round screen lives in. */
    val size = min(width, height).toFloat()
    val originX = (width - size) / 2f
    val originY = (height - size) / 2f

    val text: Box = box(0.20f, 0.075f, 0.80f, 0.175f)
    val canvas: Box = box(0.05f, 0.275f, 0.95f, 0.67f)
    val keys: Map<Key, Box>

    private val chipTop = 0.185f
    private val chipBottom = 0.265f

    init {
        val k = LinkedHashMap<Key, Box>()
        row(0.685f, 0.795f, listOf(Key.MODE to 1f, Key.ACCENT to 0.8f, Key.SPACE to 1.45f, Key.DELETE to 1f), k)
        val second = if (showSwitchKey) listOf(Key.SWITCH to 1f, Key.CASE to 1f, Key.ENTER to 1f)
        else listOf(Key.CASE to 1f, Key.ENTER to 1f)
        row(0.81f, 0.918f, second, k)
        keys = k
    }

    fun keyAt(x: Float, y: Float): Key? {
        val slop = size * 0.008f
        return keys.entries.firstOrNull { it.value.contains(x, y, slop) }?.key
    }

    /** Boxes for [count] chips, centred in the chip row. */
    fun chipBoxes(count: Int): List<Box> {
        if (count <= 0) return emptyList()
        val gap = 0.012f
        val usable = 2f * (halfChord(chipTop) - MARGIN)
        val slot = (usable - gap * (MAX_CHIPS - 1)) / MAX_CHIPS
        val total = slot * count + gap * (count - 1)
        var x = 0.5f - total / 2f
        return List(count) {
            val b = box(x, chipTop, x + slot, chipBottom)
            x += slot + gap
            b
        }
    }

    fun chipAt(x: Float, y: Float, count: Int): Int =
        chipBoxes(count).indexOfFirst { it.contains(x, y, size * 0.006f) }

    /** Keys of one row share the chord width at the row edge farther from the centre. */
    private fun row(top: Float, bottom: Float, weights: List<Pair<Key, Float>>, into: MutableMap<Key, Box>) {
        val edge = if (Math.abs(top - 0.5f) > Math.abs(bottom - 0.5f)) top else bottom
        val usable = 2f * (halfChord(edge) - MARGIN)
        val gap = 0.014f
        val unit = (usable - gap * (weights.size - 1)) / weights.sumOf { it.second.toDouble() }.toFloat()
        var x = 0.5f - usable / 2f
        for ((key, w) in weights) {
            into[key] = box(x, top, x + unit * w, bottom)
            x += unit * w + gap
        }
    }

    /** Half the width of the round screen at height y (both as fractions of the size). */
    private fun halfChord(y: Float): Float {
        val d = y - 0.5f
        return sqrt(maxOf(0f, 0.25f - d * d))
    }

    private fun box(l: Float, t: Float, r: Float, b: Float) =
        Box(originX + l * size, originY + t * size, originX + r * size, originY + b * size)

    companion object {
        const val MAX_CHIPS = 5
        private const val MARGIN = 0.02f
    }
}
