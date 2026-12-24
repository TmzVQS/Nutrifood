package app.nutrifood.ui

import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipePhrase
import app.nutrifood.data.RecipeSearch
import app.nutrifood.data.Text as T
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val kinds = listOf("Plat", "Dessert", "Entrée", "Soupe", "Accompagnement", "Sauce", "Pain", "Boisson")

/** Couleur et emoji d'une recette sans photo, selon son type. */
fun recipeLook(r: Recipe): Pair<Color, String> = kindLook(r.kinds.firstOrNull())

fun kindLook(kind: String?): Pair<Color, String> = when (kind) {
    "Dessert" -> Color(0xFFE8A0B4) to "🍰"
    "Plat" -> Color(0xFFE9A86A) to "🍲"
    "Entrée" -> Color(0xFF9CCB8B) to "🥗"
    "Soupe" -> Color(0xFFE7C46B) to "🥣"
    "Accompagnement" -> Color(0xFFB5C98A) to "🥔"
    "Sauce" -> Color(0xFFD98C6F) to "🫙"
    "Pain" -> Color(0xFFD7B27A) to "🥖"
    "Boisson" -> Color(0xFF8FC3E0) to "🥤"
    else -> Color(0xFFC9B8A6) to "🍽️"
}

@Composable
fun RecipeThumb(r: Recipe, size: Int) {
    val (bg, emoji) = recipeLook(r)
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(bg.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = (size / 2.4).sp)
        r.imageUrl(if (size > 80) 500 else 250)?.let { AsyncImage(it, null, Modifier.size(size.dp), contentScale = ContentScale.Crop) }
    }
}

