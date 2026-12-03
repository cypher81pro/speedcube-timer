package pl.cubetimer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.cubetimer.core.EventDef
import pl.cubetimer.core.Events
import pl.cubetimer.core.Penalty
import pl.cubetimer.core.TimeFormat
import pl.cubetimer.data.SolveRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.forLanguageTag("pl-PL"))
fun formatDate(ms: Long): String = if (ms <= 0) "-" else dateFmt.format(Date(ms))

/** Przycisk z rozwijaną listą konkurencji. */
@Composable
fun EventPicker(current: EventDef, enabled: Boolean, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, enabled = enabled) {
            Text(current.shortName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Events.all.forEach { ev ->
                DropdownMenuItem(
                    text = { Text(ev.name + if (!ev.isWca) "  (nieoficjalna)" else "") },
                    onClick = { open = false; onSelect(ev.id) },
                )
            }
        }
    }
}

/** Wybór sesji + zarządzanie (nowa, zmiana nazwy, usunięcie). */
@Composable
fun SessionPicker(vm: MainViewModel, enabled: Boolean) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var newDialog by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    val currentId = settings.currentSessionId
    val current = sessions.firstOrNull { it.id == currentId }
    val label = if (currentId == ALL_SESSIONS) "Wszystkie sesje" else current?.name ?: "…"

    Box {
        TextButton(onClick = { open = true }, enabled = enabled) {
            Text(label, maxLines = 1)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            sessions.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.name, fontWeight = if (s.id == currentId) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; vm.selectSession(s.id) },
                )
            }
            DropdownMenuItem(
                text = { Text("Wszystkie sesje", fontWeight = if (currentId == ALL_SESSIONS) FontWeight.Bold else FontWeight.Normal) },
                onClick = { open = false; vm.selectSession(ALL_SESSIONS) },
            )
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Nowa sesja…") }, onClick = { open = false; newDialog = true })
            if (current != null) {
                DropdownMenuItem(text = { Text("Zmień nazwę sesji…") }, onClick = { open = false; renameDialog = true })
                DropdownMenuItem(text = { Text("Usuń sesję…") }, onClick = { open = false; deleteDialog = true })
            }
        }
    }

    if (newDialog) NameDialog("Nowa sesja", "") { name -> newDialog = false; name?.let { vm.createSession(it) } }
    if (renameDialog && current != null) {
        NameDialog("Zmień nazwę sesji", current.name) { name -> renameDialog = false; name?.let { vm.renameSession(current.id, it) } }
    }
    if (deleteDialog && current != null) {
        ConfirmDialog(
            title = "Usunąć sesję?",
            text = "Sesja „${current.name}” i wszystkie jej ułożenia zostaną usunięte.",
            confirm = "Usuń",
            onResult = { ok -> deleteDialog = false; if (ok) vm.deleteSession(current.id) },
        )
    }
}

@Composable
fun NameDialog(title: String, initial: String, onResult: (String?) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { onResult(null) },
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("Nazwa") }) },
        confirmButton = { TextButton(onClick = { onResult(text.trim()) }, enabled = text.isNotBlank()) { Text("OK") } },
        dismissButton = { TextButton(onClick = { onResult(null) }) { Text("Anuluj") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onResult: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onResult(false) },
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onResult(true) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = { onResult(false) }) { Text("Anuluj") } },
    )
}

@Composable
fun PenaltyChips(selected: Penalty, onSelect: (Penalty) -> Unit, moves: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = selected == Penalty.NONE, onClick = { onSelect(Penalty.NONE) }, label = { Text("OK") })
        if (!moves) FilterChip(selected = selected == Penalty.PLUS2, onClick = { onSelect(Penalty.PLUS2) }, label = { Text("+2") })
        FilterChip(selected = selected == Penalty.DNF, onClick = { onSelect(Penalty.DNF) }, label = { Text("DNF") })
    }
}

/** Ręczne wpisanie wyniku. Dla FMC – liczba ruchów. */
@Composable
fun ManualEntryDialog(event: EventDef, onResult: (Long?, Penalty) -> Unit) {
    var text by remember { mutableStateOf("") }
    var penalty by remember { mutableStateOf(Penalty.NONE) }
    val parsed: Long? = if (event.isMoves) text.trim().toLongOrNull()?.takeIf { it in 1..80 } else TimeFormat.parse(text)
    AlertDialog(
        onDismissRequest = { onResult(null, Penalty.NONE) },
        title = { Text(if (event.isMoves) "Wpisz liczbę ruchów" else "Wpisz czas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (event.isMoves) KeyboardType.Number else KeyboardType.Decimal),
                    label = { Text(if (event.isMoves) "Ruchy" else "Czas, np. 1234 = 12.34 albo 1:02.34") },
                    supportingText = {
                        if (!event.isMoves && text.isNotBlank()) Text(parsed?.let { "= " + TimeFormat.format(it) } ?: "Nie rozpoznano czasu")
                    },
                )
                PenaltyChips(penalty, { penalty = it }, moves = event.isMoves)
            }
        },
        confirmButton = {
            TextButton(onClick = { onResult(parsed, penalty) }, enabled = parsed != null) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = { onResult(null, Penalty.NONE) }) { Text("Anuluj") } },
    )
}

/** Szczegóły jednego ułożenia: kara, komentarz, scramble, usunięcie. */
@Composable
fun SolveDialog(vm: MainViewModel, solveId: Long, number: Int?, onClose: () -> Unit) {
    var row by remember(solveId) { mutableStateOf<SolveRow?>(null) }
    var comment by remember(solveId) { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    LaunchedEffect(solveId) {
        row = vm.loadSolve(solveId)
        comment = row?.comment ?: ""
    }
    val r = row ?: return
    val ev = Events.get(r.event)
    AlertDialog(
        onDismissRequest = {
            if (comment != r.comment) vm.setComment(r.id, comment)
            onClose()
        },
        title = {
            Text(
                (number?.let { "#$it  " } ?: "") +
                    TimeFormat.formatSolve(r.timeMs, r.penalty, settings.decimals, ev.isMoves)
            )
        },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${ev.name} · ${formatDate(r.date)} · ${r.source}", style = MaterialTheme.typography.bodySmall)
                PenaltyChips(r.penalty, { p -> vm.setPenalty(r.id, p); row = r.copy(penalty = p) }, moves = ev.isMoves)
                if (r.scramble.isNotBlank()) {
                    Text("Scramble:", style = MaterialTheme.typography.labelMedium)
                    Text(r.scramble, style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = comment, onValueChange = { comment = it },
                    label = { Text("Komentarz") }, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (comment != r.comment) vm.setComment(r.id, comment)
                onClose()
            }) { Text("Zamknij") }
        },
        dismissButton = {
            TextButton(onClick = {
                if (settings.confirmDelete) confirmDelete = true else { vm.deleteSolve(r.id); onClose() }
            }) { Text("Usuń", color = MaterialTheme.colorScheme.error) }
        },
    )
    if (confirmDelete) {
        ConfirmDialog("Usunąć ułożenie?", "Tego nie da się cofnąć.", "Usuń") { ok ->
            confirmDelete = false
            if (ok) { vm.deleteSolve(r.id); onClose() }
        }
    }
}
