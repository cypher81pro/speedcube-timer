package pl.cubetimer.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID

class ImportException(message: String) : Exception(message)

/** Jedna grupa ułożeń z importowanego pliku (sesja csTimer / kategoria Cubic Timer). */
data class ImportGroup(
    val key: String,
    val name: String,
    val suggestedEvent: String,
    val solves: List<SolveRecord>,
)

data class ImportResult(val formatName: String, val groups: List<ImportGroup>) {
    val totalSolves: Int get() = groups.sumOf { it.solves.size }
}

object Importers {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(text: String): ImportResult {
        val t = text.trimStart('﻿', ' ', '\n', '\r', '\t')
        return when {
            t.startsWith("{") && t.contains("\"format\"") && t.contains(NativeBackup.FORMAT_ID) ->
                NativeBackup.parse(t)
            t.startsWith("{") -> parseCsTimer(t)
            t.startsWith("\"Puzzle\"") || t.startsWith("Puzzle;") -> parseTwistyCsv(t)
            else -> throw ImportException(
                "Nie rozpoznano formatu pliku. Obsługiwane: eksport csTimer (.txt/.json), " +
                    "kopia Cubic Timer / Twisty Timer (.txt/.csv) i kopia tej aplikacji."
            )
        }
    }

    private fun stableUuid(vararg parts: Any): String =
        UUID.nameUUIDFromBytes(parts.joinToString("|").toByteArray()).toString()

    // ---------------------------------------------------------------- csTimer

    /** Typ scrambla csTimer -> id konkurencji. */
    private val csTimerScrTypes = mapOf(
        "333" to "333", "" to "333",
        "222so" to "222", "222o" to "222",
        "444wca" to "444", "444o" to "444",
        "555wca" to "555", "666wca" to "666", "777wca" to "777",
        "333ni" to "333bf", "444bld" to "444bf", "555bld" to "555bf", "r3ni" to "333mbf",
        "333fm" to "333fm", "333oh" to "333oh",
        "clkwca" to "clock", "mgmp" to "minx", "pyrso" to "pyram", "skbso" to "skewb",
        "sqrs" to "sq1", "klmp" to "kilominx", "ftoso" to "fto", "fto" to "fto",
    )

    private fun guessEventFromName(name: String): String? {
        val n = name.lowercase()
        return when {
            "mirror" in n || "guil" in n || "gulid" in n || "relay" in n -> "other"
            "kilo" in n -> "kilominx"
            "fto" in n || "octa" in n -> "fto"
            else -> null
        }
    }

    fun parseCsTimer(text: String): ImportResult {
        val root = try {
            json.parseToJsonElement(text).jsonObject
        } catch (e: Exception) {
            throw ImportException("Plik csTimer jest uszkodzony (niepoprawny JSON).")
        }
        val sessionData: JsonObject? = root["properties"]?.let { props ->
            val sd = (props as? JsonObject)?.get("sessionData") ?: return@let null
            when (sd) {
                is JsonPrimitive -> sd.contentOrNull?.let {
                    runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull()
                }
                is JsonObject -> sd
                else -> null
            }
        }
        val groups = mutableListOf<ImportGroup>()
        val sessionKeys = root.keys.filter { it.startsWith("session") && it.drop(7).toIntOrNull() != null }
            .sortedBy { it.drop(7).toInt() }
        for (key in sessionKeys) {
            val arr = root[key] as? JsonArray ?: continue
            if (arr.isEmpty()) continue
            val num = key.drop(7)
            val meta = sessionData?.get(num) as? JsonObject
            val name = meta?.get("name")?.jsonPrimitive?.contentOrNull ?: "Sesja $num"
            val scrType = (meta?.get("opt") as? JsonObject)?.get("scrType")?.jsonPrimitive?.contentOrNull ?: ""
            val event = guessEventFromName(name) ?: csTimerScrTypes[scrType] ?: "other"
            val solves = ArrayList<SolveRecord>(arr.size)
            for (item in arr) {
                val s = item as? JsonArray ?: continue
                val res = s.getOrNull(0) as? JsonArray ?: continue
                val pen = res.getOrNull(0)?.jsonPrimitive?.longOrNull ?: 0
                val time = res.getOrNull(1)?.jsonPrimitive?.longOrNull ?: continue
                val scramble = s.getOrNull(1)?.jsonPrimitive?.contentOrNull?.trim() ?: ""
                val comment = s.getOrNull(2)?.jsonPrimitive?.contentOrNull ?: ""
                val dateSec = s.getOrNull(3)?.jsonPrimitive?.longOrNull ?: 0
                val penalty = when {
                    pen == -1L -> Penalty.DNF
                    pen > 0 -> Penalty.PLUS2
                    else -> Penalty.NONE
                }
                val date = dateSec * 1000
                solves += SolveRecord(
                    uuid = stableUuid("cstimer", num, date, time, scramble),
                    event = event, timeMs = time, penalty = penalty, date = date,
                    scramble = scramble, comment = comment, source = "csTimer",
                )
            }
            groups += ImportGroup("cstimer-$num", name, event, solves)
        }
        if (groups.isEmpty()) throw ImportException("W pliku csTimer nie znaleziono żadnych ułożeń.")
        return ImportResult("csTimer", groups)
    }