@Composable
fun RecipesScreen(vm: AppViewModel) {
    val all by vm.recipes.all.collectAsStateWithLifecycle()
    val favorites by vm.recipes.favorites.collectAsStateWithLifecycle()
    val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
    val facts by vm.app.facts.facts.collectAsStateWithLifecycle()
    var byIngredients by rememberSaveable { mutableStateOf(false) }
    // Placard : seulement les recettes faisables avec ce qu'on a (au lieu de « qui contiennent »)
    var onlyMine by rememberSaveable { mutableStateOf(false) }
    var oneMissing by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var wanted by rememberSaveable { mutableStateOf(listOf<String>()) }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var veg by rememberSaveable { mutableStateOf(false) }
    var favOnly by rememberSaveable { mutableStateOf(false) }
    var cuisine by rememberSaveable { mutableStateOf<String?>(null) }
    var pickCuisine by remember { mutableStateOf(false) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    // Recherche par phrase : ce qu'on a compris mais retiré (croix de la puce)
    var removed by rememberSaveable { mutableStateOf(listOf<String>()) }
    val focus = LocalFocusManager.current
    val c = MaterialTheme.colorScheme

    // « Que cuisiner avec mon placard ? »
    androidx.compose.runtime.LaunchedEffect(vm.pantrySearch) {
        vm.pantrySearch?.let { byIngredients = true; onlyMine = true; wanted = it; query = ""; vm.pantrySearch = null }
    }
    // Accueil (conseils, idées, catégories) tant qu'on ne cherche rien et qu'aucun filtre n'est choisi
    val filtering = kind != null || veg || favOnly || cuisine != null
    val home = !byIngredients && query.isBlank() && !filtering && !showAll
    fun clearAll() { kind = null; veg = false; favOnly = false; cuisine = null; showAll = false; query = ""; removed = emptyList() }
    androidx.activity.compose.BackHandler(enabled = !byIngredients && (filtering || showAll || query.isNotBlank())) { clearAll(); focus.clearFocus() }

    fun addWanted(s: String) {
        val t = s.trim().trimEnd(',')
        if (t.isNotBlank() && wanted.none { T.norm(it) == T.norm(t) }) wanted = wanted + t
        query = ""
    }

    val none = remember { RecipePhrase.Result(emptyList(), emptyList(), emptyList(), emptyList(), emptyMap()) }
    // Résultats calculés hors de l'écran (1 000 recettes et plus)
    // Résultat avec la recherche qui l'a produit : pendant un nouveau calcul, pas d'ancien résultat affiché
    val hiding = profile.hideAllergenRecipes && (profile.allergies.isNotEmpty() || profile.diet != app.nutrifood.data.Diet.ALL)
    val searchKey = listOf(all?.size, byIngredients, onlyMine, oneMissing, query, wanted, kind, veg, favOnly, favorites, cuisine, removed, if (hiding) profile else null, facts != null)
    val computed by produceState<Pair<Any, Pair<List<RecipeSearch.Hit>, RecipePhrase.Result>>?>(null, all, searchKey) {
        val list = all ?: return@produceState
        val key = searchKey
        // Une phrase se lit entière : pas de calcul à chaque lettre
        if (!byIngredients && query.trim().contains(' ')) kotlinx.coroutines.delay(200)
        value = key to withContext(Dispatchers.Default) {
            val filtered = list.filter { r ->
                (kind == null || kind in r.kinds) && (!veg || (facts?.get(r.id)?.vegetarian ?: app.nutrifood.data.Dietary.fits(r, app.nutrifood.data.Diet.VEGETARIAN))) && (!favOnly || r.id in favorites) &&
                    (cuisine == null || r.origins.firstOrNull() == cuisine) &&
                    (!hiding || facts?.get(r.id)?.let { f ->
                        f.allergens.none { it in profile.allergies } && when (profile.diet) {
                            app.nutrifood.data.Diet.ALL -> true; app.nutrifood.data.Diet.VEGETARIAN -> f.vegetarian; app.nutrifood.data.Diet.VEGAN -> f.vegan
                        }
                    } != false)
            }
            val ix = vm.recipes.index(list).let { all -> val keep = filtered.map { it.id }.toHashSet(); all.filter { it.recipe.id in keep } }
            if (byIngredients && onlyMine) RecipeSearch.onlyWith(ix, wanted, if (oneMissing) 1 else 0) to none
            else if (byIngredients) RecipeSearch.byIngredients(ix, wanted) to none
            else emptyList<RecipeSearch.Hit>() to RecipePhrase.search(ix, query, vm.recipes.lexicon(list), { r -> facts?.get(r.id) ?: RecipePhrase.bareFacts(r) }, removed)
        }
    }
    val results = computed?.takeIf { it.first == searchKey }?.second
    var seenKey by rememberSaveable { mutableStateOf("") }
    val suggestions = remember(query, byIngredients) {
        if (!byIngredients || query.length < 2) emptyList()
        else {
            val q = T.norm(query)
            vm.recipes.vocabulary.filter { T.norm(it).startsWith(q) || T.norm(it).contains(" $q") }.take(8)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Recettes", fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (vm.app.community.available) IconButton(onClick = { vm.push(Screen.Account()) }) {
                Icon(Icons.Rounded.Person, if (vm.app.community.account != null) "Mon compte" else "Se connecter ou créer un compte",
                    tint = if (vm.app.community.account != null) c.primary else c.onSurfaceVariant)
            }
        }
        Segmented(listOf(false to "Par nom", true to "Avec mes ingrédients"), byIngredients,
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { byIngredients = it; query = "" }
        OutlinedTextField(
            query, { v -> if (byIngredients && v.endsWith(",")) addWanted(v) else { query = v; if (v.isBlank()) removed = emptyList() } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text(if (byIngredients) "Un ingrédient (banane, poulet…)" else "Un nom, ou « rapide et sans four »") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = ""; removed = emptyList() }) { Icon(Icons.Rounded.Close, "Effacer") }
                else if (byIngredients) {
                    val pantry = remember(vm.revision) { vm.pantry() }
                    if (pantry.isNotEmpty()) IconButton(onClick = { wanted = (wanted + pantry).distinctBy { T.norm(it) }; onlyMine = true }) {
                        Icon(Icons.Rounded.Kitchen, "Ajouter mon placard")
                    }
                }
            },
            singleLine = true, shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = if (byIngredients) ImeAction.Done else ImeAction.Search),
            keyboardActions = KeyboardActions(onDone = { addWanted(query) }, onSearch = { focus.clearFocus() }),
        )
        if (byIngredients) {
            if (suggestions.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                suggestions.forEach { s -> AssistChip(onClick = { addWanted(s) }, label = { Text(s) }, modifier = Modifier.padding(horizontal = 4.dp)) }
            }
            if (wanted.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 12.dp)) {
                wanted.forEach { w ->
                    InputChip(selected = true, onClick = { wanted = wanted - w }, label = { Text(w) },
                        trailingIcon = { Icon(Icons.Rounded.Close, "Retirer $w", Modifier.size(16.dp)) }, modifier = Modifier.padding(horizontal = 4.dp))
                }
                TextButton(onClick = { wanted = emptyList() }) { Text("Tout retirer") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                FilterChip(onlyMine, { onlyMine = !onlyMine }, label = { Text("Uniquement ce que j'ai") }, modifier = Modifier.padding(horizontal = 4.dp))
                if (onlyMine) FilterChip(oneMissing, { oneMissing = !oneMissing }, label = { Text("Il peut manquer 1 ingrédient") }, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
        if (!home) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            if (!byIngredients && (filtering || showAll)) AssistChip(onClick = { clearAll() }, label = { Text("Accueil") }, modifier = Modifier.padding(horizontal = 4.dp),
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(16.dp)) })
            FilterChip(favOnly, { favOnly = !favOnly }, label = { Text("Favoris") }, modifier = Modifier.padding(horizontal = 4.dp),
                leadingIcon = { Icon(Icons.Rounded.Favorite, null, Modifier.size(16.dp)) })
            FilterChip(cuisine != null, { if (cuisine != null) cuisine = null else pickCuisine = true },
                label = { Text(cuisine?.let { "Cuisine $it" } ?: "Cuisine du monde") }, modifier = Modifier.padding(horizontal = 4.dp),
                trailingIcon = { if (cuisine != null) Icon(Icons.Rounded.Close, "Toutes les cuisines", Modifier.size(16.dp)) })
            FilterChip(veg, { veg = !veg }, label = { Text("Végétarien") }, modifier = Modifier.padding(horizontal = 4.dp))
            kinds.forEach { k -> FilterChip(kind == k, { kind = if (kind == k) null else k }, label = { Text(k) }, modifier = Modifier.padding(horizontal = 4.dp)) }
        }
        if (pickCuisine) CuisineDialog(all.orEmpty(), { pickCuisine = false }) { cuisine = it; pickCuisine = false }
        val r = results
        when {
            home -> RecipesHome(vm, all.orEmpty(), facts, profile, favorites,
                onKind = { kind = it }, onVeg = { veg = true }, onFav = { favOnly = true }, onCuisine = { cuisine = it },
                onPickCuisine = { pickCuisine = true }, onAll = { showAll = true })
            r == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator() }
            byIngredients && wanted.isEmpty() -> Hint("Ajoute un ou plusieurs ingrédients : les recettes qui les ont tous s'affichent en premier, puis celles qui en ont une partie.")
            byIngredients && onlyMine && r.first.isEmpty() -> Hint("Aucune recette faisable seulement avec ça (sel, poivre, eau et huile comptent comme toujours disponibles)." +
                if (oneMissing) "" else " Essaie « Il peut manquer 1 ingrédient », ou ajoute d'autres aliments à ton placard.")
            byIngredients && onlyMine -> {
                val state = rememberLazyListState()
                // Retour d'une recette : on garde la position ; nouvelle recherche : en haut
                androidx.compose.runtime.LaunchedEffect(searchKey) { if (seenKey != searchKey.toString()) { state.scrollToItem(0); seenKey = searchKey.toString() } }
                val ready = r.first.filter { it.complete }; val almost = r.first.filter { !it.complete }
                LazyColumn(state = state, contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (ready.isNotEmpty()) item { Section("Faisables avec ce que tu as (${ready.size})") }
                    items(ready, key = { "r" + it.recipe.id }) { h -> RecipeRow(vm, h.recipe, favorites, "Avec " + h.matched.joinToString(", ")) }
                    if (almost.isNotEmpty()) {
                        item { Section("Il manque un ingrédient (${almost.size})") }
                        items(almost, key = { "a" + it.recipe.id }) { h -> RecipeRow(vm, h.recipe, favorites, "Il manque : " + h.missing.joinToString(", ")) }
                    }
                }
            }
            byIngredients && r.first.isEmpty() -> Hint("Aucune recette avec ces ingrédients. Essaie un nom plus simple (« poulet » plutôt que « blanc de poulet »).")
            !byIngredients && !r.second.phrase && r.second.named.isEmpty() -> Hint("Aucune recette ne correspond.")
            byIngredients -> {
                val complete = r.first.filter { it.complete }; val partial = r.first.filter { !it.complete }
                val state = rememberLazyListState()
                // Retour d'une recette : on garde la position ; nouvelle recherche : en haut
                androidx.compose.runtime.LaunchedEffect(searchKey) { if (seenKey != searchKey.toString()) { state.scrollToItem(0); seenKey = searchKey.toString() } }
                LazyColumn(state = state, contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (wanted.size > 1) item { Section(if (complete.isEmpty()) "Aucune recette avec tout" else "Avec tous tes ingrédients (${complete.size})") }
                    items(complete, key = { "c" + it.recipe.id }) { h -> RecipeRow(vm, h.recipe, favorites, null) }
                    if (partial.isNotEmpty()) {
                        item { Section("Avec une partie (${partial.size})") }
                        items(partial, key = { "p" + it.recipe.id }) { h ->
                            RecipeRow(vm, h.recipe, favorites, "Avec " + h.matched.joinToString(", ") + " · sans " + h.missing.joinToString(", "))
                        }
                    }
                }
            }
            else -> {
                val state = rememberLazyListState()
                // Retour d'une recette : on garde la position ; nouvelle recherche : en haut
                androidx.compose.runtime.LaunchedEffect(searchKey) { if (seenKey != searchKey.toString()) { state.scrollToItem(0); seenKey = searchKey.toString() } }
                LazyColumn(state = state, contentPadding = PaddingValues(bottom = 24.dp)) {
                    val p = r.second
                    if (!p.phrase) item { Text("${p.named.size} recette${if (p.named.size > 1) "s" else ""}", fontSize = 13.sp, color = c.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) }
                    else item { Understood(p, p.reduced, onRemove = { removed = removed + it }, onReset = { removed = emptyList() }) }
                    if (p.phrase && p.named.isNotEmpty()) item { Section("Avec ces mots dans le nom (${p.named.size})") }
                    items(p.named, key = { it.id }) { RecipeRow(vm, it, favorites, p.notes[it.id]) }
                    if (p.sure.isNotEmpty()) item { Section("Ce qui correspond (${p.sure.size})") }
                    items(p.sure, key = { it.id }) { RecipeRow(vm, it, favorites, p.notes[it.id]) }
                    if (p.unsure.isNotEmpty()) item {
                        Section("À vérifier (${p.unsure.size})")
                        Text("Le reste correspond, mais la recette ne précise pas tout.", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp))
                    }
                    items(p.unsure, key = { it.id }) { RecipeRow(vm, it, favorites, p.notes[it.id]) }
                    if (p.phrase && p.named.isEmpty() && p.sure.isEmpty() && p.unsure.isEmpty()) item {
                        Hint(if (p.criteria.none { it.applied }) "Plus rien à chercher : remets ce que tu as retiré, ou écris autre chose." else "Aucune recette ne réunit tout ça. Retire une des demandes ci-dessus.")
                    }
                }
            }
        }
    }
}

