package cz.touchkeyboard.wear.recognizer

/**
 * Strokes → best character + the other classes in order of likelihood.
 * Pure Kotlin (no Android classes).
 */
class HandwritingRecognizer(private val net: EmnistNet) {

    private val rasterizer = InkRasterizer()

    class Result(
        /** Best character among the allowed ones. */
        val best: Char,
        /** All other characters, most likely first (not filtered by mode). */
        val others: List<Char>,
        /** Softmax probability of [best] among the allowed characters. */
        val confidence: Float,
    )

    /**
     * @param strokes flat x/y arrays in board units (see [InkRasterizer]).
     * @param allowed characters the current mode may produce (ALL / ABC / 123).
     */
    @Synchronized
    fun recognize(strokes: List<FloatArray>, allowed: (Char) -> Boolean): Result? {
        if (isTap(strokes)) return null
        val x = rasterizer.rasterize(strokes) ?: return null
        val logits = net.logits(x)
        val best = net.best(logits, allowed)
        if (best < 0) return null
        val others = net.ranking(logits).filter { it != best }.map { net.classes[it] }
        return Result(net.classes[best], others, net.confidence(logits, best, allowed))
    }

    /** A touch that barely moved is not a character (avoids typing garbage on a stray tap). */
    private fun isTap(strokes: List<FloatArray>): Boolean {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (s in strokes) {
            var i = 0
            while (i + 1 < s.size) {
                minX = minOf(minX, s[i]); maxX = maxOf(maxX, s[i])
                minY = minOf(minY, s[i + 1]); maxY = maxOf(maxY, s[i + 1])
                i += 2
            }
        }
        if (minX > maxX) return true
        return maxX - minX < TAP_SIZE && maxY - minY < TAP_SIZE
    }

    companion object {
        /** In board units (the RP2350 screen is 240 wide). */
        const val TAP_SIZE = 6f
    }
}
