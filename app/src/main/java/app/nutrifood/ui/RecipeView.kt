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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
    val r = remember(all, id) { vm.recipe(id) } ?: run { LaunchedEffect(Unit) { if (vm.current == Screen.RecipeView(id)) vm.back() }; return }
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

    // Mes allergies et mon régime
    val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
    val mine = remember(r, profile) { app.nutrifood.data.Dietary.allergensOf(r).intersect(profile.allergies) }
    val dietOk = remember(r, profile) { app.nutrifood.data.Dietary.fits(r, profile.diet) }
    fun toShopping() = vm.addToShopping(r, r.lines.withIndex().filter { !it.value.header && it.index !in checked }.map { it.value.text }, factor)
    val fav = r.id in favorites
    val photo = r.imageUrl(960)
    val scroll = rememberScrollState()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            if (photo != null) AsyncImage(photo, null, Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(c.surfaceContainerHigh), contentScale = ContentScale.Crop)
            else Spacer(Modifier.height(top + 60.dp))
            Column(Modifier.padding(horizontal = 16.dp)) {
                r.imagePage?.let { page ->
                    Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(page))) }.padding(horizontal = 4.dp, vertical = 8.dp)) {
                        Text((if (r.similar) "Photo d'un plat semblable" else "Photo : Wikimedia Commons") + " · auteur", fontSize = 12.sp, lineHeight = 15.sp, color = c.onSurfaceVariant)
                    }
                }
                val meta = listOfNotNull(r.kinds.firstOrNull(), r.origins.firstOrNull()?.let { "Cuisine $it" + (r.origins.getOrNull(1)?.let { reg -> " ($reg)" } ?: "") }, r.minutes?.let { Quantities.formatDuration(it * 60) }) + app.nutrifood.data.Dietary.shownTags(r)
                Column(Modifier.padding(horizontal = 4.dp)) {
                    if (meta.isNotEmpty()) Text(meta.joinToString(" · ").uppercase(java.util.Locale.FRENCH), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                    Text(r.title, fontSize = 30.sp, lineHeight = 35.sp, letterSpacing = (-0.7).sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp).semantics { heading() })
                    r.altTitle?.let { Text("≈ $it (traduction automatique du nom)", fontSize = 15.sp, lineHeight = 21.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
                    r.description?.let { Text(it, modifier = Modifier.padding(top = 10.dp)) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 18.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile(Icons.Outlined.CalendarMonth, "Prévoir") { planning = true }
                    ActionTile(Icons.Outlined.IosShare, "Partager") { share() }
                    ActionTile(Icons.Outlined.ShoppingCart, "Courses") { toShopping() }
                }
                if (mine.isNotEmpty() || !dietOk) NutriCard(Modifier.padding(top = 14.dp), padding = 12.dp) {
                    if (mine.isNotEmpty()) TipRow(app.nutrifood.data.Tip(app.nutrifood.data.Tip.Level.BAD, "Contient : " + mine.joinToString(", ") { it.label.lowercase() } + " (tes allergies)"))
                    if (!dietOk) TipRow(app.nutrifood.data.Tip(app.nutrifood.data.Tip.Level.WARN, "Pas ${profile.diet.label.lowercase()} d'après ses ingrédients"))
                }

                // Valeurs nutritionnelles estimées, pour une part
                estimate?.takeIf { it.reliable }?.let { e ->
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(22.dp)).background(c.surfaceContainerLowest).padding(vertical = 14.dp).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                        listOf(Triple("kcal", e.perServing.kcal, ""), Triple("Protéines", e.perServing.proteins, " g"), Triple("Glucides", e.perServing.carbs, " g"), Triple("Lipides", e.perServing.fat, " g")).forEachIndexed { i, (l, v, u) ->
                            if (i > 0) Box(Modifier.width(.5.dp).fillMaxHeight().background(c.outlineVariant))
                            NutriCell(l, v, u)
                        }
                    }
                    val all = e.perServing.kcal?.let { (it * servings).roundToInt() }
                    Footnote("Pour 1 ${base.word}. " + (if (servings > 1 && all != null) "%,d kcal pour ${base.label(servings)}. ".format(java.util.Locale.FRENCH, all) else "") +
                        "Estimé à partir de ${e.known} ingrédient${if (e.known > 1) "s" else ""} sur ${e.total} (table Ciqual).")
                }

                Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 28.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Ingrédients", fontSize = 22.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
                    Stepper(if (base.word == "part") base.label(servings) else "$servings pers.", "Moins de ${base.word}s", "Plus de ${base.word}s", servings > 1,
                        { if (servings > 1) chosen = servings - 1 }, { if (servings < 100) chosen = servings + 1 })
                }
                base.note?.let { Footnote(it, Modifier.padding(bottom = 10.dp).offset(y = (-6).dp)) }
                MenuCard(inset = 54.dp) {
                    r.lines.forEachIndexed { i, l ->
                        if (l.header) SubHead(l.text)
                        else Row(Modifier.fillMaxWidth().toggleable(i in checked, role = Role.Checkbox) { if (it) checked.add(i) else checked.remove(i) }.heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(i in checked, null)
                            Spacer(Modifier.width(13.dp))
                            Text(Quantities.scale(l.text, factor), color = if (i in checked) c.onSurfaceVariant else c.onSurface)
                        }
                    }
                }
                TextButton(onClick = { toShopping() }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.ShoppingCart, null, Modifier.size(19.dp)); Spacer(Modifier.width(8.dp))
                    Text(if (checked.isEmpty()) "Ajouter aux courses" else "Ajouter ce qui manque aux courses")
                }
                Footnote("Coche ce que tu as déjà : seul le reste part dans les courses.")

                SubTitle("Préparation")
                MenuCard(inset = 58.dp) {
                    var n = 0
                    r.steps.forEach { s ->
                        if (s.header) SubHead(s.text)
                        else {
                            val k = ++n
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                Box(Modifier.size(28.dp).clip(CircleShape).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                                    OneLine("$k", androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.Bold, color = c.onPrimaryContainer), 14.sp)
                                }
                                Spacer(Modifier.width(14.dp))
                                Text(s.text, lineHeight = 25.sp, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (r.tips.isNotEmpty()) {
                    SubTitle("Conseils")
                    MenuCard(inset = 16.dp) { r.tips.forEach { Text(it, lineHeight = 24.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) } }
                }
                r.sourceUrl?.let { url ->
                    Footnote(when {
                        r.own -> "Source : $url"
                        r.id.startsWith("en-") -> "Recette du Cookbook de Wikibooks (licence CC BY-SA), traduite automatiquement de l'anglais"
                        r.id.startsWith("es-") -> "Recette de Wikilibros (licence CC BY-SA), traduite automatiquement de l'espagnol"
                        r.id.startsWith("it-") -> "Recette de Wikibooks en italien (licence CC BY-SA), traduite automatiquement"
                        r.id.startsWith("de-") -> "Recette du Kochbuch de Wikibooks (licence CC BY-SA), traduite automatiquement de l'allemand"
                        else -> "Recette de Wikilivres (licence CC BY-SA)"
                    }, Modifier.padding(top = 14.dp))
                    LinkButton(if (r.own) "Ouvrir la page d'origine" else "Voir la recette d'origine", url, Modifier.padding(top = 10.dp))
                }
                if (vm.recipes.isCorrected(r.id)) Footnote("Recette corrigée grâce aux propositions de la communauté.")
                Spacer(Modifier.height(nav + 100.dp))
            }
        }
        // Boutons posés sur la photo ; en descendant, un voile derrière eux pour qu'ils restent lisibles
        val past by remember { androidx.compose.runtime.derivedStateOf { scroll.value > 700 } }
        if (past || photo == null) Box(Modifier.fillMaxWidth().height(top + 76.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to c.background, .62f to c.background.copy(.9f), 1f to c.background.copy(0f))))
        else Box(Modifier.fillMaxWidth().height(top + 30.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c.background.copy(.55f), c.background.copy(0f)))))
        TopAppBar(title = { if (past) Text(r.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = {
                IconButton(onClick = { vm.recipes.toggleFavorite(r.id) }) {
                    if (fav) Icon(Icons.Rounded.Favorite, "Retirer des favoris", tint = c.tertiary) else Icon(Icons.Rounded.FavoriteBorder, "Ajouter aux favoris")
                }
                MoreMenu(listOfNotNull(
                    MenuItem("Prévoir un jour", Icons.Outlined.CalendarMonth) { planning = true },
                    MenuItem("Partager", Icons.Outlined.IosShare) { share() },
                    if (!r.own && vm.app.community.available) MenuItem("Proposer une correction", Icons.Outlined.Edit) { vm.push(Screen.Suggest(r.id)) } else null,
                    if (r.own && vm.app.community.available && !r.id.startsWith("c-")) MenuItem("Publier pour la communauté", Icons.Outlined.CloudUpload) { publishing = true } else null,
                    r.imagePage?.let { page -> MenuItem("Auteur de la photo", Icons.Outlined.Image) { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(page))) } },
                    if (r.own) MenuItem("Modifier", Icons.Outlined.Edit) { vm.push(Screen.EditRecipe(r.id)) } else null,
                    if (r.own) MenuItem("Supprimer", Icons.Outlined.Delete, danger = true) { deleting = true } else null,
                ))
            })
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to c.background.copy(0f), .5f to c.background.copy(.85f), 1f to c.background))
            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = maxOf(nav, 12.dp) + 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(onClick = { eating = true }, modifier = Modifier.weight(1f)) { OneLine("J'en ai mangé") }
            Button(onClick = { vm.push(Screen.Cook(r.id, servings, base.count)) }, modifier = Modifier.weight(1f).heightIn(min = 54.dp)) { OneLine("Cuisiner") }
        }
    }
    if (eating) EatDialog(onDismiss = { eating = false }) { day, meal, portions -> vm.ateRecipe(r, day, meal, portions); eating = false }
    if (planning) PlanDialog(base = servings, word = base.word, onDismiss = { planning = false }) { day, meal, n -> vm.addPlan(day, meal, r, n); planning = false }
    if (publishing) PublishDialog(vm, r) { publishing = false }
    if (deleting) Alert(danger = true, onDismissRequest = { deleting = false }, title = { Text("Supprimer « ${r.title} » ?") },
        text = { Text("Cette recette sera retirée de Nutrifood.") },
        confirmButton = { TextButton(onClick = { deleting = false; vm.deleteRecipe(r.id); vm.back() }) { Text("Supprimer", color = c.error) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Annuler") } })
}

@Composable
private fun SubTitle(t: String) = Text(t, fontSize = 22.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 28.dp, bottom = 10.dp).semantics { heading() })

/** Intertitre dans une carte (« Pâte », « Farce »). */
@Composable
private fun SubHead(t: String) = Text(t, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp).semantics { heading() })

