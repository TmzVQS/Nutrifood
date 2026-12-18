package app.nutrifood.ui

import androidx.compose.material.icons.rounded.Image
import android.content.Intent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.data.CookTimer
import app.nutrifood.data.Meals
import app.nutrifood.data.Quantities
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeNutrition
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

/** Repas par défaut selon l'heure. */
fun mealNow(): Int = LocalTime.now().hour.let { h -> when { h < 10 -> 0; h < 15 -> 1; h < 18 -> 3; else -> 2 } }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeScreen(vm: AppViewModel, id: String) {
    val all by vm.recipes.all.collectAsStateWithLifecycle()
    val r = remember(all, id) { vm.recipe(id) } ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val favorites by vm.recipes.favorites.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val estimate by produceState<RecipeNutrition.Estimate?>(null, r) { value = vm.nutrition(r) }
    // Les quantités de la recette sont pour [base] parts ; [chosen] : ce que la personne a choisi avec − / +
    val base = remember(r, estimate) { RecipeNutrition.base(r, estimate) }
    var chosen by rememberSaveable(id) { androidx.compose.runtime.mutableStateOf<Int?>(null) }
    val servings = chosen ?: base.count
    val factor = servings.toDouble() / base.count
    val checked = remember(id) { mutableStateListOf<Int>() }
    var eating by remember { mutableStateOf(false) }
    var planning by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var publishing by remember { mutableStateOf(false) }

    val share = {
        val text = buildString {
            appendLine(r.title); appendLine()
            appendLine("Ingrédients (pour ${base.label(servings)}) :"); r.lines.forEach { appendLine(if (it.header) "\n${it.text} :" else "• " + Quantities.scale(it.text, factor)) }
            appendLine(); appendLine("Préparation :")
            var n = 0; r.steps.forEach { appendLine(if (it.header) "\n${it.text} :" else "${++n}. ${it.text}") }
            r.sourceUrl?.let { appendLine(); appendLine(it) }
        }
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), r.title))
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {},
            navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = {
                IconButton(onClick = { vm.recipes.toggleFavorite(r.id) }) {
                    if (r.id in favorites) Icon(Icons.Rounded.Favorite, "Retirer des favoris", tint = c.primary) else Icon(Icons.Rounded.FavoriteBorder, "Ajouter aux favoris")
                }
                if (r.own) {
                    if (vm.app.community.available && !r.id.startsWith("c-")) IconButton(onClick = { publishing = true }) { Icon(Icons.Rounded.CloudUpload, "Publier pour la communauté") }
                    IconButton(onClick = { vm.push(Screen.EditRecipe(r.id)) }) { Icon(Icons.Rounded.Edit, "Modifier") }
                    IconButton(onClick = { deleting = true }) { Icon(Icons.Rounded.Delete, "Supprimer") }
                }
            },
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            r.imageUrl()?.let { url ->
                AsyncImage(url, null, Modifier.fillMaxWidth().heightIn(max = 320.dp).aspectRatio(16f / 10f, matchHeightConstraintsFirst = true).padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop)
            }
            r.imagePage?.let { page ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (r.similar) "Photo d'un plat semblable" else "Photo : Wikimedia Commons", fontSize = 12.sp, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
                    SmallAction(Icons.Rounded.Image, "Auteur de la photo") { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(page))) }
                }
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(r.title, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                r.altTitle?.let { Text("≈ $it (traduction automatique du nom)", fontSize = 14.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = c.onSurfaceVariant) }
                val meta = listOfNotNull(r.kinds.firstOrNull(), r.origins.firstOrNull()?.let { "Cuisine $it" + (r.origins.getOrNull(1)?.let { reg -> " ($reg)" } ?: "") }, r.minutes?.let { Quantities.formatDuration(it * 60) }) + app.nutrifood.data.Dietary.shownTags(r)
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), fontSize = 14.sp, color = c.onSurfaceVariant)
                r.description?.let { Text(it, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp)) }
                FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallAction(Icons.Rounded.CalendarMonth, "Prévoir un jour") { planning = true }
                    SmallAction(Icons.Rounded.Share, "Partager") { share() }
                    if (!r.own && vm.app.community.available) SmallAction(Icons.Rounded.Edit, "Proposer une correction") { vm.push(Screen.Suggest(r.id)) }
                }
                // Mes allergies et mon régime
                val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
                val mine = remember(r, profile) { app.nutrifood.data.Dietary.allergensOf(r).intersect(profile.allergies) }
                val dietOk = remember(r, profile) { app.nutrifood.data.Dietary.fits(r, profile.diet) }
                if (mine.isNotEmpty()) app.nutrifood.ui.TipRow(app.nutrifood.data.Tip(app.nutrifood.data.Tip.Level.BAD,
                    "Contient : " + mine.joinToString(", ") { it.label.lowercase() } + " (tes allergies)"))
                if (!dietOk) app.nutrifood.ui.TipRow(app.nutrifood.data.Tip(app.nutrifood.data.Tip.Level.WARN, "Pas ${profile.diet.label.lowercase()} d'après ses ingrédients"))

                // Valeurs nutritionnelles estimées
                estimate?.takeIf { it.reliable }?.let { e ->
                    // Pour le nombre de personnes choisi plus bas (− / +) : le bandeau suit
                    val n = servings.toDouble()
                    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceContainerHigh).padding(12.dp)) {
                        Text("Pour ${base.label(servings)}", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            color = c.primary, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp))
                        Row(Modifier.fillMaxWidth()) {
                            NutriCell("kcal", e.perServing.kcal?.times(n)); NutriCell("protéines", e.perServing.proteins?.times(n), "g")
                            NutriCell("glucides", e.perServing.carbs?.times(n), "g"); NutriCell("lipides", e.perServing.fat?.times(n), "g")
                        }
                    }
                    val perOne = e.perServing.kcal?.roundToInt()
                    Text((if (servings > 1 && perOne != null) "Soit $perOne kcal par ${base.word}. " else "") +
                        "Estimé à partir de ${e.known} ingrédient${if (e.known > 1) "s" else ""} sur ${e.total} (table Ciqual).",
                        fontSize = 12.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }

                Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Ingrédients", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (servings > 1) chosen = servings - 1 }) { Icon(Icons.Rounded.Remove, "Moins de ${base.word}s") }
                    Text(if (base.word == "part") base.label(servings) else "$servings pers.", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    IconButton(onClick = { if (servings < 100) chosen = servings + 1 }) { Icon(Icons.Rounded.Add, "Plus de ${base.word}s") }
                }
                base.note?.let { Text(it, fontSize = 12.sp, color = c.onSurfaceVariant) }
                r.lines.forEachIndexed { i, l ->
                    if (l.header) Text(l.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                    else Row(Modifier.fillMaxWidth().clickable { if (i in checked) checked.remove(i) else checked.add(i) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(i in checked, { if (it) checked.add(i) else checked.remove(i) })
                        Text(Quantities.scale(l.text, factor), fontSize = 16.sp,
                            color = if (i in checked) c.onSurfaceVariant else c.onSurface)
                    }
                }
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        val lines = r.lines.withIndex().filter { !it.value.header && it.index !in checked }.map { it.value.text }
                        vm.addToShopping(r, lines, factor)
                    }) {
                        Icon(Icons.Rounded.ShoppingCart, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                        Text(if (checked.isEmpty()) "Ajouter aux courses" else "Ajouter ce qui manque")
                    }
                }
                if (checked.isNotEmpty()) Text("Coche ce que tu as déjà : seul le reste part dans les courses.", fontSize = 12.sp, color = c.onSurfaceVariant)

                Text("Préparation", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp))
                var n = 0
                r.steps.forEach { s ->
                    if (s.header) Text(s.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                    else {
                        n++
                        Row(Modifier.padding(vertical = 6.dp)) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                                Text("$n", fontSize = 13.sp, color = c.onPrimaryContainer, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(s.text, fontSize = 16.sp, lineHeight = 23.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (r.tips.isNotEmpty()) {
                    Text("Conseils", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
                    r.tips.forEach { Text("• $it", fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
                }
                r.sourceUrl?.let { url ->
                    Text(when {
                        r.own -> "Source : $url"
                        r.id.startsWith("en-") -> "Recette du Cookbook de Wikibooks (licence CC BY-SA), traduite automatiquement de l'anglais"
                        r.id.startsWith("es-") -> "Recette de Wikilibros (licence CC BY-SA), traduite automatiquement de l'espagnol"
                        r.id.startsWith("it-") -> "Recette de Wikibooks en italien (licence CC BY-SA), traduite automatiquement"
                        r.id.startsWith("de-") -> "Recette du Kochbuch de Wikibooks (licence CC BY-SA), traduite automatiquement de l'allemand"
                        else -> "Recette de Wikilivres (licence CC BY-SA)"
                    }, fontSize = 13.sp, color = c.onSurfaceVariant,
                        modifier = Modifier.padding(top = 20.dp))
                    LinkButton(if (r.own) "Ouvrir la page d'origine" else "Voir la recette d'origine", url, Modifier.padding(top = 4.dp))
                }
                if (vm.recipes.isCorrected(r.id)) Text("Recette corrigée grâce aux propositions de la communauté.", fontSize = 12.sp,
                    color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(100.dp))
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { eating = true }, modifier = Modifier.weight(1f)) { OneLine("J'en ai mangé") }
            Button(onClick = { vm.push(Screen.Cook(r.id, servings, base.count)) }, modifier = Modifier.weight(1f)) { OneLine("Cuisiner") }
        }
    }
    if (eating) EatDialog(onDismiss = { eating = false }) { day, meal, portions -> vm.ateRecipe(r, day, meal, portions); eating = false }
    if (planning) PlanDialog(base = servings, word = base.word, onDismiss = { planning = false }) { day, meal, n -> vm.addPlan(day, meal, r, n); planning = false }
    if (publishing) PublishDialog(vm, r) { publishing = false }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Supprimer « ${r.title} » ?") },
        text = { Text("Cette recette sera retirée de Nutrifood.") },
        confirmButton = { TextButton(onClick = { deleting = false; vm.deleteRecipe(r.id); vm.back() }) { Text("Supprimer", color = c.error) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Annuler") } })
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NutriCell(label: String, v: Double?, unit: String = "") {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        // Le chiffre glisse vers sa nouvelle valeur quand on change le nombre de personnes
        val shown by androidx.compose.animation.core.animateFloatAsState((v ?: 0.0).toFloat(), label = label)
        Text(v?.let { "${shown.roundToInt()}$unit" } ?: "—", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** « J'en ai mangé » : quel repas, combien de parts. */
@Composable
fun EatDialog(onDismiss: () -> Unit, onDone: (LocalDate, Int, Double) -> Unit) {
    var meal by remember { mutableIntStateOf(mealNow()) }
    var portions by remember { mutableStateOf(1.0) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ajouter au journal") },
        text = {
            Column {
                Meals.names.forEachIndexed { i, n ->
                    Row(Modifier.fillMaxWidth().clickable { meal = i }, verticalAlignment = Alignment.CenterVertically) { RadioButton(meal == i, { meal = i }); Text(n) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Parts", modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (portions > 0.5) portions -= 0.5 }) { Icon(Icons.Rounded.Remove, "Moins") }
                    Text(Quantities.format(portions), fontSize = 18.sp)
                    IconButton(onClick = { portions += 0.5 }) { Icon(Icons.Rounded.Add, "Plus") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(LocalDate.now(), meal, portions) }) { Text("Ajouter") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

/** Prévoir la recette un jour de la semaine (aujourd'hui et les 13 jours suivants). */
@Composable
fun PlanDialog(base: Int, word: String, onDismiss: () -> Unit, onDone: (LocalDate, Int, Int) -> Unit) {
    val days = remember { (0..13).map { LocalDate.now().plusDays(it.toLong()) } }
    var day by remember { mutableStateOf(days[0]) }
    var meal by remember { mutableIntStateOf(2) }
    var n by remember { mutableIntStateOf(base) }
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.FRENCH) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Prévoir cette recette") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEach { d -> androidx.compose.material3.FilterChip(day == d, { day = d }, label = { Text(if (d == days[0]) "Aujourd'hui" else fmt.format(d)) }) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    listOf(1, 2).forEach { i -> androidx.compose.material3.FilterChip(meal == i, { meal = i }, label = { Text(Meals.names[i]) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text(if (word == "part") "Parts" else "Personnes", modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (n > 1) n-- }) { Icon(Icons.Rounded.Remove, "Moins") }
                    Text("$n", fontSize = 18.sp)
                    IconButton(onClick = { n++ }) { Icon(Icons.Rounded.Add, "Plus") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(day, meal, n) }) { Text("Prévoir") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

/** Mode cuisine : une étape par écran, en grand, écran toujours allumé, minuteurs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookScreen(vm: AppViewModel, id: String, servings: Int, base: Int) {
    val r = remember(id) { vm.recipe(id) } ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val context = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    BackHandler { vm.back() }
    val factor = servings.toDouble() / base
    // Pages : les ingrédients, puis chaque étape (avec son sous-titre)
    val pages = remember(r) {
        val out = ArrayList<Pair<String?, String>>()
        var header: String? = null
        r.steps.forEach { s -> if (s.header) header = s.text else { out += header to s.text; header = null } }
        out
    }
    val pager = rememberPagerState { pages.size + 1 }
    val scope = rememberCoroutineScope()
    val timers = vm.app.timers.running
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    val c = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(r.title, maxLines = 1) }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Quitter") } })
        if (timers.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            timers.forEach { t -> TimerChip(t) { vm.app.timers.stop(t) } }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
                if (page == 0) {
                    Text("Ingrédients pour $servings", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    r.lines.forEach { l ->
                        Text(if (l.header) l.text else "• " + Quantities.scale(l.text, factor), fontSize = 20.sp, lineHeight = 28.sp,
                            fontWeight = if (l.header) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(top = 6.dp))
                    }
                } else {
                    val (h, text) = pages[page - 1]
                    Text("Étape $page sur ${pages.size}", fontSize = 15.sp, color = c.primary)
                    h?.let { Text(it, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
                    Text(text, fontSize = 24.sp, lineHeight = 34.sp, modifier = Modifier.padding(top = 12.dp))
                    val durations = remember(text) { Quantities.durations(text) }
                    FlowRow(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        durations.forEach { d ->
                            AssistChip(onClick = {
                                vm.app.timers.start("Étape $page", r.title, d)
                                if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                                    askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }, label = { Text("Minuteur ${Quantities.formatDuration(d)}") },
                                leadingIcon = { Icon(Icons.Rounded.Timer, null) })
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, enabled = pager.currentPage > 0,
                modifier = Modifier.weight(1f).height(56.dp)) { Text("Précédent", fontSize = 17.sp) }
            if (pager.currentPage < pages.size) Button(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                modifier = Modifier.weight(1f).height(56.dp)) { Text(if (pager.currentPage == 0) "Commencer" else "Suivant", fontSize = 17.sp) }
            else Button(onClick = { vm.say("Bon appétit !"); vm.back() }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Terminé", fontSize = 17.sp) }
        }
    }
}

@Composable
private fun TimerChip(t: CookTimer, onClose: () -> Unit) {
    var left by remember(t) { mutableIntStateOf(t.left) }
    // Une seule mise à jour par seconde, arrêtée une fois l'heure passée (la sonnerie vient de CookTimerReceiver)
    LaunchedEffect(t) {
        while (true) {
            left = t.left
            if (left <= 0) break
            delay(((t.end - System.currentTimeMillis()) % 1000).coerceAtLeast(0) + 20)
        }
    }
    val c = MaterialTheme.colorScheme
    AssistChip(onClick = onClose,
        label = { Text(if (left > 0) "${t.label} · ${Quantities.formatDuration(left)}" else "${t.label} · terminé !",
            color = if (left > 0) c.onSurface else c.error, fontWeight = if (left > 0) FontWeight.Normal else FontWeight.Bold) },
        leadingIcon = { Icon(Icons.Rounded.Timer, null) }, trailingIcon = { Text("✕", textAlign = TextAlign.Center) })
}

/** Petit bouton écrit en toutes lettres, sous le titre d'une recette. */
@Composable
private fun SmallAction(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    val p = MaterialTheme.colorScheme.primary
    androidx.compose.material3.AssistChip(onClick, { Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }, leadingIcon = { Icon(icon, null, Modifier.size(16.dp)) },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(50), border = androidx.compose.foundation.BorderStroke(1.dp, p.copy(alpha = 0.4f)),
        colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(containerColor = p.copy(alpha = 0.09f), labelColor = p, leadingIconContentColor = p))
}
