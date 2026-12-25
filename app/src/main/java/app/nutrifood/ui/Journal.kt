package app.nutrifood.ui

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.ai.MealVision
import app.nutrifood.data.CiqualFood
import app.nutrifood.data.EntryEdit
import app.nutrifood.data.JournalEntry
import app.nutrifood.data.Meals
import app.nutrifood.data.Nutrients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)

fun dayLabel(d: LocalDate): String = when (d) {
    LocalDate.now() -> "Aujourd'hui"
    LocalDate.now().minusDays(1) -> "Hier"
    else -> dayFmt.format(d).replaceFirstChar { it.uppercase() }
}

@Composable
fun JournalScreen(vm: AppViewModel, snack: androidx.compose.material3.SnackbarHostState) {
    val day = vm.day
    val entries = remember(day, vm.revision) { vm.db.entries(day) }
    val goals by vm.app.goals.values.collectAsStateWithLifecycle()
    val total = entries.fold(Nutrients()) { a, e -> a + e.values }
    // Activité du jour (Santé Connect, si activée) : lue à l'affichage, au plus toutes les 15 min
    androidx.compose.runtime.LaunchedEffect(day) { if (day == LocalDate.now()) vm.refreshActivity() }
    val bonus = remember(day, vm.revision) { vm.app.health.bonusKcal(day) }
    val budget = goals.kcal + bonus
    val yesterday = remember(day, vm.revision) { vm.db.entries(day.minusDays(1)) }
    val habits = remember(vm.revision) { vm.habits() }
    val water = remember(day, vm.revision) { vm.water(day) }
    val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
    // Ce que « Ma semaine » prévoit ce jour-là (les titres arrivent avec les recettes)
    val book by vm.recipes.all.collectAsStateWithLifecycle()
    val planned = remember(day, vm.revision, book) { vm.db.plan(day, day).mapNotNull { p -> vm.recipe(p.recipeId)?.let { p.meal to it } } }
    var savingHabit by remember { mutableStateOf<Int?>(null) }
    savingHabit?.let { meal ->
        HabitNameDialog(Meals.names[meal], onDismiss = { savingHabit = null }) { name ->
            vm.saveHabit(name, meal, entries.filter { it.meal == meal }); savingHabit = null
        }
    }
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf<JournalEntry?>(null) }
    var pickDate by remember { mutableStateOf(false) }
    if (pickDate) DayPickerDialog(day, onDismiss = { pickDate = false }) { vm.day = it; pickDate = false }
    editing?.let { e ->
        EditEntryDialog(e, onDismiss = { editing = null }, onSave = { vm.updateEntry(it); editing = null }, onDelete = {
            editing = null
            vm.deleteEntry(e)
            scope.launch {
                if (snack.showSnackbar("« ${e.name} » retiré", "Annuler", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) vm.restoreEntry(e)
            }
        })
    }

    val today = LocalDate.now()
    TitledList(if (day == today || day == today.minusDays(1)) dayLabel(day) else "Journal", again = vm.tabAgain, spacing = 12.dp) {
        item(key = "titre") {
            ScreenTitle(if (day == today || day == today.minusDays(1)) dayLabel(day) else "Journal", eyebrow = dayFmt.format(day)) {
                if (day != today) TextButton(onClick = { vm.day = today }) { Text("Aujourd'hui") }
                IconButton(onClick = { pickDate = true }) { Icon(Icons.Outlined.CalendarMonth, "Choisir une date") }
            }
            WeekStrip(vm, day, goals.kcal)
        }
        // Calories du jour : anneau avec ce qui reste, puis protéines, glucides, lipides
        item(key = "jour") {
            NutriCard(Modifier.padding(horizontal = 16.dp), padding = 0.dp) {
                val kcal = total.kcal ?: 0.0
                val over = kcal > budget * 1.1
                val left = budget - kcal.roundToInt()
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(16.dp)) {
                    // Écran étroit ou gros texte : l'anneau au-dessus, les barres dessous
                    val stacked = maxWidth < 270.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale
                    val ring = @Composable {
                        Ring((kcal / budget).toFloat(), if (over) c.error else c.primary, size = 144.dp, stroke = 17.dp) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 20.dp)) {
                                OneLine("${kotlin.math.abs(left)}", androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.Bold), 31.sp)
                                OneLine(if (left >= 0) "kcal restantes" else "kcal de plus", androidx.compose.ui.text.TextStyle(color = c.onSurfaceVariant), 13.sp)
                            }
                        }
                    }
                    val macros = @Composable { m: Modifier ->
                        Column(m, verticalArrangement = Arrangement.spacedBy(13.dp)) {
                            Macro("Protéines", total.proteins, goals.proteins, Nutri.proteins())
                            Macro("Glucides", total.carbs, goals.carbs, Nutri.carbs())
                            Macro("Lipides", total.fat, goals.fat, Nutri.fat())
                        }
                    }
                    if (stacked) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { ring(); Spacer(Modifier.height(16.dp)); macros(Modifier.fillMaxWidth()) }
                    else Row(verticalAlignment = Alignment.CenterVertically) { ring(); Spacer(Modifier.width(18.dp)); macros(Modifier.weight(1f)) }
                }
                HorizontalDivider(Modifier.padding(start = 16.dp))
                Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) { vm.push(Screen.Stats) }.heightIn(min = 48.dp).padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(androidx.compose.ui.text.buildAnnotatedString {
                            pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = c.onSurface)); append("${kcal.roundToInt()}"); pop(); append(" sur $budget kcal")
                        }, fontSize = 15.sp, lineHeight = 21.sp, color = c.onSurfaceVariant)
                        if (bonus > 0) Text("dont +$bonus kcal d'activité", fontSize = 13.sp, lineHeight = 17.sp, color = c.primary)
                    }
                    Text("Statistiques", fontSize = 15.sp, lineHeight = 21.sp, color = c.primary)
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = c.primary)
                }
            }
        }
        // Les repas d'abord : c'est ce qu'on vient noter. Une carte par repas : pastille, total, aliments, bouton +
        Meals.names.forEachIndexed { meal, name ->
            val list = entries.filter { it.meal == meal }
            item(key = "m$meal") {
                val (emoji, tint) = when (meal) { 0 -> "🥐" to Nutri.carbs(); 1 -> "🍽️" to c.primary; 2 -> "🌙" to Nutri.violet(); else -> "🍎" to Nutri.berry() }
                NutriCard(Modifier.padding(horizontal = 16.dp), padding = 0.dp) {
                    Row(Modifier.padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        EmojiBadge(emoji, tint, 38.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (list.isEmpty()) "Rien pour l'instant" else "${list.sumOf { it.values.kcal ?: 0.0 }.roundToInt()} kcal · ${list.size} aliment${if (list.size > 1) "s" else ""}",
                                fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                        }
                        PlusButton(if (name.endsWith("s")) "Ajouter aux ${name.lowercase()}" else "Ajouter au ${name.lowercase()}") { vm.push(Screen.AddFood(day, meal)) }
                    }
                    // Ajouter en un geste : le même repas qu'hier, ou un repas habituel
                    val before = yesterday.filter { it.meal == meal }
                    val mine = habits.filter { it.meal == meal }.take(3)
                    val plan = planned.filter { it.first == meal }.map { it.second }
                    if (list.isEmpty() && (before.isNotEmpty() || mine.isNotEmpty() || plan.isNotEmpty())) {
                        androidx.compose.foundation.layout.FlowRow(Modifier.padding(start = 64.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            plan.forEach { r ->
                                TextButton(onClick = { vm.ateRecipe(r, day, meal, 1.0) }) {
                                    Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                                    Text("Prévu : ${r.title}", fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (before.isNotEmpty()) TextButton(onClick = { vm.copyMeal(day.minusDays(1), day, meal) }) {
                                Icon(Icons.Rounded.Replay, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                                Text("Comme hier · ${before.sumOf { it.values.kcal ?: 0.0 }.roundToInt()} kcal", fontSize = 13.sp, lineHeight = 17.sp)
                            }
                            mine.forEach { h ->
                                TextButton(onClick = { vm.useHabit(h, day, meal) }) {
                                    Icon(Icons.Rounded.Star, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                                    Text("${h.name} · ${h.kcal.roundToInt()} kcal", fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    list.forEach { e ->
                        HorizontalDivider(Modifier.padding(start = 64.dp))
                        Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Modifier") { editing = e }.padding(start = 64.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(if (e.grams > 0) "${e.grams.roundToInt()} g" else null, e.values.kcal?.let { "${it.roundToInt()} kcal" }).joinToString(" · "),
                                    fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                            }
                            SoftClose("Retirer") {
                                vm.deleteEntry(e)
                                scope.launch {
                                    if (snack.showSnackbar("« ${e.name} » retiré", "Annuler", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) vm.restoreEntry(e)
                                }
                            }
                        }
                    }
                    if (list.isNotEmpty() && habits.none { h -> h.meal == meal && h.items.map { it.name } == list.map { it.name } }) {
                        TextButton(onClick = { savingHabit = meal }, modifier = Modifier.padding(start = 64.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
                            Icon(Icons.Rounded.StarOutline, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                            Text("Garder comme repas habituel", fontSize = 13.sp, lineHeight = 17.sp)
                        }
                    }
                }
            }
        }
        item(key = "eau") { WaterCard(water) { vm.setWater(day, it) } }
        item(key = "conseils") {
            val totals = remember(day, vm.revision) { vm.db.totalsByDay(day.minusDays(7), day.minusDays(1)) }
            val gap = app.nutrifood.data.Advice.week(totals.values, goals)
            val protLeft = goals.proteins - (total.proteins ?: 0.0)
            MenuCard(Modifier.padding(horizontal = 16.dp)) {
                MenuRow(Icons.Rounded.Lightbulb, c.secondary, if (profile.complete) "Conseils" else "Règle ton objectif", when {
                    !profile.complete -> "Pour l'instant : ${goals.kcal} kcal par jour, une moyenne. Donne ton poids et ta taille pour ton vrai chiffre."
                    gap != null && gap.days >= 3 && gap.proteins < -0.15 -> "Cette semaine : il te manque ${(-gap.proteins * 100).roundToInt()} % de protéines en moyenne"
                    protLeft > 15 && day == LocalDate.now() -> "Encore ${protLeft.roundToInt()} g de protéines aujourd'hui : voir des idées de repas"
                    else -> "Idées de repas, aliments à privilégier, bilan de la semaine"
                }) { vm.push(if (profile.complete) Screen.Advice else Screen.Profile) }
            }
        }
    }
}

/** Rond vert pâle avec un + : ajouter à ce repas. */
@Composable
private fun PlusButton(label: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.primaryContainer).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Add, label, Modifier.size(24.dp), tint = if (isDark()) c.onPrimaryContainer else c.primary)
    }
}

/** La semaine en un coup d'œil : un petit anneau de calories par jour. On glisse pour changer de semaine. */
@Composable
private fun WeekStrip(vm: AppViewModel, day: LocalDate, goal: Int) {
    val c = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val start = day.minusDays((day.dayOfWeek.value - 1).toLong())
    val week = remember(start, vm.revision) { vm.db.kcalByDay(start, start.plusDays(6)) }
    fun go(n: Long) { vm.day = minOf(day.plusDays(n), today) }
    val more = start.plusDays(7) <= today
    val swipe = Modifier.pointerInput(start) {
        var dx = 0f
        detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx > 60.dp.toPx()) go(-7) else if (dx < -60.dp.toPx() && more) go(7) }) { change, d -> change.consume(); dx += d }
    }
    Row(Modifier.fillMaxWidth().then(swipe).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Arrow(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Semaine précédente", true) { go(-7) }
        (0L..6L).forEach { i ->
            val d = start.plusDays(i); val v = week[d] ?: 0.0; val on = d == day; val future = d > today
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).selectable(on, enabled = !future) { vm.day = d }
                .semantics(mergeDescendants = true) { contentDescription = dayFmt.format(d) + ", ${v.roundToInt()} kcal" }.alpha(if (future) .35f else 1f).padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.FRENCH), fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = if (on) c.onSurface else c.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
                Spacer(Modifier.height(4.dp))
                Ring((v / goal).toFloat(), if (v > goal * 1.1) c.error else c.primary, size = 36.dp, stroke = 4.dp) {
                    androidx.compose.foundation.layout.Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (on) c.onSurface else androidx.compose.ui.graphics.Color.Transparent), contentAlignment = Alignment.Center) {
                        OneLine("${d.dayOfMonth}", androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.SemiBold, color = if (on) c.background else c.onSurface), 13.sp)
                    }
                }
            }
        }
        Arrow(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Semaine suivante", more) { go(7) }
    }
}

