package app.nutrifood.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nutrifood.data.Recipe
import app.nutrifood.net.Community
import app.nutrifood.update.friendly
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val STAR = Color(0xFFE8A93A)
private fun fr1(d: Double) = String.format(Locale.FRENCH, "%.1f", d)

/** Recettes partagées par les autres utilisateurs : parcourir, chercher, ouvrir, et partager les siennes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(vm: AppViewModel) {
    val c = vm.app.community
    val account = c.account
    val list = vm.shared
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val col = MaterialTheme.colorScheme
    val key = "${list.query}|${list.sort}|${account?.id}"
    suspend fun load(reset: Boolean) {
        busy = true; error = null
        try {
            val more = c.list(list.query, list.sort, if (reset) 0 else list.items.size)
            if (reset) list.items.clear()
            list.items.addAll(more.filter { m -> list.items.none { it.id == m.id } }); list.end = more.size < 30; list.loaded = key
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = friendly(e) }
        busy = false
    }
    // Déjà chargée (retour d'une recette) : la liste reste où elle était
    LaunchedEffect(key) { if (list.loaded != key) { delay(if (list.query.isBlank()) 0 else 400); load(true) } }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Communauté") },
            navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = { IconButton(onClick = { vm.push(Screen.Account()) }) { Icon(Icons.Rounded.Person, "Mon compte", tint = if (account != null) col.primary else col.onSurfaceVariant) } })
        OutlinedTextField(list.query, { list.query = it }, placeholder = { Text("Titre, ingrédient, cuisine…") }, singleLine = true, shape = RoundedCornerShape(28.dp),
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (list.query.isNotEmpty()) IconButton(onClick = { list.query = "" }) { Icon(Icons.Rounded.Close, "Effacer") } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Community.Sort.entries.filter { it != Community.Sort.MINE || account != null }.forEach { s ->
                FilterChip(list.sort == s, { list.sort = s }, label = { Text(s.label) })
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            error?.let { e ->
                item {
                    NutriCard(color = col.surfaceContainer) {
                        Text(e, color = col.onSurfaceVariant)
                        TextButton(onClick = { scope.launch { load(true) } }, modifier = Modifier.padding(top = 8.dp)) { Text("Réessayer") }
                    }
                }
            }
            if (!busy && error == null && list.loaded == key && list.items.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🍲", fontSize = 44.sp)
                    Text(when { list.query.isNotBlank() -> "Rien trouvé pour « ${list.query} »"; list.sort == Community.Sort.MINE -> "Tu n'as encore rien partagé"; else -> "Aucune recette partagée pour l'instant" },
                        fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                }
            }
            items(list.items, key = { it.id }) { s -> SharedRow(s) { vm.push(Screen.SharedRecipe(s.id)) } }
            if (list.items.isNotEmpty() && !list.end) item {
                TextButton(onClick = { scope.launch { load(false) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Voir plus") }
            }
            // Partager la sienne : toujours visible, même sans compte (il est demandé au moment de publier)
            if (!busy && list.query.isBlank()) item(key = "partager") {
                NutriCard(color = col.primaryContainer) {
                    Text("Tu as une bonne recette ?", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = col.onPrimaryContainer)
                    Text("Écris-la dans « Mes recettes », puis touche « Publier ».", fontSize = 13.sp, color = col.onPrimaryContainer)
                    Button(onClick = { vm.push(Screen.MyRecipes) }, modifier = Modifier.padding(top = 8.dp)) { Text("Partager une recette") }
                }
            }
        }
    }
}

/** Une recette partagée dans la liste : photo, titre, auteur, j'aime et note. */
@Composable
private fun SharedRow(s: Community.Shared, onClick: () -> Unit) {
    val col = MaterialTheme.colorScheme
    NutriCard(onClick = onClick, padding = 10.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (s.photo != null) AsyncImage(s.photo, null, Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) else RecipeThumb(s.recipe, 76)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.recipe.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2)
                Text("par ${s.pseudo}" + (if (s.mine) " (moi)" else "") + (if (s.status != "published") " · " + mapOf("draft" to "brouillon", "hidden" to "masquée", "removed" to "retirée")[s.status] else ""),
                    fontSize = 13.sp, color = col.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp)) {
                    Icon(if (s.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, Modifier.size(15.dp), tint = col.tertiary)
                    Text("${s.likes}", fontSize = 13.sp)
                    if (s.rating != null) { Spacer(Modifier.width(6.dp)); Icon(Icons.Rounded.Star, null, Modifier.size(15.dp), tint = STAR); Text(fr1(s.rating), fontSize = 13.sp) }
                    if (s.comments > 0) { Spacer(Modifier.width(6.dp)); Text("💬 ${s.comments}", fontSize = 13.sp) }
                }
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = col.onSurfaceVariant)
        }
    }
}

