package app.nutrifood.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.nutrifood.data.NutritionLabel
import app.nutrifood.data.Nutrients
import app.nutrifood.data.Product
import app.nutrifood.ocr.LabelReader
import kotlinx.coroutines.launch
import java.io.File

/** Photo du tableau nutritionnel d'un produit (même fichier que pour Open Food Facts : elle pourra y être envoyée). */
fun labelPhotoFile(context: android.content.Context, barcode: String) = File(context.cacheDir, "off-$barcode-nutrition_fr.jpg")

/**
 * Prendre le tableau en photo puis le lire sur le téléphone. Renvoie l'action « prendre la photo » et l'état « lecture
 * en cours ». [onRead] reçoit les valeurs lues (null : rien de lisible).
 */
@Composable
fun rememberLabelCapture(vm: AppViewModel, barcode: String, onRead: (NutritionLabel.Result?) -> Unit): Pair<() -> Unit, Boolean> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val file = remember(barcode) { labelPhotoFile(context, barcode) }
    fun read() {
        busy = true
        scope.launch {
            val r = runCatching { LabelReader.read(context, file) }.onFailure { vm.say("Lecture impossible : ${it.message}") }.getOrNull()
            busy = false
            onRead(r?.takeIf { it.found > 0 })
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) read() }
    return Pair({ camera.launch(FileProvider.getUriForFile(context, context.packageName + ".files", file)) }, busy)
}

/** Valeurs lues, à vérifier avant d'enregistrer le produit sur le téléphone (pour le noter dans le journal). */
@Composable
fun LabelProductDialog(barcode: String, read: Nutrients, onDismiss: () -> Unit, onSave: (Product) -> Unit) {
    var name by remember { mutableStateOf("") }
    fun f(v: Double?) = v?.let { if (it == Math.floor(it)) it.toLong().toString() else "%.2f".format(java.util.Locale.FRENCH, it).trimEnd('0').trimEnd(',') }.orEmpty()
    var values by remember { mutableStateOf(listOf(f(read.kcal), f(read.fat), f(read.saturated), f(read.carbs), f(read.sugars), f(read.fiber), f(read.proteins), f(read.salt))) }
    val labels = listOf("Énergie (kcal)", "Matières grasses (g)", "dont saturés (g)", "Glucides (g)", "dont sucres (g)", "Fibres (g)", "Protéines (g)", "Sel (g)")
    fun num(i: Int) = values[i].replace(',', '.').trim().toDoubleOrNull()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Valeurs lues sur la photo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Vérifie-les avec l'emballage (colonne « pour 100 g ») : la lecture peut se tromper.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(name, { name = it.take(80) }, label = { Text("Nom du produit") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                labels.chunked(2).forEachIndexed { row, pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEachIndexed { col, label ->
                            val i = row * 2 + col
                            OutlinedTextField(values[i], { v -> values = values.toMutableList().also { it[i] = v.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(7) } },
                                label = { Text(label, maxLines = 1, fontSize = 12.sp) }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && num(0) != null, onClick = {
                onSave(Product(barcode, name.trim(), null, null, null, null, null,
                    Nutrients(num(0), num(6), num(3), num(4), num(1), num(2), num(5), num(7)), null, emptyList(), emptyList(), emptyList(), null))
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

/** Petit indicateur « Lecture du tableau… ». */
@Composable
fun ReadingLabel() = Row(Modifier.padding(vertical = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Lecture du tableau…")
}
