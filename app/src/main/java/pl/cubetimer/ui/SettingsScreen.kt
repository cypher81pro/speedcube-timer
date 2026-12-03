package pl.cubetimer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import pl.cubetimer.data.ACCENTS
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.cubetimer.core.AvgSpec
import pl.cubetimer.core.Events
import pl.cubetimer.core.TimeFormat
import pl.cubetimer.core.Wca
import pl.cubetimer.data.RunningDisplay
import pl.cubetimer.data.Settings
import pl.cubetimer.data.ThemeMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val wca by vm.wca.collectAsStateWithLifecycle()
    val wcaStatus by vm.wcaStatus.collectAsStateWithLifecycle()
    val pending by vm.pendingImport.collectAsStateWithLifecycle()
    val total by produceState(0, pending, wcaStatus) { value = vm.totalSolves() }
    fun upd(t: (Settings) -> Settings) = vm.updateSettings(t)

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadImport(uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Section("Inspekcja")
        SwitchRow("Inspekcja WCA (15 s)", "Dotknięcie ekranu rozpoczyna odliczanie inspekcji", s.inspection) { v -> upd { it.copy(inspection = v) } }
        SwitchRow("Automatyczne kary za inspekcję", "Start po 15 s = +2, po 17 s = DNF", s.inspectionPenalties, s.inspection) { v -> upd { it.copy(inspectionPenalties = v) } }
        SwitchRow("Ostrzeżenia 8 s i 12 s", "Jak sędzia na zawodach", s.inspectionWarnings, s.inspection) { v -> upd { it.copy(inspectionWarnings = v) } }
        SwitchRow("Ostrzeżenia: wibracja", null, s.warningVibrate, s.inspection && s.inspectionWarnings) { v -> upd { it.copy(warningVibrate = v) } }
        SwitchRow("Ostrzeżenia: dźwięk", null, s.warningSound, s.inspection && s.inspectionWarnings) { v -> upd { it.copy(warningSound = v) } }

        Section("Start timera")
        SliderRow(
            "Czas przytrzymania: ${"%.2f".format(s.holdMs / 1000.0)} s" + if (s.holdMs == 550) " (jak Stackmat)" else "",
            s.holdMs.toFloat(), 0f..1000f, steps = 39,
        ) { v -> upd { it.copy(holdMs = (v / 25).roundToInt() * 25) } }
        Row(Modifier.padding(horizontal = 16.dp)) {
            OutlinedButton(onClick = { upd { it.copy(holdMs = 550) } }) { Text("Przywróć 0,55 s (Stackmat)") }
        }
        SwitchRow("Wibracja przy gotowości (zielony)", null, s.vibrateOnReady) { v -> upd { it.copy(vibrateOnReady = v) } }

        Section("Podczas układania")
        Text("Widoczność upływającego czasu", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium)
        RunningDisplay.entries.forEach { rd ->
            RadioRow(rd.label, s.runningDisplay == rd) { upd { it.copy(runningDisplay = rd) } }
        }
        SwitchRow("Ukryj statystyki podczas układania", "Na ekranie zostaje tylko czas", s.hideUiWhileSolving) { v -> upd { it.copy(hideUiWhileSolving = v) } }

        Section("Wyświetlanie")
        SwitchRow("Pokazuj tysięczne części sekundy", "Np. 9.876 zamiast 9.87", s.decimals == 3) { v -> upd { it.copy(decimals = if (v) 3 else 2) } }
        SliderRow("Wielkość czasu: ${s.timerFontSp}", s.timerFontSp.toFloat(), 40f..120f, steps = 15) { v -> upd { it.copy(timerFontSp = v.roundToInt()) } }
        SliderRow("Wielkość scrambla: ${s.scrambleFontSp} (na ekranie timera: szczypnij dwoma palcami)", s.scrambleFontSp.toFloat(), 10f..44f, steps = 16) { v -> upd { it.copy(scrambleFontSp = v.roundToInt()) } }
        SwitchRow("Wizualizacja scrambla", null, s.showScrambleImage) { v -> upd { it.copy(showScrambleImage = v) }; if (v) vm.newScramble() }
        SwitchRow("Nie wygaszaj ekranu", null, s.keepScreenOn) { v -> upd { it.copy(keepScreenOn = v) } }
        SwitchRow("Pytaj przed usunięciem wyniku", null, s.confirmDelete) { v -> upd { it.copy(confirmDelete = v) } }
        Text("Kolor akcentu", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium)
        FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ACCENTS.forEach { (_, argb) ->
                val selected = s.accent == argb
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color(argb))
                        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                        .clickable { upd { it.copy(accent = argb) } },
                    contentAlignment = Alignment.Center,
                ) { if (selected) Text("✓", color = Color.White) }
            }
        }
        Text("Motyw", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium)
        ThemeMode.entries.forEach { m -> RadioRow(m.label, s.themeMode == m) { upd { it.copy(themeMode = m) } } }

        Section("Statystyki na ekranie timera")
        FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AvgSpec.DEFAULTS.forEach { spec ->
                val on = spec.label in s.shownStats
                FilterChip(
                    selected = on,
                    onClick = { upd { it.copy(shownStats = if (on) it.shownStats - spec.label else it.shownStats + spec.label) } },
                    label = { Text(spec.label) },
                )
            }
        }
        SwitchRow("Ostatnie 5 wyników", null, s.showLast5) { v -> upd { it.copy(showLast5 = v) } }
        SwitchRow("Średnia i odchylenie", null, s.showMean) { v -> upd { it.copy(showMean = v) } }
        SwitchRow("Liczba ułożeń", null, s.showCount) { v -> upd { it.copy(showCount = v) } }
        SwitchRow("Najlepszy wynik (sesja i aplikacja)", null, s.showBest) { v -> upd { it.copy(showBest = v) } }
        SwitchRow("Oficjalne wyniki WCA", null, s.showOfficial) { v -> upd { it.copy(showOfficial = v) } }

        Section("Multi-Blind")
        SliderRow("Liczba kostek: ${s.mbldCubes}", s.mbldCubes.toFloat(), 2f..30f, steps = 27) { v -> upd { it.copy(mbldCubes = v.roundToInt()) } }

        Section("Wyniki oficjalne (WCA)")
        var idText by remember(s.wcaId) { mutableStateOf(s.wcaId) }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = idText, onValueChange = { idText = it.uppercase() }, singleLine = true,
                label = { Text("WCA ID") }, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            )
            Button(onClick = { vm.setWcaId(idText) }, modifier = Modifier.padding(start = 8.dp), enabled = Wca.isValidId(idText)) {
                Text("Pobierz")
            }
        }
        wcaStatus?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall) }
        wca?.let { p ->
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${p.name} · ${p.country} · zawody: ${p.competitionCount}", style = MaterialTheme.typography.bodyMedium)
                val tnum = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                Events.all.forEach { ev ->
                    val r = p.records[ev.id] ?: return@forEach
                    val single = if (ev.isMultiBlind) r.singleRaw?.let { Wca.describeMultiBlind(it) } ?: "-"
                    else TimeFormat.formatStat(r.single, 2, ev.isMoves)
                    val avg = r.average?.let { " / " + TimeFormat.formatStat(it, 2, ev.isMoves) } ?: ""
                    Text("${ev.shortName}: $single$avg", style = tnum)
                }
            }
        }

        Section("Dane")
        Text(
            "W aplikacji: $total ułożeń. Import obsługuje eksport z csTimer, kopię Cubic Timer / Twisty Timer " +
                "oraz kopię zapasową tej aplikacji. Ten sam plik można importować wielokrotnie – duplikaty są pomijane.",
            Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall,
        )
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Importuj z pliku") }
            OutlinedButton(onClick = {
                val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                exportLauncher.launch("speedcube-timer-kopia-$day.json")
            }) { Text("Zapisz kopię") }
        }

        Section("O aplikacji")
        Text(
            "Speedcube Timer 0.1 (etap 1). Scramble generuje oficjalna biblioteka WCA TNoodle (tnoodle-lib 0.20.0, licencja GPL-3.0).",
            Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun Section(title: String) {
    HorizontalDivider(Modifier.padding(top = 12.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun RadioRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(title, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps)
    }
}