/** Étoiles : note moyenne affichée, ou choix (onPick) — toucher la note déjà donnée la retire. */
@Composable
private fun Stars(value: Double?, size: Int = 18, onPick: ((Int?) -> Unit)? = null) {
    Row {
        for (i in 1..5) {
            val full = (value ?: 0.0) >= i - 0.25
            val m = Modifier.size(size.dp).let { if (onPick != null) it.clickable { onPick(if (value?.toInt() == i) null else i) } else it }
            Icon(if (full) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (onPick != null) "$i étoile${if (i > 1) "s" else ""}" else null, m, tint = STAR)
        }
    }
}

/** Une recette partagée, en pleine page : photos, note, ingrédients, préparation, commentaires. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedRecipeScreen(vm: AppViewModel, id: String) {
    val c = vm.app.community
    val start = remember(id) { vm.shared.items.firstOrNull { it.id == id } } ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val me = c.account
    val canPost = me != null && !me.needsTerms && !me.banned
    val scope = rememberCoroutineScope()
    var s by remember { mutableStateOf(start) }
    LaunchedEffect(s) { vm.shared.update(s) }   // la liste montre les mêmes j'aime et notes au retour
    var reporting by remember { mutableStateOf<Pair<String, Boolean>?>(null) }   // id, commentaire ?
    var removing by remember { mutableStateOf(false) }
    val comments = remember { mutableStateListOf<Community.Comment>() }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val r = s.recipe
    fun loadComments() = scope.launch { runCatching { c.comments(s.id) }.onSuccess { comments.clear(); comments.addAll(it) } }
    LaunchedEffect(s.id) { loadComments() }
    fun needAccount() { vm.say("Connecte-toi ou crée un compte pour ça"); vm.push(Screen.Account(thenBack = true)) }
    Column(Modifier.fillMaxSize()) {
            TopAppBar(title = {}, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                if (s.photos.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.photos.forEach { AsyncImage(it, null, Modifier.height(220.dp).aspectRatio(4f / 3f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
                }
                Text(r.title, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                Text("par ${s.pseudo}" + (r.servings?.let { " · pour $it" } ?: "") + " · " + date(s.at), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
                // J'aime et notes
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        if (me == null) return@OutlinedButton needAccount()
                        val old = s; val on = !s.liked
                        s = s.copy(liked = on, likes = s.likes + if (on) 1 else -1)
                        scope.launch { runCatching { c.like(s.id, on) }.onFailure { s = old; vm.say(friendly(it)) } }
                    }) {
                        Icon(if (s.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.width(6.dp)); Text(if (s.likes > 0) "${s.likes}" else "J'aime")
                    }
                    Spacer(Modifier.width(12.dp))
                    if (s.rating != null) { Stars(s.rating, 16); Text(" ${fr1(s.rating!!)} (${s.ratings})", fontSize = 13.sp) } else Text("Pas encore notée", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!s.mine) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Text("Ma note  ", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Stars(s.myStars?.toDouble(), 28) { stars ->
                        if (me == null) return@Stars needAccount()
                        val old = s
                        val n = s.ratings - (if (s.myStars != null) 1 else 0) + (if (stars != null) 1 else 0)
                        val sum = (s.rating ?: 0.0) * s.ratings - (s.myStars ?: 0) + (stars ?: 0)
                        s = s.copy(myStars = stars, ratings = n, rating = if (n > 0) Math.round(sum / n * 10) / 10.0 else null)
                        scope.launch { runCatching { c.rate(s.id, stars) }.onSuccess { vm.say(if (stars != null) "Merci pour ta note !" else "Note retirée") }.onFailure { s = old; vm.say(friendly(it)) } }
                    }
                }
                r.description?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }
                Text("Ingrédients", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
                r.lines.forEach { Text(if (it.header) it.text else "• ${it.text}", fontSize = 16.sp, fontWeight = if (it.header) FontWeight.SemiBold else null, modifier = Modifier.padding(vertical = 2.dp)) }
                Text("Préparation", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
                var n = 0
                r.steps.forEach { Text(if (it.header) it.text else "${++n}. ${it.text}", fontSize = 16.sp, lineHeight = 23.sp, fontWeight = if (it.header) FontWeight.SemiBold else null, modifier = Modifier.padding(vertical = 5.dp)) }
                // Actions
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp)) {
                    if (s.mine) TextButton(onClick = { removing = true }) { Icon(Icons.Rounded.Delete, null); Text(" Retirer ma recette", color = MaterialTheme.colorScheme.error) }
                    else if (me != null) TextButton(onClick = { reporting = s.id to false }) { Icon(Icons.Rounded.Flag, null); Text(" Signaler") }
                    if (me?.staff == true) TextButton(onClick = {
                        val action = if (s.status == "published") "hide" else "restore"
                        scope.launch { runCatching { c.moderate("recipe", s.id, action) }.onSuccess { s = s.copy(status = if (action == "hide") "hidden" else "published"); vm.say("Fait") }.onFailure { vm.say(friendly(it)) } }
                    }) { Text(if (s.status == "published") "Masquer (modération)" else "Rétablir (modération)") }
                }
                // Commentaires
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Commentaires" + if (comments.isNotEmpty()) " (${comments.size})" else "", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                if (comments.isEmpty()) Text("Aucun commentaire pour l'instant.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                comments.forEach { cm ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(cm.pseudo, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("  " + date(cm.at) + (if (cm.edited) " · modifié" else "") + (if (cm.status != "visible") " · masqué" else ""), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            if (me != null && cm.author == me.id) IconButton(onClick = {
                                scope.launch { runCatching { c.deleteComment(cm.id) }.onSuccess { comments.remove(cm); s = s.copy(comments = (s.comments - 1).coerceAtLeast(0)) }.onFailure { vm.say(friendly(it)) } }
                            }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Delete, "Supprimer mon commentaire", Modifier.size(18.dp)) }
                            else if (me != null) IconButton(onClick = { reporting = cm.id to true }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Flag, "Signaler ce commentaire", Modifier.size(18.dp)) }
                        }
                        Text(cm.body, fontSize = 14.sp)
                    }
                }
                if (canPost) {
                    OutlinedTextField(text, { if (it.length <= 1000) text = it }, label = { Text("Ton avis, une astuce, une variante…") }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    Button(enabled = text.isNotBlank() && !sending, onClick = {
                        sending = true
                        scope.launch {
                            runCatching { c.comment(s.id, text) }.onSuccess { text = ""; s = s.copy(comments = s.comments + 1); loadComments() }.onFailure { vm.say(friendly(it)) }
                            sending = false
                        }
                    }, modifier = Modifier.padding(top = 4.dp)) { Text("Commenter") }
                } else if (me == null) TextButton(onClick = { needAccount() }, modifier = Modifier.padding(top = 8.dp)) { Text("Se connecter pour commenter") }
                else Text(when { me.banned -> "Ton compte est suspendu : tu ne peux pas commenter pour le moment."; else -> "Accepte les conditions (Mon compte) pour commenter." },
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
            // La garder : elle s'ouvre alors comme les autres (calories, courses, mode cuisine, journal)
            if (!s.mine) {
                HorizontalDivider()
                Button(onClick = {
                    scope.launch { vm.saveRecipeNow(r.copy(id = "ma-" + s.id, own = true, source = null)); vm.back(); vm.push(Screen.RecipeView("ma-" + s.id)) }
                }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) { Text("Ajouter à mes recettes") }
            }
    }

    reporting?.let { (id, isComment) -> ReportDialog(vm, id, isComment) { reporting = null } }
    if (removing) AlertDialog(onDismissRequest = { removing = false }, title = { Text("Retirer ma recette ?") },
        text = { Text("Elle disparaît de la communauté avec ses photos, j'aime, notes et commentaires. Elle reste dans « Mes recettes ».") },
        confirmButton = {
            TextButton(onClick = {
                removing = false
                scope.launch { runCatching { c.delete(s.id) }.onSuccess { vm.say("Recette retirée"); vm.shared.items.removeAll { it.id == s.id }; vm.back() }.onFailure { vm.say(friendly(it)) } }
            }) { Text("Retirer", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { removing = false }) { Text("Annuler") } })
}

@Composable
private fun ReportDialog(vm: AppViewModel, id: String, comment: Boolean, onDone: () -> Unit) {
    val reasons = listOf("Ce n'est pas une recette", "Contenu choquant ou insultant", "Copie sans autorisation", "Publicité ou spam", "Autre")
    var reason by remember { mutableStateOf(reasons[0]) }
    var more by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    AlertDialog(onDismissRequest = onDone, title = { Text(if (comment) "Signaler ce commentaire" else "Signaler cette recette") },
        text = {
            Column {
                reasons.forEach { x -> Row(Modifier.fillMaxWidth().clickable { reason = x }, verticalAlignment = Alignment.CenterVertically) { RadioButton(reason == x, { reason = x }); Text(x) } }
                OutlinedTextField(more, { more = it.take(200) }, label = { Text("Précisions (facultatif)") })
                Text("Au bout de 3 signalements, c'est masqué en attendant qu'un modérateur regarde.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    runCatching { vm.app.community.report(id, reason + if (more.isNotBlank()) " : ${more.trim()}" else "", comment) }
                        .onSuccess { vm.say("Merci, c'est signalé à la modération"); onDone() }.onFailure { vm.say(friendly(it)) }
                }
            }) { Text("Signaler", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Annuler") } })
}

/** Publier (ou mettre à jour) une de ses recettes, avec jusqu'à 6 photos. */
@Composable
fun PublishDialog(vm: AppViewModel, recipe: Recipe, onDone: () -> Unit) {
    val c = vm.app.community
    val me = c.account
    if (me == null || me.needsTerms || me.banned) {
        AlertDialog(onDismissRequest = onDone, title = { Text("Partager cette recette") },
            text = { Text(when { me == null -> "Pour la publier, il faut un compte gratuit : un e-mail et un pseudo."; me.banned -> "Ton compte est suspendu : tu ne peux pas publier pour le moment."
                else -> "Les conditions d'utilisation ont changé : accepte-les dans Mon compte pour publier." }) },
            confirmButton = { Button(onClick = { onDone(); vm.push(Screen.Account(thenBack = true)) }) { Text(if (me == null) "Se connecter" else "Mon compte") } },
            dismissButton = { TextButton(onClick = onDone) { Text("Annuler") } })
        return
    }
    val remoteId = remember { c.publishedId(recipe.id) }
    val photos = remember { mutableStateListOf<android.net.Uri>() }
    var draft by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var unpublish by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { list -> photos.addAll(list.take(6 - photos.size)) }
    AlertDialog(onDismissRequest = { if (!busy) onDone() }, title = { Text(if (remoteId != null) "Mettre à jour « ${recipe.title} »" else "Publier « ${recipe.title} »") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(if (remoteId != null) "Tes changements remplacent la version publiée (j'aime, notes et commentaires sont gardés)."
                    else "Elle sera visible par tous les utilisateurs de Nutrifood, avec ton pseudo (${me.pseudo}). Tu pourras la modifier ou la retirer à tout moment.")
                if (photos.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    photos.toList().forEach { uri ->
                        AsyncImage(uri, null, Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)).clickable { photos.remove(uri) }, contentScale = ContentScale.Crop)
                    }
                }
                if (photos.isNotEmpty()) Text("Touche une photo pour l'enlever. La première sert de vignette.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (photos.size < 6) OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.padding(top = 8.dp)) {
                    Text(if (photos.isEmpty()) "Ajouter des photos (jusqu'à 6)" else "Ajouter d'autres photos")
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Column(Modifier.weight(1f)) { Text("Brouillon"); Text("Visible par toi seul, à publier plus tard", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Switch(draft, { draft = it })
                }
                if (remoteId != null) TextButton(enabled = !busy, onClick = { unpublish = true }) { Text("Retirer de la communauté", color = MaterialTheme.colorScheme.error) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true; error = null
                scope.launch {
                    runCatching { c.publish(recipe, photos.toList(), draft) }
                        .onSuccess { vm.say(if (draft) "Brouillon enregistré (visible par toi seul)" else if (remoteId != null) "Recette mise à jour" else "Recette publiée, merci !"); onDone() }
                        .onFailure { error = friendly(it) }
                    busy = false
                }
            }) { Text(if (draft) "Enregistrer" else if (remoteId != null) "Mettre à jour" else "Publier") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDone) { Text("Annuler") } })
    if (unpublish) AlertDialog(onDismissRequest = { unpublish = false }, title = { Text("Retirer de la communauté ?") },
        text = { Text("Elle disparaît de la communauté avec ses photos, j'aime, notes et commentaires. Elle reste dans « Mes recettes ».") },
        confirmButton = {
            TextButton(onClick = {
                unpublish = false; busy = true
                scope.launch { runCatching { c.delete(remoteId!!) }.onSuccess { vm.say("Recette retirée de la communauté"); onDone() }.onFailure { error = friendly(it) }; busy = false }
            }) { Text("Retirer", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { unpublish = false }) { Text("Annuler") } })
}