@Composable
private fun Arrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) =
    androidx.compose.foundation.layout.Box(Modifier.width(26.dp).height(56.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).alpha(if (enabled) 1f else .25f), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }

/** Un nutriment du jour : nom, grammes sur l'objectif, barre de sa couleur. */
@Composable
private fun Macro(label: String, v: Double?, goal: Int, color: androidx.compose.ui.graphics.Color) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(4.dp))
            Text(androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = c.onSurface)); append("${(v ?: 0.0).roundToInt()}"); pop(); append(" / $goal g")
            }, fontSize = 14.sp, lineHeight = 18.sp, color = c.onSurfaceVariant, maxLines = 1)
        }
        ColorBar(((v ?: 0.0) / goal).toFloat(), color, Modifier.padding(top = 4.dp), height = 7.dp)
    }
}

/** Ce qu'on a choisi d'ajouter : valeurs pour 100 g, quantité proposée, d'où ça vient (pour les statistiques). */
private class Picked(val name: String, val per100: Nutrients, val grams: Double?, val source: String?, val unit: String? = null)

/** Résultats d'une recherche, réunis : mes produits scannés, les aliments, les recettes. */
private class Found(val products: List<app.nutrifood.data.Product>, val foods: List<CiqualFood>, val recipes: List<Pair<app.nutrifood.data.Recipe, Double?>>,
    /** Nombre d'aliments si le texte décrit un repas (« 2 oeufs et un café »), sinon 0. */ val meal: Int)

