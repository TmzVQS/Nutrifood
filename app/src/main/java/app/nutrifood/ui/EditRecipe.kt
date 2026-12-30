package app.nutrifood.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nutrifood.data.IngLine
import app.nutrifood.data.Quantities
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeForm
import app.nutrifood.data.RecipeJson
import app.nutrifood.data.Step
import app.nutrifood.data.Text as T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/*
 * Ajouter ou modifier une recette : une question par page, un ingrédient ou une étape à la fois, sans rien à savoir
 * d'avance. Même parcours que web/js/ui/edit-recipe.js ; les phrases sont écrites par data/RecipeForm.kt.
 */

/** Une ligne de la recette en cours : ingrédient, étape ou titre de partie. */
private data class FormLine(val text: String, val header: Boolean = false, val keys: List<String> = emptyList())

private data class Form(val title: String = "", val kind: String? = null, val servings: Int = 4, val lines: List<FormLine> = emptyList(), val steps: List<FormLine> = emptyList(), val page: Int = 0) {
    val empty get() = title.isBlank() && lines.isEmpty() && steps.isEmpty()
    fun list(ing: Boolean) = if (ing) lines else steps
    fun with(ing: Boolean, l: List<FormLine>) = if (ing) copy(lines = l) else copy(steps = l)
    fun missing(p: Int): String? = when {
        p == 0 && title.isBlank() -> "Écris d'abord le nom de ta recette."
        p == 1 && lines.none { !it.header } -> "Ajoute d'abord au moins un ingrédient."
        p == 2 && steps.none { !it.header } -> "Ajoute d'abord au moins une étape."
        else -> null
    }
    fun recipe(id: String, old: Recipe?) = Recipe(
        id = id, title = title.trim(), kinds = kind?.let { listOf(it) + old?.kinds.orEmpty().drop(1) }.orEmpty(), lines = lines.map { IngLine(it.text, it.keys, it.header) }, steps = steps.map { Step(it.text, it.header) },
        servings = servings, description = old?.description, image = old?.image, similar = old?.similar ?: false, tips = old?.tips.orEmpty(), source = old?.source, own = true,
        tags = old?.tags.orEmpty(), origins = old?.origins.orEmpty(), minutes = old?.minutes, altTitle = old?.altTitle)
}

private fun formOf(r: Recipe, page: Int) = Form(r.title, r.kinds.firstOrNull(), r.servings ?: 4, r.lines.map { FormLine(it.text, it.header, it.keys) }, r.steps.map { FormLine(it.text, it.header) }, page)

/** Recette commencée, gardée sur ce téléphone : on peut s'arrêter et revenir. */
private object Draft {
    private fun key(id: String?) = "brouillon" + (id?.let { ":$it" } ?: "")
    fun get(vm: AppViewModel, id: String?): Form? = vm.app.prefs.getString(key(id), null)?.let { s ->
        runCatching { JSONObject(s).let { formOf(RecipeJson.decode(it.getJSONObject("r")), it.optInt("page").coerceIn(0, 3)) } }.getOrNull()
    }
    fun set(vm: AppViewModel, id: String?, f: Form?) = vm.app.prefs.edit().apply {
        if (f == null) remove(key(id)) else putString(key(id), JSONObject().put("r", RecipeJson.encode(f.recipe("brouillon", null))).put("page", f.page).toString())
    }.apply()
}

/** Nom de la recette commencée (vide si pas encore donné), ou null s'il n'y en a pas. */
internal fun startedRecipe(vm: AppViewModel): String? = Draft.get(vm, null)?.title?.trim()

/** Fenêtre ouverte : [index] null pour une nouvelle ligne. */
private data class Sheet(val ing: Boolean, val index: Int?, val kind: Kind = Kind.LINE) { enum class Kind { LINE, PART, PASTE } }
private data class HalfStep(val text: String, val minutes: Int)

