package pl.cubetimer.core

enum class Penalty(val code: Int) {
    NONE(0), PLUS2(1), DNF(2);

    companion object {
        fun fromCode(c: Int): Penalty = entries.firstOrNull { it.code == c } ?: NONE
    }
}

/** Wartość specjalna oznaczająca DNF w obliczeniach statystyk. */
const val DNF_VALUE: Long = Long.MAX_VALUE

/**
 * Lekka reprezentacja ułożenia używana do statystyk (bez scrambla i komentarza).
 * [timeMs] to czas surowy, BEZ doliczonej kary.
 */
data class TimeEntry(
    val id: Long,
    val timeMs: Long,
    val penalty: Penalty,
    val date: Long,
    val comment: String = "",
) {
    /** Czas do statystyk: z karą +2, a DNF = [DNF_VALUE]. */
    val effective: Long
        get() = when (penalty) {
            Penalty.NONE -> timeMs
            Penalty.PLUS2 -> timeMs + 2000
            Penalty.DNF -> DNF_VALUE
        }
}

/** Ułożenie w postaci pośredniej – tak wychodzi z importu i trafia do bazy. */
data class SolveRecord(
    val uuid: String,
    val event: String,
    val timeMs: Long,
    val penalty: Penalty,
    val date: Long,
    val scramble: String,
    val comment: String,
    val source: String,
)