/** Ce que la recherche a compris de la phrase : chaque demande se retire d'une croix ; ce qui n'est pas pris en compte est dit. */
@Composable
private fun Understood(p: RecipePhrase.Result, changed: Boolean, onRemove: (String) -> Unit, onReset: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val (used, lost) = p.criteria.partition { it.applied }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        if (used.isNotEmpty()) Text("Compris (touche pour retirer) :", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            used.forEach { k ->
                InputChip(selected = true, onClick = { onRemove(k.id) }, label = { Text(k.label) }, trailingIcon = { Icon(Icons.Rounded.Close, "Retirer ${k.label}", Modifier.size(16.dp)) })
            }
            if (changed) TextButton(onClick = onReset) { Text("Tout remettre") }
        }
        if (lost.isNotEmpty()) Text("Pas pris en compte : " + lost.joinToString(", ") { it.label }, fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
        RecipePhrase.warnings(p.criteria).forEach { w ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(c.errorContainer).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("⚠️", modifier = Modifier.padding(end = 10.dp)); Text(w, fontSize = 13.sp, color = c.onErrorContainer)
            }
        }
    }
}

/** Choix d'une cuisine du monde (avec le nombre de recettes de chacune). */
@Composable
private fun CuisineDialog(all: List<Recipe>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val counts = remember(all) { all.mapNotNull { it.origins.firstOrNull() }.groupingBy { it }.eachCount().entries.sortedBy { T.norm(it.key) } }
    var filter by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(onDismissRequest = onDismiss, title = { Text("Cuisine du monde") },
        text = {
            Column {
                OutlinedTextField(filter, { filter = it }, placeholder = { Text("Chercher (indienne, japonaise…)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.height(380.dp)) {
                    items(counts.filter { filter.isBlank() || T.norm(it.key).contains(T.norm(filter)) }, key = { it.key }) { (k, n) ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(k) }.padding(vertical = 10.dp)) {
                            Text(k.replaceFirstChar { it.uppercase() }, modifier = Modifier.weight(1f))
                            Text("$n", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

@Composable
fun Section(t: String) = Text(t, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp))

@Composable
fun Hint(t: String) = Text(t, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))

@Composable
private fun RecipeRow(vm: AppViewModel, r: Recipe, favorites: Set<String>, note: String?) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable { vm.push(Screen.RecipeView(r.id)) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RecipeThumb(r, 56)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(r.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            r.altTitle?.let { Text("≈ $it", fontSize = 13.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text(note ?: listOfNotNull(r.kinds.firstOrNull(), r.origins.firstOrNull()?.replaceFirstChar { it.uppercase() },
                "${r.ingredients.size} ingrédients", if (r.own) "ma recette" else null).joinToString(" · "),
                fontSize = 13.sp, color = if (note != null) c.primary else c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        // Les ingrédients de la recette (pour le nombre de parts prévu) partent dans la liste de courses
        IconButton(onClick = { vm.addToShopping(r, r.lines.filter { !it.header }.map { it.text }, 1.0) }) {
            Icon(Icons.Rounded.AddShoppingCart, "Ajouter les ingrédients aux courses", tint = c.onSurfaceVariant)
        }
        IconButton(onClick = { vm.recipes.toggleFavorite(r.id) }) {
            if (r.id in favorites) Icon(Icons.Rounded.Favorite, "Retirer des favoris", tint = c.primary)
            else Icon(Icons.Rounded.FavoriteBorder, "Ajouter aux favoris", tint = c.onSurfaceVariant)
        }
    }
}

/** Accueil des recettes : mon objectif, idées pour aujourd'hui, puis des catégories à parcourir. */
@Composable
private fun RecipesHome(
    vm: AppViewModel, all: List<Recipe>, facts: Map<String, app.nutrifood.data.RecipeFacts>?, profile: app.nutrifood.data.Profile, favorites: Set<String>,
    onKind: (String) -> Unit, onVeg: () -> Unit, onFav: () -> Unit, onCuisine: (String) -> Unit, onPickCuisine: () -> Unit, onAll: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val goals by vm.app.goals.values.collectAsStateWithLifecycle()
    val today by produceState(app.nutrifood.data.Nutrients(), vm.revision) {
        value = withContext(Dispatchers.IO) { vm.db.entries(java.time.LocalDate.now()).fold(app.nutrifood.data.Nutrients()) { a, e -> a + e.values } }
    }
    val kcalLeft = goals.kcal - (today.kcal ?: 0.0)
    val protLeft = goals.proteins - (today.proteins ?: 0.0)
    val ideas by produceState<List<Recipe>?>(null, all, facts, profile, vm.openedOn, kcalLeft.toInt() / 50, protLeft.toInt() / 10) {
        val f = facts ?: return@produceState
        value = withContext(Dispatchers.Default) { app.nutrifood.data.Advice.recipes(all, f, profile, kcalLeft, protLeft, vm.openedOn, vm.ideasSeed, limit = 12).map { it.first } }
    }
    val cuisines = remember(all) {
        all.mapNotNull { it.origins.firstOrNull() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(12).map { it.key }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        // Tout ce qui touche à la cuisine, au même endroit
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Shortcut(Icons.Rounded.CalendarMonth, Nutri.violet(), "Ma semaine") { vm.push(Screen.Week) }
                Shortcut(Icons.AutoMirrored.Rounded.MenuBook, Nutri.berry(), "Mes recettes") { vm.push(Screen.MyRecipes) }
                Shortcut(Icons.Rounded.Kitchen, c.primary, "Mon placard") { vm.push(Screen.Pantry) }
                if (vm.app.community.available) Shortcut(Icons.Rounded.Groups, Nutri.teal(), "Communauté") { vm.openCommunity() }
            }
        }
        // Mon objectif : où j'en suis aujourd'hui
        item {
            NutriCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = c.primaryContainer,
                onClick = { vm.push(if (profile.complete) Screen.Advice else Screen.Profile) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Flag, c.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (profile.complete) "Objectif : ${profile.goal.label.lowercase()}" else "Règle ton objectif",
                            fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = c.onPrimaryContainer)
                        Text(if (!profile.complete) "Poids, taille, objectif, allergies : pour des idées et des conseils adaptés"
                            else "Aujourd'hui : " + (if (kcalLeft >= 0) "encore ${kcalLeft.toInt()} kcal" else "${(-kcalLeft).toInt()} kcal de plus") +
                                (if (protLeft > 0) " et ${protLeft.toInt()} g de protéines" else ", protéines atteintes"),
                            fontSize = 13.sp, color = c.onPrimaryContainer)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.onPrimaryContainer)
                }
            }
        }
        // Idées pour aujourd'hui
        item {
            Section(if (profile.goal == app.nutrifood.data.Goal.MAINTAIN) "Idées pour aujourd'hui" else "Idées pour ${profile.goal.label.replaceFirstChar { it.lowercase() }}")
            val list = ideas
            if (!list.isNullOrEmpty()) Text("De nouvelles idées chaque jour, choisies pour toi.", fontSize = 13.sp, color = c.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp))
            when {
                list == null -> Text("Calcul des valeurs des recettes…", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                list.isEmpty() -> Text("Pas d'idée qui tienne dans ce qu'il reste aujourd'hui.", fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                else -> androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(list, key = { it.id }) { r -> RecipeCard(vm, r, facts?.get(r.id)?.kcal) }
                }
            }
        }
        // Parcourir
        item {
            Section("Parcourir")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (favorites.isNotEmpty()) BrowseTile("❤️", "Favoris (${favorites.size})", onFav)
                BrowseTile("🥕", "Végétarien", onVeg)
                kinds.forEach { k ->
                    BrowseTile(kindLook(k).second, k) { onKind(k) }
                }
            }
        }
        item {
            Section("Cuisines du monde")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cuisines.forEach { k -> AssistChip(onClick = { onCuisine(k) }, label = { Text(k.replaceFirstChar { it.uppercase() }) }) }
                AssistChip(onClick = onPickCuisine, label = { Text("Toutes les cuisines…") }, leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(16.dp)) })
            }
        }
        item {
            TextButton(onClick = onAll, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { Text("Voir toutes les recettes (${all.size})") }
        }
    }
}

/** Raccourci de l'accueil : pastille et libellé dans une petite carte, à parts égales. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.Shortcut(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, label: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.weight(1f).padding(horizontal = 4.dp).clip(shape).background(c.surfaceContainerLowest).border(1.dp, c.outlineVariant, shape)
        .clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconBadge(icon, tint, 40.dp)
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.text.BasicText(label, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(color = c.onSurface, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp))
    }
}

@Composable
private fun BrowseTile(emoji: String, label: String, onClick: () -> Unit) {
    Row(Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerLowest)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50)).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 16.sp); Spacer(Modifier.width(8.dp)); Text(label, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun RecipeCard(vm: AppViewModel, r: Recipe, kcal: Double?) {
    val (bg, emoji) = recipeLook(r)
    Column(Modifier.width(150.dp).clip(RoundedCornerShape(14.dp)).clickable { vm.push(Screen.RecipeView(r.id)) }) {
        Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(18.dp)).background(bg.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 40.sp)
            r.imageUrl(500)?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Text(r.altTitle ?: r.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        kcal?.let { Box(Modifier.padding(top = 4.dp)) { Tag("≈ ${it.toInt()} kcal / part", MaterialTheme.colorScheme.primary) } }
    }
}
