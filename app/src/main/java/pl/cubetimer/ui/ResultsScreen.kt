package pl.cubetimer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.cubetimer.core.Penalty
import pl.cubetimer.core.TimeEntry
import pl.cubetimer.core.TimeFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val shortDate = SimpleDateFormat("d.MM", Locale.forLanguageTag("pl-PL"))
private val PenaltyRed = Color(0xFFFF5A4E)

@Composable
fun ResultsScreen(vm: MainViewModel, onSettings: () -> Unit) {
    val ev by vm.event.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    var query by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary

    // Numer ułożenia = pozycja w sesji (1 = najstarsze); lista od najnowszych.
    val shown: List<Pair<TimeEntry, Int>> = remember(entries, query) {
        val q = query.trim()
        val all = entries.mapIndexed { i, e -> e to (i + 1) }.asReversed()
        if (q.isEmpty()) all else all.filter { it.first.comment.contains(q, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize()) {
        HeaderBar(vm, onSettings)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Row(Modifier.height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { manual = true }) { CubeIconView(CubeIcon.ADD_TIME, MaterialTheme.colorScheme.onSurface) }
                Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    if (query.isEmpty()) Text("Szukaj w komentarzach", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 18.sp)
                    BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Wyczyść", tint = MaterialTheme.colorScheme.onSurface) }
                }
                Text(
                    "${shown.size}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp, modifier = Modifier.padding(end = 10.dp),
                )
            }
        }

        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (query.isBlank()) "Brak ułożeń w tej sesji" else "Brak wyników z takim komentarzem")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(count = shown.size, key = { i -> shown[i].first.id }) { i ->
                    val (e, number) = shown[i]
                    SolveCard(e, s.decimals, ev.isMoves) { open = e.id to number }
                }
            }
        }
    }

    open?.let { (id, num) -> SolveDialog(vm, id, num) { open = null } }
    if (manual) {
        ManualEntryDialog(ev) { value, penalty ->
            manual = false
            if (value != null) vm.addManual(value, penalty)
        }
    }
}

@Composable
private fun SolveCard(e: TimeEntry, decimals: Int, moves: Boolean, onClick: () -> Unit) {
    val main = when {
        e.penalty == Penalty.DNF -> "DNF"
        moves -> e.timeMs.toString()
        e.penalty == Penalty.PLUS2 -> TimeFormat.format(e.timeMs + 2000, decimals)
        else -> TimeFormat.format(e.timeMs, decimals)
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().height(74.dp).clickable(onClick = onClick),
    ) {
        Box(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                shortDate.format(Date(e.date)), fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.TopStart),
            )
            if (e.penalty == Penalty.PLUS2) {
                Text("+2", color = PenaltyRed, fontSize = 13.sp, modifier = Modifier.align(Alignment.TopEnd))
            }
            if (e.comment.isNotBlank()) {
                Text("•", color = MaterialTheme.colorScheme.primary, fontSize = 16.sp, modifier = Modifier.align(Alignment.BottomEnd))
            }
            Text(
                timeAnnotated(main, 0.75f),
                fontSize = 24.sp, fontWeight = FontWeight.Bold,
                color = if (e.penalty == Penalty.DNF) PenaltyRed else MaterialTheme.colorScheme.onSurface,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.align(Alignment.Center).padding(top = 10.dp),
            )
        }
    }
}
