package cz.touchkeyboard.wear.recognizer

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Turns finger strokes into the 28×28 input of [EmnistNet], exactly like
 * `pen_dot` / `pen_line` / `rasterize` in micropython-touch-keyboard.
 *
 * Coordinates are "board units": the RP2350's 240×240 round screen, pen radius 5.
 * The watch scales its touch points into these units, so a letter drawn across the
 * watch canvas produces the same image the network saw on the RP2350.
 *
 * Pure Kotlin (no Android classes) so it can be tested on a desktop JVM.
 */
class InkRasterizer(private val size: Int = BOARD_SIZE, private val penRadius: Int = PEN_RADIUS) {

    private val ink = BooleanArray(size * size)
    private var bx0 = 0
    private var by0 = 0
    private var bx1 = 0
    private var by1 = 0

    /**
     * @param strokes each stroke is a flat array x0, y0, x1, y1, … in board units.
     * @return 784 values 0..255, or null if there is (almost) no ink.
     */
    fun rasterize(strokes: List<FloatArray>): IntArray? {
        ink.fill(false)
        bx0 = 1000; by0 = 1000; bx1 = -1; by1 = -1
        for (s in strokes) {
            if (s.size < 2) continue
            var lx = s[0].roundToInt()
            var ly = s[1].roundToInt()
            dot(lx, ly)                              // pen_dot on touch-down
            var i = 2
            while (i + 1 < s.size) {
                val x = s[i].roundToInt()
                val y = s[i + 1].roundToInt()
                line(lx, ly, x, y)                   // pen_line between samples
                lx = x; ly = y
                i += 2
            }
        }
        return toInput()
    }

    private fun dot(x: Int, y: Int) {
        val r = penRadius
        for (dy in -r..r) {
            val yy = y + dy
            if (yy < 0 || yy >= size) continue
            val a = sqrt((r * r - dy * dy).toDouble()).toInt()
            val x0 = max(0, x - a)
            val x1 = min(size - 1, x + a)
            val row = yy * size
            for (xx in x0..x1) ink[row + xx] = true
        }
        if (x - r < bx0) bx0 = max(0, x - r)
        if (y - r < by0) by0 = max(0, y - r)
        if (x + r > bx1) bx1 = min(size - 1, x + r)
        if (y + r > by1) by1 = min(size - 1, y + r)
    }

    private fun line(x0: Int, y0: Int, x1: Int, y1: Int) {
        val d = max(Math.abs(x1 - x0), Math.abs(y1 - y0))
        if (d == 0) {
            dot(x1, y1)
            return
        }
        // Python's // rounds towards minus infinity, hence floorDiv.
        var i = 0
        while (i <= d) {
            dot(x0 + Math.floorDiv((x1 - x0) * i, d), y0 + Math.floorDiv((y1 - y0) * i, d))
            i += 2
        }
    }

    private fun toInput(): IntArray? {
        val bw = bx1 - bx0 + 1
        val bh = by1 - by0 + 1
        if (bw < 3 || bh < 3) return null
        val side = max(bw, bh)
        val tw = max(1, (bw * 20 + side / 2) / side)
        val th = max(1, (bh * 20 + side / 2) / side)

        val grid = IntArray(tw * th)
        for (gy in 0 until th) {
            val y0 = by0 + bh * gy / th
            var y1 = by0 + bh * (gy + 1) / th
            if (y1 <= y0) y1 = y0 + 1
            for (gx in 0 until tw) {
                val x0 = bx0 + bw * gx / tw
                var x1 = bx0 + bw * (gx + 1) / tw
                if (x1 <= x0) x1 = x0 + 1
                var cnt = 0
                for (yy in y0 until y1) {
                    val row = yy * size
                    for (xx in x0 until x1) if (ink[row + xx]) cnt++
                }
                val area = (y1 - y0) * (x1 - x0)
                grid[gy * tw + gx] = min(255, cnt * 510 / area)
            }
        }

        var sg = 0L
        var sx = 0L
        var sy = 0L
        for (gy in 0 until th) for (gx in 0 until tw) {
            val g = grid[gy * tw + gx]
            sg += g; sx += g.toLong() * gx; sy += g.toLong() * gy
        }
        if (sg == 0L) return null
        val comx = sx.toDouble() / sg
        val comy = sy.toDouble() / sg
        val ox = (14 - comx + 0.5).toInt().coerceIn(0, 28 - tw)
        val oy = (14 - comy + 0.5).toInt().coerceIn(0, 28 - th)

        val out = IntArray(28 * 28)
        for (gy in 0 until th) {
            val dst = (gy + oy) * 28 + ox
            val src = gy * tw
            for (gx in 0 until tw) out[dst + gx] = grid[src + gx]
        }
        return out
    }

    companion object {
        const val BOARD_SIZE = 240
        const val PEN_RADIUS = 5
    }
}