private val PAGES = listOf("Le plat", "Ingrédients", "Préparation", "Vérifier")
private val KINDS = listOf("Plat", "Dessert", "Entrée", "Soupe", "Accompagnement", "Sauce", "Pain", "Boisson")
private val STARTS = listOf("Couper", "Mélanger", "Ajouter", "Faire cuire", "Mettre au four", "Laisser reposer", "Servir")
private val TIMES = listOf(5, 10, 15, 20, 30, 45, 60)
private fun time(m: Int) = Quantities.formatDuration(m * 60)

@Composable
fun EditRecipeScreen(vm: AppViewModel, id: String?) {
    val old = remember(id) { id?.let { vm.recipe(it) } }
    fun blank() = old?.let { formOf(it, 3) } ?: Form()
    val kept = remember { Draft.get(vm, id) }
    var resumed by remember { mutableStateOf(kept != null) }
    var f by remember { mutableStateOf(kept ?: blank()) }
    var dirty by remember { mutableStateOf(kept != null) }
    var saved by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf(old != null) }   // venu de « Vérifier » : on y retourne
    var error by remember { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    // Fenêtre fermée avant « Ajouter » : ce qui était écrit
    var halfIng by remember { mutableStateOf<RecipeForm.Ingredient?>(null) }
    var halfStep by remember { mutableStateOf<HalfStep?>(null) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val focus = LocalFocusManager.current
    val c = MaterialTheme.colorScheme

    LaunchedEffect(f) { if (dirty && !saved) { delay(250); Draft.set(vm, id, f.takeIf { !it.empty }) } }
    DisposableEffect(Unit) {
        onDispose {
            if (dirty && !saved) {
                Draft.set(vm, id, f.takeIf { !it.empty })
                if (!f.empty && vm.current !is Screen.EditRecipe) vm.say(if (old != null) "Pas encore enregistré : touche « Modifier » pour finir" else "Recette gardée : tu pourras la finir dans « Mes recettes »")
            }
        }
    }
    fun set(n: Form) { error = null; dirty = true; f = n }
    fun go(p: Int) { focus.clearFocus(); error = null; f = f.copy(page = p); scope.launch { scroll.scrollTo(0) } }
    fun next() { val m = f.missing(f.page); if (m != null) error = m else go(if (review) 3 else f.page + 1) }
    fun edit(p: Int) { review = true; go(p) }
    fun back() { if (if (f.page == 3) old != null else f.page == 0 && !review) vm.back() else go(if (review && f.page != 3) 3 else f.page - 1) }
    fun restart() { Draft.set(vm, id, null); dirty = false; halfIng = null; halfStep = null; resumed = false; review = old != null; error = null; f = blank() }
    fun save() {
        if (saved) return
        for (p in 0..2) f.missing(p)?.let { m -> review = true; go(p); error = m; return }
        val r = f.recipe(old?.id ?: ("ma-" + T.slug(f.title) + "-" + System.currentTimeMillis().toString(36)), old)
        saved = true; Draft.set(vm, id, null)
        scope.launch { vm.saveRecipeNow(r); vm.back(); if (old == null) vm.push(Screen.RecipeView(r.id)) }
    }
    /** Range ce qui vient d'une fenêtre : [items] remplace la ligne ouverte, ou s'ajoute à la fin. */
    fun put(s: Sheet, items: List<FormLine>) {
        val l = f.list(s.ing)
        if (s.index == null) { if (s.ing) halfIng = null else halfStep = null }
        set(f.with(s.ing, if (s.index == null) l + items else l.take(s.index) + items + l.drop(s.index + 1)))
        sheet = null
        if (s.index == null) scope.launch { delay(120); scroll.animateScrollTo(scroll.maxValue) }
    }
    fun move(s: Sheet, d: Int) {
        val i = s.index ?: return
        val l = f.list(s.ing).toMutableList(); val x = l.removeAt(i); l.add(i + d, x)
        set(f.with(s.ing, l)); sheet = s.copy(index = i + d)
    }
    BackHandler { back() }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(if (old != null) "Modifier la recette" else "Nouvelle recette") }, navigationIcon = { IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 16.dp)) {
            if (old == null) Row(Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics { contentDescription = "Page ${f.page + 1} sur 4 : ${PAGES[f.page]}" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PAGES.forEachIndexed { i, t ->
                    val on = i <= f.page
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(if (on) c.primary else c.surfaceContainerHighest))
                        Spacer(Modifier.height(5.dp))
                        OneLine(t, TextStyle(color = if (on) c.primary else c.onSurfaceVariant, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium), 12.sp)
                    }
                }
            }
            val (ask, sub) = when (f.page) {
                0 -> "Quel plat veux-tu ajouter ?" to "On te guide : une question à la fois. Tu pourras tout changer après."
                1 -> "Que faut-il acheter ou sortir du placard ?" to "Ajoute les ingrédients un par un."
                2 -> "Comment le prépare-t-on ?" to "Raconte dans l'ordre, une action à la fois. Pour une cuisson ou une attente, tu peux mettre un minuteur."
                else -> if (old != null) "Que veux-tu changer ?" to null else "Tout est bon ?" to "Relis ta recette, puis enregistre-la."
            }
            Text(ask, fontSize = 27.sp, lineHeight = 33.sp, letterSpacing = (-0.5).sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp).semantics { heading() })
            if (sub != null) Text(sub, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp))
            Spacer(Modifier.height(18.dp))
            if (resumed) Row(Modifier.fillMaxWidth().padding(bottom = 18.dp).clip(RoundedCornerShape(22.dp)).background(c.primaryContainer).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (old != null) "Tes changements pas encore enregistrés sont là." else "On reprend là où tu t'étais arrêté.", fontSize = 15.sp, lineHeight = 20.sp, color = c.onPrimaryContainer, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp)); TextButton(onClick = { restart() }) { Text(if (old != null) "Les oublier" else "Repartir de zéro") }
            }
            when (f.page) {
                0 -> {
                    OutlinedTextField(f.title, { set(f.copy(title = it.take(120))) }, Modifier.fillMaxWidth(), label = { Text("Nom du plat") }, placeholder = { Text("Ex. : Gâteau au yaourt de mamie") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
                    Question("C'est plutôt…", "(si tu veux)")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KINDS.forEach { k -> FilterChip(f.kind == k, { set(f.copy(kind = if (f.kind == k) null else k)) }, label = { Text("${kindLook(k).second} $k") }) }
                    }
                    Question("Pour combien de personnes ?")
                    Cell("Personnes") { Stepper("${f.servings}", "Une personne de moins", "Une personne de plus", f.servings > 1, { if (f.servings > 1) set(f.copy(servings = f.servings - 1)) }, { set(f.copy(servings = f.servings + 1)) }, f.servings < 100) }
                    Footnote("Si tu cuisines un jour pour plus de monde, les quantités se calculeront toutes seules.")
                }
                1, 2 -> {
                    val ing = f.page == 1
                    val l = f.list(ing)
                    if (l.isNotEmpty()) {
                        EditRows(l, ing) { sheet = Sheet(ing, it, if (l[it].header) Sheet.Kind.PART else Sheet.Kind.LINE) }
                        Footnote("Touche une ligne pour la changer, la déplacer ou l'enlever.")
                    }
                    OutlinedButton(onClick = { error = null; sheet = Sheet(ing, null) }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 54.dp)) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(21.dp)); Spacer(Modifier.width(8.dp))
                        Text(if (ing) (if (l.isEmpty()) "Ajouter un ingrédient" else "Ajouter un autre ingrédient") else if (l.isEmpty()) "Ajouter la première étape" else "Ajouter l'étape suivante")
                    }
                    if (l.isEmpty() || l.size > 1) Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { error = null; sheet = Sheet(ing, null, if (l.isEmpty()) Sheet.Kind.PASTE else Sheet.Kind.PART) }) { Text(if (l.isEmpty()) "J'ai déjà la liste : la coller" else "Ajouter un titre (pâte, sauce…)") }
                    }
                }
                else -> {
                    Block("Le plat", f.missing(0), { edit(0) }) {
                        NutriCard {
                            Text(f.title, fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(f.kind, "pour ${f.servings} personne${if (f.servings > 1) "s" else ""}").joinToString(" · "), fontSize = 15.sp, color = c.onSurfaceVariant)
                        }
                    }
                    Block("Ingrédients", f.missing(1), { edit(1) }) { EditRows(f.lines, true, null) }
                    Block("Préparation", f.missing(2), { edit(2) }) { EditRows(f.steps, false, null) }
                }
            }
            error?.let { ErrorBox(it) }
            Spacer(Modifier.height(24.dp))
        }
        Button(onClick = { if (f.page == 3) save() else next() }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 54.dp)) {
            Text(if (f.page == 3) (if (old != null) "Enregistrer les changements" else "Enregistrer ma recette") else if (review) "C'est bon" else "Continuer")
        }
    }

    sheet?.let { s ->
        val l = f.list(s.ing)
        val line = s.index?.let { l.getOrNull(it) }
        val tools: @Composable () -> Unit = { if (s.index != null) LineTools(s.index > 0, s.index < l.lastIndex, { move(s, it) }) { put(s, emptyList()) } }
        when {
            s.kind == Sheet.Kind.PASTE -> PasteSheet(s.ing, { sheet = null }) { put(s, it) }
            s.kind == Sheet.Kind.PART -> PartSheet(line, { sheet = null }, { put(s, listOf(it)) }, tools)
            s.ing -> IngredientSheet(vm, line, halfIng.takeIf { s.index == null }, { if (s.index == null) halfIng = it; sheet = null }, { put(s, listOf(it)) }, tools)
            else -> StepSheet(line, halfStep.takeIf { s.index == null }, l.take(s.index ?: l.size).count { !it.header } + 1, { if (s.index == null) halfStep = it; sheet = null }, { put(s, it) }, tools)
        }
    }
}

