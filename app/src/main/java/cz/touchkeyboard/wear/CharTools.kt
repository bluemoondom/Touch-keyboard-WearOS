package cz.touchkeyboard.wear

/** Which characters the recogniser may return (the RP2350's ALL / ABC / 123). */
enum class InputMode {
    ALL, LETTERS, DIGITS;

    fun allows(c: Char): Boolean = when (this) {
        ALL -> true
        LETTERS -> c.isLetter()
        DIGITS -> c.isDigit()
    }

    fun next(): InputMode = values()[(ordinal + 1) % values().size]
}

/** AUTO follows the text field (capital at the start of a sentence), UPPER = caps lock. */
enum class CaseMode {
    AUTO, UPPER, LOWER;

    fun next(): CaseMode = values()[(ordinal + 1) % values().size]

    val label: String
        get() = when (this) {
            AUTO -> "Aa"
            UPPER -> "AA"
            LOWER -> "aa"
        }
}

/** Pure helpers (no Android classes), tested on the JVM. */
object CharTools {

    /** Accent cycles, Czech first, then French and German. The base letter closes the cycle. */
    private val CYCLES = listOf(
        "aáàâä", "cčç", "dď", "eéěèêë", "iíîï", "nň", "oóôö",
        "rř", "sšß", "tť", "uúůùûü", "yýÿ", "zž",
    )

    /** e → é → ě → è → ê → ë → e …; null if the character has no accented forms. */
    fun nextAccent(c: Char): Char? {
        val upper = c.isUpperCase()
        val lower = c.lowercaseChar()
        for (cycle in CYCLES) {
            val i = cycle.indexOf(lower)
            if (i < 0) continue
            var j = (i + 1) % cycle.length
            // ß has no capital in everyday use, skip it after a capital S
            if (upper && cycle[j] == 'ß') j = (j + 1) % cycle.length
            return if (upper) cycle[j].uppercaseChar() else cycle[j]
        }
        return null
    }

    /**
     * The network returns capitals (and a few lower-case classes such as a, b, d);
     * the case actually typed is decided by the case key and the text field.
     */
    fun applyCase(c: Char, mode: CaseMode, capitalHere: Boolean): Char {
        if (!c.isLetter()) return c
        return when (mode) {
            CaseMode.UPPER -> c.uppercaseChar()
            CaseMode.LOWER -> c.lowercaseChar()
            CaseMode.AUTO -> if (capitalHere) c.uppercaseChar() else c.lowercaseChar()
        }
    }

    /**
     * Alternatives offered after a character was typed: the other likely classes,
     * in the case that would be typed, without duplicates (O/o, 0) and without the typed one.
     */
    fun alternatives(
        typed: String,
        others: List<Char>,
        mode: CaseMode,
        capitalHere: Boolean,
        digitsOnly: Boolean,
        max: Int,
    ): List<String> {
        val out = ArrayList<String>(max)
        for (c in others) {
            if (digitsOnly && !c.isDigit()) continue
            val s = applyCase(c, mode, capitalHere).toString()
            if (s == typed || s in out) continue
            out.add(s)
            if (out.size == max) break
        }
        return out
    }

    /** Quick punctuation shown in the chip row when there is nothing to correct. */
    fun punctuation(kind: FieldKind): List<String> = when (kind) {
        FieldKind.EMAIL -> listOf("@", ".", "-", "_", ",")
        FieldKind.URI -> listOf(".", "/", ":", "-", "_")
        FieldKind.NUMBER -> listOf(".", ",", "-", "+", ":")
        FieldKind.PHONE -> listOf("+", "*", "#", "-", ",")
        FieldKind.TEXT -> listOf(".", ",", "?", "!", "@")
    }
}

enum class FieldKind { TEXT, EMAIL, URI, NUMBER, PHONE }
