package pl.cubetimer.ui

import android.app.Application
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.cubetimer.CubeApp
import pl.cubetimer.core.AvgSpec
import pl.cubetimer.core.BackupSolve
import pl.cubetimer.core.EventDef
import pl.cubetimer.core.Events
import pl.cubetimer.core.ImportException
import pl.cubetimer.core.ImportGroup
import pl.cubetimer.core.Importers
import pl.cubetimer.core.NativeBackup
import pl.cubetimer.core.Penalty
import pl.cubetimer.core.RoundFormat
import pl.cubetimer.core.SessionStats
import pl.cubetimer.core.Stats
import pl.cubetimer.core.TimeEntry
import pl.cubetimer.core.Wca
import pl.cubetimer.core.WcaProfile
import pl.cubetimer.data.SessionRow
import pl.cubetimer.data.Settings
import pl.cubetimer.data.SolveRow
import pl.cubetimer.data.WcaClient

enum class Phase { IDLE, INSPECTION, HOLDING, READY, RUNNING }

data class TimerState(
    val phase: Phase = Phase.IDLE,
    val startNanos: Long = 0,
    /** 0 = inspekcja nie trwa. */
    val inspectionStartNanos: Long = 0,
    val pendingPenalty: Penalty = Penalty.NONE,
    val lastTimeMs: Long? = null,
    val lastPenalty: Penalty = Penalty.NONE,
    val lastSolveId: Long? = null,
)

data class ScrambleState(
    val text: String? = null,
    val loading: Boolean = false,
    val unsupported: Boolean = false,
    val image: ImageBitmap? = null,
)

/** Najlepsze wyniki konkurencji we wszystkich sesjach (PB z aplikacji). */
data class EventBest(val single: Long?, val average: Long?, val averageLabel: String?)

data class ImportChoice(val group: ImportGroup, val event: String, val include: Boolean)
data class PendingImport(val formatName: String, val choices: List<ImportChoice>)

