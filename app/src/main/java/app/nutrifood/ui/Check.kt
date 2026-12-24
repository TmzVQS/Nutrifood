package app.nutrifood.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.toggleable
import androidx.core.content.FileProvider
import app.nutrifood.data.CiqualFood
import app.nutrifood.data.MealPhrase
import app.nutrifood.data.MealPhrase.State
import app.nutrifood.data.Meals
import app.nutrifood.data.Nutrients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

// ---------------------------------------------------------------------- Repas écrit en une phrase

/** Chaque aliment lu dans la phrase : quantité et aliment modifiables, ligne retirable. Rien n'est noté avant « Ajouter ». */
@Composable
fun MealCheckScreen(vm: AppViewModel, day: LocalDate, meal: Int) = Page(vm, "Vérifier le repas") {
    val c = MaterialTheme.colorScheme
    val lines = vm.mealLines
    var weigh by remember { mutableStateOf<Int?>(null) }
    var choose by remember { mutableStateOf<Int?>(null) }
    val ready = lines.filter { it.state == State.OK }
    val todo = lines.count { it.state == State.QUANTITY || it.state == State.UNKNOWN }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("${Meals.names[meal]} · ${dayLabel(day)}. Les poids viennent de portions courantes : ajuste-les si besoin.", fontSize = 14.sp, color = c.onSurfaceVariant) }
        if (lines.isEmpty()) item { Hint("Plus aucun aliment. Reviens en arrière pour écrire autre chose.") }
        itemsIndexed(lines) { i, l -> MealLineCard(l, onQuantity = { weigh = i }, onChoose = { choose = i }, onRemove = { lines.removeAt(i) }) }
        if (lines.isNotEmpty()) item {
            val t = ready.fold(Nutrients()) { a, l -> a + l.food!!.per100.times(l.grams!!) }
            NutriCard(color = c.primaryContainer) {
                Text("Total : ${(t.kcal ?: 0.0).roundToInt()} kcal", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimaryContainer)
                Text("protéines ${(t.proteins ?: 0.0).roundToInt()} g · glucides ${(t.carbs ?: 0.0).roundToInt()} g · lipides ${(t.fat ?: 0.0).roundToInt()} g", fontSize = 13.sp, color = c.onPrimaryContainer)
                if (todo > 0) Text(if (todo == 1) "1 ligne à compléter : elle n'est pas comptée." else "$todo lignes à compléter : elles ne sont pas comptées.",
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimaryContainer, modifier = Modifier.padding(top = 4.dp))
                Button(onClick = { vm.saveMeal(day, meal) }, enabled = ready.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Text(if (todo > 0) "Ajouter ${ready.size} sur ${ready.size + todo}" else if (ready.size > 1) "Ajouter les ${ready.size} aliments" else "Ajouter au journal")
                }
            }
        }
    }
    weigh?.let { i -> lines.getOrNull(i)?.let { l -> l.food?.let { f ->
        val piece = app.nutrifood.data.Portions.piece(f.name)
        QuantityDialog(f.name, f.per100, l.grams ?: piece, if (l.grams == null && piece != null) "1 pièce" else null, "Valider", onDismiss = { weigh = null }) { g ->
            lines[i] = l.copy(grams = g, portion = null, state = State.OK); weigh = null
        }
    } } }
    choose?.let { i -> lines.getOrNull(i)?.let { l ->
        FoodDialog(vm, if (l.food == null) MealPhrase.searchText(l.text) else "", onDismiss = { choose = null }) { f ->
            // Un poids écrit (« 200 g ») vaut pour le nouvel aliment ; une portion (« 1 tranche »), non
            val g = l.grams?.takeIf { l.portion == null && l.food != null } ?: MealPhrase.writtenGrams(l.text, f)
            lines[i] = l.copy(food = f, grams = g, portion = null, note = null, state = if (g != null) State.OK else State.QUANTITY)
            choose = null; if (g == null) weigh = i
        }
    } }
}

@Composable
private fun MealLineCard(l: MealPhrase.Line, onQuantity: () -> Unit, onChoose: () -> Unit, onRemove: () -> Unit) {
    val c = MaterialTheme.colorScheme
    NutriCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("« ${l.text} »", fontSize = 13.sp, color = c.onSurfaceVariant)
                Text(l.food?.name ?: if (l.state == State.NOT) "Pas mangé : pas compté" else "Aliment pas reconnu", fontWeight = FontWeight.SemiBold,
                    color = if (l.state == State.UNKNOWN) c.error else c.onSurface)
                val g = l.grams
                if (l.food != null) Text(
                    if (g == null) "Quantité à donner" else listOfNotNull(l.portion, "${if (g < 10) app.nutrifood.data.Quantities.format(g) else g.roundToInt().toString()} g", l.food.per100.times(g).kcal?.let { "${it.roundToInt()} kcal" }).joinToString(" · "),
                    fontSize = 14.sp, color = if (g == null) c.error else c.onSurface)
                if (l.food != null) l.note?.let { Text(it, fontSize = 13.sp, color = c.onSurfaceVariant) }
            }
            IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, "Retirer ${l.text}", tint = c.onSurfaceVariant) }
        }
        if (l.state != State.NOT) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (l.food != null) TextButton(onClick = onQuantity) { Text(if (l.grams == null) "Donner la quantité" else "Quantité") }
            TextButton(onClick = onChoose) { Text(if (l.food == null) "Choisir l'aliment" else "Changer d'aliment") }
        }
    }
}

