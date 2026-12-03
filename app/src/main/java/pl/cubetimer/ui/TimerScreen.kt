package pl.cubetimer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.cubetimer.core.EventDef
import pl.cubetimer.core.Penalty
import pl.cubetimer.core.SessionStats
import pl.cubetimer.core.TimeFormat
import pl.cubetimer.core.Wca
import pl.cubetimer.core.WcaProfile
import pl.cubetimer.data.RunningDisplay
import pl.cubetimer.data.Settings

private val HoldColor = Color(0xFFE53935)
private val ReadyColor = Color(0xFF43A047)
private val InspectColor = Color(0xFFFFA000)

@Composable
fun TimerScreen(vm: MainViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val ev by vm.event.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val scr by vm.scramble.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val best by vm.eventBest.collectAsStateWithLifecycle()
    val wca by vm.wca.collectAsStateWithLifecycle()
    var manual by remember { mutableStateOf(false) }

    val idle = timer.phase == Phase.IDLE
    val hideStats = !idle && s.hideUiWhileSolving

    Column(Modifier.fillMaxSize()) {
        if (idle) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                EventPicker(ev, enabled = true) { vm.selectEvent(it) }
                Spacer(Modifier.weight(1f))
                SessionPicker(vm, enabled = true)
            }
            ScramblePanel(
                s = s, ev = ev, scr = scr,
                onSmaller = { vm.updateSettings { it.copy(scrambleFontSp = (it.scrambleFontSp - 2).coerceAtLeast(10)) } },
                onBigger = { vm.updateSettings { it.copy(scrambleFontSp = (it.scrambleFontSp + 2).coerceAtMost(40)) } },
                onRefresh = { vm.newScramble() },
                onManual = { manual = true },
            )
        }

        // Obszar dotyku timera: cały dół ekranu (bez scrambla i przycisków).
        val touchModifier = if (ev.isMoves) Modifier else Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = true)
                vm.onTouchDown()
                do {
                    val e = awaitPointerEvent()
                } while (e.changes.any { it.pressed })
                vm.onTouchUp()
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().then(touchModifier)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimerDisplay(vm, s, ev, timer, onManual = { manual = true })
            }
            if (!hideStats) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
                    StatsPanel(s, ev, stats, best, wca, Modifier.weight(1f))
                    val img = scr.image
                    if (idle && s.showScrambleImage && img != null) {
                        Image(
                            bitmap = img, contentDescription = "Podgląd scrambla",
                            modifier = Modifier.width(130.dp).padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }

    if (manual) {
        ManualEntryDialog(ev) { value, penalty ->
            manual = false
            if (value != null) vm.addManual(value, penalty)
        }
    }
}

@Composable
private fun ScramblePanel(
    s: Settings, ev: EventDef, scr: ScrambleState,
    onSmaller: () -> Unit, onBigger: () -> Unit, onRefresh: () -> Unit, onManual: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.weight(1f).heightIn(min = 48.dp, max = 300.dp).verticalScroll(rememberScrollState())) {
            when {
                scr.unsupported -> Text("Brak scramblera dla tej konkurencji", style = MaterialTheme.typography.bodyMedium)
                scr.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("  Generowanie scrambla…", style = MaterialTheme.typography.bodyMedium)
                }
                else -> Text(
                    scr.text ?: "",
                    fontSize = s.scrambleFontSp.sp,
                    lineHeight = (s.scrambleFontSp * 1.35f).sp,
                    fontFamily = if (ev.id == "minx" || ev.id == "kilominx") FontFamily.Monospace else FontFamily.Default,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row {
                TextButton(onClick = onSmaller, modifier = Modifier.width(44.dp)) { Text("A−", fontSize = 13.sp) }
                TextButton(onClick = onBigger, modifier = Modifier.width(44.dp)) { Text("A+", fontSize = 17.sp) }
            }
            Row {
                IconButton(onClick = onRefresh) { Icon(Icons.Filled.Refresh, contentDescription = "Nowy scramble") }
                IconButton(onClick = onManual) { Icon(Icons.Filled.Edit, contentDescription = "Wpisz czas ręcznie") }
            }
        }
    }
}

