package app.nutrifood.ui

import kotlin.math.roundToInt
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import app.nutrifood.data.Cuisine
import app.nutrifood.data.Cuisines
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
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * .22f).dp)).background(bg.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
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
    val listState = rememberLazyListState()
    fun clearAll() { kind = null; veg = false; favOnly = false; cuisine = null; showAll = false; query = ""; removed = emptyList() }
    androidx.activity.compose.BackHandler(enabled = !byIngredients && (filtering || showAll || query.isNotBlank())) { clearAll(); focus.clearFocus() }
    // Onglet retouché : retour à l'accueil des recettes
    val again = remember { vm.tabAgain }
    androidx.compose.runtime.LaunchedEffect(vm.tabAgain) { if (vm.tabAgain != again) { clearAll(); byIngredients = false; focus.clearFocus(); listState.animateScrollToItem(0) } }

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

    // Retour d'une recette : on garde la position ; nouvelle recherche : en haut
    androidx.compose.runtime.LaunchedEffect(searchKey, home) {
        val k = if (home) "accueil" else searchKey.toString()
        if (seenKey.isNotEmpty() && seenKey != k) listState.scrollToItem(0)
        seenKey = k
    }
    val homeData = homeData(vm, all.orEmpty(), facts, profile)
    if (pickCuisine) CuisineDialog(all.orEmpty(), { pickCuisine = false }) { cuisine = it; pickCuisine = false }
    TitledList("Recettes", state = listState) {
        item(key = "tete") {
            ScreenTitle("Recettes")
            OutlinedTextField(
                query, { v -> if (byIngredients && v.endsWith(",")) addWanted(v) else { query = v; if (v.isBlank()) removed = emptyList() } },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text(if (byIngredients) "Un ingrédient (banane, poulet…)" else "Un nom, ou « rapide et sans four »", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) SoftClose("Effacer") { query = ""; removed = emptyList() }
                    else if (byIngredients) {
                        val pantry = remember(vm.revision) { vm.pantry() }
                        if (pantry.isNotEmpty()) IconButton(onClick = { wanted = (wanted + pantry).distinctBy { T.norm(it) }; onlyMine = true }) {
                            Icon(Icons.Rounded.Kitchen, "Ajouter mon placard", tint = c.primary)
                        }
                    }
                },
                singleLine = true, shape = SearchShape,
                keyboardOptions = KeyboardOptions(imeAction = if (byIngredients) ImeAction.Done else ImeAction.Search),
                keyboardActions = KeyboardActions(onDone = { addWanted(query) }, onSearch = { focus.clearFocus() }),
            )
            Segmented(listOf(false to "Par nom", true to "Avec mes ingrédients"), byIngredients,
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { byIngredients = it; query = "" }
            if (byIngredients) {
                if (suggestions.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    suggestions.forEach { s -> AssistChip(onClick = { addWanted(s) }, label = { Text(s) }) }
                }
                if (wanted.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    wanted.forEach { w ->
                        InputChip(selected = true, onClick = { wanted = wanted - w }, label = { Text(w) }, trailingIcon = { Icon(Icons.Rounded.Close, "Retirer $w", Modifier.size(16.dp)) })
                    }
                    TextButton(onClick = { wanted = emptyList() }, modifier = Modifier.padding(vertical = 3.dp)) { Text("Tout retirer") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(onlyMine, { onlyMine = !onlyMine }, label = { Text("Uniquement ce que j'ai") })
                    if (onlyMine) FilterChip(oneMissing, { oneMissing = !oneMissing }, label = { Text("Il peut manquer 1 ingrédient") })
                }
            }
            if (!home) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!byIngredients && (filtering || showAll)) AssistChip(onClick = { clearAll() }, label = { Text("Recettes") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, Modifier.size(18.dp)) })
                FilterChip(favOnly, { favOnly = !favOnly }, label = { Text("Favoris") }, leadingIcon = { Icon(Icons.Rounded.Favorite, null, Modifier.size(16.dp)) })
                FilterChip(cuisine != null, { if (cuisine != null) cuisine = null else pickCuisine = true },
                    label = { Text(cuisine?.let { "Cuisine $it" } ?: "Cuisine du monde") },
                    trailingIcon = if (cuisine != null) ({ Icon(Icons.Rounded.Close, "Toutes les cuisines", Modifier.size(16.dp)) }) else null)
                FilterChip(veg, { veg = !veg }, label = { Text("Végétarien") })
                kinds.forEach { k -> FilterChip(kind == k, { kind = if (kind == k) null else k }, label = { Text(k) }) }
            }
        }
        val r = results
        when {
            home -> recipesHome(vm, homeData, all.orEmpty(), facts, profile, favorites,
                onKind = { kind = it }, onVeg = { veg = true }, onFav = { favOnly = true }, onCuisine = { cuisine = it },
                onPickCuisine = { pickCuisine = true }, onAll = { showAll = true })
            r == null -> item(key = "attente") { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator() } }
            byIngredients && wanted.isEmpty() -> item { Hint("Ajoute un ou plusieurs ingrédients : les recettes qui les ont tous s'affichent en premier, puis celles qui en ont une partie.") }
            byIngredients && onlyMine && r.first.isEmpty() -> item { Hint("Aucune recette faisable seulement avec ça (sel, poivre, eau et huile comptent comme toujours disponibles)." +
                if (oneMissing) "" else " Essaie « Il peut manquer 1 ingrédient », ou ajoute d'autres aliments à ton placard.") }
            byIngredients && onlyMine -> {
                val ready = r.first.filter { it.complete }; val almost = r.first.filter { !it.complete }
                if (ready.isNotEmpty()) item { Section("Faisables avec ce que tu as (${ready.size})") }
                rows(vm, "r", ready.map { it.recipe to "Avec " + it.matched.joinToString(", ") }, favorites)
                if (almost.isNotEmpty()) item { Section("Il manque un ingrédient (${almost.size})") }
                rows(vm, "a", almost.map { it.recipe to "Il manque : " + it.missing.joinToString(", ") }, favorites)
            }
            byIngredients && r.first.isEmpty() -> item { Hint("Aucune recette avec ces ingrédients. Essaie un nom plus simple (« poulet » plutôt que « blanc de poulet »).") }
            !byIngredients && !r.second.phrase && r.second.named.isEmpty() -> item { Hint("Aucune recette ne correspond.") }
            byIngredients -> {
                val complete = r.first.filter { it.complete }; val partial = r.first.filter { !it.complete }
                item { if (wanted.size > 1) Section(if (complete.isEmpty()) "Aucune recette avec tout" else "Avec tous tes ingrédients (${complete.size})") else Spacer(Modifier.height(10.dp)) }
                rows(vm, "c", complete.map { it.recipe to null }, favorites)
                if (partial.isNotEmpty()) item { Section("Avec une partie (${partial.size})") }
                rows(vm, "p", partial.map { it.recipe to "Avec " + it.matched.joinToString(", ") + " · sans " + it.missing.joinToString(", ") }, favorites)
            }
            else -> {
                val p = r.second
                if (!p.phrase) item { Text("${p.named.size} recette${if (p.named.size > 1) "s" else ""}", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp)) }
                else item { Understood(p, p.reduced, onRemove = { removed = removed + it }, onReset = { removed = emptyList() }) }
                if (p.phrase && p.named.isNotEmpty()) item { Section("Avec ces mots dans le nom (${p.named.size})") }
                rows(vm, "n", p.named.map { it to p.notes[it.id] }, favorites)
                if (p.sure.isNotEmpty()) item { Section("Ce qui correspond (${p.sure.size})") }
                rows(vm, "s", p.sure.map { it to p.notes[it.id] }, favorites)
                if (p.unsure.isNotEmpty()) item {
                    Section("À vérifier (${p.unsure.size})")
                    Text("Le reste correspond, mais la recette ne précise pas tout.", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp))
                }
                rows(vm, "u", p.unsure.map { it to p.notes[it.id] }, favorites)
                if (p.phrase && p.named.isEmpty() && p.sure.isEmpty() && p.unsure.isEmpty()) item {
                    Hint(if (p.criteria.none { it.applied }) "Plus rien à chercher : remets ce que tu as retiré, ou écris autre chose." else "Aucune recette ne réunit tout ça. Retire une des demandes ci-dessus.")
                }
            }
        }
    }
}

