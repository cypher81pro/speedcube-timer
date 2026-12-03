package pl.cubetimer.core

/** Układ scrambla do wyświetlenia. */
object ScrambleFormat {

    /**
     * Megaminx: każda linijka MUSI kończyć się ruchem U / U' (notacja Pochmanna, 7 linii).
     * Niezależnie od tego, czy generator wstawił znaki nowej linii, składamy linie od nowa:
     * ruchy zbieramy aż do ruchu zaczynającego się od "U".
     */
    fun megaminxLines(scramble: String): List<String> {
        val tokens = scramble.split(Regex("\\s+")).filter { it.isNotBlank() }
        val lines = mutableListOf<String>()
        val cur = mutableListOf<String>()
        for (t in tokens) {
            cur += t
            if (t.startsWith("U")) {
                lines += cur.joinToString(" ")
                cur.clear()
            }
        }
        if (cur.isNotEmpty()) lines += cur.joinToString(" ")
        return lines
    }

    /** Linie scrambla dla danej konkurencji (null = zwykłe zawijanie tekstu). */
    fun fixedLines(eventId: String, scramble: String): List<String>? = when (eventId) {
        "minx", "kilominx" -> megaminxLines(scramble)
        else -> null
    }
}