    // ---------------------------------------------------- Cubic / Twisty Timer

    private val twistyPuzzles = mapOf(
        "222" to "222", "333" to "333", "444" to "444", "555" to "555", "666" to "666", "777" to "777",
        "333oh" to "333oh", "oh" to "333oh", "333bld" to "333bf", "333bf" to "333bf",
        "444bld" to "444bf", "555bld" to "555bf", "333fm" to "333fm", "fmc" to "333fm",
        "clock" to "clock", "mega" to "minx", "minx" to "minx", "pyra" to "pyram", "pyram" to "pyram",
        "skewb" to "skewb", "sq1" to "sq1", "fto" to "fto", "kilo" to "kilominx", "kilominx" to "kilominx",
    )

    /** Dzieli linię CSV z polami w cudzysłowach (z obsługą znaków nowej linii w polach). */
    private fun parseCsv(text: String, sep: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && text[i + 1] == '"') { field.append('"'); i++ } else inQuotes = false
                } else field.append(c)
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    sep -> { row.add(field.toString()); field.setLength(0) }
                    '\r' -> {}
                    '\n' -> {
                        row.add(field.toString()); field.setLength(0)
                        if (row.size > 1 || row[0].isNotEmpty()) rows.add(row)
                        row = mutableListOf()
                    }
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            rows.add(row)
        }
        return rows
    }

    /**
     * Kopia zapasowa Twisty Timer / Cubic Timer:
     * "Puzzle";"Category";"Time(millis)";"Date(millis)";"Scramble";"Penalty";"Comment"
     * Kara: 0 = brak, 1 = +2, 2 = DNF. Twisty Timer zapisuje czas z już doliczonym +2,
     * więc przy +2 odejmujemy 2 s, żeby przechowywać czas surowy.
     */
    fun parseTwistyCsv(text: String): ImportResult {
        val rows = parseCsv(text, ';')
        if (rows.isEmpty()) throw ImportException("Pusty plik.")
        val header = rows[0].map { it.trim().lowercase() }
        fun col(prefix: String) = header.indexOfFirst { it.startsWith(prefix) }
        val iPuzzle = col("puzzle"); val iCat = col("category"); val iTime = col("time")
        val iDate = col("date"); val iScr = col("scramble"); val iPen = col("penalty"); val iCom = col("comment")
        if (iPuzzle < 0 || iTime < 0) throw ImportException("Brak wymaganych kolumn Puzzle/Time w pliku.")

        val byGroup = LinkedHashMap<Pair<String, String>, MutableList<SolveRecord>>()
        for (r in rows.drop(1)) {
            if (r.size <= iTime) continue
            val puzzle = r[iPuzzle].trim()
            val category = if (iCat >= 0 && iCat < r.size) r[iCat].trim() else "Normal"
            val rawTime = r[iTime].trim().toLongOrNull() ?: continue
            val date = if (iDate >= 0 && iDate < r.size) r[iDate].trim().toLongOrNull() ?: 0 else 0
            val scramble = if (iScr >= 0 && iScr < r.size) r[iScr].trim() else ""
            val penCode = if (iPen >= 0 && iPen < r.size) r[iPen].trim().toIntOrNull() ?: 0 else 0
            val comment = if (iCom >= 0 && iCom < r.size) r[iCom] else ""
            val penalty = Penalty.fromCode(penCode)
            val time = if (penalty == Penalty.PLUS2) (rawTime - 2000).coerceAtLeast(0) else rawTime
            val event = twistyPuzzles[puzzle.lowercase()] ?: "other"
            byGroup.getOrPut(puzzle to category) { mutableListOf() } += SolveRecord(
                uuid = stableUuid("twisty", puzzle, category, date, rawTime, scramble),
                event = event, timeMs = time, penalty = penalty, date = date,
                scramble = scramble, comment = comment, source = "Cubic Timer",
            )
        }
        if (byGroup.isEmpty()) throw ImportException("W pliku nie znaleziono żadnych ułożeń.")
        val groups = byGroup.map { (k, list) ->
            val (puzzle, category) = k
            val normal = category.equals("Normal", true)
            val name = if (normal) puzzle else "$puzzle – ${category.trim()}"
            // Kategorie treningowe (np. "LL", "team solve") domyślnie do "Inne",
            // żeby nie mieszały się z rekordami właściwej konkurencji. Można to zmienić przy imporcie.
            val suggested = if (normal) list.first().event else "other"
            ImportGroup("twisty-$puzzle-$category", name, suggested, list)
        }
        return ImportResult("Cubic Timer / Twisty Timer", groups)
    }
}