// ---------------------------------------------------------------------- petites briques

/** Une question au-dessus de ses réponses. */
@Composable
private fun Question(text: String, detail: String? = null, icon: ImageVector? = null) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 22.dp, bottom = 8.dp).semantics(mergeDescendants = true) { heading() }, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(21.dp)); Spacer(Modifier.width(7.dp)) }
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(text) }
            if (detail != null) withStyle(SpanStyle(color = c.onSurfaceVariant, fontSize = 15.sp)) { append(" $detail") }
        })
    }
}

/** Message clair quand il manque quelque chose, plutôt qu'un bouton gris sans explication. */
@Composable
private fun ErrorBox(text: String) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(16.dp)).background(c.errorContainer).padding(horizontal = 16.dp, vertical = 13.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Info, null, Modifier.size(20.dp), tint = c.error); Spacer(Modifier.width(10.dp)); Text(text, color = c.error, fontWeight = FontWeight.Medium)
    }
}

/** Une partie de la page « Vérifier », avec son bouton. */
@Composable
private fun Block(title: String, missing: String?, onEdit: () -> Unit, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
        TextButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, null, Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)); Text("Modifier") }
    }
    if (missing != null) Text(missing, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 4.dp)) else content()
}

/** Les lignes déjà écrites ; avec [onEdit], chacune se touche (crayon à droite). */
@Composable
private fun EditRows(list: List<FormLine>, ing: Boolean, onEdit: ((Int) -> Unit)?) {
    val c = MaterialTheme.colorScheme
    MenuCard(inset = if (ing) 40.dp else 58.dp) {
        var n = 0
        list.forEachIndexed { i, l ->
            val step = if (!ing && !l.header) RecipeForm.readStep(l.text) else null
            val rings = step?.let { (_, m) -> if (m > 0) listOf(m * 60) else Quantities.durations(l.text) }.orEmpty()
            Row(Modifier.fillMaxWidth().then(if (onEdit != null) Modifier.clickable(onClickLabel = "Modifier", role = Role.Button) { onEdit(i) } else Modifier).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step != null) Box(Modifier.size(28.dp).background(c.primaryContainer, CircleShape), contentAlignment = Alignment.Center) { Text("${++n}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.onPrimaryContainer) }
                else if (!l.header) Box(Modifier.size(8.dp).background(c.primary, CircleShape))
                if (!l.header) Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(step?.first ?: l.text, fontWeight = if (l.header) FontWeight.Bold else FontWeight.Normal)
                    if (rings.isNotEmpty()) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rings.forEach { d ->
                            Row(Modifier.padding(bottom = 2.dp).clip(RoundedCornerShape(12.dp)).background(c.secondaryContainer).padding(start = 7.dp, end = 10.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Timer, "Minuteur", Modifier.size(15.dp), tint = c.onSecondaryContainer); Spacer(Modifier.width(5.dp))
                                Text(Quantities.formatDuration(d), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, color = c.onSecondaryContainer)
                            }
                        }
                    }
                }
                if (onEdit != null) { Spacer(Modifier.width(10.dp)); Box(Modifier.size(34.dp).background(c.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Edit, null, Modifier.size(17.dp), tint = c.primary) } }
            }
        }
    }
}