@Composable
private fun TimerDisplay(vm: MainViewModel, s: Settings, ev: EventDef, timer: TimerState, onManual: () -> Unit) {
    var now by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(timer.phase, timer.inspectionStartNanos) {
        if (timer.phase != Phase.IDLE) {
            while (true) {
                withFrameNanos { }
                now = System.nanoTime()
            }
        }
    }
    val style = TextStyle(
        fontSize = s.timerFontSp.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
        textAlign = TextAlign.Center,
    )
    val inspecting = timer.inspectionStartNanos != 0L

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            ev.isMoves -> {
                Text(
                    timer.lastTimeMs?.let { TimeFormat.formatSolve(it, timer.lastPenalty, moves = true) } ?: "FMC",
                    style = style,
                )
                FilledTonalButton(onClick = onManual) { Text("Wpisz liczbę ruchów") }
            }
            timer.phase == Phase.RUNNING -> {
                val ms = (now - timer.startNanos) / 1_000_000
                val text = when (s.runningDisplay) {
                    RunningDisplay.FULL -> TimeFormat.format(ms, 2)
                    RunningDisplay.TENTHS -> TimeFormat.format(ms, 1)
                    RunningDisplay.SECONDS -> TimeFormat.format(ms, 0)
                    RunningDisplay.HIDDEN -> "Układanie"
                }
                Text(text, style = if (s.runningDisplay == RunningDisplay.HIDDEN) style.copy(fontSize = (s.timerFontSp * 0.5f).sp) else style)
            }
            inspecting -> {
                val elapsedMs = (now - timer.inspectionStartNanos) / 1_000_000
                val text = when {
                    elapsedMs >= 17_000 -> "DNF"
                    elapsedMs >= 15_000 -> "+2"
                    else -> ((15_000 - elapsedMs + 999) / 1000).toString()
                }
                val color = when (timer.phase) {
                    Phase.HOLDING -> HoldColor
                    Phase.READY -> ReadyColor
                    else -> InspectColor
                }
                Text(text, style = style, color = color)
                Text("Inspekcja – przytrzymaj, puść żeby wystartować", style = MaterialTheme.typography.bodySmall)
                if (timer.phase == Phase.INSPECTION) {
                    TextButton(onClick = { vm.cancelInspection() }) { Text("Anuluj inspekcję") }
                }
            }
            else -> {
                val color = when (timer.phase) {
                    Phase.HOLDING -> HoldColor
                    Phase.READY -> ReadyColor
                    else -> Color.Unspecified
                }
                val text = when (timer.phase) {
                    Phase.HOLDING, Phase.READY -> TimeFormat.format(0, s.decimals)
                    else -> timer.lastTimeMs?.let { TimeFormat.formatSolve(it, timer.lastPenalty, s.decimals) }
                        ?: TimeFormat.format(0, s.decimals)
                }
                Text(text, style = style, color = color)
                if (timer.phase == Phase.IDLE && timer.lastSolveId != null) {
                    LastSolveActions(vm, s, timer)
                } else if (timer.phase == Phase.IDLE) {
                    Text(
                        if (s.inspection) "Dotknij, aby rozpocząć inspekcję" else "Przytrzymaj i puść, aby wystartować",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun LastSolveActions(vm: MainViewModel, s: Settings, timer: TimerState) {
    var confirm by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PenaltyButton("OK", timer.lastPenalty == Penalty.NONE) { vm.setLastPenalty(Penalty.NONE) }
        PenaltyButton("+2", timer.lastPenalty == Penalty.PLUS2) { vm.setLastPenalty(Penalty.PLUS2) }
        PenaltyButton("DNF", timer.lastPenalty == Penalty.DNF) { vm.setLastPenalty(Penalty.DNF) }
        OutlinedButton(onClick = { if (s.confirmDelete) confirm = true else vm.deleteLast() }) {
            Text("Usuń", color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirm) {
        ConfirmDialog("Usunąć ostatnie ułożenie?", "Tego nie da się cofnąć.", "Usuń") { ok ->
            confirm = false
            if (ok) vm.deleteLast()
        }
    }
}

@Composable
private fun PenaltyButton(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) FilledTonalButton(onClick = onClick) { Text(label) }
    else OutlinedButton(onClick = onClick) { Text(label) }
}

@Composable
private fun StatsPanel(
    s: Settings, ev: EventDef, stats: SessionStats, best: EventBest, wca: WcaProfile?, modifier: Modifier,
) {
    val small = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
    val bold = small.copy(fontWeight = FontWeight.Bold)
    fun f(v: Long?) = TimeFormat.formatStat(v, s.decimals, ev.isMoves)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        if (stats.lines.isNotEmpty()) {
            Row {
                Text("", Modifier.weight(0.8f), style = small)
                Text("bieżąca", Modifier.weight(1f), style = small, color = MaterialTheme.colorScheme.outline)
                Text("najlepsza", Modifier.weight(1f), style = small, color = MaterialTheme.colorScheme.outline)
            }
            stats.lines.forEach { line ->
                Row {
                    Text(line.spec.label, Modifier.weight(0.8f), style = bold)
                    Text(f(line.current), Modifier.weight(1f), style = small)
                    Text(f(line.best), Modifier.weight(1f), style = small)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 3.dp))
        }
        if (s.showLast5) {
            val last = stats.lastSolves.joinToString("  ") {
                TimeFormat.formatSolve(it.timeMs, it.penalty, s.decimals, ev.isMoves)
            }
            Text("Ostatnie: " + last.ifEmpty { "-" }, style = small, maxLines = 1)
        }
        if (s.showMean || s.showCount) {
            Row {
                if (s.showMean) Text("Średnia: ${f(stats.meanAll)}", Modifier.weight(1f), style = small)
                if (s.showCount) {
                    Text(
                        "Ułożeń: ${stats.count}" + if (stats.dnfCount > 0) " (DNF ${stats.dnfCount})" else "",
                        Modifier.weight(1f), style = small,
                    )
                }
            }
        }
        if (s.showBest) {
            Text(
                "Najlepszy: ${f(stats.bestSingle)}   PB apki: ${f(best.single)}" +
                    (best.averageLabel?.let { " / $it ${f(best.average)}" } ?: ""),
                style = small, maxLines = 1,
            )
        }
        if (s.showOfficial) {
            val rec = wca?.records?.get(ev.id)
            val text = when {
                wca == null -> if (s.wcaId.isBlank()) null else "WCA: brak danych (sprawdź w Ustawieniach)"
                rec == null -> "WCA: brak oficjalnego wyniku"
                ev.isMultiBlind -> "WCA: " + (rec.singleRaw?.let { Wca.describeMultiBlind(it) } ?: "-")
                else -> "WCA: single ${f(rec.single)}" + (rec.average?.let { " / średnia ${f(it)}" } ?: "")
            }
            if (text != null) Text(text, style = bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
        Spacer(Modifier.height(2.dp))
    }
}