/** Choisir un aliment de la table Ciqual. */
@Composable
private fun FoodDialog(vm: AppViewModel, initial: String, onDismiss: () -> Unit, onPick: (CiqualFood) -> Unit) {
    var q by remember { mutableStateOf(initial) }
    val found by produceState<List<CiqualFood>?>(null, q) { value = if (q.trim().length < 2) null else withContext(Dispatchers.Default) { vm.searchFoods(q) } }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Quel aliment ?") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Chercher un aliment") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, shape = RoundedCornerShape(28.dp))
                val f = found
                if (f != null && f.isEmpty()) Hint("Rien trouvé. Essaie un mot plus simple.")
                LazyColumn(Modifier.height(320.dp)) { items(f.orEmpty(), key = { it.code }) { x -> FoodLine(x) { onPick(x) } } }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

// ---------------------------------------------------------------------- Ticket de caisse

/** Boutons du placard : photo du ticket ou image déjà prise. La photo est une copie temporaire, effacée après lecture. */
@Composable
fun ReceiptButtons(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = remember { File(context.cacheDir, "ticket.jpg") }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) vm.readReceipt(file) else file.delete() }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)!!.use { i -> file.outputStream().use { i.copyTo(it) } } }.isSuccess }
            if (ok) vm.readReceipt(file) else { file.delete(); vm.say("Photo illisible") }
        }
    }
    NutriCard(Modifier.padding(top = 12.dp)) {
        Text("Remplir avec un ticket de caisse", fontWeight = FontWeight.SemiBold)
        Text("Pose le ticket à plat et prends-le de près. Il est lu sur le téléphone et Nutrifood ne garde pas la photo. Tu choisis ce qui est ajouté.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (vm.readingReceipt) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Lecture du ticket…")
        } else Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { camera.launch(FileProvider.getUriForFile(context, context.packageName + ".files", file)) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); OneLine("Photo")
            }
            TextButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); OneLine("Galerie")
            }
        }
    }
}

/** Ce qui a été lu sur le ticket : cocher, renommer, puis ajouter au placard. */
@Composable
fun ReceiptCheckScreen(vm: AppViewModel) = Page(vm, "Vérifier le ticket") {
    val c = MaterialTheme.colorScheme
    val list = vm.receipt
    var rename by remember { mutableStateOf<Int?>(null) }
    var aside by remember { mutableStateOf(false) }
    val n = list.count { it.checked }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item { Text("Coche ce que tu veux mettre au placard. Ce qui n'est pas sûr n'est pas coché : la lecture peut se tromper.", fontSize = 14.sp, color = c.onSurfaceVariant) }
        itemsIndexed(list) { i, it ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).toggleable(it.checked, role = Role.Checkbox) { on -> list[i] = it.copy(checked = on) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(it.checked, null, Modifier.padding(horizontal = 8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(it.name, fontWeight = FontWeight.Medium)
                        Text(listOfNotNull("lu « ${it.raw} »", it.note).joinToString(" · "), fontSize = 13.sp, color = c.onSurfaceVariant)
                    }
                }
                IconButton(onClick = { rename = i }) { Icon(Icons.Rounded.Edit, "Changer le nom de ${it.name}", tint = c.primary) }
            }
        }
        item {
            Button(onClick = { vm.saveReceipt() }, enabled = n > 0, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) { Text(if (n <= 1) "Ajouter $n aliment au placard" else "Ajouter $n aliments au placard") }
            if (vm.receiptAside.isNotEmpty()) TextButton(onClick = { aside = !aside }) { Text(if (aside) "Masquer les lignes écartées" else "Voir les ${vm.receiptAside.size} lignes écartées") }
        }
        if (aside) items(vm.receiptAside) { Text(it, fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) }
    }
    rename?.let { i -> list.getOrNull(i)?.let { item ->
        var t by remember(i) { mutableStateOf(item.name) }
        AlertDialog(onDismissRequest = { rename = null }, title = { Text("Nom dans le placard") },
            text = { OutlinedTextField(t, { t = it.take(60) }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { Button(enabled = t.isNotBlank(), onClick = { list[i] = item.copy(name = t.trim(), checked = true); rename = null }) { Text("Valider") } },
            dismissButton = { TextButton(onClick = { rename = null }) { Text("Annuler") } })
    } }
}
