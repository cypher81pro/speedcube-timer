package pl.cubetimer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.cubetimer.core.AvgSpec
import pl.cubetimer.core.DNF_VALUE
import pl.cubetimer.core.SessionStats
import pl.cubetimer.core.Stats
import pl.cubetimer.core.TimeFormat

private val ALL_SPECS = listOf(
    AvgSpec.MO3, AvgSpec.AO5, AvgSpec.AO12, AvgSpec.AO25, AvgSpec.AO50,
    AvgSpec.AO100, AvgSpec(200, false), AvgSpec(500, false), AvgSpec.AO1000,
)

private class ChartData(val singles: List<Long?>, val avg: List<Long?>, val avgLabel: String)

@Composable
fun StatsScreen(vm: MainViewModel) {
    val ev by vm.event.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    val best by vm.eventBest.collectAsStateWithLifecycle()
    val wca by vm.wca.collectAsStateWithLifecycle()
    var range by remember { mutableIntStateOf(100) }

    val full by produceState(SessionStats.EMPTY, entries, ev) {
        value = withContext(Dispatchers.Default) { Stats.summarize(entries, ALL_SPECS, ev.isMoves) }
    }
    val chart by produceState<ChartData?>(null, entries, ev, range) {
        value = withContext(Dispatchers.Default) {
            val values = entries.map { Stats.valueOf(it, ev.isMoves) }
            val spec = if (range <= 100) AvgSpec.AO5 else if (range <= 1000) AvgSpec.AO12 else AvgSpec.AO100
            val rolling = Stats.rolling(values, spec, ev.isMoves)
            val from = if (range == 0) 0 else (values.size - range).coerceAtLeast(0)
            ChartData(
                singles = values.subList(from, values.size).map { if (it == DNF_VALUE) null else it },
                avg = rolling.subList(from, rolling.size).map { if (it == DNF_VALUE) null else it },
                avgLabel = spec.label,
            )
        }
    }
    fun f(v: Long?) = TimeFormat.formatStat(v, s.decimals, ev.isMoves)
    val tnum = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            EventPicker(ev, enabled = true) { vm.selectEvent(it) }
            Spacer(Modifier.weight(1f))
            SessionPicker(vm, enabled = true)
        }

        Card(Modifier.fillMaxWidth().padding(12.dp)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Podsumowanie", style = MaterialTheme.typography.titleMedium)
                Text("Ułożeń: ${full.count}   DNF: ${full.dnfCount}", style = tnum)
                Text("Najlepszy: ${f(full.bestSingle)}   Najgorszy: ${f(full.worstSingle)}", style = tnum)
                Text("Średnia ze wszystkich: ${f(full.meanAll)}", style = tnum)
                Text(
                    "PB w aplikacji (wszystkie sesje): ${f(best.single)}" +
                        (best.averageLabel?.let { " / $it ${f(best.average)}" } ?: ""),
                    style = tnum,
                )
                wca?.records?.get(ev.id)?.let { r ->
                    Text(
                        "Oficjalnie (WCA): single ${f(r.single)}" + (r.average?.let { " / średnia ${f(it)}" } ?: "") +
                            (r.singleNationalRank?.let { "  · NR $it" } ?: ""),
                        style = tnum, color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row {
                    Text("Średnia", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    Text("bieżąca", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    Text("najlepsza", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                }
                full.lines.forEach { l ->
                    Row {
                        Text(l.spec.label, Modifier.weight(1f), style = tnum, fontWeight = FontWeight.Bold)
                        Text(f(l.current), Modifier.weight(1f), style = tnum)
                        Text(f(l.best), Modifier.weight(1f), style = tnum)
                    }
                }
            }
        }

        Text("Wykres czasów", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, top = 16.dp))
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(100 to "100", 1000 to "1000", 0 to "Wszystkie").forEach { (n, label) ->
                FilterChip(selected = range == n, onClick = { range = n }, label = { Text(label) })
            }
        }
        chart?.let { c ->
            TimeChart(c, Modifier.fillMaxWidth().height(240.dp).padding(12.dp))
            Text(
                "Kropki: pojedyncze ułożenia · linia: ${c.avgLabel}",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Text(
            "Rozbudowana analiza (zakresy dat, porównania okresów, rozkład czasów) pojawi się w etapie 2.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun TimeChart(c: ChartData, modifier: Modifier) {
    val dotColor = MaterialTheme.colorScheme.outline
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val values = c.singles.filterNotNull()
        if (values.size < 2) return@Canvas
        // Zakres osi Y bez skrajnych wartości (1% i 99%), żeby pojedyncze wpadki nie spłaszczały wykresu.
        val sorted = values.sorted()
        val lo = sorted[(sorted.size * 0.01).toInt()].toFloat()
        val hi = sorted[((sorted.size - 1) * 0.99).toInt()].toFloat()
        val span = (hi - lo).coerceAtLeast(1f)
        val n = c.singles.size
        fun x(i: Int) = if (n <= 1) 0f else size.width * i / (n - 1)
        fun y(v: Long) = size.height - ((v - lo) / span).coerceIn(0f, 1f) * size.height
        for (k in 0..4) {
            val yy = size.height * k / 4
            drawLine(gridColor, Offset(0f, yy), Offset(size.width, yy), strokeWidth = 1f)
        }
        val r = if (n > 500) 1.5f else 3f
        c.singles.forEachIndexed { i, v -> if (v != null) drawCircle(dotColor, r, Offset(x(i), y(v))) }
        val path = Path()
        var started = false
        c.avg.forEachIndexed { i, v ->
            if (v == null) { started = false; return@forEachIndexed }
            if (!started) { path.moveTo(x(i), y(v)); started = true } else path.lineTo(x(i), y(v))
        }
        drawPath(path, lineColor, style = Stroke(width = 4f))
    }
}