/**
 * Ajouter un aliment : un seul champ cherche partout. Sans rien taper : repas habituels, derniers ajouts et produits
 * déjà scannés. Deux raccourcis : scanner un produit, prendre le plat en photo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFoodScreen(vm: AppViewModel, day: LocalDate, meal: Int) {
    var q by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var photo by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Picked?>(null) }
    var dish by remember { mutableStateOf<Pair<app.nutrifood.data.Recipe, Double?>?>(null) }
    val recent = remember(vm.revision) { vm.db.recentFoods() }
    val habits = remember(vm.revision) { vm.habits().sortedBy { if (it.meal == meal) 0 else 1 } }
    val products = remember(vm.revision) { vm.db.products(favFirst = true).map { it.first } }
    val book by vm.recipes.all.collectAsStateWithLifecycle()
    val facts by vm.app.facts.facts.collectAsStateWithLifecycle()
    val found by produceState<Found?>(null, q, products, book, facts) {
        value = if (q.trim().length < 2) null else withContext(Dispatchers.Default) {
            val words = app.nutrifood.data.Text.norm(q).split(' ').filter { it.isNotBlank() }
            Found(products.filter { p -> app.nutrifood.data.Text.norm(p.name + " " + (p.brand ?: "")).let { n -> words.all { it in n } } }.take(5),
                vm.searchFoods(q),
                // Seulement les recettes dont les calories sont fiables : sinon le journal serait faux
                app.nutrifood.data.RecipeSearch.byName(vm.recipes.index(book.orEmpty()), q).asSequence()
                    .mapNotNull { r -> facts?.get(r.id)?.takeIf { it.reliable && it.kcal != null }?.let { r to it.kcal } }.take(5).toList(),
                if (app.nutrifood.data.MealPhrase.looksLikeMeal(q)) app.nutrifood.data.MealPhrase.parse(q, vm.app.foods.index).count { it.state != app.nutrifood.data.MealPhrase.State.NOT } else 0)
        }
    }
    val c = MaterialTheme.colorScheme
    fun pickProduct(p: app.nutrifood.data.Product) { picked = Picked(p.name + (p.brand?.let { " ($it)" } ?: ""), p.per100, p.servingGrams, "produit:${p.barcode}", p.servingGrams?.let { "1 portion" }) }
    androidx.activity.compose.BackHandler(enabled = photo || q.isNotEmpty()) { if (photo) photo = false else q = "" }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(if (photo) "Photo du plat" else "${Meals.names[meal]} · ${dayLabel(day)}") },
            navigationIcon = { IconButton(onClick = { if (photo) photo = false else vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        if (photo) PhotoGuess(vm) { food, grams -> picked = Picked(food.name, food.per100, grams, "ciqual:${food.code}") }
        else {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Pomme, ou « 2 oeufs et un café »") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, shape = SearchShape,
                trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Rounded.Close, "Effacer") } })
            LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
                val f = found
                if (q.trim().length < 2) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 0.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TextButton(onClick = { vm.push(Screen.ScanFor(day, meal)) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.QrCodeScanner, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); OneLine("Scanner")
                            }
                            TextButton(onClick = { photo = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); OneLine("Photo du plat")
                            }
                        }
                    }
                    if (recent.isEmpty() && habits.isEmpty() && products.isEmpty())
                        item { Hint("Cherche un aliment, un produit ou une recette, ou écris tout ton repas : « 2 oeufs, une tranche de pain et un café ». Ce que tu ajoutes apparaîtra ici, pour le remettre en un geste.") }
                    if (habits.isNotEmpty()) item { SectionLabel("Mes repas habituels") }
                    itemsIndexed(habits, key = { _, h -> "h" + h.id }) { i, h -> HabitRow(h, i == 0, i == habits.lastIndex, onDelete = { vm.deleteHabit(h) }) { vm.useHabit(h, day, meal); vm.back() } }
                    if (recent.isNotEmpty()) item { SectionLabel("Ajoutés récemment") }
                    itemsIndexed(recent.take(15), key = { _, e -> "j" + e.id }) { i, e -> RecentRow(e, i == 0, i == minOf(15, recent.size) - 1) { vm.addFood(day, meal, e.name, if (e.grams > 0) e.grams else 100.0, perHundred(e), e.source); vm.back() } }
                    if (products.isNotEmpty()) item { SectionLabel("Produits déjà scannés") }
                    itemsIndexed(products, key = { _, p -> "p" + p.barcode }) { i, p -> ProductLine(p, i == 0, i == products.lastIndex) { pickProduct(p) } }
                } else if (f != null) {
                    if (f.meal > 0) item {
                        LinkCard({ vm.checkMeal(day, meal, q) }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight) {
                            IconBadge(Icons.Rounded.EditNote, c.primary, 38.dp); Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (f.meal == 1) "Noter cette quantité" else "Noter ces ${f.meal} aliments d'un coup", fontWeight = FontWeight.SemiBold)
                                Text("Tu vérifies tout avant l'ajout", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                            }
                        }
                    }
                    if (f.meal == 0 && f.products.isEmpty() && f.foods.isEmpty() && f.recipes.isEmpty()) item { Hint("Rien trouvé. Essaie un mot plus simple, ou scanne le produit.") }
                    if (f.products.isNotEmpty()) item { SectionLabel("Mes produits") }
                    itemsIndexed(f.products, key = { _, p -> "p" + p.barcode }) { i, p -> ProductLine(p, i == 0, i == f.products.lastIndex) { pickProduct(p) } }
                    // Recettes avant une longue liste d'aliments : sinon personne ne les verrait
                    if (f.foods.isNotEmpty()) item { SectionLabel("Aliments") }
                    val few = if (f.recipes.isEmpty()) f.foods.size else 6
                    itemsIndexed(f.foods.take(few), key = { _, x -> x.code }) { i, it -> FoodLine(it, i == 0, i == minOf(few, f.foods.size) - 1) { picked = Picked(it.name, it.per100, app.nutrifood.data.Portions.piece(it.name), "ciqual:${it.code}", app.nutrifood.data.Portions.piece(it.name)?.let { "1 pièce" }) } }
                    if (f.recipes.isNotEmpty()) item { SectionLabel("Recettes") }
                    itemsIndexed(f.recipes, key = { _, x -> "r" + x.first.id }) { i, (r, kcal) ->
                        GroupRow(i == 0, i == f.recipes.lastIndex, inset = 72.dp, onClick = { dish = r to kcal }) {
                            RecipeThumb(r, 44); Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.altTitle ?: r.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("≈ ${kcal?.roundToInt()} kcal par part", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.Add, null, tint = c.primary)
                        }
                    }
                    if (f.foods.size > few) item { SectionLabel("Autres aliments") }
                    itemsIndexed(f.foods.drop(few), key = { _, x -> x.code }) { i, it -> FoodLine(it, i == 0, i == f.foods.size - few - 1) { picked = Picked(it.name, it.per100, app.nutrifood.data.Portions.piece(it.name), "ciqual:${it.code}", app.nutrifood.data.Portions.piece(it.name)?.let { "1 pièce" }) } }
                }
            }
        }
    }
    picked?.let { p ->
        QuantityDialog(p.name, p.per100, p.grams, p.unit, onDismiss = { picked = null }) { g -> vm.addFood(day, meal, p.name, g, p.per100, p.source); picked = null; vm.back() }
    }
    dish?.let { (r, kcal) -> PartsDialog(r.altTitle ?: r.title, kcal, onDismiss = { dish = null }) { n -> vm.ateRecipe(r, day, meal, n); dish = null; vm.back() } }
}

@Composable
internal fun FoodLine(f: CiqualFood, first: Boolean = true, last: Boolean = true, onClick: () -> Unit) {
    GroupRow(first, last, onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${f.per100.kcal?.roundToInt() ?: "?"} kcal pour 100 g", fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ProductLine(p: app.nutrifood.data.Product, first: Boolean, last: Boolean, onClick: () -> Unit) {
    GroupRow(first, last, onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(p.brand, p.per100.kcal?.let { "${it.roundToInt()} kcal/100 g" }).joinToString(" · "), fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        NutriScoreBadge(p.nutriScore, 26)
    }
}

/** Combien de parts d'une recette. */
@Composable
private fun PartsDialog(title: String, kcal: Double?, onDismiss: () -> Unit, onDone: (Double) -> Unit) {
    var n by remember { mutableStateOf(1.0) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title, maxLines = 3) },
        text = {
            Column {
                Cell("Parts") { Stepper(app.nutrifood.data.Quantities.format(n), "Moins", "Plus", n > 0.5, { if (n > 0.5) n -= 0.5 }, { if (n < 20) n += 0.5 }) }
                kcal?.let { Footnote("≈ ${(it * n).roundToInt()} kcal") }
            }
        },
        confirmButton = { Button(onClick = { onDone(n) }) { Text("Ajouter") } })
}

