package pl.cubetimer.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import pl.cubetimer.core.BackupSession
import pl.cubetimer.core.BackupSolve
import pl.cubetimer.core.Penalty
import pl.cubetimer.core.SolveRecord
import pl.cubetimer.core.TimeEntry
import java.util.UUID

data class SessionRow(val id: Long, val uuid: String, val event: String, val name: String, val created: Long)

data class SolveRow(
    val id: Long,
    val uuid: String,
    val sessionId: Long,
    val event: String,
    val timeMs: Long,
    val penalty: Penalty,
    val date: Long,
    val scramble: String,
    val comment: String,
    val source: String,
)

/**
 * Baza SQLite. Każdy rekord ma uuid oraz znacznik "updated", a usunięcia są tylko oznaczane
 * (deleted = 1) – to przygotowanie pod przyszłą synchronizację z wersją na komputer.
 */
class CubeDatabase(context: Context) : SQLiteOpenHelper(context, "cubetimer.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE sessions(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                uuid TEXT NOT NULL UNIQUE,
                event TEXT NOT NULL,
                name TEXT NOT NULL,
                created INTEGER NOT NULL,
                updated INTEGER NOT NULL,
                deleted INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL(
            """CREATE TABLE solves(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                uuid TEXT NOT NULL UNIQUE,
                session_id INTEGER NOT NULL,
                event TEXT NOT NULL,
                time_ms INTEGER NOT NULL,
                penalty INTEGER NOT NULL DEFAULT 0,
                date INTEGER NOT NULL,
                scramble TEXT NOT NULL DEFAULT '',
                comment TEXT NOT NULL DEFAULT '',
                source TEXT NOT NULL DEFAULT 'app',
                updated INTEGER NOT NULL,
                deleted INTEGER NOT NULL DEFAULT 0)"""
        )
        db.execSQL("CREATE INDEX idx_solves_session ON solves(session_id, deleted, date)")
        db.execSQL("CREATE INDEX idx_solves_event ON solves(event, deleted, date)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Przyszłe migracje schematu dopisujemy tutaj – nigdy nie kasujemy danych.
    }

    // ------------------------------------------------------------------ sesje

    private fun Cursor.toSession() = SessionRow(getLong(0), getString(1), getString(2), getString(3), getLong(4))

    fun sessions(event: String): List<SessionRow> {
        val out = mutableListOf<SessionRow>()
        readableDatabase.rawQuery(
            "SELECT id, uuid, event, name, created FROM sessions WHERE event = ? AND deleted = 0 ORDER BY created, id",
            arrayOf(event)
        ).use { c -> while (c.moveToNext()) out += c.toSession() }
        return out
    }

    fun session(id: Long): SessionRow? =
        readableDatabase.rawQuery(
            "SELECT id, uuid, event, name, created FROM sessions WHERE id = ? AND deleted = 0",
            arrayOf(id.toString())
        ).use { c -> if (c.moveToFirst()) c.toSession() else null }

    fun createSession(event: String, name: String, uuid: String = UUID.randomUUID().toString()): Long {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("uuid", uuid); put("event", event); put("name", name)
            put("created", now); put("updated", now)
        }
        return writableDatabase.insertOrThrow("sessions", null, cv)
    }

    fun findSessionByUuid(uuid: String): Long? =
        readableDatabase.rawQuery("SELECT id FROM sessions WHERE uuid = ? AND deleted = 0", arrayOf(uuid))
            .use { c -> if (c.moveToFirst()) c.getLong(0) else null }

    fun renameSession(id: Long, name: String) {
        val cv = ContentValues().apply { put("name", name); put("updated", System.currentTimeMillis()) }
        writableDatabase.update("sessions", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteSession(id: Long) {
        val now = System.currentTimeMillis()
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.update("sessions", ContentValues().apply { put("deleted", 1); put("updated", now) }, "id = ?", arrayOf(id.toString()))
            db.update("solves", ContentValues().apply { put("deleted", 1); put("updated", now) }, "session_id = ?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Zwraca id pierwszej sesji konkurencji, tworząc sesję "Główna", gdy jej nie ma. */
    fun ensureSession(event: String): Long =
        sessions(event).firstOrNull()?.id ?: createSession(event, "Główna")

    // --------------------------------------------------------------- ułożenia

    /** Lekka lista do statystyk, chronologicznie. sessionId = null → wszystkie sesje konkurencji. */
    fun entries(event: String, sessionId: Long?): List<TimeEntry> {
        val out = ArrayList<TimeEntry>()
        val (sql, args) = if (sessionId != null) {
            "SELECT id, time_ms, penalty, date, comment FROM solves WHERE session_id = ? AND deleted = 0 ORDER BY date, id" to
                arrayOf(sessionId.toString())
        } else {
            "SELECT id, time_ms, penalty, date, comment FROM solves WHERE event = ? AND deleted = 0 ORDER BY date, id" to
                arrayOf(event)
        }
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out += TimeEntry(c.getLong(0), c.getLong(1), Penalty.fromCode(c.getInt(2)), c.getLong(3), c.getString(4))
        }
        return out
    }

    fun solve(id: Long): SolveRow? =
        readableDatabase.rawQuery(
            "SELECT id, uuid, session_id, event, time_ms, penalty, date, scramble, comment, source FROM solves WHERE id = ?",
            arrayOf(id.toString())
        ).use { c ->
            if (!c.moveToFirst()) null else SolveRow(
                c.getLong(0), c.getString(1), c.getLong(2), c.getString(3), c.getLong(4),
                Penalty.fromCode(c.getInt(5)), c.getLong(6), c.getString(7), c.getString(8), c.getString(9)
            )
        }

    fun insertSolve(sessionId: Long, event: String, timeMs: Long, penalty: Penalty, scramble: String, comment: String = ""): Long {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("uuid", UUID.randomUUID().toString()); put("session_id", sessionId); put("event", event)
            put("time_ms", timeMs); put("penalty", penalty.code); put("date", now)
            put("scramble", scramble); put("comment", comment); put("source", "app"); put("updated", now)
        }
        return writableDatabase.insertOrThrow("solves", null, cv)
    }

    fun setPenalty(id: Long, penalty: Penalty) = updateSolve(id, ContentValues().apply { put("penalty", penalty.code) })
    fun setComment(id: Long, comment: String) = updateSolve(id, ContentValues().apply { put("comment", comment) })
    fun deleteSolve(id: Long) = updateSolve(id, ContentValues().apply { put("deleted", 1) })

    private fun updateSolve(id: Long, cv: ContentValues) {
        cv.put("updated", System.currentTimeMillis())
        writableDatabase.update("solves", cv, "id = ?", arrayOf(id.toString()))
    }

    // ---------------------------------------------------------------- import

    /** Dodaje ułożenia do sesji. Zwraca (dodane, pominięte jako duplikaty). */
    fun importSolves(sessionId: Long, event: String, solves: List<SolveRecord>): Pair<Int, Int> {
        val db = writableDatabase
        var added = 0
        var skipped = 0
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val cv = ContentValues()
            for (s in solves) {
                cv.clear()
                cv.put("uuid", s.uuid); cv.put("session_id", sessionId); cv.put("event", event)
                cv.put("time_ms", s.timeMs); cv.put("penalty", s.penalty.code); cv.put("date", s.date)
                cv.put("scramble", s.scramble); cv.put("comment", s.comment); cv.put("source", s.source)
                cv.put("updated", now)
                val id = db.insertWithOnConflict("solves", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                if (id == -1L) skipped++ else added++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return added to skipped
    }

    // --------------------------------------------------------- kopia zapasowa

    fun allSessions(): List<BackupSession> {
        val out = mutableListOf<BackupSession>()
        readableDatabase.rawQuery("SELECT uuid, event, name, created FROM sessions WHERE deleted = 0 ORDER BY id", null)
            .use { c -> while (c.moveToNext()) out += BackupSession(c.getString(0), c.getString(1), c.getString(2), c.getLong(3)) }
        return out
    }

    /** Przechodzi po wszystkich ułożeniach kursorem (bez ładowania całości do pamięci naraz). */
    fun forEachSolveForBackup(action: (BackupSolve) -> Unit) {
        readableDatabase.rawQuery(
            """SELECT s.uuid, ss.uuid, s.event, s.time_ms, s.penalty, s.date, s.scramble, s.comment, s.source, s.updated
               FROM solves s JOIN sessions ss ON ss.id = s.session_id
               WHERE s.deleted = 0 AND ss.deleted = 0 ORDER BY s.date, s.id""",
            null
        ).use { c ->
            while (c.moveToNext()) {
                action(
                    BackupSolve(
                        sessionUuid = c.getString(1),
                        record = SolveRecord(
                            uuid = c.getString(0), event = c.getString(2), timeMs = c.getLong(3),
                            penalty = Penalty.fromCode(c.getInt(4)), date = c.getLong(5),
                            scramble = c.getString(6), comment = c.getString(7), source = c.getString(8),
                        ),
                        updated = c.getLong(9),
                    )
                )
            }
        }
    }

    fun totalSolves(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM solves WHERE deleted = 0", null)
            .use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
}