/** Déplacer ou enlever la ligne ouverte. */
@Composable
private fun LineTools(up: Boolean, down: Boolean, onMove: (Int) -> Unit, onDelete: () -> Unit) {
    val e = MaterialTheme.colorScheme.error
    FlowRow(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { onMove(-1) }, enabled = up) { Text("↑ Monter") }
        TextButton(onClick = { onMove(1) }, enabled = down) { Text("↓ Descendre") }
        Box(Modifier.clip(RoundedCornerShape(50)).background(e.copy(alpha = .11f)).clickable(role = Role.Button, onClick = onDelete).heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
            Text("Enlever", color = e, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Le clavier s'ouvre tout seul pour une nouvelle ligne (une fois la fenêtre montée). */
@Composable
private fun rememberFirstFocus(auto: Boolean): FocusRequester {
    val r = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (auto) { delay(350); runCatching { r.requestFocus() } } }
    return r
}

// ---------------------------------------------------------------------- fenêtres

/** Ferme le clavier : la suite de la fenêtre se voit. À appeler dans le contenu de la fenêtre : dehors, ce serait le clavier de la page derrière. */
@Composable
private fun rememberHideKeys(): () -> Unit {
    val focus = LocalFocusManager.current
    val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    return { focus.clearFocus(); keys?.hide() }
}

@Composable
private fun IngredientSheet(vm: AppViewModel, line: FormLine?, left: RecipeForm.Ingredient?, onClose: (RecipeForm.Ingredient?) -> Unit, onDone: (FormLine) -> Unit, tools: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val new = line == null
    var v by remember { mutableStateOf(left ?: line?.let { RecipeForm.readIngredient(it.text) } ?: RecipeForm.Ingredient("", "", "")) }
    var picked by remember { mutableStateOf(!new) }
    var error by remember { mutableStateOf(false) }
    val first = rememberFirstFocus(new)
    val text = RecipeForm.ingredient(v.qty, v.unit, v.name)
    val ideas = remember(v.name, picked) {
        val q = T.norm(v.name)
        if (picked || q.length < 2) emptyList() else vm.recipes.vocabulary.filter { val n = T.norm(it); n.startsWith(q) && n != q }.take(5)
    }
    AlertDialog(onDismissRequest = { onClose(v.takeIf { it.name.isNotBlank() || it.qty.isNotBlank() }) }, title = { Text(if (new) "Un ingrédient" else "Changer l'ingrédient") },
        confirmButton = { Button(onClick = { if (text.isEmpty()) error = true else onDone(if (line?.text == text) line else FormLine(text)) }) { Text(if (new) "Ajouter" else "C'est bon") } },
        text = {
            Column {
                val hideKeys = rememberHideKeys()
                OutlinedTextField(v.name, { picked = false; error = false; v = v.copy(name = it) }, Modifier.fillMaxWidth().focusRequester(first), label = { Text("Quel ingrédient ?") }, placeholder = { Text("Ex. : farine") }, singleLine = true, isError = error,
                    supportingText = if (error) ({ Text("Écris le nom de l'ingrédient.") }) else null, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { hideKeys() }))
                if (ideas.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { ideas.forEach { x -> AssistChip(onClick = { picked = true; error = false; v = v.copy(name = x); hideKeys() }, label = { Text(x) }) } }
                Question("Quelle quantité ?", "(vide si tu ne sais pas)")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RoundButton(Icons.Rounded.Remove, "Moins", v.qty.isNotEmpty()) { hideKeys(); v = v.copy(qty = RecipeForm.bump(v.qty, v.unit, -1)) }
                    OutlinedTextField(v.qty, { t -> v = v.copy(qty = t.filter { it.isDigit() || it in ".,/ ½¼¾⅓⅔" }.take(7)) }, Modifier.weight(1f).semantics { contentDescription = "Quantité" }, placeholder = { Text("—") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { hideKeys() }))
                    RoundButton(Icons.Rounded.Add, "Plus", true) { hideKeys(); v = v.copy(qty = RecipeForm.bump(v.qty, v.unit, 1)) }
                }
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecipeForm.units.forEach { u ->
                        FilterChip(v.unit == u.code, { hideKeys(); v = v.copy(unit = u.code, qty = if (v.qty.isBlank() && u.code !in setOf("", "g", "kg", "ml", "cl")) "1" else v.qty) }, label = { Text(u.label) })
                    }
                }
                if (text.isNotEmpty()) Text(buildAnnotatedString { append("Ce sera écrit : "); withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(text) } }, color = c.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(c.primaryContainer).padding(horizontal = 16.dp, vertical = 13.dp))
                tools()
            }
        })
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(52.dp).clip(CircleShape).background(c.primaryContainer.copy(alpha = if (enabled) 1f else .4f)).clickable(enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(25.dp), tint = c.onPrimaryContainer.copy(alpha = if (enabled) 1f else .4f))
    }
}

