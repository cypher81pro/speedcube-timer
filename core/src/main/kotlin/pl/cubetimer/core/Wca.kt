package pl.cubetimer.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Rekord osobisty z WCA. Wartości w "jednostkach statystyk" (ms dla czasów, setne ruchu dla FMC). */
data class WcaRecord(
    val event: String,
    val single: Long?,
    val average: Long?,
    val singleRaw: Long?,
    val averageRaw: Long?,
    val singleNationalRank: Int?,
    val averageNationalRank: Int?,
)

data class WcaProfile(
    val wcaId: String,
    val name: String,
    val country: String,
    val competitionCount: Int,
    val records: Map<String, WcaRecord>,
)

object Wca {
    fun personUrl(wcaId: String) =
        "https://www.worldcubeassociation.org/api/v0/persons/${wcaId.trim().uppercase()}"

    fun isValidId(id: String): Boolean = Regex("^\\d{4}[A-Z]{4}\\d{2}$").matches(id.trim().uppercase())

    private val json = Json { ignoreUnknownKeys = true }

    /** Przelicza surową wartość WCA na jednostki aplikacji. */
    fun toAppUnits(event: String, raw: Long, isAverage: Boolean): Long? {
        if (raw <= 0) return if (raw == -1L) DNF_VALUE else null
        return when (event) {
            "333fm" -> if (isAverage) raw else raw * 100
            "333mbf" -> null // osobny format, patrz describeMultiBlind
            else -> raw * 10 // setne sekundy -> ms
        }
    }

    /** Dekoduje wynik Multi-Blind (format 0DDTTTTTMM): np. "5/6 45:12". */
    fun describeMultiBlind(raw: Long): String {
        if (raw <= 0) return "DNF"
        val s = raw.toString().padStart(10, '0')
        val dd = s.substring(1, 3).toInt()
        val ttttt = s.substring(3, 8).toInt()
        val mm = s.substring(8, 10).toInt()
        val difference = 99 - dd
        val solved = difference + mm
        val attempted = solved + mm
        val time = if (ttttt == 99999) "?" else TimeFormat.format(ttttt * 1000L, 0)
        return "$solved/$attempted $time"
    }

    fun parsePerson(text: String): WcaProfile {
        val root = json.parseToJsonElement(text).jsonObject
        val person = root["person"]?.jsonObject ?: throw IllegalArgumentException("Brak danych zawodnika")
        val prs = root["personal_records"] as? JsonObject
        val records = mutableMapOf<String, WcaRecord>()
        prs?.forEach { (event, el) ->
            val o = el as? JsonObject ?: return@forEach
            val s = o["single"] as? JsonObject
            val a = o["average"] as? JsonObject
            val sRaw = s?.get("best")?.jsonPrimitive?.longOrNull
            val aRaw = a?.get("best")?.jsonPrimitive?.longOrNull
            records[event] = WcaRecord(
                event = event,
                single = sRaw?.let { toAppUnits(event, it, false) },
                average = aRaw?.let { toAppUnits(event, it, true) },
                singleRaw = sRaw,
                averageRaw = aRaw,
                singleNationalRank = s?.get("country_rank")?.jsonPrimitive?.longOrNull?.toInt(),
                averageNationalRank = a?.get("country_rank")?.jsonPrimitive?.longOrNull?.toInt(),
            )
        }
        return WcaProfile(
            wcaId = person["wca_id"]?.jsonPrimitive?.contentOrNull ?: "",
            name = person["name"]?.jsonPrimitive?.contentOrNull ?: "",
            country = (person["country"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull ?: "",
            competitionCount = root["competition_count"]?.jsonPrimitive?.longOrNull?.toInt() ?: 0,
            records = records,
        )
    }
}
