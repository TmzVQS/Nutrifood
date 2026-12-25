package app.nutrifood.ui

import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.animateContentSize
import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.AddShoppingCart
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.BuildConfig
import app.nutrifood.data.Goals
import app.nutrifood.data.IngLine
import app.nutrifood.data.Meals
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeJson
import app.nutrifood.data.Step
import app.nutrifood.data.Text as T
import app.nutrifood.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------------- Courses

@Composable
fun ShoppingScreen(vm: AppViewModel) {
    val items = remember(vm.revision) { vm.shopping() }
    var text by remember { mutableStateOf("") }
    var clearing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val todo = items.filter { !it.checked }
    val done = items.filter { it.checked }
    fun add() { if (text.isNotBlank()) { vm.addShopping(text); text = "" } }
    val share = {
        val t = todo.joinToString("\n") { "• " + it.text }
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Liste de courses :\n$t"), "Partager la liste"))
    }
    TitledList("Courses", again = vm.tabAgain) {
        item(key = "tete") {
            ScreenTitle("Courses") {
                if (items.isNotEmpty()) {
                    IconButton(onClick = { share() }) { Icon(Icons.Outlined.IosShare, "Partager la liste") }
                    MoreMenu(listOfNotNull(
                        if (done.isNotEmpty()) MenuItem("Retirer les cochés", Icons.Rounded.Check) { vm.clearChecked() } else null,
                        MenuItem("Tout vider", Icons.Outlined.Delete, danger = true) { clearing = true },
                    ))
                }
            }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Nouvel article") }, singleLine = true, shape = SearchShape,
                leadingIcon = { Icon(Icons.Rounded.Add, null) },
                trailingIcon = if (text.isNotBlank()) ({ IconButton(onClick = { add() }) { Icon(Icons.Rounded.CheckCircle, "Ajouter", tint = c.primary) } }) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }))
            Spacer(Modifier.height(14.dp))
        }
        if (items.isEmpty()) item(key = "vide") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                IconBadge(Icons.AutoMirrored.Rounded.FormatListBulleted, c.primary, 64.dp)
                Text("Rien à acheter", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
                Text("Ajoute un article ci-dessus, les ingrédients d'une recette, ou ceux de toute ta semaine.", color = c.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
                TextButton(onClick = { vm.push(Screen.Week) }) { Text("Prévoir ma semaine") }
            }
        } else item(key = "resume") {
            // Où en est la liste, et où acheter
            MenuCard(Modifier.padding(horizontal = 16.dp), inset = 16.dp) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (todo.isEmpty()) "Tout est dans le panier !" else "${todo.size} article${if (todo.size > 1) "s" else ""} à acheter", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (done.isNotEmpty()) Text("${done.size} sur ${items.size}", color = c.onSurfaceVariant)
                    }
                    ColorBar(done.size / items.size.toFloat(), c.primary, Modifier.padding(top = 10.dp), height = 6.dp)
                }
                if (todo.isNotEmpty()) MenuRow(Icons.Outlined.Storefront, c.secondary, "Où faire mes courses ?", "Les magasins proches qui ont tout, d'habitude") { vm.push(Screen.Stores) }
            }
        }
        // À acheter, regroupé par recette
        todo.groupBy { it.recipe }.toList().sortedBy { it.first == null }.forEach { (recipe, list) ->
            item(key = "g$recipe") {
                SectionLabel(recipe ?: "Mes articles")
                MenuCard(Modifier.padding(horizontal = 16.dp), inset = 54.dp) { list.forEach { ShopRow(it, vm) } }
            }
        }
        if (done.isNotEmpty()) item(key = "panier") {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Dans le panier", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.clearChecked() }) { Text("Effacer") }
            }
            MenuCard(Modifier.padding(horizontal = 16.dp), inset = 54.dp) { done.forEach { ShopRow(it, vm) } }
        }
    }
    if (clearing) Alert(danger = true, onDismissRequest = { clearing = false }, title = { Text("Vider la liste ?") }, text = { Text("Tous les articles seront retirés.") },
        confirmButton = { TextButton(onClick = { vm.clearShopping(); clearing = false }) { Text("Vider", color = c.error) } },
        dismissButton = { TextButton(onClick = { clearing = false }) { Text("Annuler") } })
}

/** Un article : case ronde, texte (barré une fois pris), croix pour le retirer. */
@Composable
private fun ShopRow(it2: app.nutrifood.data.ShoppingItem, vm: AppViewModel) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().toggleable(it2.checked, role = androidx.compose.ui.semantics.Role.Checkbox) { vm.toggle(it2) }.heightIn(min = 52.dp).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(it2.checked, null)
        Spacer(Modifier.width(13.dp))
        Text(it2.text, color = if (it2.checked) c.onSurfaceVariant else c.onSurface, modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            textDecoration = if (it2.checked) TextDecoration.LineThrough else null)
        SoftClose("Retirer") { vm.deleteShopping(it2) }
    }
}

// ---------------------------------------------------------------------- Profil

private val looks = listOf("auto" to "Système", "light" to "Clair", "dark" to "Sombre")

