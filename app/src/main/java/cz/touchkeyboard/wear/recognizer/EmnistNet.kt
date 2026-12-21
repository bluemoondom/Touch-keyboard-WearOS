package cz.touchkeyboard.wear.recognizer

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Kotlin port of `EmnistNet` from micropython-touch-keyboard (main.py).
 *
 * MLP 784 → hidden → classes, int8 weights, ReLU hidden layer quantised to 0..255.
 * File format EMK2 (little endian):
 *   "EMK2", u16 nIn, u16 nHidden, u16 nOut, f32 s1, f32 hs, f32 s2,
 *   u8 W1[nHidden*nIn] (value + 128), f32 b1[nHidden],
 *   u8 W2[nOut*nHidden] (value + 128), f32 b2[nOut], ASCII class map[nOut]
 *
 * Pure Kotlin (no Android classes) so it can be tested on a desktop JVM.
 */
class EmnistNet(bytes: ByteArray) {
    val nIn: Int
    val nHidden: Int
    val nOut: Int
    /** One character per output class, e.g. "0123456789ABC…abdefghnqrt". */
    val classes: String

    private val s1: Float
    private val hs: Float
    private val s2: Float
    private val w1: ByteArray   // signed, already shifted by -128
    private val b1: FloatArray
    private val w2: ByteArray
    private val b2: FloatArray

    init {
        if (bytes.size < 22) throw IllegalArgumentException("Weights file is too short")
        val magic = String(bytes, 0, 4, Charsets.US_ASCII)
        if (magic != "EMK2") throw IllegalArgumentException("Unsupported weights format '$magic' (expected EMK2)")
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(4)
        nIn = bb.short.toInt() and 0xFFFF
        nHidden = bb.short.toInt() and 0xFFFF
        nOut = bb.short.toInt() and 0xFFFF
        s1 = bb.float
        hs = bb.float
        s2 = bb.float
        val need = 22 + nHidden * nIn + 4 * nHidden + nOut * nHidden + 4 * nOut + nOut
        if (bytes.size < need) throw IllegalArgumentException("Weights file is damaged (${bytes.size} < $need bytes)")
        w1 = ByteArray(nHidden * nIn)
        bb.get(w1)
        shift(w1)
        b1 = FloatArray(nHidden) { bb.float }
        w2 = ByteArray(nOut * nHidden)
        bb.get(w2)
        shift(w2)
        b2 = FloatArray(nOut) { bb.float }
        val map = ByteArray(nOut)
        bb.get(map)
        classes = String(map, Charsets.US_ASCII)
    }

    /** Stored as u8 = w + 128; flipping the top bit gives w as a signed byte. */
    private fun shift(a: ByteArray) {
        for (i in a.indices) a[i] = (a[i].toInt() xor 0x80).toByte()
    }

    /**
     * Raw class scores for a 28×28 image (row-major, 0..255, ink = high).
     * Same arithmetic as `EmnistNet.predict` in main.py (single precision floats).
     */
    fun logits(x: IntArray): FloatArray {
        require(x.size == nIn) { "Expected $nIn inputs, got ${x.size}" }
        val k1 = s1 / 255f
        val hq = IntArray(nHidden)
        for (j in 0 until nHidden) {
            var acc = 0
            val base = j * nIn
            for (i in 0 until nIn) {
                val xi = x[i]
                if (xi != 0) acc += xi * w1[base + i]
            }
            val v = acc * k1 + b1[j]
            hq[j] = when {
                v <= 0f -> 0
                v >= hs -> 255
                else -> (v / hs * 255f + 0.5f).toInt()
            }
        }
        val k2 = s2 * hs / 255f
        return FloatArray(nOut) { o ->
            var acc = 0
            val base = o * nHidden
            for (j in 0 until nHidden) {
                val h = hq[j]
                if (h != 0) acc += h * w2[base + j]
            }
            acc * k2 + b2[o]
        }
    }

    /** Class indices ordered from the most to the least likely. */
    fun ranking(logits: FloatArray): List<Int> =
        logits.indices.sortedByDescending { logits[it] }

    /** Best class among those whose character passes [allowed]; -1 if none does. */
    fun best(logits: FloatArray, allowed: (Char) -> Boolean): Int {
        var bi = -1
        var bs = Float.NEGATIVE_INFINITY
        for (c in logits.indices) {
            if (allowed(classes[c]) && logits[c] > bs) {
                bs = logits[c]
                bi = c
            }
        }
        return bi
    }

    /** Softmax probability of [cls] within the allowed classes (as shown on the RP2350). */
    fun confidence(logits: FloatArray, cls: Int, allowed: (Char) -> Boolean): Float {
        if (cls < 0) return 0f
        val top = logits[cls]
        var total = 0.0
        for (c in logits.indices) {
            if (allowed(classes[c])) total += Math.exp((logits[c] - top).toDouble())
        }
        return (1.0 / total).toFloat()
    }
}
