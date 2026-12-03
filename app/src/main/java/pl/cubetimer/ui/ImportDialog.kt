package pl.cubetimer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import pl.cubetimer.core.Events
import pl.cubetimer.core.TimeFormat

/** Podgląd importu: każdą grupę (sesję) można włączyć/wyłączyć i przypisać do konkurencji. */
@Composable
fun ImportDialog(vm: MainViewModel, pending: PendingImport) {
    Dialog(onDismissRequest = { vm.cancelImport() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(12.dp), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp)) {
                Text("Import: ${pending.formatName}", style = MaterialTheme.typography.titleLarge)
                val selected = pending.choices.filter { it.include }.sumOf { it.group.solves.size }
                Text(
                    "Sprawdź, do której konkurencji trafi każda sesja. Każda grupa stanie się osobną sesją. " +
                        "Do zaimportowania: $selected ułożeń.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                HorizontalDivider()
                LazyColumn(Modifier.weight(1f)) {
                    itemsIndexed(pending.choices) { i, c ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = c.include, onCheckedChange = { vm.updateImportChoice(i, c.copy(include = it)) })
                            Column(Modifier.weight(1f)) {
                                Text(c.group.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                                val best = c.group.solves.filter { it.penalty != pl.cubetimer.core.Penalty.DNF }
                                    .minOfOrNull { it.timeMs + if (it.penalty == pl.cubetimer.core.Penalty.PLUS2) 2000 else 0 }
                                Text(
                                    "${c.group.solves.size} ułożeń · najlepszy ${best?.let { TimeFormat.format(it) } ?: "-"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline,
                                )
                            }
                            EventChooser(c.event, enabled = c.include) { vm.updateImportChoice(i, c.copy(event = it)) }
                        }
                        HorizontalDivider(thickness = 0.5.dp)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = { vm.cancelImport() }) { Text("Anuluj") }
                    Button(onClick = { vm.confirmImport() }, modifier = Modifier.padding(start = 12.dp), enabled = selected > 0) {
                        Text("Importuj")
                    }
                }
            }
        }
    }
}

@Composable
private fun EventChooser(current: String, enabled: Boolean, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, enabled = enabled) {
            Text(Events.get(current).shortName)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Events.all.forEach { ev ->
                DropdownMenuItem(text = { Text(ev.name) }, onClick = { open = false; onSelect(ev.id) })
            }
        }
    }
}