@Composable
private fun androidx.compose.foundation.layout.RowScope.ActionTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(Modifier.weight(1f).fillMaxHeight().press(src).clip(RoundedCornerShape(18.dp)).background(c.surfaceContainerLowest).clickable(src, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 11.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, Modifier.size(23.dp), tint = c.primary)
        OneLine(label, androidx.compose.ui.text.TextStyle(color = c.primary, fontWeight = FontWeight.SemiBold), 14.sp)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NutriCell(label: String, v: Double?, unit: String = "") {
    Column(Modifier.weight(1f).padding(horizontal = 4.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        OneLine(v?.let { "${it.roundToInt()}$unit" } ?: "—", androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.Bold), 21.sp)
        OneLine(label, androidx.compose.ui.text.TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant), 12.5.sp)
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
                Choices(Meals.names.mapIndexed { i, n -> i to n }, meal) { meal = it }
                Spacer(Modifier.height(16.dp))
                Cell("Parts") { Stepper(Quantities.format(portions), "Moins", "Plus", portions > 0.5, { if (portions > 0.5) portions -= 0.5 }, { portions += 0.5 }) }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(LocalDate.now(), meal, portions) }) { Text("Ajouter") } })
}

/** Prévoir la recette un jour de la semaine (aujourd'hui et les 13 jours suivants). */
@Composable
fun PlanDialog(base: Int, word: String, onDismiss: () -> Unit, onDone: (LocalDate, Int, Int) -> Unit) {
    val days = remember { (0..13).map { LocalDate.now().plusDays(it.toLong()) } }
    var day by remember { mutableStateOf(days[0]) }
    var meal by remember { mutableIntStateOf(2) }
    var n by remember { mutableIntStateOf(base) }
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("EEE", java.util.Locale.FRENCH) }
    val full = remember { java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.FRENCH) }
    val c = MaterialTheme.colorScheme
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Prévoir cette recette") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    days.forEach { d ->
                        val on = d == day
                        Column(Modifier.width(50.dp).clip(RoundedCornerShape(16.dp)).background(if (on) c.primary else c.surfaceContainerLowest).selectable(on, role = Role.RadioButton) { day = d }
                            .semantics(mergeDescendants = true) { contentDescription = full.format(d) }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            OneLine(fmt.format(d).replace(".", ""), androidx.compose.ui.text.TextStyle(color = if (on) c.onPrimary else c.onSurfaceVariant), 13.sp)
                            OneLine("${d.dayOfMonth}", androidx.compose.ui.text.TextStyle(color = if (on) c.onPrimary else c.onSurface, fontWeight = FontWeight.Bold), 20.sp)
                        }
                    }
                }
                Text(if (day == days[0]) "Aujourd'hui" else full.format(day).replaceFirstChar { it.uppercase() }, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
                Segmented(listOf(1 to Meals.names[1], 2 to Meals.names[2]), meal) { meal = it }
                Spacer(Modifier.height(16.dp))
                Cell(if (word == "part") "Parts" else "Personnes") { Stepper("$n", "Moins", "Plus", n > 1, { if (n > 1) n-- }, { n++ }) }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(day, meal, n) }) { Text("Prévoir") } })
}

