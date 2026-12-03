package pl.cubetimer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.cubetimer.core.EventDef
import pl.cubetimer.core.Penalty
import pl.cubetimer.core.ScrambleFormat
import pl.cubetimer.core.SessionStats
import pl.cubetimer.core.TimeFormat
import pl.cubetimer.core.Wca
import pl.cubetimer.core.WcaProfile
import pl.cubetimer.data.RunningDisplay
import pl.cubetimer.data.Settings
import kotlin.math.roundToInt

private val HoldColor = Color(0xFFE53935)
private val ReadyColor = Color(0xFF43A047)
private val InspectColor = Color(0xFFFFA000)

/** "36.14" -> "36" duże + ".14" mniejsze (jak w Cubic Timer). */
fun timeAnnotated(text: String, smallScale: Float = 0.62f): AnnotatedString {
    val i = text.lastIndexOf('.')
    if (i < 0) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text.substring(0, i))
        withStyle(SpanStyle(fontSize = smallScale.em)) { append(text.substring(i)) }
    }
}

@Composable
fun TimerScreen(vm: MainViewModel, onSettings: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val ev by vm.event.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val scr by vm.scramble.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val best by vm.eventBest.collectAsStateWithLifecycle()
    val wca by vm.wca.collectAsStateWithLifecycle()
    var manual by remember { mutableStateOf(false) }
    var editScramble by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary

    val idle = timer.phase == Phase.IDLE
    val hideStats = !idle && s.hideUiWhileSolving

    Column(Modifier.fillMaxSize()) {
        if (idle) {
            HeaderBar(vm, onSettings)
            ScrambleArea(vm, s, ev, scr)
            Row(
                Modifier.fillMaxWidth().padding(end = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                IconButton(onClick = { manual = true }) { CubeIconView(CubeIcon.ADD_TIME, accent) }
                IconButton(onClick = { editScramble = true }) { Icon(Icons.Filled.Edit, "Wpisz własny scramble", tint = accent) }
                IconButton(onClick = { vm.newScramble() }) { Icon(Icons.Filled.Refresh, "Nowy scramble", tint = accent) }
            }
        }

        // Obszar dotyku timera: wszystko poniżej scrambla.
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
                BottomStats(s, ev, stats, best, wca, scr.image.takeIf { idle && s.showScrambleImage })
            }
        }
    }

    if (manual) {
        ManualEntryDialog(ev) { value, penalty ->
            manual = false
            if (value != null) vm.addManual(value, penalty)
        }
    }
    if (editScramble) {
        var text by remember { mutableStateOf(scr.text ?: "") }
        AlertDialog(
            onDismissRequest = { editScramble = false },
            title = { Text("Własny scramble") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            },
            confirmButton = {
                TextButton(onClick = { editScramble = false; vm.setCustomScramble(text) }, enabled = text.isNotBlank()) { Text("Użyj") }
            },
            dismissButton = { TextButton(onClick = { editScramble = false }) { Text("Anuluj") } },
        )
    }
}

/**
 * Scramble wyśrodkowany, w kolorze akcentu. Wielkość zmienia się gestem szczypania (dwa palce)
 * albo w Ustawieniach. Dla Megaminxa każda linijka kończy się na U/U' – jeśli linia nie mieści się
 * w ekranie, litery są automatycznie zmniejszane tak, by nigdy nie przenieść końca linii.
 */
@Composable
private fun ScrambleArea(vm: MainViewModel, s: Settings, ev: EventDef, scr: ScrambleState) {
    val accent = MaterialTheme.colorScheme.primary
    var live by remember { mutableFloatStateOf(s.scrambleFontSp.toFloat()) }
    LaunchedEffect(s.scrambleFontSp) { live = s.scrambleFontSp.toFloat() }

    val pinch = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var zoomed = false
            do {
                val e = awaitPointerEvent()
                if (e.changes.count { it.pressed } >= 2) {
                    val z = e.calculateZoom()
                    if (z != 1f) {
                        live = (live * z).coerceIn(10f, 44f)
                        zoomed = true
                        e.changes.forEach { it.consume() }
                    }
                }
            } while (e.changes.any { it.pressed })
            if (zoomed) vm.updateSettings { it.copy(scrambleFontSp = live.roundToInt()) }
        }
    }

    Box(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
            .heightIn(min = 56.dp, max = 340.dp).then(pinch).verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        when {
            scr.unsupported -> Text("Brak scramblera dla tej konkurencji", color = accent)
            scr.loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                Text("  Generowanie scrambla…", color = accent)
            }
            else -> ScrambleText(scr.text ?: "", ev.id, live, accent)
        }
    }
}