@Composable
fun MoreScreen(vm: AppViewModel) {
    val update by vm.updater.state.collectAsStateWithLifecycle()
    val goals by vm.app.goals.values.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    var report by remember { mutableStateOf(false) }
    var look by remember { mutableStateOf(false) }
    val side = Modifier.padding(horizontal = 16.dp)
    TitledList("Profil", again = vm.tabAgain, spacing = 22.dp) {
        item {
            ScreenTitle("Profil")
            if (vm.app.community.available) {
                val acc = vm.app.community.account
                Row(side.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surfaceContainerLowest).clickable(role = androidx.compose.ui.semantics.Role.Button) { vm.push(Screen.Account()) }
                    .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(60.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(androidx.compose.ui.graphics.Color(0xFFA9B0BD), androidx.compose.ui.graphics.Color(0xFF858C99)))), contentAlignment = Alignment.Center) {
                        if (acc != null) OneLine(acc.pseudo.take(1).uppercase(), androidx.compose.ui.text.TextStyle(color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.SemiBold), 28.sp)
                        else Icon(Icons.Rounded.Person, null, Modifier.size(34.dp), tint = androidx.compose.ui.graphics.Color.White)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(acc?.pseudo ?: "Se connecter", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (acc != null) "Compte, mes données, mes recettes publiées" else "Facultatif : partager des recettes, retrouver mes données ailleurs", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                    }
                    Chevron()
                }
            }
        }
        item {
            MenuCard(side) {
                MenuRow(Icons.Outlined.Flag, c.primary, "Mes objectifs", value = "${goals.kcal} kcal") { vm.push(Screen.Profile) }
                MenuRow(Icons.Rounded.BarChart, Nutri.proteins(), "Statistiques") { vm.push(Screen.Stats) }
                MenuRow(Icons.Outlined.Lightbulb, c.secondary, "Conseils") { vm.push(Screen.Advice) }
                MenuRow(Icons.Outlined.Spa, Nutri.teal(), "Vitamines et minéraux") { vm.push(Screen.Micros) }
                MenuRow(Icons.Outlined.PictureAsPdf, Nutri.berry(), "Relevé pour un nutritionniste") { report = true }
            }
        }
        item {
            val u = update
            MenuCard(side) {
                MenuRow(Icons.Outlined.LightMode, Nutri.proteins(), "Apparence", value = looks.first { it.first == vm.theme }.second) { look = true }
                MenuRow(Icons.Outlined.Backup, c.primary, "Sauvegarde") { vm.push(Screen.Backup) }
                MenuRow(Icons.AutoMirrored.Rounded.HelpOutline, c.secondary, "Aide et questions") { vm.push(Screen.Help) }
                MenuRow(Icons.Outlined.Info, androidx.compose.ui.graphics.Color(0xFF7C7C82), "Mises à jour et à propos", if (u is Updater.State.Available) "Version ${u.release.version} disponible" else null,
                    value = if (u is Updater.State.Available) null else BuildConfig.VERSION_NAME) { vm.push(Screen.Settings) }
            }
        }
    }
    if (report) ReportDialog(vm, null, null) { report = false }
    if (look) AlertDialog(onDismissRequest = { look = false }, title = { Text("Apparence") },
        text = { Choices(looks, vm.theme, detail = { if (it == "auto") "Suit le réglage du téléphone" else null }) { vm.chooseTheme(it) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Page(vm: AppViewModel, title: String, actions: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(title) }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = { actions() })
        content()
    }
}

// ---------------------------------------------------------------------- Placard

@Composable
fun PantryScreen(vm: AppViewModel) = Page(vm, "Mon placard") {
    val items = remember(vm.revision) { vm.pantry() }
    var text by remember { mutableStateOf("") }
    val suggestions = remember(text) {
        if (text.length < 2) emptyList() else vm.recipes.vocabulary.filter { T.norm(it).startsWith(T.norm(text)) }.take(6)
    }
    fun add(s: String) { if (s.isNotBlank()) { vm.addPantry(s.trim()); text = "" } }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Text("Note ce que tu as chez toi. Dans Recettes › « Avec mes ingrédients », le bouton placard les ajoute d'un coup.",
            fontSize = 15.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("Riz, oeufs, tomates…") }, singleLine = true, shape = SearchShape, leadingIcon = { Icon(Icons.Rounded.Add, null) },
                trailingIcon = if (text.isNotBlank()) ({ IconButton(onClick = { add(text) }) { Icon(Icons.Rounded.CheckCircle, "Ajouter", tint = MaterialTheme.colorScheme.primary) } }) else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add(text) }))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { suggestions.forEach { s -> AssistChip(onClick = { add(s) }, label = { Text(s) }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(16.dp)) }) } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
            items.forEach { s -> InputChip(true, { vm.removePantry(s) }, label = { Text(s) }, trailingIcon = { Icon(Icons.Rounded.Close, "Retirer $s", Modifier.size(16.dp)) }) }
        }
        ReceiptButtons(vm)
        if (items.isNotEmpty()) Button(onClick = { vm.tab = Tab.RECIPES; vm.stack.clear(); vm.pantrySearch = items }, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            Text("Que cuisiner avec mon placard ?")
        }
    }
}

// ---------------------------------------------------------------------- Semaine

