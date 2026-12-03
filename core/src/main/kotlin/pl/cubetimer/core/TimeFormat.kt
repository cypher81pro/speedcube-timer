package pl.cubetimer.core

import kotlin.math.roundToLong

object TimeFormat {

    /**
     * Formatuje czas w ms. Domyślnie obcina do setnych (jak Stackmat i WCA dla pojedynczych).
     * [decimals]: 0, 1, 2 lub 3.
     */
    fun format(ms: Long, decimals: Int = 2): String {
        if (ms == DNF_VALUE) return "DNF"
        if (ms < 0) return "-"
        val totalSec = ms / 1000
        val frac = ms % 1000
        val minutes = totalSec / 60
        val seconds = totalSec % 60
        val fracStr = when (decimals) {
            0 -> ""
            1 -> "." + (frac / 100).toString()
            2 -> "." + (frac / 10).toString().padStart(2, '0')
            else -> "." + frac.toString().padStart(3, '0')
        }
        return if (minutes > 0) {
            "$minutes:${seconds.toString().padStart(2, '0')}$fracStr"
        } else {
            "$seconds$fracStr"
        }
    }

    /** Wynik pojedynczego ułożenia z uwzględnieniem kary, np. "12.34+" lub "DNF(12.34)". */
    fun formatSolve(timeMs: Long, penalty: Penalty, decimals: Int = 2, moves: Boolean = false): String {
        val base = if (moves) timeMs.toString() else format(timeMs, decimals)
        return when (penalty) {
            Penalty.NONE -> base
            Penalty.PLUS2 -> if (moves) base else format(timeMs + 2000, decimals) + "+"
            Penalty.DNF -> "DNF($base)"
        }
    }

    /** Formatuje wynik statystyki (średnia) – wartość efektywna lub DNF. */
    fun formatStat(value: Long?, decimals: Int = 2, moves: Boolean = false): String {
        if (value == null) return "-"
        if (value == DNF_VALUE) return "DNF"
        if (moves) {
            // dla FMC średnie trzymamy w setnych ruchu (jak WCA): 2433 -> 24.33
            return if (value % 100 == 0L) (value / 100).toString() else "%.2f".format(value / 100.0)
        }
        return format(value, decimals)
    }

    /** Zaokrąglenie średniej do setnych sekundy (WCA: zaokrąglenie do najbliższej). */
    fun roundAverage(ms: Double): Long = ((ms / 10.0).roundToLong()) * 10

    /**
     * Parsuje ręcznie wpisany czas. Akceptuje:
     *  - "1234"     -> 12.34 (styl csTimer: same cyfry, dwie ostatnie to setne)
     *  - "12.34", "12,34", "12.345"
     *  - "1:02.34", "1:02", "1:02:03.45"
     * Zwraca ms albo null, gdy nie da się odczytać.
     */
    fun parse(input: String): Long? {
        val s = input.trim().replace(',', '.')
        if (s.isEmpty()) return null
        if (s.all { it.isDigit() }) {
            if (s.length > 9) return null
            // cyfry: [[hh]mm]ss cc
            val padded = s.padStart(3, '0')
            val cs = padded.takeLast(2).toLong()
            val rest = padded.dropLast(2)
            val secPart = rest.takeLast(2).toLong()
            val minPart = rest.dropLast(2).ifEmpty { "0" }.toLong()
            if (rest.length > 2 && secPart >= 60) return null
            return minPart * 60_000 + secPart * 1000 + cs * 10
        }
        val parts = s.split(':')
        if (parts.size > 3) return null
        return try {
            val secStr = parts.last()
            if (secStr.isEmpty()) return null
            val sec = secStr.toDouble()
            if (sec < 0) return null
            if (parts.size > 1 && sec >= 60) return null
            var total = (sec * 1000).roundToLong()
            if (parts.size >= 2) total += parts[parts.size - 2].toLong() * 60_000
            if (parts.size == 3) total += parts[0].toLong() * 3_600_000
            total
        } catch (e: NumberFormatException) {
            null
        }
    }
}