/** Des recettes l'une sous l'autre, dans une carte. */
private fun LazyListScope.rows(vm: AppViewModel, key: String, list: List<Pair<Recipe, String?>>, favorites: Set<String>) =
    itemsIndexed(list, key = { _, x -> key + x.first.id }) { i, (r, note) -> RecipeRow(vm, r, favorites, note, i == 0, i == list.lastIndex) }

/** Ce que la recherche a compris de la phrase : chaque demande se retire d'une croix ; ce qui n'est pas pris en compte est dit. */
@Composable
private fun Understood(p: RecipePhrase.Result, changed: Boolean, onRemove: (String) -> Unit, onReset: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val (used, lost) = p.criteria.partition { it.applied }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        if (used.isNotEmpty()) Text("Compris (touche pour retirer) :", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
        FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            used.forEach { k ->
                InputChip(selected = true, onClick = { onRemove(k.id) }, label = { Text(k.label) }, trailingIcon = { Icon(Icons.Rounded.Close, "Retirer ${k.label}", Modifier.size(16.dp)) })
            }
            if (changed) TextButton(onClick = onReset) { Text("Tout remettre") }
        }
        if (lost.isNotEmpty()) Text("Pas pris en compte : " + lost.joinToString(", ") { it.label }, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
        RecipePhrase.warnings(p.criteria).forEach { w ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(c.errorContainer).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("⚠️", modifier = Modifier.padding(end = 10.dp)); Text(w, fontSize = 13.sp, lineHeight = 17.sp, color = c.onErrorContainer)
            }
        }
    }
}