@Composable
fun WeekScreen(vm: AppViewModel) = Page(vm, "Ma semaine") {
    val plan = remember(vm.revision, vm.weekStart) { vm.plan() }
    val facts by vm.app.facts.facts.collectAsStateWithLifecycle()
    val goals by vm.app.goals.values.collectAsStateWithLifecycle()
    val fmt = remember { DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH) }
    val c = MaterialTheme.colorScheme
    var compose by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(vm.revision) { busy = false }
    if (compose) ComposeWeekDialog(vm.menuOptions, onDismiss = { compose = false }) { opt -> compose = false; busy = true; vm.composeWeek(opt) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.weekStart = vm.weekStart.minusWeeks(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Semaine précédente") }
                Text("Semaine du ${DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH).format(vm.weekStart)}", fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { vm.weekStart = vm.weekStart.plusWeeks(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Semaine suivante") }
            }
            val ended = vm.weekStart.plusDays(6) < java.time.LocalDate.now()
            if (!ended) NutriCard(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = c.surfaceContainerLowest) {
                Text("Composer ma semaine", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Déjeuners et dîners choisis pour ton objectif, tes allergies et ton régime, avec ce qu'il y a dans ton placard et ce qui t'a manqué ces derniers jours. " +
                    "Ce qui est déjà prévu est gardé.", fontSize = 15.sp, lineHeight = 21.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                Button(onClick = { compose = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    if (busy) { androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = c.onPrimary, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                    Text(if (plan.isEmpty()) "Composer le menu" else "Compléter le menu")
                }
            }
            if (plan.isEmpty()) Hint("Rien de prévu. Compose le menu, ou ouvre une recette et touche « Prévoir ».")
            else {
                val on = remember(vm.revision) { vm.weekShoppingAuto }
                MenuCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    SwitchRow("Courses qui suivent le menu", "Les ingrédients des repas à venir sont dans la liste de courses (sauf ce qui est au placard) et changent avec le menu.", on) {
                        vm.weekShoppingAuto = it; if (it) vm.refreshWeekShopping() else vm.reread()
                    }
                }
                if (!remember(vm.revision) { vm.weekShoppingAuto }) FilledTonalButton(onClick = { vm.weekToShopping() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text("Ajouter tous les ingrédients aux courses")
                }
            }
        }
        // Les jours passés sans rien de prévu n'apprennent rien : aujourd'hui arrive tout de suite
        val today = java.time.LocalDate.now()
        (0..6).map { vm.weekStart.plusDays(it.toLong()) }.filter { d -> d >= today || vm.weekStart.plusDays(6) < today || plan.any { it.day == d } }.forEach { d ->
            val list = plan.filter { it.day == d }
            item(key = d.toString()) {
                val kcal = list.sumOf { p -> facts?.get(vm.recipe(p.recipeId)?.id ?: p.recipeId)?.kcal ?: 0.0 }
                Row(Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                    Text(if (d == today) "Aujourd'hui" else fmt.format(d).replaceFirstChar { it.uppercase() }, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (kcal > 0) Text("≈ ${kcal.roundToInt()} kcal / pers.", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                }
                MenuCard(Modifier.padding(horizontal = 16.dp), inset = 74.dp) {
                    if (list.isEmpty()) Text("Rien de prévu", color = c.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                    list.forEach { p ->
                        val r = vm.recipe(p.recipeId)
                        val f = r?.let { facts?.get(it.id) }
                        Row(Modifier.fillMaxWidth().clickable(enabled = r != null) { vm.push(Screen.RecipeView(p.recipeId)) }.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (r != null) { RecipeThumb(r, 48); Spacer(Modifier.width(12.dp)) }
                            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                Text(r?.title ?: "Recette supprimée", lineHeight = 21.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text(listOfNotNull("${Meals.names[p.meal]} · ${p.servings} pers.", f?.kcal?.let { "${it.roundToInt()} kcal/pers." },
                                    f?.proteins?.let { "${it.roundToInt()} g prot." }, r?.let { "${app.nutrifood.data.MenuPlanner.minutes(it)} min" }).joinToString(" · "),
                                    fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                            }
                            if (d >= java.time.LocalDate.now()) IconButton(onClick = { vm.replacePlanned(p) }) { Icon(Icons.Rounded.Refresh, "Une autre recette", tint = c.primary) }
                            SoftClose("Retirer") { vm.deletePlan(p) }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** Réglages du menu composé : repas, nombre de personnes, temps de préparation, placard. */
@Composable
private fun ComposeWeekDialog(initial: app.nutrifood.data.MenuPlanner.Options, onDismiss: () -> Unit, onGo: (app.nutrifood.data.MenuPlanner.Options) -> Unit) {
    var meals by remember { mutableStateOf(initial.meals) }
    var servings by remember { mutableStateOf(initial.servings) }
    var minutes by remember { mutableStateOf(initial.maxMinutes) }
    var pantry by remember { mutableStateOf(initial.usePantry) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Composer ma semaine") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "Déjeuners", 2 to "Dîners").forEach { (m, l) ->
                        FilterChip(m in meals, { meals = if (m in meals && meals.size > 1) meals - m else meals + m }, label = { Text(l) })
                    }
                }
                Spacer(Modifier.height(16.dp))
                Cell("Personnes") { Stepper("$servings", "Une personne de moins", "Une personne de plus", servings > 1, { servings = (servings - 1).coerceAtLeast(1) }, { servings = (servings + 1).coerceAtMost(12) }) }
                GroupLabel("Temps de préparation")
                Segmented(listOf(null to "Peu importe", 30 to "30 min", 45 to "45 min", 60 to "1 h"), minutes) { minutes = it }
                Spacer(Modifier.height(16.dp))
                MenuCard { SwitchRow("Utiliser mon placard", "D'abord ce que j'ai déjà chez moi", pantry) { pantry = it } }
                Text("Les calories visées : 35 % de ton objectif au déjeuner, 30 % au dîner (le reste pour le petit-déjeuner et les collations).",
                    fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp))
            }
        },
        confirmButton = { Button(onClick = { onGo(initial.copy(meals = meals, servings = servings, maxMinutes = minutes, usePantry = pantry, seed = initial.seed + 1)) }) { Text("Composer") } })
}

// ---------------------------------------------------------------------- Mes recettes

@Composable
fun MyRecipesScreen(vm: AppViewModel) {
    val all by vm.recipes.all.collectAsStateWithLifecycle()
    val own = remember(all) { all.orEmpty().filter { it.own } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf(false) }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { vm.importFile(uri) }
    }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(RecipeJson.encodeAll(own).toByteArray()) } }
            withContext(Dispatchers.Main) { vm.say("${own.size} recettes exportées") }
        }
    }
    Page(vm, "Mes recettes") {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                val c = MaterialTheme.colorScheme
                Column(Modifier.padding(horizontal = 16.dp)) {
                    MenuCard {
                        MenuRow(Icons.Outlined.Edit, c.primary, "Écrire une recette") { vm.push(Screen.EditRecipe(null)) }
                        MenuRow(Icons.Rounded.Link, Nutri.proteins(), "Importer depuis un lien", "Marmiton, 750g, blog…") { link = true }
                        MenuRow(Icons.Outlined.FileOpen, c.secondary, "Importer un fichier de recettes", ".json") { openFile.launch(arrayOf("application/json", "text/plain", "*/*")) }
                        if (own.isNotEmpty()) MenuRow(Icons.Outlined.IosShare, Nutri.teal(), if (own.size == 1) "Exporter ma recette" else "Exporter mes ${own.size} recettes") { saveFile.launch("mes-recettes.json") }
                    }
                    Footnote("Astuce : depuis le navigateur, « Partager » une page de recette vers Nutrifood l'importe directement.")
                }
                if (own.isEmpty()) Hint("Aucune recette à toi pour l'instant.") else Section("${own.size} recette${if (own.size > 1) "s" else ""}")
            }
            itemsIndexed(own, key = { _, r -> r.id }) { i, r ->
                GroupRow(i == 0, i == own.lastIndex, inset = 78.dp, onClick = { vm.push(Screen.RecipeView(r.id)) }) {
                    RecipeThumb(r, 48); Spacer(Modifier.width(14.dp))
                    Text(r.title, modifier = Modifier.weight(1f)); Chevron()
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    if (link) ImportLinkDialog(vm) { link = false }
}

@Composable
fun ImportLinkDialog(vm: AppViewModel, initial: String = "", onDone: () -> Unit) {
    var url by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun go() {
        busy = true; error = null
        scope.launch {
            vm.importFromWeb(url.trim()).onSuccess { r -> vm.saveRecipeNow(r); onDone(); vm.push(Screen.RecipeView(r.id)) }
                .onFailure { error = app.nutrifood.update.friendly(it) }
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (initial.startsWith("http")) go() }
    AlertDialog(onDismissRequest = onDone, title = { Text("Importer une recette") },
        text = {
            Column {
                OutlinedTextField(url, { url = it; error = null }, label = { Text("Lien de la page") }, singleLine = true, isError = error != null,
                    supportingText = { error?.let { Text(it) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = url.startsWith("http") && !busy, onClick = { go() }) { Text("Importer") } })
}

/** Écrire ou modifier une recette à soi. */
@Composable
fun EditRecipeScreen(vm: AppViewModel, id: String?) {
    val old = remember(id) { id?.let { vm.recipe(it) } }
    var title by remember { mutableStateOf(old?.title ?: "") }
    var servings by remember { mutableStateOf((old?.servings ?: 4).toString()) }
    var kind by remember { mutableStateOf(old?.kinds?.firstOrNull()) }
    var ingredients by remember { mutableStateOf(old?.lines?.joinToString("\n") { if (it.header) "# ${it.text}" else it.text } ?: "") }
    var steps by remember { mutableStateOf(old?.steps?.joinToString("\n") { if (it.header) "# ${it.text}" else it.text } ?: "") }
    val ok = title.isNotBlank() && ingredients.isNotBlank() && steps.isNotBlank()
    val scope = rememberCoroutineScope()
    Page(vm, if (old == null) "Nouvelle recette" else "Modifier", actions = {
        TextButton(enabled = ok, onClick = {
            val r = Recipe(
                id = old?.id ?: ("ma-" + T.slug(title) + "-" + System.currentTimeMillis().toString(36)), title = title.trim(),
                kinds = listOfNotNull(kind), lines = ingredients.lines().map { it.trim() }.filter { it.isNotBlank() }
                    .map { if (it.startsWith("#")) IngLine(it.trimStart('#', ' '), header = true) else IngLine(it.trimStart('-', '•', '*', ' ')) },
                steps = steps.lines().map { it.trim() }.filter { it.isNotBlank() }
                    .map { if (it.startsWith("#")) Step(it.trimStart('#', ' '), true) else Step(it.replace(Regex("^\\d+[.)]\\s*"), "")) },
                servings = servings.toIntOrNull()?.takeIf { it in 1..100 }, description = old?.description, image = old?.image,
                source = old?.source, own = true, tags = old?.tags.orEmpty(), origins = old?.origins.orEmpty(), minutes = old?.minutes,
            )
            scope.launch { vm.saveRecipeNow(r); vm.back() }
        }) { Text("Enregistrer") }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Nom") }, singleLine = true)
            OutlinedTextField(servings, { servings = it.filter { c -> c.isDigit() }.take(3) }, Modifier.padding(top = 8.dp), label = { Text("Personnes") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                listOf("Plat", "Dessert", "Entrée", "Soupe", "Accompagnement", "Sauce", "Pain", "Boisson").forEach { k ->
                    FilterChip(kind == k, { kind = if (kind == k) null else k }, label = { Text(k) })
                }
            }
            OutlinedTextField(ingredients, { ingredients = it }, Modifier.fillMaxWidth().padding(top = 8.dp), minLines = 7, label = { Text("Ingrédients (un par ligne)") },
                supportingText = { Text("« 200 g de farine » : la quantité au début s'ajuste au nombre de personnes. « # Pâte » pour un sous-titre.") })
            OutlinedTextField(steps, { steps = it }, Modifier.fillMaxWidth().padding(top = 8.dp), minLines = 9, label = { Text("Étapes (une par ligne)") })
            Spacer(Modifier.height(32.dp))
        }
    }
}

// ---------------------------------------------------------------------- Objectifs, mises à jour, à propos

@Composable
fun SettingsScreen(vm: AppViewModel) = Page(vm, "Mises à jour et à propos") {
    val update by vm.updater.state.collectAsStateWithLifecycle()
    var auto by remember { mutableStateOf(vm.app.prefs.getBoolean("autoUpdate", !vm.updater.fromStore)) }
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Section0("Mises à jour de Nutrifood")
        MenuCard(inset = 16.dp) {
        Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Version ${BuildConfig.VERSION_NAME}")
                Text(when (val u = update) {
                    Updater.State.UpToDate -> "Nutrifood est à jour."
                    is Updater.State.Error -> "Vérification impossible : ${u.message}"
                    is Updater.State.Available -> u.note ?: "Version ${u.release.version} disponible"
                    else -> "Depuis les versions publiées sur GitHub"
                }, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
            }
            when (val u = update) {
                Updater.State.Checking, Updater.State.Installing -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                is Updater.State.Downloading -> Text("${(u.progress * 100).toInt()} %", color = c.primary)
                is Updater.State.Available -> TextButton(onClick = { vm.installUpdate(u.release) }) { Text("Installer") }
                else -> TextButton(onClick = { vm.checkUpdate() }) { Text("Rechercher") }
            }
        }
        SwitchRow("Vérifier à l'ouverture", null, auto) { auto = it; vm.app.prefs.edit().putBoolean("autoUpdate", it).apply() }
        }
        when (val u = update) {
            is Updater.State.Downloading -> Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Téléchargement de la version ${u.release.version} : ${(u.progress * 100).toInt()} %", fontSize = 13.sp, lineHeight = 17.sp, color = c.primary)
                LinearProgressIndicator({ u.progress }, Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            Updater.State.Installing -> Text("Installation… confirme dans la fenêtre d'Android si elle s'affiche.", fontSize = 13.sp, lineHeight = 17.sp, color = c.primary)
            is Updater.State.Available -> if (u.release.notes.isNotBlank()) NutriCard(Modifier.padding(top = 12.dp)) {
                Text("Ce qu'apporte la mise à jour", fontSize = 13.sp, lineHeight = 17.sp, color = c.primary)
                Text(u.release.notes.replace(Regex("(?m)^- "), "• "), fontSize = 14.sp, lineHeight = 19.sp)
            }
            else -> {}
        }
        Section0("À propos et sources")
        Text("Nutrifood ne contient ni publicité ni pistage, et ne demande aucun compte. Ton journal, tes recettes et tes listes restent sur le téléphone. " +
            "Internet sert seulement à lire les fiches produits (Open Food Facts), afficher les photos des recettes, importer une recette depuis un lien et vérifier les mises à jour.",
            fontSize = 15.sp, lineHeight = 21.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 10.dp))
        val sources = listOf(
            "Recettes : Wikilivres « Livre de cuisine » et les livres de cuisine Wikibooks anglais, espagnol, italien et allemand (traduits automatiquement), licence CC BY-SA 4.0" to "https://fr.wikibooks.org/wiki/Livre_de_cuisine",
            "Valeurs nutritionnelles : table Ciqual 2020 de l'ANSES (licence ouverte Etalab)" to "https://ciqual.anses.fr",
            "Produits : Open Food Facts (licence ODbL)" to "https://world.openfoodfacts.org",
            "Reconnaissance des plats : MobileCLIP d'Apple (licence Apple, voir le dépôt)" to "https://github.com/apple/ml-mobileclip",
            "Lecture des codes-barres : ZXing (Apache 2.0)" to "https://github.com/zxing/zxing",
            "Drapeaux : Twemoji (CC BY 4.0)" to "https://github.com/jdecked/twemoji",
            "Code source de Nutrifood (GPL 3.0)" to "https://github.com/TmzVQS/Nutrifood",
        )
        MenuCard(inset = 16.dp) {
            sources.forEach { (t, u) ->
                Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u))) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t, fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f)); Spacer(Modifier.width(12.dp)); Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Ouvre le navigateur", Modifier.size(18.dp), tint = c.primary)
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun Section0(t: String) = SectionLabel(t, Modifier.padding(start = 0.dp).offset(x = (-16).dp))

// ---------------------------------------------------------------------- Aide

private val FAQ = listOf(
    "Comment l'appli me propose-t-elle des repas ?" to "Recettes › Ma semaine › « Composer le menu ». Choisis les repas (déjeuners, dîners), le nombre de personnes, le temps de préparation et si ton placard doit servir d'abord. Nutrifood remplit les repas libres de la semaine affichée, à partir d'aujourd'hui, avec des plats qui conviennent à ton objectif (environ 35 % de tes calories au déjeuner, 30 % au dîner, assez de protéines), à tes allergies et à ton régime, en favorisant ce que tu as au placard et ce qui t'a manqué ces derniers jours (fer, calcium…). Pas deux fois la même viande, le même poisson ou les mêmes légumineuses deux jours de suite. Le petit-déjeuner et les collations restent libres. Pour la semaine suivante, avance avec la flèche puis compose.",
    "Un repas proposé ne me plaît pas." to "Dans Ma semaine, touche ↻ « Une autre recette » sur ce repas : lui seul change. ✕ le retire. « Compléter le menu » remplit ensuite les repas libres sans toucher aux autres. Tu peux aussi prévoir une recette toi-même : ouvre-la, puis touche « Prévoir ».",
    "Les courses de la semaine se font-elles toutes seules ?" to "Oui, si « Courses qui suivent le menu » est activé dans Ma semaine (c'est le cas au départ) : les ingrédients des repas à venir sont ajoutés à la liste de courses, sans ce qui est déjà dans ton placard ni les basiques (sel, huile…). Quand tu changes ou retires un repas, la liste suit.",
    "Comment noter mes repas plus vite ?" to "Dans le Journal, un repas vide propose « Comme hier » (le même repas que la veille) et tes repas habituels. Pour créer un repas habituel : note-le une fois, puis touche « Garder comme repas habituel » sous ce repas. Ils sont aussi en haut de l'écran d'ajout, avec tes derniers aliments. Si un repas est prévu dans Ma semaine, « Prévu : … » le note en un geste. L'eau se note au verre près (carte Eau du Journal, ou widget).",
    "Comment chercher une recette avec une phrase ?" to "Dans Recettes › Par nom, écris ce que tu veux : « un truc chaud et rapide sans four », « dessert sans oeufs en moins de 20 min », « végétarien avec des lentilles ». Nutrifood comprend la durée, le four et quelques ustensiles, chaud ou froid, le régime, le genre de plat, la cuisine, les ingrédients voulus ou refusés, léger ou protéiné. Ce qu'il a compris s'affiche en étiquettes : touche-en une pour la retirer. « À vérifier » regroupe les recettes qui ne précisent pas tout (durée ou four, par exemple). Un simple nom de plat marche comme avant.",
    "« Sans gluten », « sans lait »… : est-ce sûr ?" to "Non, ce n'est pas une garantie. Nutrifood cherche les allergènes dans le titre, les ingrédients et les étapes, et écarte la recette dans le doute. Mais une recette peut oublier de citer un ingrédient, et un produit tout prêt peut en contenir : en cas d'allergie, vérifie toujours la recette et les étiquettes.",
    "Puis-je noter tout un repas en une phrase ?" to "Oui. Dans le Journal, touche le + du repas et écris par exemple « 2 oeufs, une tranche de pain et un café », puis touche « Noter ces 3 aliments d'un coup ». Tu vérifies chaque ligne : changer la quantité, changer d'aliment ou retirer. Les poids viennent de portions courantes. Ce qui n'est pas reconnu, ou sans quantité, est montré et n'est pas compté tant que tu ne l'as pas complété. Rien n'est noté avant ta validation.",
    "Puis-je remplir mon placard avec un ticket de caisse ?" to "Oui. Dans Recettes › Mon placard, touche « Photo » (ou « Galerie »), ticket bien à plat et de près. Il est lu sur le téléphone, sans Internet, et Nutrifood ne garde pas la photo (celle de ta galerie y reste). Nutrifood coche les aliments dont il est sûr ; le reste est proposé sans être coché, et les produits ménagers, totaux et paiements sont mis de côté. Tu peux renommer une ligne. Rien n'est ajouté avant ta validation.",
    "Comment ajouter un widget sur l'écran d'accueil ?" to "Appui long sur un endroit vide de l'écran d'accueil › Widgets › Nutrifood. Il y en a cinq : Eau (1×1, une touche = un verre), Calories (l'anneau, 1×1 à 2×2), Raccourcis (4×1 : ce qui reste, Repas, Scanner, Eau), Mon jour (4×2) et Ma journée (4×4 : chaque repas du jour et le repas prévu dans Ma semaine). Ils se mettent à jour quand tu notes ou retires un plat, sans user la batterie.",
    "Vitamines et minéraux : comment ça marche ?" to "Profil › Vitamines et minéraux (aussi dans Conseils et Statistiques). Nutrifood fait la moyenne de ce que tu as noté sur 7, 14 ou 30 jours (seulement les jours assez remplis) et la compare aux repères de l'ANSES pour un adulte : fer, calcium, magnésium, zinc, potassium, iode, vitamines D, B12, B9, C et A. Touche une ligne pour voir les aliments et les recettes qui en apportent. Ce sont des estimations (table Ciqual) : pour un vrai manque, parles-en à un médecin.",
    "Le scanner ne connaît pas un produit." to "Touche « Lire le tableau nutritionnel en photo » : le tableau est lu sur le téléphone, sans Internet. Vérifie les valeurs, donne un nom, et le produit est gardé pour le noter. Tu peux aussi l'ajouter à Open Food Facts pour tout le monde (« Ajouter ce produit », avec ton compte Open Food Facts).",
    "À quoi sert Santé Connect ?" to "C'est l'endroit d'Android où les applis de santé partagent leurs données. Dans Mes objectifs, tu peux : importer ton poids et ta taille, envoyer tes repas (pour les retrouver dans d'autres applis), et ajuster ton budget du jour à ton activité (calories dépensées ou pas lus dans Santé Connect ; seule la moitié de l'activité en plus de ton niveau habituel compte). Tout est facultatif et reste sur le téléphone.",
    "Où sont les recettes des autres utilisateurs ?" to "Recettes › Communauté. Tu peux les lire sans compte. Pour partager la tienne : Recettes › Mes recettes, ouvre-la, touche ••• en haut à droite, puis « Publier pour la communauté ».",
    "Faut-il créer un compte ?" to "Non. Tout marche sans compte. Le compte sert seulement à partager des recettes, noter, commenter, proposer des corrections, et (si tu le veux) retrouver tes données sur un autre appareil.",
    "Où sont gardées mes données ?" to "Dans le téléphone, dans l'appli. Une sauvegarde est faite chaque jour dans un dossier (Profil › Sauvegarde), pour les retrouver si tu changes de téléphone.",
    "Sans compte, est-ce que quelque chose part sur Internet ?" to "Rien de personnel. Pour fonctionner, Nutrifood demande seulement : la fiche d'un produit à Open Food Facts (le code-barres scanné), les photos des recettes à Wikimedia, la liste des corrections de recettes à notre serveur, et les magasins proches à OpenStreetMap (la ville ou la position que tu indiques). L'appli regarde aussi sur GitHub s'il existe une nouvelle version.",
    "Avec un compte, que garde le serveur ?" to "Ton adresse e-mail (jamais affichée), ton pseudo, l'historique de tes connexions (date, appareil, adresse IP, gardé 12 mois pour la sécurité), et ce que tu publies : recettes, commentaires, notes, propositions. Ton journal, ton placard, ton poids, tes courses… ne sont envoyés que si tu actives l'envoi de tes données dans Mon compte.",
    "Qui voit quoi ?" to "Tout le monde voit ton pseudo et ce que tu publies. Personne ne voit ton e-mail, ni tes données personnelles. L'administrateur du site peut lire les contenus signalés et masquer ce qui ne respecte pas les règles.",
    "Où est le serveur ? Mes données sont-elles vendues ?" to "Le serveur des comptes est chez Supabase, en Irlande (Union européenne). Les e-mails (validation, mot de passe oublié) partent par Brevo. Le site est hébergé par Cloudflare. Il n'y a ni publicité ni traceur, et tes données ne sont ni vendues ni partagées.",
    "Comment tout effacer ?" to "Dans Mon compte, tu peux effacer du serveur les données que tu y as envoyées (elles restent sur ton appareil), ou supprimer ton compte : il part avec tes recettes, commentaires et notes. Une photo déjà acceptée pour une recette y reste. Pour effacer ce qui est sur le téléphone : désinstalle l'appli (et supprime le dossier de sauvegarde si tu en as choisi un).",
    "J'ai oublié mon mot de passe." to "Sur l'écran de connexion, touche « Mot de passe oublié ? » : un lien arrive par e-mail pour en choisir un nouveau. Une fois connecté, tu peux aussi le changer sur le site, dans Mon compte.",
    "Les calories sont-elles exactes ?" to "Ce sont des estimations, calculées avec la table Ciqual (ANSES) et les fiches Open Food Facts. Elles aident à se repérer, mais ne remplacent pas l'avis d'un médecin ou d'un diététicien.",
    "Une recette contient une erreur." to "Ouvre la recette, touche ••• en haut à droite, puis « Proposer une correction » (il faut un compte). La proposition est relue avant d'être appliquée pour tout le monde.",
)

/** Premier lancement : à quoi sert Nutrifood, et par où commencer. */
@Composable
fun WelcomeDialog(vm: AppViewModel, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    fun go(tab: Tab, then: Screen? = null) { onClose(); vm.tab = tab; then?.let { vm.push(it) } }
    AlertDialog(onDismissRequest = onClose, title = { Text("Bienvenue dans Nutrifood") },
        text = {
            Column {
                Text("Gratuit, sans publicité et sans compte : ce que tu notes reste sur ce téléphone. Que veux-tu faire ?", modifier = Modifier.padding(bottom = 14.dp))
                MenuCard {
                    MenuRow(RingsIcon, c.secondary, "Noter ce que je mange", "Les calories et les protéines sont comptées pour moi") { go(Tab.JOURNAL) }
                    MenuRow(Icons.AutoMirrored.Outlined.MenuBook, c.primary, "Trouver une recette", "Par son nom, ou avec ce que j'ai dans la cuisine") { go(Tab.RECIPES) }
                    MenuRow(Icons.Rounded.QrCodeScanner, Nutri.teal(), "Scanner un produit", "Savoir s'il est bon pour la santé, grâce à son code-barres") { go(Tab.SCAN) }
                    MenuRow(Icons.AutoMirrored.Rounded.FormatListBulleted, Nutri.violet(), "Faire ma liste de courses", "À la main, ou en un geste depuis une recette") { go(Tab.SHOPPING) }
                    MenuRow(Icons.Outlined.CalendarMonth, Nutri.proteins(), "Avoir un menu pour la semaine", "Composé pour mon objectif, et la liste de courses qui va avec") { go(Tab.RECIPES, Screen.Week) }
                }
            }
        },
        confirmButton = { Button(onClick = onClose) { Text("Commencer") } },
        dismissButton = { TextButton(onClick = { onClose(); vm.tab = Tab.MORE; vm.push(Screen.Help) }) { Text("Mode d'emploi") } })
}

/** Mode d'emploi en mots simples et questions sur les données : pour quelqu'un qui découvre. */
@Composable
fun HelpScreen(vm: AppViewModel) = Page(vm, "Aide et questions") {
    val c = MaterialTheme.colorScheme
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Text("Nutrifood t'aide à savoir ce que tu manges, à trouver des recettes et à faire tes courses. Tout se fait avec la barre en bas de l'écran. Pour revenir en arrière, touche la flèche en haut à gauche.",
            fontSize = 16.sp, lineHeight = 24.sp)
        Section0("Les 5 onglets")
        listOf(
            "Journal" to "Note ce que tu as mangé : touche le + du repas, cherche un aliment, un produit ou une recette, ou scanne-le, puis indique la quantité. Tu peux aussi écrire tout le repas d'un coup (« 2 oeufs et un café »). Les calories sont comptées pour toi. « Comme hier », tes repas habituels et le compteur d'eau font gagner du temps.",
            "Recettes" to "Tape le nom d'un plat (« soupe ») ou une envie (« rapide et sans four »), puis touche une recette pour la lire. « Avec mes ingrédients » cherche ce que tu peux cuisiner avec ce que tu as. Sous la recherche : tes favoris, tes recettes, ta semaine de repas (que Nutrifood peut composer pour toi), ton placard et les recettes de la communauté.",
            "Courses" to "Ta liste de courses : ajoute un article, coche-le quand il est dans ton panier. Le menu ••• retire les articles cochés ou vide la liste.",
            "Profil" to "Tes objectifs, tes statistiques, tes conseils, tes vitamines et minéraux, le relevé pour un nutritionniste, l'apparence claire ou sombre, la sauvegarde, et ton compte si tu en veux un.",
            "Scanner" to "Montre le code-barres d'un produit à la caméra pour voir s'il est bon pour la santé.",
        ).let { tabs ->
            MenuCard {
                tabs.forEach { (t, d) ->
                    val tab = Tab.entries.first { it.label == t }
                    Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) { vm.stack.clear(); vm.tab = tab }.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
                        IconBadge(tab.icon, when (tab) { Tab.JOURNAL -> c.secondary; Tab.RECIPES -> c.primary; Tab.SHOPPING -> Nutri.violet(); Tab.MORE -> Nutri.proteins(); Tab.SCAN -> Nutri.teal() })
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t, fontWeight = FontWeight.SemiBold)
                            Text(d, fontSize = 15.sp, lineHeight = 21.sp, color = c.onSurfaceVariant)
                        }
                        Box(Modifier.align(Alignment.CenterVertically)) { Chevron() }
                    }
                }
            }
        }
        Section0("Questions fréquentes")
        MenuCard(inset = 16.dp) {
            FAQ.forEach { (q, a) ->
                var open by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Replier" else "Lire la réponse") { open = !open }.animateContentSize().padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(q, modifier = Modifier.weight(1f)); Spacer(Modifier.width(8.dp))
                        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(22.dp), tint = c.outline)
                    }
                    if (open) Text(a, fontSize = 15.sp, lineHeight = 22.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp, top = 8.dp))
                }
            }
        }
    }
}
