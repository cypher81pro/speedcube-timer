package pl.cubetimer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.cubetimer.core.Penalty
import pl.cubetimer.core.TimeFormat

@Composable
fun ResultsScreen(vm: MainViewModel) {
    val ev by vm.event.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    val tnum = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum")

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            EventPicker(ev, enabled = true) { vm.selectEvent(it) }
            Spacer(Modifier.weight(1f))
            SessionPicker(vm, enabled = true)
        }
        Text(
            "Ułożeń: ${entries.size}  ·  dotknij wyniku, aby zmienić karę, dodać komentarz lub usunąć",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        HorizontalDivider()
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Brak ułożeń w tej sesji") }
        } else {
            val n = entries.size
            LazyColumn(Modifier.fillMaxSize()) {
                items(count = n, key = { i -> entries[n - 1 - i].id }) { i ->
                    val e = entries[n - 1 - i]
                    val number = n - i
                    Row(
                        Modifier.fillMaxWidth().clickable { open = e.id to number }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("$number.", Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        Text(
                            TimeFormat.formatSolve(e.timeMs, e.penalty, s.decimals, ev.isMoves),
                            Modifier.weight(1f), style = tnum,
                            fontWeight = if (e.penalty == Penalty.NONE) FontWeight.Medium else FontWeight.Normal,
                            color = if (e.penalty == Penalty.DNF) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(formatDate(e.date), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
        }
    }

    open?.let { (id, num) -> SolveDialog(vm, id, num) { open = null } }
}
