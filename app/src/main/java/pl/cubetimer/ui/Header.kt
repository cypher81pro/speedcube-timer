package pl.cubetimer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.cubetimer.core.Events

/**
 * Górny pasek w stylu Cubic Timera: zębatka (ustawienia), nazwa konkurencji z sesją pod spodem
 * (dotknięcie nazwy = wybór konkurencji, dotknięcie sesji = wybór sesji) i ikony po prawej.
 */
@Composable
fun HeaderBar(
    vm: MainViewModel,
    onSettings: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val ev by vm.event.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var eventMenu by remember { mutableStateOf(false) }
    var sessionMenu by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val currentId = settings.currentSessionId
    val sessionName = if (currentId == ALL_SESSIONS) "wszystkie sesje"
    else sessions.firstOrNull { it.id == currentId }?.name ?: ""

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(Modifier.height(76.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Ustawienia", tint = accent, modifier = Modifier.width(30.dp))
            }
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Row(
                        Modifier.clickable { eventMenu = true }.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            ev.name.let { if (it.length > 16) ev.shortName else it },
                            color = accent, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = accent)
                    }
                    DropdownMenu(expanded = eventMenu, onDismissRequest = { eventMenu = false }) {
                        Events.all.forEach { e ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        e.name + if (!e.isWca) "  (nieoficjalna)" else "",
                                        fontWeight = if (e.id == ev.id) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = { eventMenu = false; vm.selectEvent(e.id) },
                            )
                        }
                    }
                }
                Box {
                    Text(
                        sessionName, color = accent, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { sessionMenu = true }.padding(horizontal = 8.dp),
                    )
                    SessionMenu(vm, sessionMenu) { sessionMenu = false }
                }
            }
            actions()
            IconButton(onClick = { sessionMenu = true }) { CubeIconView(CubeIcon.SHAPES, accent) }
        }
    }
}

/** Menu sesji + okna: nowa, zmiana nazwy, usunięcie. */
@Composable
fun SessionMenu(vm: MainViewModel, expanded: Boolean, onDismiss: () -> Unit) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var newDialog by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    val currentId = settings.currentSessionId
    val current = sessions.firstOrNull { it.id == currentId }

    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        sessions.forEach { s ->
            DropdownMenuItem(
                text = { Text(s.name, fontWeight = if (s.id == currentId) FontWeight.Bold else FontWeight.Normal) },
                onClick = { onDismiss(); vm.selectSession(s.id) },
            )
        }
        DropdownMenuItem(
            text = { Text("Wszystkie sesje", fontWeight = if (currentId == ALL_SESSIONS) FontWeight.Bold else FontWeight.Normal) },
            onClick = { onDismiss(); vm.selectSession(ALL_SESSIONS) },
        )
        HorizontalDivider()
        DropdownMenuItem(text = { Text("Nowa sesja…") }, onClick = { onDismiss(); newDialog = true })
        if (current != null) {
            DropdownMenuItem(text = { Text("Zmień nazwę sesji…") }, onClick = { onDismiss(); renameDialog = true })
            DropdownMenuItem(text = { Text("Usuń sesję…") }, onClick = { onDismiss(); deleteDialog = true })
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
