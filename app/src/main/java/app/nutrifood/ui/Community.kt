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
import androidx.compose.material3.TextButton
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
private fun date(iso: String): String = runCatching {
    OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.FRENCH))
}.getOrDefault(iso.take(10))
private fun fr1(d: Double) = String.format(Locale.FRENCH, "%.1f", d)

/** Recettes partagées par les autres utilisateurs : parcourir, chercher, aimer, noter, commenter, ajouter à ses recettes, signaler. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(vm: AppViewModel) {
    val c = vm.app.community
    var account by remember { mutableStateOf(c.account) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(Community.Sort.RECENT) }
    val items = remember { mutableStateListOf<Community.Shared>() }
    var busy by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var login by remember { mutableStateOf(vm.openLogin) }
    LaunchedEffect(Unit) { vm.openLogin = false }
    var open by remember { mutableStateOf<Community.Shared?>(null) }
    val scope = rememberCoroutineScope()
    fun load(reset: Boolean) {
        if (busy && !reset) return
        busy = true; error = null
        scope.launch {
            runCatching { c.list(query, sort, if (reset) 0 else items.size) }
                .onSuccess { if (reset) items.clear(); items.addAll(it); end = it.size < 30 }
                .onFailure { error = friendly(it) }
            busy = false
        }
    }
    LaunchedEffect(query, sort) { delay(if (query.isBlank()) 0 else 400); load(true) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Recettes de la communauté") },
            navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = { IconButton(onClick = { login = true }) { Icon(Icons.Rounded.Person, "Mon compte", tint = if (account != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) } })
        OutlinedTextField(query, { query = it }, label = { Text("Chercher (titre, ingrédient, cuisine…)") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Community.Sort.entries.filter { it != Community.Sort.MINE || account != null }.forEach { s ->
                FilterChip(sort == s, { sort = s }, label = { Text(s.label) })
            }
        }
        if (account != null) Text("Connecté : ${account!!.pseudo}. Pour partager une de tes recettes : Mes recettes › la recette › « Publier ».",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp, 4.dp))
        else Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Parcourir est libre. Pour publier, aimer, noter, commenter ou corriger une recette, il faut un compte.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(end = 8.dp))
            Button(onClick = { login = true }) { Text("Se connecter") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Hint(it) }
        LazyColumn(Modifier.weight(1f)) {
            if (!busy && error == null && items.isEmpty()) item {
                Hint(when { query.isNotBlank() -> "Rien trouvé."; sort == Community.Sort.MINE -> "Tu n'as encore rien publié."; else -> "Aucune recette partagée pour l'instant : sois le premier !" })
            }
            items(items, key = { it.id }) { s ->
                Row(Modifier.fillMaxWidth().clickable { open = s }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RecipeThumb(s.recipe, 64); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.recipe.title, fontWeight = FontWeight.Medium, maxLines = 2)
                        Text("par ${s.pseudo}" + (if (s.mine) " (moi)" else "") + (if (s.status != "published") " · " + mapOf("draft" to "brouillon", "hidden" to "masquée", "removed" to "retirée")[s.status] else ""),
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(if (s.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.tertiary)
                            Text("${s.likes}", fontSize = 12.sp)
                            if (s.rating != null) { Spacer(Modifier.width(6.dp)); Icon(Icons.Rounded.Star, null, Modifier.size(14.dp), tint = STAR); Text(fr1(s.rating), fontSize = 12.sp) }
                            if (s.comments > 0) { Spacer(Modifier.width(6.dp)); Text("💬 ${s.comments}", fontSize = 12.sp) }
                        }
                    }
                }
            }
            if (items.isNotEmpty() && !end) item {
                TextButton(onClick = { load(false) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Voir plus") }
            }
        }
    }
    if (login) AccountDialog(vm, onDone = { login = false; account = c.account; load(true) })
    open?.let { s ->
        SharedRecipeDialog(vm, s, onDone = { updated -> open = null; updated?.let { u -> items.indexOfFirst { it.id == u.id }.takeIf { it >= 0 }?.let { items[it] = u } } },
            onRemoved = { items.remove(s) })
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

@Composable
private fun SharedRecipeDialog(vm: AppViewModel, start: Community.Shared, onDone: (Community.Shared?) -> Unit, onRemoved: () -> Unit) {
    val c = vm.app.community
    val me = c.account
    val canPost = me != null && !me.needsTerms && !me.banned
    val scope = rememberCoroutineScope()
    var s by remember { mutableStateOf(start) }
    var reporting by remember { mutableStateOf<Pair<String, Boolean>?>(null) }   // id, commentaire ?
    var removing by remember { mutableStateOf(false) }
    val comments = remember { mutableStateListOf<Community.Comment>() }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val r = s.recipe
    fun loadComments() = scope.launch { runCatching { c.comments(s.id) }.onSuccess { comments.clear(); comments.addAll(it) } }
    LaunchedEffect(s.id) { loadComments() }
    fun needAccount() = vm.say("Crée un compte ou connecte-toi (icône en haut de la liste)")
    AlertDialog(onDismissRequest = { onDone(s) }, title = { Text(r.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (s.photos.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.photos.forEach { AsyncImage(it, null, Modifier.height(150.dp).aspectRatio(4f / 3f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
                }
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
                Text("Ingrédients", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                r.lines.forEach { Text(if (it.header) it.text else "• ${it.text}", fontWeight = if (it.header) FontWeight.Medium else null) }
                Text("Préparation", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                var n = 0
                r.steps.forEach { Text(if (it.header) it.text else "${++n}. ${it.text}", modifier = Modifier.padding(vertical = 2.dp)) }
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
                Text("Commentaires" + if (comments.isNotEmpty()) " (${comments.size})" else "", fontWeight = FontWeight.Bold)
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
                } else Text(when { me == null -> "Connecte-toi pour commenter."; me.banned -> "Ton compte est suspendu : tu ne peux pas commenter pour le moment."; else -> "Accepte les conditions (Mon compte) pour commenter." },
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            if (!s.mine) TextButton(onClick = {
                scope.launch { vm.saveRecipeNow(r.copy(id = "ma-" + s.id, own = true, source = null)); onDone(s); vm.push(Screen.RecipeView("ma-" + s.id)) }
            }) { Text("Ajouter à mes recettes") }
        },
        dismissButton = { TextButton(onClick = { onDone(s) }) { Text("Fermer") } })

    reporting?.let { (id, isComment) -> ReportDialog(vm, id, isComment) { reporting = null } }
    if (removing) AlertDialog(onDismissRequest = { removing = false }, title = { Text("Retirer ma recette ?") },
        text = { Text("Elle disparaît de la communauté avec ses photos, j'aime, notes et commentaires. Elle reste dans « Mes recettes ».") },
        confirmButton = {
            TextButton(onClick = {
                removing = false
                scope.launch { runCatching { c.delete(s.id) }.onSuccess { vm.say("Recette retirée"); onRemoved(); onDone(null) }.onFailure { vm.say(friendly(it)) } }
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

/** Connexion, création de compte (e-mail + pseudo + mot de passe + conditions), mot de passe oublié ; une fois connecté : mon compte. */
@Composable
fun AccountDialog(vm: AppViewModel, onDone: () -> Unit) {
    val c = vm.app.community
    var me by remember { mutableStateOf(c.account) }
    var mode by remember { mutableStateOf("login") }   // login | create | reset
    var email by remember { mutableStateOf("") }
    var pseudo by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var terms by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    me?.let { account -> MyAccountDialog(vm, account, onChanged = { me = c.account }, onDone = onDone); return }
    val create = mode == "create"
    AlertDialog(onDismissRequest = onDone, title = { Text(when (mode) { "create" -> "Créer un compte"; "reset" -> "Mot de passe oublié"; else -> "Se connecter" }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (mode != "reset") Text("Facultatif : Nutrifood marche sans compte. Il sert à partager, aimer, noter, commenter et corriger des recettes.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(email, { email = it.trim(); error = null }, label = { Text("E-mail") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                if (create) OutlinedTextField(pseudo, { pseudo = it.take(24); error = null }, label = { Text("Pseudo (visible par tous)") }, singleLine = true)
                if (mode != "reset") OutlinedTextField(password, { password = it; error = null }, label = { Text("Mot de passe (6 caractères min.)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (create) Row(Modifier.clickable { terms = !terms }.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                    Checkbox(terms, { terms = it })
                    Text("J'accepte les conditions d'utilisation et la politique de confidentialité (v${Community.TERMS_VERSION}) : adresse IP de connexion gardée 12 mois pour la sécurité, " +
                        "recettes et commentaires publiés visibles par tous sous mon pseudo, contenus signalés modérés, compte et données effaçables à tout moment.", fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                info?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = { mode = if (create) "login" else "create"; error = null; info = null }) { Text(if (create) "J'ai déjà un compte" else "Pas de compte ? En créer un") }
                if (mode == "login") TextButton(onClick = { mode = "reset"; error = null; info = null }) { Text("Mot de passe oublié ?") }
                if (mode == "reset") TextButton(onClick = { mode = "login"; error = null }) { Text("Retour") }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && "@" in email && (mode == "reset" || password.length >= 6) && (!create || (pseudo.trim().length >= 3 && terms)), onClick = {
                busy = true; error = null; info = null
                scope.launch {
                    runCatching {
                        when (mode) {
                            "reset" -> { c.resetPassword(email); null }
                            "create" -> c.signUp(email, password, pseudo.trim())
                            else -> { c.signIn(email, password); true }
                        }
                    }.onSuccess { ready ->
                        when (ready) {
                            null -> { info = "Si un compte existe avec cette adresse, un lien pour choisir un nouveau mot de passe vient de partir."; mode = "login" }
                            true -> { vm.say("Bienvenue ${c.account?.pseudo ?: ""} !"); me = c.account }
                            false -> { info = "Compte créé : ouvre le lien reçu par e-mail, puis connecte-toi."; mode = "login" }
                        }
                    }.onFailure { error = friendly(it) }
                    busy = false
                }
            }) { Text(if (busy) "Un instant…" else when (mode) { "create" -> "Créer"; "reset" -> "Envoyer le lien"; else -> "Connexion" }) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Annuler") } })
}

@Composable
private fun MyAccountDialog(vm: AppViewModel, me: Community.Account, onChanged: () -> Unit, onDone: () -> Unit) {
    val c = vm.app.community
    val scope = rememberCoroutineScope()
    var connections by remember { mutableStateOf<List<Community.Connection>?>(null) }
    var showConnections by remember { mutableStateOf(false) }
    var editPseudo by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDone, title = { Text("Mon compte") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(me.pseudo + when (me.role) { "admin" -> " · admin"; "moderator" -> " · modération"; else -> "" }, fontWeight = FontWeight.Bold)
                        Text(me.email, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { editPseudo = me.pseudo }) { Text("Changer") }
                }
                editPseudo?.let { p ->
                    OutlinedTextField(p, { editPseudo = it.take(24) }, label = { Text("Nouveau pseudo") }, singleLine = true)
                    Row {
                        TextButton(onClick = { editPseudo = null }) { Text("Annuler") }
                        TextButton(enabled = p.trim().length >= 3 && p.trim() != me.pseudo && !busy, onClick = {
                            busy = true
                            scope.launch { runCatching { c.setPseudo(p) }.onSuccess { editPseudo = null; onChanged(); vm.say("Pseudo changé") }.onFailure { vm.say(friendly(it)) }; busy = false }
                        }) { Text("Enregistrer") }
                    }
                }
                Text("Ton e-mail n'est jamais affiché : seul ton pseudo apparaît sur tes recettes et commentaires.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                if (me.banned) Text("Compte suspendu jusqu'au ${date(me.bannedUntil!!)}" + (me.banReason?.let { " : $it" } ?: "") + ". Tu peux lire les recettes, mais pas publier, noter ni commenter.",
                    color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                if (me.needsTerms) {
                    Text("Les conditions d'utilisation ont changé : accepte-les pour publier, noter et commenter.", fontSize = 13.sp)
                    Button(enabled = !busy, onClick = {
                        busy = true
                        scope.launch { runCatching { c.acceptTerms() }.onSuccess { onChanged(); vm.say("Merci !") }.onFailure { vm.say(friendly(it)) }; busy = false }
                    }) { Text("J'accepte") }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Historique des connexions", fontWeight = FontWeight.Medium)
                        Text("Pour vérifier que personne d'autre n'utilise ton compte : date, appareil, adresse IP (gardées 12 mois)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = {
                        showConnections = !showConnections
                        if (showConnections && connections == null) scope.launch { connections = runCatching { c.myConnections() }.getOrElse { vm.say(friendly(it)); emptyList() } }
                    }) { Text(if (showConnections) "Masquer" else "Afficher") }
                }
                if (showConnections) {
                    if (connections == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    connections?.forEach { e ->
                        Text("${date(e.at)} · ${mapOf("signup" to "inscription", "login" to "connexion", "open" to "ouverture")[e.kind] ?: e.kind}\n${e.ip ?: "—"} · ${e.client ?: ""}",
                            fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                    }
                    if (connections?.isEmpty() == true) Text("Aucune connexion notée.", fontSize = 12.sp)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SyncSection(vm)
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                TextButton(onClick = { deleting = true }) { Text("Supprimer mon compte", color = MaterialTheme.colorScheme.error) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("OK") } },
        dismissButton = { TextButton(onClick = { vm.app.sync.disable(); c.signOut(); vm.say("Déconnecté"); onDone() }) { Text("Se déconnecter") } })
    if (deleting) AlertDialog(onDismissRequest = { if (!busy) deleting = false }, title = { Text("Supprimer mon compte ?") },
        text = { Text("Ton compte, tes recettes publiées, leurs photos, tes j'aime, notes, commentaires, connexions notées et la copie de tes données seront effacés du serveur. Tout reste sur cet appareil. Irréversible.") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { runCatching { vm.app.sync.erase() }; c.deleteAccount() }.onSuccess { vm.say("Compte supprimé"); deleting = false; onDone() }.onFailure { vm.say(friendly(it)) }
                    busy = false
                }
            }) { Text(if (busy) "Un instant…" else "Supprimer", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { deleting = false }) { Text("Annuler") } })
}

/** Mes données sur mon compte (facultatif) : les retrouver sur le site ou un autre appareil, et les effacer du serveur. */
@Composable
private fun SyncSection(vm: AppViewModel) {
    val sync = vm.app.sync
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(sync.on) }
    var explain by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<Community.UserData?>(null) }
    var erasing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun run(ok: String, block: suspend () -> Unit) {
        busy = true
        scope.launch {
            runCatching { block() }.onSuccess { if (ok.isNotEmpty()) vm.say(ok) }.onFailure { vm.say(friendly(it)) }
            on = sync.on; busy = false
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Mes données sur mon compte", fontWeight = FontWeight.Medium)
            Text("Journal, placard, courses, semaine, poids, profil, recettes : les retrouver sur le site ou un autre appareil. Facultatif.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, { v -> if (v) explain = true else { sync.disable(); on = false; vm.say("Envoi arrêté : tes données restent sur cet appareil") } }, enabled = !busy)
    }
    if (on) {
        Text(when {
            sync.lastError != null -> "Pas envoyé : ${sync.lastError}"
            sync.last != null -> "À jour · " + date(sync.last!!)
            else -> "Envoi en attente"
        }, fontSize = 12.sp, color = if (sync.lastError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            TextButton(enabled = !busy, onClick = { run("Données envoyées") { sync.push(); sync.lastError?.let { throw java.io.IOException(it) } } }) { Text("Envoyer maintenant") }
            TextButton(enabled = !busy, onClick = { erasing = true }) { Text("Effacer du serveur", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (explain) AlertDialog(onDismissRequest = { explain = false }, title = { Text("Envoyer mes données ?") },
        text = {
            Column {
                Text("Une copie de tes données (ce que tu manges, ton poids, ton profil…) sera gardée sur le serveur de Nutrifood (Supabase, en Europe), liée à ton compte.")
                Text("Seul ton compte peut la lire par l'appli et le site. L'hébergeur du service peut techniquement y accéder : n'active pas si tu ne le souhaites pas.", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                Text("Tu peux arrêter et effacer cette copie à tout moment, ici même.", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { explain = false; run("") { sync.enable()?.let { asking = it } ?: vm.say("Tes données sont enregistrées sur ton compte") } }) { Text("Envoyer") } },
        dismissButton = { TextButton(onClick = { explain = false }) { Text("Annuler") } })
    asking?.let { r ->
        AlertDialog(onDismissRequest = { asking = null; sync.disable(); on = false }, title = { Text("Des données sont déjà sur ton compte") },
            text = {
                Text("Une copie envoyée le ${date(r.updatedAt)}" + (r.device?.let { " depuis $it" } ?: "") + " existe déjà.\n\n« Reprendre celles du compte » remplace les données de cet appareil " +
                    "(l'état actuel reste gardé dans l'appli). « Garder celles de l'appareil » remplace la copie du compte.")
            },
            confirmButton = { TextButton(onClick = { asking = null; run("Données du compte reprises") { sync.choose(server = true); vm.afterRestore() } }) { Text("Reprendre celles du compte") } },
            dismissButton = { TextButton(onClick = { asking = null; run("Données de cet appareil envoyées") { sync.choose(server = false) } }) { Text("Garder celles de l'appareil") } })
    }
    if (erasing) AlertDialog(onDismissRequest = { erasing = false }, title = { Text("Effacer mes données du serveur ?") },
        text = { Text("La copie de tes données sur le serveur (et ses versions précédentes) sera effacée et l'envoi arrêté. Tout reste sur cet appareil.") },
        confirmButton = { TextButton(onClick = { erasing = false; run("Tes données ont été effacées du serveur") { sync.erase() } }) { Text("Effacer", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { erasing = false }) { Text("Annuler") } })
}

/** Publier (ou mettre à jour) une de ses recettes, avec jusqu'à 6 photos. */
@Composable
fun PublishDialog(vm: AppViewModel, recipe: Recipe, onDone: () -> Unit) {
    val c = vm.app.community
    val me = c.account
    if (me == null || me.needsTerms || me.banned) { AccountDialog(vm, onDone); return }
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
                Button(onClick = { vm.openLogin = true; vm.back(); vm.push(Screen.Community) }) { Text("Se connecter ou créer un compte") }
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
