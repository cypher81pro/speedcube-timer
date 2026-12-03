package pl.cubetimer.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import pl.cubetimer.core.AvgSpec

/** Jak pokazywać czas w trakcie układania. */
enum class RunningDisplay(val label: String) {
    FULL("Pełny (setne)"),
    TENTHS("Dziesiąte części"),
    SECONDS("Pełne sekundy"),
    HIDDEN("Ukryty (napis „Układanie”)"),
}

/** Kolory akcentu do wyboru (pierwszy = domyślny, jak w Cubic Timer). */
val ACCENTS: List<Pair<String, Long>> = listOf(
    "Różowy" to 0xFFF0359AL,
    "Fioletowy" to 0xFF9C6BFFL,
    "Niebieski" to 0xFF3D9BFFL,
    "Turkusowy" to 0xFF1FC8C2L,
    "Zielony" to 0xFF4CD964L,
    "Żółty" to 0xFFFFC83DL,
    "Pomarańczowy" to 0xFFFF8A3DL,
    "Czerwony" to 0xFFFF4D4DL,
)

enum class ThemeMode(val label: String) { SYSTEM("Jak w systemie"), DARK("Ciemny"), LIGHT("Jasny") }

data class Settings(
    // Inspekcja
    val inspection: Boolean = true,
    val inspectionPenalties: Boolean = true,
    val inspectionWarnings: Boolean = true,
    val warningVibrate: Boolean = true,
    val warningSound: Boolean = false,
    // Start / stop
    val holdMs: Int = 550,
    val vibrateOnReady: Boolean = false,
    val runningDisplay: RunningDisplay = RunningDisplay.FULL,
    val hideUiWhileSolving: Boolean = true,
    // Wyświetlanie
    val decimals: Int = 2,
    val timerFontSp: Int = 72,
    val scrambleFontSp: Int = 18,
    val showScrambleImage: Boolean = true,
    val keepScreenOn: Boolean = true,
    val confirmDelete: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accent: Long = ACCENTS.first().second,
    // Statystyki widoczne na ekranie timera
    val shownStats: Set<String> = AvgSpec.DEFAULTS.map { it.label }.toSet(),
    val showLast5: Boolean = true,
    val showMean: Boolean = true,
    val showBest: Boolean = true,
    val showCount: Boolean = true,
    val showOfficial: Boolean = true,
    // Multi-Blind
    val mbldCubes: Int = 5,
    // WCA
    val wcaId: String = "",
    // Ostatni wybór
    val currentEvent: String = "333",
    val currentSessionId: Long = 0,
) {
    val statSpecs: List<AvgSpec>
        get() = AvgSpec.DEFAULTS.filter { it.label in shownStats }
}

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<Settings> = _state

    val current: Settings get() = _state.value

    fun update(transform: (Settings) -> Settings) {
        val new = transform(_state.value)
        _state.value = new
        save(new)
    }

    private fun load(): Settings {
        val d = Settings()
        val p = prefs
        return Settings(
            inspection = p.getBoolean("inspection", d.inspection),
            inspectionPenalties = p.getBoolean("inspectionPenalties", d.inspectionPenalties),
            inspectionWarnings = p.getBoolean("inspectionWarnings", d.inspectionWarnings),
            warningVibrate = p.getBoolean("warningVibrate", d.warningVibrate),
            warningSound = p.getBoolean("warningSound", d.warningSound),
            holdMs = p.getInt("holdMs", d.holdMs),
            vibrateOnReady = p.getBoolean("vibrateOnReady", d.vibrateOnReady),
            runningDisplay = enumOr(p.getString("runningDisplay", null), d.runningDisplay),
            hideUiWhileSolving = p.getBoolean("hideUiWhileSolving", d.hideUiWhileSolving),
            decimals = p.getInt("decimals", d.decimals),
            timerFontSp = p.getInt("timerFontSp", d.timerFontSp),
            scrambleFontSp = p.getInt("scrambleFontSp", d.scrambleFontSp),
            showScrambleImage = p.getBoolean("showScrambleImage", d.showScrambleImage),
            keepScreenOn = p.getBoolean("keepScreenOn", d.keepScreenOn),
            confirmDelete = p.getBoolean("confirmDelete", d.confirmDelete),
            themeMode = enumOr(p.getString("themeMode", null), d.themeMode),
            accent = p.getLong("accent", d.accent),
            shownStats = p.getStringSet("shownStats", null)?.toSet() ?: d.shownStats,
            showLast5 = p.getBoolean("showLast5", d.showLast5),
            showMean = p.getBoolean("showMean", d.showMean),
            showBest = p.getBoolean("showBest", d.showBest),
            showCount = p.getBoolean("showCount", d.showCount),
            showOfficial = p.getBoolean("showOfficial", d.showOfficial),
            mbldCubes = p.getInt("mbldCubes", d.mbldCubes),
            wcaId = p.getString("wcaId", d.wcaId) ?: "",
            currentEvent = p.getString("currentEvent", d.currentEvent) ?: d.currentEvent,
            currentSessionId = p.getLong("currentSessionId", d.currentSessionId),
        )
    }

    private fun save(s: Settings) {
        prefs.edit()
            .putBoolean("inspection", s.inspection)
            .putBoolean("inspectionPenalties", s.inspectionPenalties)
            .putBoolean("inspectionWarnings", s.inspectionWarnings)
            .putBoolean("warningVibrate", s.warningVibrate)
            .putBoolean("warningSound", s.warningSound)
            .putInt("holdMs", s.holdMs)
            .putBoolean("vibrateOnReady", s.vibrateOnReady)
            .putString("runningDisplay", s.runningDisplay.name)
            .putBoolean("hideUiWhileSolving", s.hideUiWhileSolving)
            .putInt("decimals", s.decimals)
            .putInt("timerFontSp", s.timerFontSp)
            .putInt("scrambleFontSp", s.scrambleFontSp)
            .putBoolean("showScrambleImage", s.showScrambleImage)
            .putBoolean("keepScreenOn", s.keepScreenOn)
            .putBoolean("confirmDelete", s.confirmDelete)
            .putString("themeMode", s.themeMode.name)
            .putLong("accent", s.accent)
            .putStringSet("shownStats", s.shownStats)
            .putBoolean("showLast5", s.showLast5)
            .putBoolean("showMean", s.showMean)
            .putBoolean("showBest", s.showBest)
            .putBoolean("showCount", s.showCount)
            .putBoolean("showOfficial", s.showOfficial)
            .putInt("mbldCubes", s.mbldCubes)
            .putString("wcaId", s.wcaId)
            .putString("currentEvent", s.currentEvent)
            .putLong("currentSessionId", s.currentSessionId)
            .apply()
    }

    // Pamięć podręczna profilu WCA (surowy JSON), żeby rekordy były widoczne bez internetu.
    var wcaCacheJson: String?
        get() = prefs.getString("wcaCacheJson", null)
        set(v) { prefs.edit().putString("wcaCacheJson", v).apply() }

    var wcaCacheTime: Long
        get() = prefs.getLong("wcaCacheTime", 0)
        set(v) { prefs.edit().putLong("wcaCacheTime", v).apply() }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        name?.let { n -> enumValues<T>().firstOrNull { it.name == n } } ?: default
}
