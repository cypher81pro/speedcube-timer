package pl.cubetimer.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Sesja w kopii zapasowej. */
data class BackupSession(val uuid: String, val event: String, val name: String, val created: Long)

/** Ułożenie w kopii zapasowej (z identyfikatorem sesji). */
data class BackupSolve(val sessionUuid: String, val record: SolveRecord, val updated: Long)

/**
 * Własny format kopii zapasowej (JSON). Ten sam format posłuży do przenoszenia danych
 * na przyszłą wersję komputerową i do synchronizacji (uuid + znacznik "updated").
 */
object NativeBackup {
    const val FORMAT_ID = "speedcube-timer-backup"
    const val VERSION = 1

    private val json = Json { ignoreUnknownKeys = true }

    private fun q(s: String) = JsonPrimitive(s).toString()

    fun write(sessions: List<BackupSession>, solves: Sequence<BackupSolve>, out: Appendable, now: Long) {
        out.append("{\"format\":").append(q(FORMAT_ID))
        out.append(",\"version\":").append(VERSION.toString())
        out.append(",\"exported\":").append(now.toString())
        out.append(",\"sessions\":[")
        sessions.forEachIndexed { i, s ->
            if (i > 0) out.append(',')
            out.append("{\"uuid\":").append(q(s.uuid))
                .append(",\"event\":").append(q(s.event))
                .append(",\"name\":").append(q(s.name))
                .append(",\"created\":").append(s.created.toString()).append('}')
        }
        out.append("],\n\"solves\":[\n")
        var first = true
        for (b in solves) {
            val r = b.record
            if (!first) out.append(",\n")
            first = false
            out.append("{\"uuid\":").append(q(r.uuid))
                .append(",\"session\":").append(q(b.sessionUuid))
                .append(",\"event\":").append(q(r.event))
                .append(",\"time\":").append(r.timeMs.toString())
                .append(",\"penalty\":").append(r.penalty.code.toString())
                .append(",\"date\":").append(r.date.toString())
                .append(",\"scramble\":").append(q(r.scramble))
                .append(",\"comment\":").append(q(r.comment))
                .append(",\"source\":").append(q(r.source))
                .append(",\"updated\":").append(b.updated.toString())
                .append('}')
        }
        out.append("\n]}\n")
    }

    fun parse(text: String): ImportResult {
        val root = try {
            json.parseToJsonElement(text).jsonObject
        } catch (e: Exception) {
            throw ImportException("Kopia zapasowa jest uszkodzona.")
        }
        val sessions = (root["sessions"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            BackupSession(
                uuid = o["uuid"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                event = o["event"]?.jsonPrimitive?.contentOrNull ?: "other",
                name = o["name"]?.jsonPrimitive?.contentOrNull ?: "Sesja",
                created = o["created"]?.jsonPrimitive?.longOrNull ?: 0,
            )
        }
        val bySession = LinkedHashMap<String, MutableList<SolveRecord>>()
        for (el in root["solves"] as? JsonArray ?: JsonArray(emptyList())) {
            val o = el as? JsonObject ?: continue
            val sess = o["session"]?.jsonPrimitive?.contentOrNull ?: continue
            val rec = SolveRecord(
                uuid = o["uuid"]?.jsonPrimitive?.contentOrNull ?: continue,
                event = o["event"]?.jsonPrimitive?.contentOrNull ?: "other",
                timeMs = o["time"]?.jsonPrimitive?.longOrNull ?: continue,
                penalty = Penalty.fromCode(o["penalty"]?.jsonPrimitive?.intOrNull ?: 0),
                date = o["date"]?.jsonPrimitive?.longOrNull ?: 0,
                scramble = o["scramble"]?.jsonPrimitive?.contentOrNull ?: "",
                comment = o["comment"]?.jsonPrimitive?.contentOrNull ?: "",
                source = o["source"]?.jsonPrimitive?.contentOrNull ?: "app",
            )
            bySession.getOrPut(sess) { mutableListOf() } += rec
        }
        val known = sessions.associateBy { it.uuid }
        val groups = bySession.map { (uuid, list) ->
            val s = known[uuid]
            ImportGroup(
                key = "native-$uuid",
                name = s?.name ?: "Sesja",
                suggestedEvent = s?.event ?: list.first().event,
                solves = list,
            )
        }
        if (groups.isEmpty()) throw ImportException("Kopia zapasowa nie zawiera ułożeń.")
        return ImportResult("Kopia Speedcube Timer", groups)
    }
}