@Composable
private fun StepSheet(line: FormLine?, left: HalfStep?, number: Int, onClose: (HalfStep?) -> Unit, onDone: (List<FormLine>) -> Unit, tools: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val new = line == null
    val from = remember { left ?: line?.let { l -> RecipeForm.readStep(l.text).let { HalfStep(it.first, it.second) } } ?: HalfStep("", 0) }
    // Curseur gardé en fin de phrase quand un début est proposé
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(from.text, TextRange(from.text.length))) }
    var minutes by remember { mutableIntStateOf(from.minutes) }
    var error by remember { mutableStateOf(false) }
    val first = rememberFirstFocus(new)
    val text = field.text
    val said = remember(text) { Quantities.durations(text) }
    val several = remember(text) { if (new) RecipeForm.pasted(text) else emptyList() }
    fun done() {
        if (text.isBlank()) { error = true; return }
        if (several.size > 1) onDone(several.mapIndexed { i, s -> FormLine(if (s.header || i < several.lastIndex) s.text else RecipeForm.step(s.text, minutes), s.header) })
        else RecipeForm.step(text, minutes).let { t -> onDone(listOf(if (line?.text == t) line else FormLine(t))) }
    }
    AlertDialog(onDismissRequest = { onClose(HalfStep(text, minutes).takeIf { text.isNotBlank() || minutes > 0 }) }, title = { Text("Étape $number") },
        confirmButton = { Button(onClick = { done() }) { Text(if (!new) "C'est bon" else if (several.size > 1) "Ajouter ces ${several.size} étapes" else "Ajouter cette étape") } },
        text = {
            Column {
                val hideKeys = rememberHideKeys()
                StepField(field, { field = it; error = false }, Modifier.fillMaxWidth().focusRequester(first), error)
                if (text.isBlank()) {
                    Text("Pour commencer ta phrase :", fontSize = 15.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        STARTS.forEach { s -> AssistChip(onClick = { field = androidx.compose.ui.text.input.TextFieldValue("$s ", TextRange(s.length + 1)); error = false; runCatching { first.requestFocus() } }, label = { Text("$s…") }) }
                    }
                }
                Question("Faut-il un minuteur ?", icon = Icons.Rounded.Timer)
                if (said.isNotEmpty() && minutes == 0) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surfaceContainerLowest).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp), tint = c.primary); Spacer(Modifier.width(12.dp))
                    Text("C'est déjà prêt : tu as écrit ${said.joinToString(" et ") { Quantities.formatDuration(it) }}, le minuteur sera proposé pendant la cuisine.", fontSize = 15.sp, lineHeight = 20.sp)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(minutes == 0, { hideKeys(); minutes = 0 }, label = { Text("Non") })
                        TIMES.forEach { m -> FilterChip(minutes == m, { hideKeys(); minutes = m }, label = { Text(time(m)) }) }
                    }
                    if (minutes > 0) {
                        Cell("Durée exacte", Modifier.padding(top = 8.dp)) { Stepper(time(minutes), "Moins longtemps", "Plus longtemps", minutes > 1, { minutes = RecipeForm.bumpMinutes(minutes, -1) }, { minutes = RecipeForm.bumpMinutes(minutes, 1) }) }
                        Footnote("Pendant la cuisine, un bouton lancera ce minuteur, et ça sonnera à la fin.")
                    }
                }
                tools()
            }
        })
}