// ---------------------------------------------------------------------------------------------- propositions de correction

private fun linesText(r: Recipe) = r.lines.joinToString("\n") { if (it.header) "## " + it.text else it.text }
private fun stepsText(r: Recipe) = r.steps.joinToString("\n") { if (it.header) "## " + it.text else it.text }
private fun nonBlankLines(s: String) = s.lines().map { it.trim() }.filter { it.isNotEmpty() }

/** Proposer une correction du texte ou une photo d'une recette (de base ou de la communauté) : relue par la modération. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestScreen(vm: AppViewModel, id: String) {
    val c = vm.app.community
    val r = remember(id) { vm.recipe(id) } ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val scope = rememberCoroutineScope()
    var photoMode by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf(r.title) }
    var desc by remember { mutableStateOf(r.description.orEmpty()) }
    var ings by remember { mutableStateOf(linesText(r)) }
    var steps by remember { mutableStateOf(stepsText(r)) }
    var tips by remember { mutableStateOf(r.tips.joinToString("\n")) }
    var note by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) photo = uri }

    fun changes(): org.json.JSONObject {
        val o = org.json.JSONObject()
        if (title.isNotBlank() && title.trim() != r.title) o.put("t", title.trim().take(120))
        if (desc.isNotBlank() && desc.trim() != r.description.orEmpty().trim()) o.put("d", desc.trim().take(2000))
        if (ings.trim() != linesText(r).trim()) o.put("i", org.json.JSONArray().apply {
            nonBlankLines(ings).forEach { put(if (it.startsWith("## ")) org.json.JSONObject().put("h", it.drop(3).trim()) else org.json.JSONObject().put("x", it)) } })
        if (steps.trim() != stepsText(r).trim()) o.put("s", org.json.JSONArray().apply {
            nonBlankLines(steps).forEach { if (it.startsWith("## ")) put(org.json.JSONObject().put("h", it.drop(3).trim())) else put(it) } })
        val t = nonBlankLines(tips)
        if (t.isNotEmpty() && t != r.tips) o.put("tip", org.json.JSONArray(t))
        return o
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Proposer une correction") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("« ${r.title} » · ta proposition sera relue avant d'être appliquée${if (r.id.startsWith("c-")) "" else ", pour tout le monde"}.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (c.account == null) {
                Text("Pour proposer une correction, connecte-toi ou crée un compte (gratuit, un e-mail et un pseudo).")
                Button(onClick = { vm.push(Screen.Account(thenBack = true)) }) { Text("Se connecter ou créer un compte") }
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!photoMode, { photoMode = false }, label = { Text("Corriger le texte") })
                FilterChip(photoMode, { photoMode = true }, label = { Text("Proposer une photo") })
            }
            if (!photoMode) {
                OutlinedTextField(title, { title = it.take(120) }, label = { Text("Titre") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(desc, { desc = it.take(2000) }, label = { Text("Présentation") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(ings, { ings = it }, label = { Text("Ingrédients (un par ligne ; « ## » devant un intertitre)") }, minLines = 5, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(steps, { steps = it }, label = { Text("Préparation (une étape par ligne)") }, minLines = 5, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tips, { tips = it }, label = { Text("Conseils (un par ligne)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            } else {
                Text("Une photo du plat terminé, prise par toi (pas trouvée sur Internet : elle doit être libre de droits).", style = MaterialTheme.typography.bodySmall)
                photo?.let { AsyncImage(it, "Photo proposée", Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop) }
                OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(if (photo == null) "Choisir une photo" else "Changer de photo")
                }
            }
            OutlinedTextField(note, { note = it.take(500) }, label = { Text("Un mot pour la modération (facultatif)") }, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { vm.back() }) { Text("Annuler") }
                Button(enabled = !busy, onClick = {
                    error = null
                    val data = if (photoMode) null else changes()
                    when {
                        photoMode && photo == null -> { error = "Choisis une photo."; return@Button }
                        !photoMode && data!!.length() == 0 -> { error = "Tu n'as rien changé."; return@Button }
                        !photoMode && (data!!.optJSONArray("i")?.let { a -> (0 until a.length()).none { a.getJSONObject(it).has("x") } } == true
                            || data.optJSONArray("s")?.let { a -> (0 until a.length()).none { a.get(it) is String } } == true) -> {
                            error = "Une recette doit garder au moins un ingrédient et une étape."; return@Button
                        }
                    }
                    busy = true
                    scope.launch {
                        runCatching { c.suggest(r.id, data, if (photoMode) photo else null, note) }
                            .onSuccess { vm.say("Merci ! Ta proposition sera relue par la modération."); vm.back() }
                            .onFailure { error = friendly(it) }
                        busy = false
                    }
                }) { Text(if (busy) "Envoi…" else "Envoyer") }
            }
        }
    }
}