/** Mode cuisine : une étape par écran, en grand, écran toujours allumé, minuteurs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookScreen(vm: AppViewModel, id: String, servings: Int, base: Int) {
    val r = remember(id) { vm.recipe(id) } ?: run { LaunchedEffect(Unit) { if (vm.current is Screen.Cook) vm.back() }; return }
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
        TopAppBar(title = { Text(r.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Quitter") } })
        // Où l'on en est : un trait par étape
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(if (pages.size > 20) 1.dp else 4.dp)) {
            for (i in 0..pages.size) Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(if (i <= pager.currentPage) c.primary else c.surfaceContainerHighest))
        }
        if (timers.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            timers.forEach { t -> TimerChip(t) { vm.app.timers.stop(t) } }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
                if (page == 0) {
                    Text("Ingrédients pour $servings", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
                    r.lines.forEach { l ->
                        Text(if (l.header) l.text else "• " + Quantities.scale(l.text, factor), fontSize = 20.sp, lineHeight = 28.sp,
                            fontWeight = if (l.header) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(top = 6.dp))
                    }
                } else {
                    val (h, text) = pages[page - 1]
                    Text("ÉTAPE $page SUR ${pages.size}", fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = c.primary)
                    h?.let { Text(it, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
                    Text(text, fontSize = 26.sp, lineHeight = 36.sp, letterSpacing = (-0.3).sp, modifier = Modifier.padding(top = 12.dp))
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
            GlassButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, enabled = pager.currentPage > 0,
                modifier = Modifier.weight(1f).heightIn(min = 54.dp)) { OneLine("Précédent") }
            if (pager.currentPage < pages.size) Button(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                modifier = Modifier.weight(1f).heightIn(min = 54.dp)) { Text(if (pager.currentPage == 0) "Commencer" else "Suivant") }
            else Button(onClick = { vm.say("Bon appétit !"); vm.back() }, modifier = Modifier.weight(1f).heightIn(min = 54.dp)) { Text("Terminé") }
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