/** Valeurs pour 100 g d'une ligne du journal (pour la rajouter avec une autre quantité). */
private fun perHundred(e: JournalEntry): Nutrients = if (e.grams > 0) e.values.times(100.0 / e.grams) else e.values.times(100.0)

@Composable
private fun HabitRow(h: app.nutrifood.data.Habit, first: Boolean, last: Boolean, onDelete: () -> Unit, onClick: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    if (confirm) Alert(danger = true, onDismissRequest = { confirm = false }, title = { Text("Oublier « ${h.name} » ?") },
        text = { Text("Le repas habituel est retiré de la liste. Le journal ne change pas.") },
        confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text("Oublier") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Annuler") } })
    GroupRow(first, last, inset = 48.dp, onClick = onClick, padding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
        Icon(Icons.Rounded.Star, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(h.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${Meals.names[h.meal]} · ${h.kcal.roundToInt()} kcal · " + h.items.joinToString(", ") { it.name }, fontSize = 13.sp, lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { confirm = true }) { Icon(Icons.Rounded.Delete, "Oublier ce repas habituel", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Nom d'un repas habituel (« Mon petit-déjeuner »). */
@Composable
private fun HabitNameDialog(meal: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("Mon ${meal.lowercase()}") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Repas habituel") },
        text = {
            Column {
                Text("Ces aliments pourront être rajoutés d'un geste, depuis le journal ou « Ajouter ».", fontSize = 14.sp, lineHeight = 19.sp)
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("Nom") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name) }) { Text("Enregistrer") } })
}

/** Verres d'eau du jour (25 cl chacun) : une goutte par verre, + et −. */
@Composable
private fun WaterCard(glasses: Int, onSet: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val tint = Nutri.teal()
    NutriCard(Modifier.padding(horizontal = 16.dp), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            EmojiBadge("💧", tint, 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Eau", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(if (glasses == 0) "Aucun verre noté" else "$glasses verre${if (glasses > 1) "s" else ""} · ${app.nutrifood.data.Water.liters(glasses)} L sur ${app.nutrifood.data.Water.liters(app.nutrifood.data.Water.GOAL)} L",
                    fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
            }
            Stepper("", "Un verre de moins", "Un verre d'eau de plus", glasses > 0, { onSet(glasses - 1) }, { onSet(glasses + 1) })
        }
        ColorBar(glasses.toFloat() / app.nutrifood.data.Water.GOAL, tint, Modifier.padding(start = 50.dp, top = 10.dp), height = 7.dp)
    }
}

@Composable
private fun RecentRow(e: JournalEntry, first: Boolean, last: Boolean, onClick: () -> Unit) {
    GroupRow(first, last, onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(if (e.grams > 0) "${e.grams.roundToInt()} g" else null, e.values.kcal?.let { "${it.roundToInt()} kcal" }).joinToString(" · "),
                fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.Add, "Ajouter", tint = MaterialTheme.colorScheme.primary)
    }
}

