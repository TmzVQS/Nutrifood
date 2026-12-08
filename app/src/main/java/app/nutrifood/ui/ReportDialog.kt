package app.nutrifood.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nutrifood.data.Reports
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private enum class ReportSpan(val label: String) { SHOWN("Période affichée"), WEEK("7 derniers jours"), MONTH("30 derniers jours"), CUSTOM("Choisir les dates") }

/**
 * Relevé PDF pour un nutritionniste : période, nom et remarques facultatifs, détail des repas ;
 * puis partager (messagerie, mail…) ou enregistrer dans un dossier.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportDialog(vm: AppViewModel, shownFrom: LocalDate?, shownTo: LocalDate?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()
    val hasShown = shownFrom != null && shownTo != null
    var span by rememberSaveable { mutableStateOf(if (hasShown) ReportSpan.SHOWN else ReportSpan.WEEK) }
    var custom by rememberSaveable { mutableStateOf(minOf(shownFrom ?: today.minusDays(6), today) to minOf(shownTo ?: today, today)) }
    var picking by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var detail by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var encrypt by rememberSaveable { mutableStateOf(false) }
    var sealed by remember { mutableStateOf<Pair<android.net.Uri, String>?>(null) }

    val (from, to) = when (span) {
        ReportSpan.SHOWN -> (shownFrom ?: today) to (shownTo ?: today)
        ReportSpan.WEEK -> today.minusDays(6) to today
        ReportSpan.MONTH -> today.minusDays(29) to today
        ReportSpan.CUSTOM -> custom
    }
    val request = AppViewModel.ReportRequest(from, to, name, notes, detail)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let { vm.saveReport(request, it); onDismiss() }
    }
    val fmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH)
    val days = ChronoUnit.DAYS.between(from, minOf(to, today)) + 1

    sealed?.let { (file, link) ->
        SealedDialog(file, link, "Relevé alimentaire du ${fmt.format(from)} au ${fmt.format(to)}") { sealed = null; onDismiss() }
        return
    }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Relevé pour un nutritionniste") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Un PDF avec ce que tu as mangé, les calories, protéines, glucides, lipides, fibres et sel, tes moyennes " +
                    "face à tes objectifs et aux repères, ton poids et le détail des repas.", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportSpan.entries.filter { hasShown || it != ReportSpan.SHOWN }.forEach { s ->
                        FilterChip(selected = span == s, onClick = { span = s; if (s == ReportSpan.CUSTOM) picking = true }, label = { Text(s.label) })
                    }
                }
                Text("Du ${fmt.format(from)} au ${fmt.format(to)}" + if (days > 0) " · $days jour${if (days > 1) "s" else ""}" else "",
                    fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Détail des repas", fontSize = 15.sp)
                        Text("Chaque aliment, jour par jour, avec sa quantité", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(detail, { detail = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Envoi chiffré", fontSize = 15.sp)
                        Text("Le fichier part d'un côté, la clé de l'autre (lien ou QR code) : seul le soignant peut le lire, dans son navigateur",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(encrypt, { encrypt = it })
                }
                OutlinedTextField(name, { name = it }, label = { Text("Nom sur le relevé (facultatif)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Remarques (facultatif)") },
                    placeholder = { Text("Sport, sommeil, digestion, questions à poser…") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                app.nutrifood.carnet.CarnetSend({ vm.carnetOutgoing(request) }, java.io.File(context.cacheDir, "releves"), enabled = days > 0)
            }
        },
        confirmButton = {
            Button(enabled = !busy && days > 0, onClick = {
                busy = true
                scope.launch {
                    if (encrypt) { sealed = vm.reportSealed(request); busy = false; return@launch }
                    val uri = vm.reportToShare(request)
                    busy = false
                    if (uri != null) {
                        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                            .putExtra(Intent.EXTRA_SUBJECT, "Relevé alimentaire du ${fmt.format(from)} au ${fmt.format(to)}")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        runCatching { context.startActivity(Intent.createChooser(send, "Partager le relevé")) }
                        onDismiss()
                    }
                }
            }) { Text(if (busy) "Préparation…" else "Partager") }
        },
        dismissButton = {
            Row {
                if (!encrypt) TextButton(enabled = !busy && days > 0, onClick = { save.launch(Reports.fileName(from, to)) }) { Text("Enregistrer") }
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
        })

    if (picking) {
        val utc = ZoneOffset.UTC
        val todayMs = today.atStartOfDay(utc).toInstant().toEpochMilli()
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = custom.first.atStartOfDay(utc).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = custom.second.atStartOfDay(utc).toInstant().toEpochMilli(),
            yearRange = 2000..today.year,
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMs })
        fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(utc).toLocalDate()
        DatePickerDialog(onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(enabled = state.selectedStartDateMillis != null, onClick = {
                    val a = day(state.selectedStartDateMillis!!)
                    custom = a to (state.selectedEndDateMillis?.let(::day) ?: a)
                    picking = false
                }) { Text("Valider") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Annuler") } }) {
            DateRangePicker(state, Modifier.height(480.dp).padding(top = 8.dp), showModeToggle = true)
        }
    }
}
