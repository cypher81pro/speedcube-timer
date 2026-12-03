package pl.cubetimer.core

/** Format rundy na zawodach WCA – decyduje o tym, co liczy licznik zawodów. */
enum class RoundFormat { AO5, MO3, BO3, BO1 }

/**
 * Definicja konkurencji.
 *
 * @param id identyfikator zgodny z WCA (np. "333", "minx", "pyram"), dzięki czemu
 *           wyniki oficjalne z API WCA dopasowują się bez tłumaczenia.
 * @param tnoodleKey nazwa stałej z PuzzleRegistry w TNoodle (null = brak scramblera).
 * @param isMoves wynik to liczba ruchów (FMC), a nie czas.
 */
data class EventDef(
    val id: String,
    val name: String,
    val shortName: String,
    val format: RoundFormat,
    val tnoodleKey: String?,
    val isWca: Boolean = true,
    val isMoves: Boolean = false,
    val isMultiBlind: Boolean = false,
)

object Events {
    val all: List<EventDef> = listOf(
        EventDef("333", "3x3x3", "3x3", RoundFormat.AO5, "THREE"),
        EventDef("222", "2x2x2", "2x2", RoundFormat.AO5, "TWO"),
        EventDef("444", "4x4x4", "4x4", RoundFormat.AO5, "FOUR"),
        EventDef("555", "5x5x5", "5x5", RoundFormat.AO5, "FIVE"),
        EventDef("666", "6x6x6", "6x6", RoundFormat.MO3, "SIX"),
        EventDef("777", "7x7x7", "7x7", RoundFormat.MO3, "SEVEN"),
        EventDef("333bf", "3x3x3 Blindfolded", "3BLD", RoundFormat.BO3, "THREE_NI"),
        EventDef("333fm", "3x3x3 Fewest Moves", "FMC", RoundFormat.MO3, "THREE_FM", isMoves = true),
        EventDef("333oh", "3x3x3 One-Handed", "OH", RoundFormat.AO5, "THREE"),
        EventDef("clock", "Clock", "Clock", RoundFormat.AO5, "CLOCK"),
        EventDef("minx", "Megaminx", "Mega", RoundFormat.AO5, "MEGA"),
        EventDef("pyram", "Pyraminx", "Pyra", RoundFormat.AO5, "PYRA"),
        EventDef("skewb", "Skewb", "Skewb", RoundFormat.AO5, "SKEWB"),
        EventDef("sq1", "Square-1", "SQ1", RoundFormat.AO5, "SQ1"),
        EventDef("444bf", "4x4x4 Blindfolded", "4BLD", RoundFormat.BO3, "FOUR_NI"),
        EventDef("555bf", "5x5x5 Blindfolded", "5BLD", RoundFormat.BO3, "FIVE_NI"),
        EventDef("333mbf", "3x3x3 Multi-Blind", "MBLD", RoundFormat.BO1, "THREE_NI", isMultiBlind = true),
        EventDef("fto", "Face-Turning Octahedron", "FTO", RoundFormat.AO5, "FTO"),
        EventDef("kilominx", "Kilominx", "Kilo", RoundFormat.AO5, null, isWca = false),
        EventDef("other", "Inne", "Inne", RoundFormat.AO5, null, isWca = false),
    )

    private val byId = all.associateBy { it.id }

    fun get(id: String): EventDef = byId[id] ?: byId.getValue("other")
    fun exists(id: String): Boolean = byId.containsKey(id)
}