/** Photo du repas : suggestions d'aliments (sur le téléphone), on choisit puis on ajuste la portion. */
@Composable
private fun PhotoGuess(vm: AppViewModel, onPick: (CiqualFood, Double) -> Unit) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var guesses by remember { mutableStateOf<List<MealVision.Guess>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { kotlin.concurrent.thread { vm.app.vision.release() } } }
    val photoFile = remember { File(context.cacheDir, "repas.jpg") }
    val photoUri = remember { FileProvider.getUriForFile(context, context.packageName + ".files", photoFile) }
    fun analyze(b: Bitmap) {
        bitmap = b; busy = true; guesses = null
        scope.launch { guesses = runCatching { vm.guessMeal(b) }.getOrElse { vm.say("Analyse impossible : ${it.message}"); emptyList() }; busy = false }
    }
    fun load(uri: android.net.Uri) = scope.launch {
        val b = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                val s = 1024f / maxOf(info.size.width, info.size.height); if (s < 1f) d.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            } }.getOrNull()
        }
        if (b != null) analyze(b) else vm.say("Photo illisible")
    }
    val camera = rememberCamera { ok -> if (ok) load(photoUri) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { load(it) } }
    var portion by remember { mutableIntStateOf(1) }
    val grams = listOf(150.0, 250.0, 400.0)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { camera(photoUri) }, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.CameraAlt, null); Spacer(Modifier.width(6.dp)); Text("Prendre") }
                OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PhotoLibrary, null); Spacer(Modifier.width(6.dp)); Text("Galerie")
                }
            }
            bitmap?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop) }
            if (bitmap == null) Text("Prends ton assiette en photo : Nutrifood propose les aliments les plus ressemblants. L'analyse se fait sur le téléphone, la photo n'est envoyée nulle part. " +
                "C'est une estimation : choisis le bon aliment et ajuste la portion.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (busy) Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(22.dp)); Text("  Analyse…") }
            if (!guesses.isNullOrEmpty()) {
                // Score mesuré : un plat dépasse presque toujours 0,19, une photo sans nourriture rarement
                if (guesses!!.first().score < 0.19f) Text("Cette photo ne ressemble pas beaucoup à un plat : vérifie-la, ou reviens chercher l'aliment par son nom.",
                    color = MaterialTheme.colorScheme.error, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 10.dp))
                Text("Portion : ${grams[portion].roundToInt()} g", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                Segmented(listOf(0 to "Petite", 1 to "Moyenne", 2 to "Grande"), portion, Modifier.padding(top = 8.dp)) { portion = it }
                Text("C'est plutôt…", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
            }
        }
        items(guesses.orEmpty(), key = { it.code }) { g ->
            val food = remember(g.code) { vm.foodByCode(g.code) }
            if (food != null) Row(Modifier.fillMaxWidth().clickable { onPick(food, grams[portion]) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(food.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("≈ ${((food.per100.kcal ?: 0.0) * grams[portion] / 100).roundToInt()} kcal pour ${grams[portion].roundToInt()} g", fontSize = 13.sp, lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!guesses.isNullOrEmpty()) item {
            Text("Pas dans la liste ? Reviens en arrière et cherche l'aliment par son nom.", fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp))
        }
    }
}

/** Quantités courantes à toucher : la pièce ou la portion de l'emballage d'abord, puis des poids ronds. */
@Composable
fun GramChips(selected: Double?, one: Double?, unit: String?, onPick: (Double) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (one != null && unit != null) listOf(1, 2).forEach { n ->
            FilterChip(selected == (one * n).roundToInt().toDouble(), { onPick(one * n) }, label = { Text((if (n == 1) unit else unit.replace("1 ", "$n ") + "s") + " · ${(one * n).roundToInt()} g") })
        }
        app.nutrifood.data.Portions.GRAMS.filter { v -> one == null || unit == null || (v != one && v != one * 2) }.forEach { v -> FilterChip(selected == v, { onPick(v) }, label = { Text("${v.roundToInt()} g") }) }
    }
}

@Composable
fun QuantityDialog(name: String, per100: Nutrients, proposed: Double?, unit: String? = null, confirm: String = "Ajouter", onDismiss: () -> Unit, onDone: (Double) -> Unit) {
    var grams by remember { mutableStateOf((proposed ?: 100.0).roundToInt().toString()) }
    // Une faute de frappe (« 10000 » pour « 100 ») fausserait le journal et les bilans : 5 kg au plus
    val g = grams.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 5000 }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(name, maxLines = 3) },
        text = {
            Column {
                OutlinedTextField(grams, { grams = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(6) }, label = { Text("Quantité (g)") }, singleLine = true, isError = g == null,
                    supportingText = { if (g == null) Text("Entre 1 g et 5 kg") }, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                GramChips(g, proposed.takeIf { unit != null }, unit) { grams = it.roundToInt().toString() }
                if (g != null) {
                    val v = per100.times(g)
                    Text(listOfNotNull(v.kcal?.let { "${it.roundToInt()} kcal" }, v.proteins?.let { "protéines ${it.roundToInt()} g" },
                        v.carbs?.let { "glucides ${it.roundToInt()} g" }, v.fat?.let { "lipides ${it.roundToInt()} g" }).joinToString(" · "),
                        fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { Button(enabled = g != null && g > 0, onClick = { onDone(g!!) }) { Text(confirm) } })
}

/** Modifier une ligne du journal : nom, repas, quantité (grammes, ou portions pour une recette). */
@Composable
private fun EditEntryDialog(e: JournalEntry, onDismiss: () -> Unit, onSave: (JournalEntry) -> Unit, onDelete: () -> Unit) {
    val inGrams = e.grams > 0
    var name by remember(e.id) { mutableStateOf(EntryEdit.baseName(e)) }
    var meal by remember(e.id) { mutableIntStateOf(e.meal) }
    var amount by remember(e.id) { mutableStateOf(EntryEdit.amount(e).let { if (inGrams) it.roundToInt().toString() else app.nutrifood.data.Quantities.format(it) }) }
    val a = amount.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= (if (inGrams) 5000.0 else 50.0) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Modifier") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(120) }, label = { Text("Nom") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(6) },
                    label = { Text(if (inGrams) "Quantité (g)" else "Portions") }, singleLine = true, isError = a == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                if (!inGrams) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5, 1.0, 1.5, 2.0).forEach { p ->
                        val t = app.nutrifood.data.Quantities.format(p)
                        FilterChip(a == p, { amount = t }, label = { Text("×$t") })
                    }
                }
                if (a != null) {
                    val v = EntryEdit.apply(e, name, meal, a).values
                    Text(listOfNotNull(v.kcal?.let { "${it.roundToInt()} kcal" }, v.proteins?.let { "protéines ${it.roundToInt()} g" },
                        v.carbs?.let { "glucides ${it.roundToInt()} g" }, v.fat?.let { "lipides ${it.roundToInt()} g" }).joinToString(" · "),
                        fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
                }
                GroupLabel("Repas")
                Choices(Meals.names.mapIndexed { i, n -> i to n }, meal) { meal = it }
                DangerButton("Retirer du journal", Icons.Rounded.Delete, Modifier.fillMaxWidth().padding(top = 16.dp)) { onDelete() }
            }
        },
        confirmButton = { TextButton(enabled = a != null, onClick = { onSave(EntryEdit.apply(e, name, meal, a!!)) }) { Text("Enregistrer") } })
}

/** Aller à une date (jamais dans le futur). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val utc = java.time.ZoneOffset.UTC
    val todayMs = LocalDate.now().atStartOfDay(utc).toInstant().toEpochMilli()
    val state = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(utc).toInstant().toEpochMilli(),
        yearRange = 2000..LocalDate.now().year,
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMs
        })
    androidx.compose.material3.DatePickerDialog(onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate()) } ?: onDismiss() }) { Text("Aller à cette date") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onPick(LocalDate.now()) }) { Text("Aujourd'hui") }
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
        }) { androidx.compose.material3.DatePicker(state, showModeToggle = true) }
}