/** Choix d'une cuisine du monde (avec le nombre de recettes de chacune). */
@Composable
private fun CuisineDialog(all: List<Recipe>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val counts = remember(all) { Cuisines.counts(all).map { (k, n) -> Cuisines.of(k) to n }.sortedWith(compareBy({ it.first.iso == null }, { T.norm(it.first.place) })) }
    var filter by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Toutes les cuisines") },
        text = {
            Column {
                OutlinedTextField(filter, { filter = it }, placeholder = { Text("Chercher un pays (Inde, Japon…)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = SearchShape,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) })
                Spacer(Modifier.height(12.dp))
                val shown = counts.filter { filter.isBlank() || T.norm(it.first.place).contains(T.norm(filter)) || T.norm(it.first.name).contains(T.norm(filter)) }
                val countries = shown.count { it.first.iso != null }
                // Hauteur fixe : la fenêtre ne saute pas pendant qu'on tape
                LazyColumn(Modifier.height(420.dp).clip(RoundedCornerShape(22.dp))) {
                    if (shown.isEmpty()) item { Hint("Aucune cuisine à ce nom.") }
                    itemsIndexed(shown, key = { _, x -> x.first.name }) { i, (k, n) ->
                        Column {
                            if (i == countries) SectionLabel("Régions et traditions")
                            GroupRow(i == 0 || i == countries, i == shown.lastIndex || i == countries - 1, inset = 68.dp, side = 0.dp, onClick = { onPick(k.name) }) {
                                Box(Modifier.width(38.dp), contentAlignment = Alignment.Center) {
                                    if (k.iso != null) Flag(k.iso, 38.dp, edge = MaterialTheme.colorScheme.onSurface.copy(alpha = .14f))
                                    else Text("🌍", fontSize = 24.sp, lineHeight = 28.sp, modifier = Modifier.clearAndSetSemantics {})
                                }
                                Spacer(Modifier.width(14.dp))
                                Text(k.place, modifier = Modifier.weight(1f))
                                Text(if (n > 1) "$n recettes" else "1 recette", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        })
}

@Composable
fun Section(t: String) = SectionLabel(t)

@Composable
fun Hint(t: String) = Text(t, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp))

@Composable
private fun RecipeRow(vm: AppViewModel, r: Recipe, favorites: Set<String>, note: String?, first: Boolean, last: Boolean) {
    val c = MaterialTheme.colorScheme
    val fav = r.id in favorites
    GroupRow(first, last, inset = 86.dp, onClick = { vm.push(Screen.RecipeView(r.id)) }, padding = PaddingValues(start = 16.dp, end = 4.dp, top = 9.dp, bottom = 9.dp)) {
        RecipeThumb(r, 56)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(r.title, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            r.altTitle?.let { Text("≈ $it", fontSize = 13.sp, lineHeight = 17.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text(note ?: listOfNotNull(r.kinds.firstOrNull(), r.origins.firstOrNull()?.replaceFirstChar { it.uppercase() },
                "${r.ingredients.size} ingrédients", if (r.own) "ma recette" else null).joinToString(" · "),
                fontSize = 13.sp, lineHeight = 17.sp, color = if (note != null) c.primary else c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (fav) Icon(Icons.Rounded.Favorite, "Favori", Modifier.padding(start = 6.dp).size(15.dp), tint = c.tertiary)
        MoreMenu(listOf(
            MenuItem(if (fav) "Retirer des favoris" else "Ajouter aux favoris", if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder) { vm.recipes.toggleFavorite(r.id) },
            // Les ingrédients de la recette (pour le nombre de parts prévu) partent dans la liste de courses
            MenuItem("Ajouter aux courses", Icons.Outlined.ShoppingCart) { vm.addToShopping(r, r.lines.filter { !it.header }.map { it.text }, 1.0) },
        ), "Actions pour ${r.title}", tint = c.onSurfaceVariant)
    }
}

/** Ce que l'accueil des recettes calcule : ce qui reste à manger aujourd'hui, les idées, quelques pays au hasard. */
private class HomeData(val kcalLeft: Double, val ideas: List<Recipe>?, val cuisines: List<Cuisine>, val cuisineCount: Int)

@Composable
private fun homeData(vm: AppViewModel, all: List<Recipe>, facts: Map<String, app.nutrifood.data.RecipeFacts>?, profile: app.nutrifood.data.Profile): HomeData {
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
    val counts = remember(all) { Cuisines.counts(all) }
    // 6 tuiles, et 3 autres drapeaux pour « Toutes les cuisines »
    val cuisines = remember(counts, vm.openedOn) { Cuisines.pick(counts, vm.cuisineSeed + vm.openedOn.toEpochDay(), 9) }
    return HomeData(kcalLeft, ideas, cuisines, counts.size)
}

/** Accueil des recettes : ma cuisine, les idées du jour, puis des catégories à parcourir. */
private fun LazyListScope.recipesHome(
    vm: AppViewModel, data: HomeData, all: List<Recipe>, facts: Map<String, app.nutrifood.data.RecipeFacts>?, profile: app.nutrifood.data.Profile, favorites: Set<String>,
    onKind: (String) -> Unit, onVeg: () -> Unit, onFav: () -> Unit, onCuisine: (String) -> Unit, onPickCuisine: () -> Unit, onAll: () -> Unit,
) {
    // Tout ce qui touche à ma cuisine, au même endroit
    item(key = "bibliotheque") { Library(vm, all, favorites.size, onFav) }
    item(key = "idees") {
        val list = data.ideas
        SectionLabel(if (profile.goal == app.nutrifood.data.Goal.MAINTAIN) "Idées du jour" else "Idées pour ${profile.goal.label.replaceFirstChar { it.lowercase() }}", Modifier.padding(top = 8.dp).padding(bottom = 0.dp))
        Text(when {
            list == null -> "Calcul des valeurs des recettes…"
            list.isEmpty() -> "Pas d'idée qui tienne dans ce qu'il reste aujourd'hui."
            profile.complete && data.kcalLeft >= 0 -> "Choisies pour les ${data.kcalLeft.toInt()} kcal qu'il te reste"
            else -> "Renouvelées chaque jour"
        }, fontSize = 15.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, end = 20.dp).offset(y = (-6).dp))
        if (!list.isNullOrEmpty()) {
            val row = rememberLazyListState()
            LazyRow(Modifier.padding(top = 6.dp), row, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
                flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(row, androidx.compose.foundation.gestures.snapping.SnapPosition.Start)) {
                itemsIndexed(list, key = { _, r -> r.id }) { i, r -> RecipeCard(vm, r, facts?.get(r.id)?.kcal, i == 0) }
            }
        }
    }
    if (!profile.complete) item(key = "objectif") {
        MenuCard(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            MenuRow(Icons.Outlined.Flag, MaterialTheme.colorScheme.primary, "Règle ton objectif", "Poids, taille, allergies : pour des idées et des conseils adaptés") { vm.push(Screen.Profile) }
        }
    }
    item(key = "parcourir") {
        SectionLabel("Parcourir")
        val tiles = listOf(Triple("Végétarien", "🥕", onVeg)) + kinds.map { k -> Triple(k, kindLook(k).second) { onKind(k) } }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(horizontal = 16.dp)) {
            val n = (maxWidth / 158.dp).toInt().coerceIn(2, 4)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                tiles.chunked(n).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        line.forEach { (l, e, go) -> BrowseTile(e, l, tones.getValue(l), Modifier.weight(1f), go) }
                        repeat(n - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    item(key = "cuisines") {
        SectionLabel("Cuisines du monde")
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(horizontal = 16.dp)) {
            // 6 pays + une tuile double = 8 cases : 2 ou 4 colonnes, jamais 3 (il resterait un trou)
            val n = if (maxWidth / 158.dp >= 4f) 4 else 2
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val lines = data.cuisines.take(6).chunked(n)
                lines.forEachIndexed { i, line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        line.forEach { k -> CountryTile(k, Modifier.weight(1f)) { onCuisine(k.name) } }
                        if (i == lines.lastIndex && line.size == n - 2) AllCuisinesTile(data, Modifier.weight(2f), onPickCuisine)
                        else repeat(n - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (lines.isEmpty() || lines.last().size != n - 2) AllCuisinesTile(data, Modifier.fillMaxWidth(), onPickCuisine)
            }
        }
    }
    item(key = "toutes") {
        MenuCard(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) {
            MenuRow(Icons.AutoMirrored.Outlined.MenuBook, Gray, "Toutes les recettes", "%,d recettes".format(java.util.Locale.FRENCH, all.size)) { onAll() }
        }
    }
}

/** Ma cuisine : favoris, mes recettes, semaine, placard, communauté, avec leur nombre. */
@Composable
private fun Library(vm: AppViewModel, all: List<Recipe>, favorites: Int, onFav: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val today = java.time.LocalDate.now()
    val week = remember(vm.revision) { vm.db.plan(today, today.plusDays(6)).size }
    val pantry = remember(vm.revision) { vm.pantry().size }
    val own = remember(all) { all.count { it.own } }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LibraryTile(Icons.Rounded.FavoriteBorder, Nutri.berry(), "Favoris", favorites, Modifier.weight(1f), onFav)
            LibraryTile(Icons.AutoMirrored.Outlined.MenuBook, c.secondary, "Mes recettes", own, Modifier.weight(1f)) { vm.push(Screen.MyRecipes) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LibraryTile(Icons.Outlined.CalendarMonth, Nutri.proteins(), "Ma semaine", week, Modifier.weight(1f)) { vm.push(Screen.Week) }
            LibraryTile(Icons.Outlined.Kitchen, Nutri.teal(), "Mon placard", pantry, Modifier.weight(1f)) { vm.push(Screen.Pantry) }
        }
        if (vm.app.community.available) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surfaceContainerLowest).clickable(role = Role.Button) { vm.openCommunity() }
            .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Outlined.Groups, Nutri.violet()); Spacer(Modifier.width(12.dp))
            Text("Communauté", fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = c.onSurfaceVariant, modifier = Modifier.weight(1f)); Chevron()
        }
    }
}

@Composable
private fun LibraryTile(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, label: String, n: Int, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(modifier.press(src).clip(RoundedCornerShape(22.dp)).background(c.surfaceContainerLowest).clickable(src, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick)
        .padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { IconBadge(icon, tint); Spacer(Modifier.weight(1f)); Text("$n", fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        OneLine(label, androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.SemiBold, color = c.onSurfaceVariant), 16.sp)
    }
}

/** Couleurs des tuiles « Parcourir », assez foncées pour un texte blanc. */
private val tones = mapOf("Végétarien" to Color(0xFF1F7F3B), "Plat" to Color(0xFFC2540F), "Dessert" to Color(0xFFD6336C), "Entrée" to Color(0xFF3F8F3A), "Soupe" to Color(0xFF9A6412),
    "Accompagnement" to Color(0xFF58761B), "Sauce" to Color(0xFFC0392B), "Pain" to Color(0xFF8D6239), "Boisson" to Color(0xFF1B75AB))
private val Gray = Color(0xFF7C7C82)

@Composable
private fun BrowseTile(emoji: String, label: String, tone: Color, modifier: Modifier, onClick: () -> Unit) {
    ToneTile(tone, modifier, onClick) {
        // Taille fixe : l'émoji décore, il ne doit pas grossir avec le texte
        Text(emoji, fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toSp() }, lineHeight = with(androidx.compose.ui.platform.LocalDensity.current) { 66.dp.toSp() },
            modifier = Modifier.align(Alignment.BottomEnd).offset(6.dp, 12.dp).rotate(-12f).clearAndSetSemantics {})
        Box(Modifier.padding(14.dp)) { OneLine(label, androidx.compose.ui.text.TextStyle(color = Color.White, fontWeight = FontWeight.Bold)) }
    }
}

/** Fond commun des tuiles colorées. */
@Composable
private fun ToneTile(tone: Color, modifier: Modifier, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(modifier.press(src).height(96.dp).clip(RoundedCornerShape(20.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.lerp(tone, Color.White, .12f), tone)))
        .clickable(src, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick), content = content)
}

private val FlagEdge = Color.White.copy(alpha = .85f)

/** Un pays : la même tuile que « Parcourir », avec son drapeau. */
@Composable
private fun CountryTile(k: Cuisine, modifier: Modifier, onClick: () -> Unit) = ToneTile(Color(k.tone), modifier, onClick) {
    k.iso?.let { Flag(it, 74.dp, Modifier.align(Alignment.BottomEnd).offset(10.dp, 8.dp).rotate(-12f), FlagEdge) }
    Box(Modifier.padding(14.dp)) { OneLine(k.place, androidx.compose.ui.text.TextStyle(color = Color.White, fontWeight = FontWeight.Bold)) }
}

/** La liste complète : deux cases, avec trois autres drapeaux en éventail. */
@Composable
private fun AllCuisinesTile(data: HomeData, modifier: Modifier, onClick: () -> Unit) = ToneTile(Color(0xFF3B4757), modifier, onClick) {
    data.cuisines.drop(6).forEachIndexed { i, k ->
        k.iso?.let { Flag(it, 74.dp, Modifier.align(Alignment.BottomEnd).offset((-8 - 40 * (2 - i)).dp, (if (i == 1) 2 else 8).dp).rotate(-14f + 14f * i), FlagEdge) }
    }
    Column(Modifier.padding(14.dp).fillMaxWidth(.56f)) {
        OneLine("Toutes les cuisines", androidx.compose.ui.text.TextStyle(color = Color.White, fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(2.dp))
        OneLine("${data.cuisineCount} cuisines du monde", androidx.compose.ui.text.TextStyle(color = Color.White.copy(.88f)), max = 13.sp)
    }
}

/** Grande photo avec le nom écrit dessus ; la première est « la recette du jour ». */
@Composable
private fun RecipeCard(vm: AppViewModel, r: Recipe, kcal: Double?, big: Boolean) {
    val (bg, emoji) = recipeLook(r)
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(Modifier.press(src).width(if (big) 300.dp else 210.dp).height(270.dp).clip(RoundedCornerShape(24.dp)).background(bg)
        .clickable(src, androidx.compose.foundation.LocalIndication.current, role = Role.Button) { vm.push(Screen.RecipeView(r.id)) }) {
        Text(emoji, fontSize = 64.sp, modifier = Modifier.align(Alignment.Center).clearAndSetSemantics {})
        r.imageUrl(if (big) 960 else 500)?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(.62f), Color.Black.copy(.78f))))
            .padding(start = 16.dp, end = 16.dp, top = 44.dp, bottom = 14.dp)) {
            if (big) Text("RECETTE DU JOUR", fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(.88f))
            Text(r.altTitle ?: r.title, fontSize = if (big) 21.sp else 17.sp, lineHeight = if (big) 25.sp else 21.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(r.kinds.firstOrNull(), kcal?.let { "${it.roundToInt()} kcal par part" }).joinToString(" · "), fontSize = 13.sp, lineHeight = 17.sp, color = Color.White.copy(.88f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