/** Champ de l'étape, qui garde la place du curseur (OutlinedTextField ne prend qu'un texte). */
@Composable
private fun StepField(value: androidx.compose.ui.text.input.TextFieldValue, onChange: (androidx.compose.ui.text.input.TextFieldValue) -> Unit, modifier: Modifier, error: Boolean) {
    val c = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface)
    Column {
        Text("Que faut-il faire ?", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 6.dp))
        androidx.compose.foundation.text.BasicTextField(value, onChange, modifier.semantics { contentDescription = "Que faut-il faire ?" }, textStyle = style, cursorBrush = androidx.compose.ui.graphics.SolidColor(c.primary), minLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)) { inner ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surfaceContainerLowest).padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (value.text.isEmpty()) Text("Ex. : Couper les oignons en petits morceaux", style = style.copy(color = c.onSurfaceVariant))
                inner()
            }
        }
        if (error) Text("Écris ce qu'il faut faire.", fontSize = 13.sp, color = c.error, modifier = Modifier.padding(start = 16.dp, top = 5.dp))
    }
}

/** Titre d'une partie : « Pour la pâte ». */
@Composable
private fun PartSheet(line: FormLine?, onClose: () -> Unit, onDone: (FormLine) -> Unit, tools: @Composable () -> Unit) {
    var text by remember { mutableStateOf(line?.text ?: "") }
    val first = rememberFirstFocus(line == null)
    AlertDialog(onDismissRequest = onClose, title = { Text("Titre d'une partie") },
        confirmButton = { Button(enabled = text.isNotBlank(), onClick = { onDone(FormLine(text.trim(), true)) }) { Text(if (line == null) "Ajouter" else "C'est bon") } },
        text = {
            Column {
                OutlinedTextField(text, { text = it.take(80) }, Modifier.fillMaxWidth().focusRequester(first), label = { Text("Titre") }, placeholder = { Text("Ex. : Pour la pâte") }, singleLine = true,
                    supportingText = { Text("Ce que tu ajoutes ensuite se range en dessous.") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done))
                tools()
            }
        })
}

/** Liste déjà écrite ailleurs (message, note, page) : une ligne par ingrédient ou par étape. */
@Composable
private fun PasteSheet(ing: Boolean, onClose: () -> Unit, onDone: (List<FormLine>) -> Unit) {
    var text by remember { mutableStateOf("") }
    val list = remember(text) { RecipeForm.pasted(text) }
    AlertDialog(onDismissRequest = onClose, title = { Text("Coller une liste") },
        confirmButton = { Button(enabled = list.isNotEmpty(), onClick = { onDone(list.map { FormLine(it.text, it.header) }) }) { Text(if (list.isEmpty()) "Ajouter" else "Ajouter ${list.size} ligne${if (list.size > 1) "s" else ""}") } },
        text = {
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(if (ing) "Un ingrédient par ligne" else "Une étape par ligne") }, minLines = 6,
                placeholder = { Text(if (ing) "200 g de farine\n3 œufs\n1 pincée de sel" else "Mélanger la farine et les œufs\nCuire 30 minutes") },
                supportingText = { Text("Tu pourras ensuite changer chaque ${if (ing) "ingrédient" else "étape"}.") })
        })
}
