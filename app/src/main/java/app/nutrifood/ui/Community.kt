package app.nutrifood.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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

/** Recettes partagées par les autres utilisateurs : parcourir, chercher, ajouter à ses recettes, signaler. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(vm: AppViewModel) {
    val c = vm.app.community
    var account by remember { mutableStateOf(c.account) }
    var query by remember { mutableStateOf("") }
    val items = remember { mutableStateListOf<Community.Shared>() }
    var busy by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var login by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Community.Shared?>(null) }
    val scope = rememberCoroutineScope()
    fun load(reset: Boolean) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            runCatching { c.list(query, if (reset) 0 else items.size) }
                .onSuccess { if (reset) items.clear(); items.addAll(it); end = it.size < 30 }
                .onFailure { error = friendly(it) }
            busy = false
        }
    }
    LaunchedEffect(query) { delay(400); load(true) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Recettes de la communauté") },
            navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = { IconButton(onClick = { login = true }) { Icon(Icons.Rounded.Person, "Mon compte") } })
        OutlinedTextField(query, { query = it }, label = { Text("Chercher une recette") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Text(account?.let { "Connecté : ${it.pseudo}. Pour partager une de tes recettes : Mes recettes › la recette › « Publier »." }
            ?: "Parcourir est libre. Pour partager tes recettes, crée un compte (e-mail + pseudo) avec l'icône en haut.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp, 8.dp))
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Hint(it) }
        LazyColumn(Modifier.weight(1f)) {
            if (!busy && error == null && items.isEmpty()) item { Hint(if (query.isBlank()) "Aucune recette partagée pour l'instant : sois le premier !" else "Rien trouvé.") }
            items(items, key = { it.id }) { s ->
                Row(Modifier.fillMaxWidth().clickable { open = s }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RecipeThumb(s.recipe, 56); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.recipe.title, fontWeight = FontWeight.Medium)
                        Text("par ${s.pseudo}" + (s.recipe.kinds.firstOrNull()?.let { " · $it" } ?: ""), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (items.isNotEmpty() && !end) item {
                TextButton(onClick = { load(false) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Voir plus") }
            }
        }
    }
    if (login) AccountDialog(vm, onDone = { login = false; account = c.account })
    open?.let { s -> SharedRecipeDialog(vm, s, onDone = { open = null }, onRemoved = { items.remove(s) }) }
}

@Composable
private fun SharedRecipeDialog(vm: AppViewModel, s: Community.Shared, onDone: () -> Unit, onRemoved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reporting by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    val r = s.recipe
    AlertDialog(onDismissRequest = onDone, title = { Text(r.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                s.photo?.let { AsyncImage(it, null, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
                Text("par ${s.pseudo}" + (r.servings?.let { " · pour $it" } ?: ""), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                r.description?.let { Text(it, modifier = Modifier.padding(bottom = 6.dp)) }
                Text("Ingrédients", fontWeight = FontWeight.Bold)
                r.lines.forEach { Text(if (it.header) it.text else "• ${it.text}", fontWeight = if (it.header) FontWeight.Medium else null) }
                Text("Préparation", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                var n = 0
                r.steps.forEach { Text(if (it.header) it.text else "${++n}. ${it.text}", modifier = Modifier.padding(vertical = 2.dp)) }
                if (reporting) {
                    OutlinedTextField(reason, { reason = it }, label = { Text("Pourquoi ? (contenu choquant, pas une recette…)") }, modifier = Modifier.padding(top = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { reporting = false }) { Text("Annuler") }
                        Button(enabled = reason.isNotBlank(), onClick = {
                            scope.launch {
                                runCatching { vm.app.community.report(s.id, reason) }
                                    .onSuccess { vm.say("Merci, la recette est signalée"); onDone() }.onFailure { vm.say(friendly(it)) }
                            }
                        }) { Text("Signaler") }
                    }
                } else Row {
                    if (s.mine) TextButton(onClick = {
                        scope.launch { runCatching { vm.app.community.delete(s.id) }.onSuccess { vm.say("Recette retirée"); onRemoved(); onDone() }.onFailure { vm.say(friendly(it)) } }
                    }) { Text("Retirer ma recette") }
                    else if (vm.app.community.account != null) TextButton(onClick = { reporting = true }) { Text("Signaler") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch { vm.saveRecipeNow(r.copy(own = true)); onDone(); vm.push(Screen.RecipeView(r.id)) }
            }) { Text("Ajouter à mes recettes") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Fermer") } })
}

/** Connexion, création de compte (e-mail + pseudo + mot de passe), déconnexion. */
@Composable
fun AccountDialog(vm: AppViewModel, onDone: () -> Unit) {
    val c = vm.app.community
    val me = c.account
    var create by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var pseudo by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    if (me != null) {
        AlertDialog(onDismissRequest = onDone, title = { Text("Mon compte") },
            text = { Text("Pseudo : ${me.pseudo}\nE-mail : ${me.email}\n\nTon e-mail n'est jamais affiché : seul ton pseudo apparaît sur tes recettes.") },
            confirmButton = { TextButton(onClick = onDone) { Text("OK") } },
            dismissButton = { TextButton(onClick = { c.signOut(); vm.say("Déconnecté"); onDone() }) { Text("Se déconnecter") } })
        return
    }
    AlertDialog(onDismissRequest = onDone, title = { Text(if (create) "Créer un compte" else "Se connecter") },
        text = {
            Column {
                OutlinedTextField(email, { email = it.trim(); error = null }, label = { Text("E-mail") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                if (create) OutlinedTextField(pseudo, { pseudo = it; error = null }, label = { Text("Pseudo (visible par tous)") }, singleLine = true)
                OutlinedTextField(password, { password = it; error = null }, label = { Text("Mot de passe (6 caractères min.)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = { create = !create; error = null }) { Text(if (create) "J'ai déjà un compte" else "Pas de compte ? En créer un") }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && "@" in email && password.length >= 6 && (!create || pseudo.trim().length >= 3), onClick = {
                busy = true; error = null
                scope.launch {
                    runCatching { if (create) c.signUp(email, password, pseudo.trim()) else { c.signIn(email, password); true } }
                        .onSuccess { ready ->
                            if (ready) { vm.say("Bienvenue ${c.account?.pseudo ?: ""} !"); onDone() }
                            else { error = "Compte créé : ouvre le lien reçu par e-mail, puis connecte-toi."; create = false }
                        }
                        .onFailure { error = friendly(it) }
                    busy = false
                }
            }) { Text(if (create) "Créer" else "Connexion") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Annuler") } })
}

/** Publier une de ses recettes, avec une photo de présentation facultative. */
@Composable
fun PublishDialog(vm: AppViewModel, recipe: Recipe, onDone: () -> Unit) {
    val c = vm.app.community
    if (c.account == null) { AccountDialog(vm, onDone); return }
    var photo by remember { mutableStateOf<android.net.Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo = it ?: photo }
    AlertDialog(onDismissRequest = { if (!busy) onDone() }, title = { Text("Publier « ${recipe.title} »") },
        text = {
            Column {
                Text("Elle sera visible par tous les utilisateurs de Nutrifood, avec ton pseudo (${c.account?.pseudo}). Tu pourras la retirer à tout moment.")
                photo?.let { AsyncImage(it, null, Modifier.fillMaxWidth().aspectRatio(16f / 10f).padding(top = 8.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
                OutlinedButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.padding(top = 8.dp)) {
                    Text(if (photo == null) "Ajouter une photo" else "Changer de photo")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { c.publish(recipe, photo) }.onSuccess { vm.say("Recette publiée, merci !"); onDone() }.onFailure { error = friendly(it) }
                    busy = false
                }
            }) { Text("Publier") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDone) { Text("Annuler") } })
}