@Composable
private fun ScrambleText(text: String, eventId: String, fontSp: Float, color: Color) {
    val base = TextStyle(fontSize = fontSp.sp, lineHeight = (fontSp * 1.4f).sp, color = color, textAlign = TextAlign.Center)
    val lines = remember(text, eventId) { ScrambleFormat.fixedLines(eventId, text) }
    if (lines == null) {
        Text(text, style = base, modifier = Modifier.fillMaxWidth())
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val maxW = constraints.maxWidth
        val widest = remember(lines, fontSp, maxW) {
            lines.maxOfOrNull {
                measurer.measure(AnnotatedString(it), style = base, softWrap = false, maxLines = 1).size.width
            } ?: 0
        }
        val factor = if (widest > maxW && widest > 0) maxW * 0.97f / widest else 1f
        val style = base.copy(fontSize = (fontSp * factor).sp, lineHeight = (fontSp * factor * 1.4f).sp)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            lines.forEach { Text(it, style = style, softWrap = false, maxLines = 1) }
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
    val accent = MaterialTheme.colorScheme.primary
    val style = TextStyle(
        fontSize = s.timerFontSp.sp * 1.25f,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        textAlign = TextAlign.Center,
        color = accent,
    )
    val inspecting = timer.inspectionStartNanos != 0L

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            ev.isMoves -> {
                Text(timer.lastTimeMs?.let { TimeFormat.formatSolve(it, timer.lastPenalty, moves = true) } ?: "FMC", style = style)
                OutlinedButton(onClick = onManual) { Text("Wpisz liczbę ruchów", color = accent) }
            }
            timer.phase == Phase.RUNNING -> {
                val ms = (now - timer.startNanos) / 1_000_000
                when (s.runningDisplay) {
                    RunningDisplay.FULL -> Text(timeAnnotated(TimeFormat.format(ms, 2)), style = style)
                    RunningDisplay.TENTHS -> Text(timeAnnotated(TimeFormat.format(ms, 1)), style = style)
                    RunningDisplay.SECONDS -> Text(TimeFormat.format(ms, 0), style = style)
                    RunningDisplay.HIDDEN -> Text("Układanie", style = style.copy(fontSize = (s.timerFontSp * 0.55f).sp))
                }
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
                Text(text, style = style.copy(color = color))
                Text("Inspekcja – przytrzymaj i puść, aby wystartować", color = accent, style = MaterialTheme.typography.bodySmall)
                if (timer.phase == Phase.INSPECTION) {
                    TextButton(onClick = { vm.cancelInspection() }) { Text("Anuluj inspekcję", color = accent) }
                }
            }
            else -> {
                val color = when (timer.phase) {
                    Phase.HOLDING -> HoldColor
                    Phase.READY -> ReadyColor
                    else -> accent
                }
                val text = when (timer.phase) {
                    Phase.HOLDING, Phase.READY -> TimeFormat.format(0, s.decimals)
                    else -> timer.lastTimeMs?.let { TimeFormat.formatSolve(it, timer.lastPenalty, s.decimals) }
                        ?: TimeFormat.format(0, s.decimals)
                }
                Text(timeAnnotated(text), style = style.copy(color = color))
                if (timer.phase == Phase.IDLE && timer.lastSolveId != null) LastSolveActions(vm, s, timer)
            }
        }
    }
}

@Composable
private fun LastSolveActions(vm: MainViewModel, s: Settings, timer: TimerState) {
    var confirm by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Penalty.NONE to "OK", Penalty.PLUS2 to "+2", Penalty.DNF to "DNF").forEach { (p, label) ->
            TextButton(onClick = { vm.setLastPenalty(p) }) {
                Text(
                    label,
                    color = if (timer.lastPenalty == p) accent else accent.copy(alpha = 0.45f),
                    fontWeight = if (timer.lastPenalty == p) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        TextButton(onClick = { if (s.confirmDelete) confirm = true else vm.deleteLast() }) {
            Text("Usuń", color = accent.copy(alpha = 0.45f))
        }
    }
    if (confirm) {
        ConfirmDialog("Usunąć ostatnie ułożenie?", "Tego nie da się cofnąć.", "Usuń") { ok ->
            confirm = false
            if (ok) vm.deleteLast()
        }
    }
}

/** Dół ekranu jak w Cubic Timer: po lewej podsumowanie, w środku podgląd, po prawej ostatnie wyniki i średnie. */
@Composable
private fun BottomStats(
    s: Settings, ev: EventDef, stats: SessionStats, best: EventBest, wca: WcaProfile?,
    image: androidx.compose.ui.graphics.ImageBitmap?,
) {
    val accent = MaterialTheme.colorScheme.primary
    val st = TextStyle(fontSize = 15.sp, lineHeight = 19.sp, color = accent, fontFeatureSettings = "tnum")
    fun f(v: Long?) = TimeFormat.formatStat(v, s.decimals, ev.isMoves)

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            if (s.showMean) {
                Text("Odchylenie: ${f(stats.deviation)}", style = st)
                Text("Średnia: ${f(stats.meanAll)}", style = st)
            }
            if (s.showBest) {
                Text("Najlepszy: ${f(stats.bestSingle)}", style = st)
                val pb = best.single
                if (pb != null && (stats.bestSingle == null || pb < stats.bestSingle!!)) {
                    Text("PB (wszystkie sesje): ${f(pb)}", style = st)
                }
            }
            if (s.showCount) {
                Text("Ułożeń: ${stats.count}" + if (stats.dnfCount > 0) " (DNF ${stats.dnfCount})" else "", style = st)
            }
            if (s.showOfficial) {
                val rec = wca?.records?.get(ev.id)
                val text = when {
                    wca == null -> null
                    rec == null -> "WCA: -"
                    ev.isMultiBlind -> "WCA: " + (rec.singleRaw?.let { Wca.describeMultiBlind(it) } ?: "-")
                    else -> "WCA: ${f(rec.single)}" + (rec.average?.let { " / ${f(it)}" } ?: "")
                }
                if (text != null) Text(text, style = st.copy(fontWeight = FontWeight.Bold))
            }
        }
        if (image != null) {
            Image(bitmap = image, contentDescription = "Podgląd scrambla", modifier = Modifier.width(110.dp).padding(horizontal = 4.dp))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            if (s.showLast5 && stats.lastSolves.isNotEmpty()) {
                Text("Ostatnie wyniki:", style = st)
                stats.lastSolves.forEach {
                    Text(TimeFormat.formatSolve(it.timeMs, it.penalty, s.decimals, ev.isMoves), style = st)
                }
                Text("", style = st.copy(fontSize = 6.sp, lineHeight = 6.sp))
            }
            stats.lines.forEach { line ->
                val label = line.spec.label.replaceFirstChar { it.uppercase() }
                Text("$label: ${f(line.current)}", style = st)
            }
        }
    }
}
