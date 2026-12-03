package pl.cubetimer.core

import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * Rodzaj statystyki: średnia "aoN" (odrzucamy najlepsze i najgorsze) albo "moN" (zwykła średnia).
 */
data class AvgSpec(val n: Int, val isMean: Boolean) {
    val label: String get() = (if (isMean) "mo" else "ao") + n

    /** Ile wyników odrzucamy z każdej strony (jak csTimer: 5% w górę, minimum 1 dla ao5+). */
    val trim: Int get() = if (isMean || n < 5) 0 else ceil(n * 0.05).toInt()

    companion object {
        val MO3 = AvgSpec(3, true)
        val AO5 = AvgSpec(5, false)
        val AO12 = AvgSpec(12, false)
        val AO25 = AvgSpec(25, false)
        val AO50 = AvgSpec(50, false)
        val AO100 = AvgSpec(100, false)
        val AO1000 = AvgSpec(1000, false)
        val DEFAULTS = listOf(MO3, AO5, AO12, AO25, AO50, AO100, AO1000)

        fun parse(label: String): AvgSpec? {
            val l = label.lowercase()
            val n = l.drop(2).toIntOrNull() ?: return null
            if (n < 3) return null
            return when {
                l.startsWith("mo") -> AvgSpec(n, true)
                l.startsWith("ao") -> AvgSpec(n, false)
                else -> null
            }
        }
    }
}

data class StatLine(val spec: AvgSpec, val current: Long?, val best: Long?)

data class SessionStats(
    val count: Int,
    val dnfCount: Int,
    val bestSingle: Long?,
    val worstSingle: Long?,
    val meanAll: Long?,
    val lines: List<StatLine>,
    /** Ostatnie wyniki – od najnowszego. */
    val lastSolves: List<TimeEntry>,
    /** Odchylenie standardowe ułożeń bez DNF (w jednostkach statystyk). */
    val deviation: Long? = null,
) {
    companion object {
        val EMPTY = SessionStats(0, 0, null, null, null, emptyList(), emptyList(), null)
    }
}

object Stats {

    /** Wartość efektywna w "jednostkach statystyk": ms dla czasów, setne ruchu dla FMC. */
    fun valueOf(e: TimeEntry, moves: Boolean): Long =
        if (moves) {
            if (e.penalty == Penalty.DNF) DNF_VALUE else e.timeMs * 100
        } else e.effective

    /** Liczy jedną średnią z dokładnie [spec.n] wartości (w kolejności dowolnej). */
    fun average(values: List<Long>, spec: AvgSpec, moves: Boolean = false): Long? {
        if (values.size != spec.n) return null
        val sorted = values.sorted()
        return averageOfSorted(sorted, spec, moves)
    }

    private fun averageOfSorted(sorted: List<Long>, spec: AvgSpec, moves: Boolean): Long {
        val t = spec.trim
        val n = sorted.size
        // DNF ma wartość maksymalną, więc ląduje na końcu listy.
        if (sorted[n - 1 - t] == DNF_VALUE) return DNF_VALUE
        var sum = 0.0
        for (i in t until n - t) sum += sorted[i]
        val mean = sum / (n - 2 * t)
        return round(mean, moves)
    }

    private fun round(mean: Double, moves: Boolean): Long =
        if (moves) mean.roundToLong() else TimeFormat.roundAverage(mean)

    /** Bieżąca średnia: z ostatnich N ułożeń (lista chronologiczna, najstarsze pierwsze). */
    fun current(values: List<Long>, spec: AvgSpec, moves: Boolean = false): Long? {
        if (values.size < spec.n) return null
        return average(values.subList(values.size - spec.n, values.size), spec, moves)
    }

    /**
     * Najlepsza średnia w całej historii (okno przesuwne).
     * Utrzymujemy posortowaną kopię okna, więc koszt to ~O(liczba ułożeń × N) – dla ao1000
     * i kilkunastu tysięcy ułożeń to ułamek sekundy.
     */
    fun best(values: List<Long>, spec: AvgSpec, moves: Boolean = false): Long? {
        val n = spec.n
        if (values.size < n) return null
        val window = ArrayList<Long>(n + 1)
        for (i in 0 until n) insertSorted(window, values[i])
        var best = averageOfSorted(window, spec, moves)
        for (i in n until values.size) {
            removeSorted(window, values[i - n])
            insertSorted(window, values[i])
            val avg = averageOfSorted(window, spec, moves)
            if (avg < best) best = avg
        }
        return best
    }

    /** Wszystkie kolejne średnie (do wykresów i historii) – element i odpowiada oknu kończącemu się na i. */
    fun rolling(values: List<Long>, spec: AvgSpec, moves: Boolean = false): List<Long?> {
        val n = spec.n
        val out = ArrayList<Long?>(values.size)
        if (values.size < n) {
            repeat(values.size) { out.add(null) }
            return out
        }
        repeat(n - 1) { out.add(null) }
        val window = ArrayList<Long>(n + 1)
        for (i in 0 until n) insertSorted(window, values[i])
        out.add(averageOfSorted(window, spec, moves))
        for (i in n until values.size) {
            removeSorted(window, values[i - n])
            insertSorted(window, values[i])
            out.add(averageOfSorted(window, spec, moves))
        }
        return out
    }

    private fun insertSorted(list: ArrayList<Long>, v: Long) {
        var idx = list.binarySearch(v)
        if (idx < 0) idx = -idx - 1
        list.add(idx, v)
    }

    private fun removeSorted(list: ArrayList<Long>, v: Long) {
        val idx = list.binarySearch(v)
        if (idx >= 0) list.removeAt(idx)
    }

    /** Pełne podsumowanie dla listy ułożeń posortowanej chronologicznie. */
    fun summarize(
        entries: List<TimeEntry>,
        specs: List<AvgSpec>,
        moves: Boolean = false,
        lastCount: Int = 5,
    ): SessionStats {
        if (entries.isEmpty()) return SessionStats.EMPTY.copy(
            lines = specs.map { StatLine(it, null, null) }
        )
        val values = entries.map { valueOf(it, moves) }
        val ok = values.filter { it != DNF_VALUE }
        val meanAll = if (ok.isEmpty()) null else round(ok.average(), moves)
        val deviation = if (ok.size < 2) null else {
            val m = ok.average()
            var acc = 0.0
            for (v in ok) acc += (v - m) * (v - m)
            round(kotlin.math.sqrt(acc / (ok.size - 1)), moves)
        }
        return SessionStats(
            count = entries.size,
            dnfCount = values.size - ok.size,
            bestSingle = ok.minOrNull(),
            worstSingle = ok.maxOrNull(),
            meanAll = meanAll,
            lines = specs.map { StatLine(it, current(values, it, moves), best(values, it, moves)) },
            lastSolves = entries.takeLast(lastCount).reversed(),
            deviation = deviation,
        )
    }
}