const val ALL_SESSIONS = -1L

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val cube = app as CubeApp
    private val db = cube.db
    private val settingsStore = cube.settings
    private val scrambles = cube.scrambles
    private val feedback = cube.feedback

    val settings: StateFlow<Settings> = settingsStore.state

    private val dbVersion = MutableStateFlow(0L)
    private fun bump() = dbVersion.update { it + 1 }

    val event: StateFlow<EventDef> = settings.map { Events.get(it.currentEvent) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, Events.get(settings.value.currentEvent))

    val sessions: StateFlow<List<SessionRow>> = combine(event, dbVersion) { ev, _ -> ev }
        .mapLatest { ev -> withContext(Dispatchers.IO) { db.sessions(ev.id) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val selection = settings.map { it.currentEvent to it.currentSessionId }.distinctUntilChanged()

    /** Ułożenia aktualnej sesji (lub wszystkich sesji), chronologicznie. */
    val entries: StateFlow<List<TimeEntry>> = combine(selection, dbVersion) { sel, _ -> sel }
        .mapLatest { (ev, sid) ->
            withContext(Dispatchers.IO) { db.entries(ev, if (sid == ALL_SESSIONS) null else sid) }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val stats: StateFlow<SessionStats> =
        combine(entries, settings.map { it.statSpecs }.distinctUntilChanged(), event) { e, specs, ev ->
            Triple(e, specs, ev)
        }.mapLatest { (e, specs, ev) ->
            withContext(Dispatchers.Default) { Stats.summarize(e, specs, ev.isMoves) }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, SessionStats.EMPTY)

    val eventBest: StateFlow<EventBest> = combine(event, dbVersion) { ev, _ -> ev }
        .mapLatest { ev ->
            withContext(Dispatchers.IO) {
                val all = db.entries(ev.id, null)
                val values = all.map { Stats.valueOf(it, ev.isMoves) }
                val spec = when (ev.format) {
                    RoundFormat.AO5 -> AvgSpec.AO5
                    RoundFormat.MO3 -> AvgSpec.MO3
                    else -> null
                }
                EventBest(
                    single = values.filter { it != pl.cubetimer.core.DNF_VALUE }.minOrNull(),
                    average = spec?.let { Stats.best(values, it, ev.isMoves) },
                    averageLabel = spec?.label,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, EventBest(null, null, null))

    // ------------------------------------------------------------- komunikaty

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message
    fun clearMessage() { _message.value = null }

    // ------------------------------------------------- konkurencje i sesje

    fun selectEvent(id: String) {
        if (_timer.value.phase != Phase.IDLE) return
        viewModelScope.launch {
            val sid = withContext(Dispatchers.IO) { db.ensureSession(id) }
            settingsStore.update { it.copy(currentEvent = id, currentSessionId = sid) }
            _timer.update { TimerState() }
        }
    }

    fun selectSession(id: Long) {
        settingsStore.update { it.copy(currentSessionId = id) }
        _timer.update { TimerState() }
    }

    fun createSession(name: String) {
        val ev = event.value.id
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) { db.createSession(ev, name.ifBlank { "Sesja" }) }
            bump()
            selectSession(id)
        }
    }

    fun renameSession(id: Long, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.renameSession(id, name.trim()) }
            bump()
        }
    }

    fun deleteSession(id: Long) {
        val ev = event.value.id
        viewModelScope.launch {
            val sid = withContext(Dispatchers.IO) {
                db.deleteSession(id)
                db.ensureSession(ev)
            }
            bump()
            selectSession(sid)
        }
    }

    // --------------------------------------------------------------- scramble

    private val _scramble = MutableStateFlow(ScrambleState(loading = true))
    val scramble: StateFlow<ScrambleState> = _scramble
    private var scrambleJob: Job? = null

    /** Własny scramble wpisany ręcznie (np. z zawodów albo od kolegi). */
    fun setCustomScramble(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        scrambleJob?.cancel()
        val ev = event.value
        _scramble.value = ScrambleState(text = t)
        if (settings.value.showScrambleImage && ev.tnoodleKey != null) {
            scrambleJob = viewModelScope.launch {
                val bmp = scrambles.image(ev, t, 640)
                if (bmp != null) _scramble.update { if (it.text == t) it.copy(image = bmp.asImageBitmap()) else it }
            }
        }
    }

    fun newScramble() {
        scrambleJob?.cancel()
        scrambleJob = viewModelScope.launch {
            val ev = event.value
            val n = settings.value.mbldCubes
            if (ev.tnoodleKey == null) {
                _scramble.value = ScrambleState(unsupported = true)
                return@launch
            }
            _scramble.value = ScrambleState(loading = true)
            val text = try {
                scrambles.next(ev, n)
            } catch (t: Throwable) {
                _message.value = "Błąd generowania scrambla: ${t.message}"
                null
            }
            _scramble.value = ScrambleState(text = text)
            if (text != null && settings.value.showScrambleImage) {
                val bmp = scrambles.image(ev, text, 640)
                if (bmp != null) _scramble.update { if (it.text == text) it.copy(image = bmp.asImageBitmap()) else it }
            }
            scrambles.prefetch(ev, n)
        }
    }

    // ------------------------------------------------------------------ timer

    private val _timer = MutableStateFlow(TimerState())
    val timer: StateFlow<TimerState> = _timer

    private var holdJob: Job? = null
    private var inspectionJob: Job? = null
    private var ignoreNextUp = false
    private var startInspectionOnUp = false

    fun onTouchDown() {
        val now = System.nanoTime()
        when (_timer.value.phase) {
            Phase.RUNNING -> {
                stopSolve(now)
                ignoreNextUp = true
            }
            Phase.IDLE -> {
                if (settings.value.inspection) startInspectionOnUp = true else beginHold()
            }
            Phase.INSPECTION -> beginHold()
            Phase.HOLDING, Phase.READY -> Unit
        }
    }

    fun onTouchUp() {
        if (ignoreNextUp) {
            ignoreNextUp = false
            return
        }
        val now = System.nanoTime()
        val t = _timer.value
        when (t.phase) {
            Phase.HOLDING -> {
                holdJob?.cancel()
                _timer.update { it.copy(phase = if (it.inspectionStartNanos != 0L) Phase.INSPECTION else Phase.IDLE) }
            }
            Phase.READY -> {
                val s = settings.value
                val penalty = if (t.inspectionStartNanos != 0L && s.inspectionPenalties) {
                    val inspMs = (now - t.inspectionStartNanos) / 1_000_000
                    when {
                        inspMs > 17_000 -> Penalty.DNF
                        inspMs > 15_000 -> Penalty.PLUS2
                        else -> Penalty.NONE
                    }
                } else Penalty.NONE
                inspectionJob?.cancel()
                _timer.update { it.copy(phase = Phase.RUNNING, startNanos = now, pendingPenalty = penalty) }
            }
            Phase.IDLE -> if (startInspectionOnUp) {
                startInspectionOnUp = false
                startInspection(now)
            }
            else -> Unit
        }
    }

    private fun beginHold() {
        val hold = settings.value.holdMs
        if (hold <= 0) {
            _timer.update { it.copy(phase = Phase.READY) }
            return
        }
        _timer.update { it.copy(phase = Phase.HOLDING) }
        holdJob?.cancel()
        holdJob = viewModelScope.launch {
            delay(hold.toLong())
            if (_timer.value.phase == Phase.HOLDING) {
                _timer.update { it.copy(phase = Phase.READY) }
                if (settings.value.vibrateOnReady) feedback.vibrate(30)
            }
        }
    }

    private fun startInspection(now: Long) {
        _timer.update { it.copy(phase = Phase.INSPECTION, inspectionStartNanos = now) }
        inspectionJob?.cancel()
        inspectionJob = viewModelScope.launch {
            val s = settings.value
            if (!s.inspectionWarnings) return@launch
            delay(8_000)
            warn(1)
            delay(4_000)
            warn(2)
        }
    }

    private fun warn(level: Int) {
        val ph = _timer.value.phase
        if (ph == Phase.IDLE || ph == Phase.RUNNING) return
        val s = settings.value
        if (s.warningVibrate) feedback.vibrate(if (level == 1) 150 else 450)
        if (s.warningSound) feedback.beep(level)
    }

    fun cancelInspection() {
        holdJob?.cancel()
        inspectionJob?.cancel()
        startInspectionOnUp = false
        _timer.update { it.copy(phase = Phase.IDLE, inspectionStartNanos = 0) }
    }

    private fun stopSolve(now: Long) {
        val t = _timer.value
        val elapsed = (now - t.startNanos) / 1_000_000
        val penalty = t.pendingPenalty
        _timer.update {
            it.copy(
                phase = Phase.IDLE, inspectionStartNanos = 0, pendingPenalty = Penalty.NONE,
                lastTimeMs = elapsed, lastPenalty = penalty, lastSolveId = null,
            )
        }
        saveSolve(elapsed, penalty)
    }

    private fun saveSolve(timeMs: Long, penalty: Penalty) {
        val ev = event.value.id
        val scr = _scramble.value.text ?: ""
        val sel = settings.value.currentSessionId
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                val sid = if (sel == ALL_SESSIONS) db.ensureSession(ev) else sel
                db.insertSolve(sid, ev, timeMs, penalty, scr)
            }
            _timer.update { it.copy(lastSolveId = id) }
            bump()
        }
        newScramble()
    }

    /** Wynik wpisany ręcznie (dla FMC: liczba ruchów). */
    fun addManual(timeMs: Long, penalty: Penalty) {
        _timer.update { it.copy(lastTimeMs = timeMs, lastPenalty = penalty, lastSolveId = null) }
        saveSolve(timeMs, penalty)
    }

    fun setLastPenalty(p: Penalty) {
        val id = _timer.value.lastSolveId ?: return
        _timer.update { it.copy(lastPenalty = p) }
        setPenalty(id, p)
    }

    fun deleteLast() {
        val id = _timer.value.lastSolveId ?: return
        _timer.update { it.copy(lastSolveId = null, lastTimeMs = null, lastPenalty = Penalty.NONE) }
        deleteSolve(id)
    }

    // ---------------------------------------------------------- edycja ułożeń

    suspend fun loadSolve(id: Long): SolveRow? = withContext(Dispatchers.IO) { db.solve(id) }

    fun setPenalty(id: Long, p: Penalty) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.setPenalty(id, p) }
            if (_timer.value.lastSolveId == id) _timer.update { it.copy(lastPenalty = p) }
            bump()
        }
    }

    fun setComment(id: Long, comment: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.setComment(id, comment) }
            bump()
        }
    }

    fun deleteSolve(id: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.deleteSolve(id) }
            if (_timer.value.lastSolveId == id) {
                _timer.update { it.copy(lastSolveId = null, lastTimeMs = null, lastPenalty = Penalty.NONE) }
            }
            bump()
        }
    }

    // --------------------------------------------------------------- ustawienia

    fun updateSettings(transform: (Settings) -> Settings) = settingsStore.update(transform)

    // --------------------------------------------------------------------- WCA

    private val _wca = MutableStateFlow<WcaProfile?>(null)
    val wca: StateFlow<WcaProfile?> = _wca
    private val _wcaStatus = MutableStateFlow<String?>(null)
    val wcaStatus: StateFlow<String?> = _wcaStatus

    private fun loadCachedWca() {
        val json = settingsStore.wcaCacheJson ?: return
        _wca.value = runCatching { Wca.parsePerson(json) }.getOrNull()
            ?.takeIf { it.wcaId.equals(settings.value.wcaId, ignoreCase = true) }
    }

    fun setWcaId(id: String) {
        val clean = id.trim().uppercase()
        settingsStore.update { it.copy(wcaId = clean) }
        if (_wca.value?.wcaId?.equals(clean, true) != true) _wca.value = null
        refreshWca(force = true)
    }

    fun refreshWca(force: Boolean) {
        val id = settings.value.wcaId
        if (id.isBlank()) return
        if (!Wca.isValidId(id)) {
            _wcaStatus.value = "Niepoprawny format WCA ID (np. 2024ABCD01)"
            return
        }
        val age = System.currentTimeMillis() - settingsStore.wcaCacheTime
        if (!force && _wca.value != null && age < 12 * 3600 * 1000L) return
        viewModelScope.launch {
            _wcaStatus.value = "Pobieranie wyników z WCA…"
            try {
                val (profile, raw) = WcaClient.fetch(id)
                settingsStore.wcaCacheJson = raw
                settingsStore.wcaCacheTime = System.currentTimeMillis()
                _wca.value = profile
                _wcaStatus.value = "Zaktualizowano: ${profile.name}"
            } catch (t: Throwable) {
                _wcaStatus.value = "Nie udało się pobrać wyników: ${t.message ?: "brak połączenia"}"
            }
        }
    }

    // ------------------------------------------------------------------ import

    private val _pendingImport = MutableStateFlow<PendingImport?>(null)
    val pendingImport: StateFlow<PendingImport?> = _pendingImport
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy

    fun loadImport(uri: Uri) {
        viewModelScope.launch {
            _busy.value = "Wczytywanie pliku…"
            try {
                val result = withContext(Dispatchers.IO) {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw ImportException("Nie można otworzyć pliku.")
                    Importers.parse(text)
                }
                _pendingImport.value = PendingImport(
                    result.formatName,
                    result.groups.map { ImportChoice(it, it.suggestedEvent, true) },
                )
            } catch (e: ImportException) {
                _message.value = e.message
            } catch (t: Throwable) {
                _message.value = "Błąd importu: ${t.message}"
            } finally {
                _busy.value = null
            }
        }
    }

    fun updateImportChoice(index: Int, choice: ImportChoice) {
        _pendingImport.update { p ->
            p?.copy(choices = p.choices.toMutableList().also { it[index] = choice })
        }
    }

    fun cancelImport() { _pendingImport.value = null }

    fun confirmImport() {
        val p = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            _busy.value = "Importowanie…"
            try {
                var added = 0
                var skipped = 0
                var sessionsCount = 0
                withContext(Dispatchers.IO) {
                    val prefix = when {
                        p.formatName.startsWith("csTimer") -> "csTimer: "
                        p.formatName.startsWith("Cubic") -> "Cubic: "
                        else -> ""
                    }
                    for (c in p.choices.filter { it.include }) {
                        val isNative = c.group.key.startsWith("native-")
                        var created = false
                        val sid = if (isNative) {
                            val uuid = c.group.key.removePrefix("native-")
                            db.findSessionByUuid(uuid) ?: db.createSession(c.event, c.group.name, uuid).also { created = true }
                        } else {
                            created = true
                            db.createSession(c.event, prefix + c.group.name)
                        }
                        val (a, s) = db.importSolves(sid, c.event, c.group.solves)
                        added += a
                        skipped += s
                        if (a == 0 && created) db.deleteSession(sid) else if (created) sessionsCount++
                    }
                }
                bump()
                _message.value = buildString {
                    append("Zaimportowano $added ułożeń")
                    if (sessionsCount > 0) append(" w $sessionsCount sesjach")
                    if (skipped > 0) append(" (pominięto $skipped już istniejących)")
                    append(". Sesje zobaczysz po wybraniu konkurencji na ekranie timera.")
                }
            } catch (t: Throwable) {
                _message.value = "Błąd importu: ${t.message}"
            } finally {
                _busy.value = null
            }
        }
    }

    // ------------------------------------------------------------ eksport

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            _busy.value = "Zapisywanie kopii…"
            try {
                val count = withContext(Dispatchers.IO) {
                    val sessions = db.allSessions()
                    val list = ArrayList<BackupSolve>()
                    db.forEachSolveForBackup { list.add(it) }
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?.bufferedWriter(Charsets.UTF_8)?.use { w ->
                            NativeBackup.write(sessions, list.asSequence(), w, System.currentTimeMillis())
                        } ?: throw IllegalStateException("Nie można zapisać pliku.")
                    list.size
                }
                _message.value = "Zapisano kopię zapasową: $count ułożeń."
            } catch (t: Throwable) {
                _message.value = "Błąd zapisu kopii: ${t.message}"
            } finally {
                _busy.value = null
            }
        }
    }

    suspend fun totalSolves(): Int = withContext(Dispatchers.IO) { db.totalSolves() }

    // ------------------------------------------------------------------ init
    // Na końcu klasy: wszystkie pola muszą być już zainicjalizowane.

    init {
        viewModelScope.launch {
            val s = settings.value
            val valid = withContext(Dispatchers.IO) {
                s.currentSessionId == ALL_SESSIONS || db.session(s.currentSessionId)?.event == s.currentEvent
            }
            if (!valid) {
                val sid = withContext(Dispatchers.IO) { db.ensureSession(s.currentEvent) }
                settingsStore.update { it.copy(currentSessionId = sid) }
            }
        }
        viewModelScope.launch {
            combine(event, settings.map { it.mbldCubes }.distinctUntilChanged()) { ev, n -> ev to n }
                .distinctUntilChanged()
                .collect { newScramble() }
        }
        loadCachedWca()
        refreshWca(force = false)
    }
}
