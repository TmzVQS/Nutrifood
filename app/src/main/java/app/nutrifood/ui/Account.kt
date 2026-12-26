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
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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

/** Date et heure lisibles d'un instant donné par le serveur. */
internal fun date(iso: String): String = runCatching {
    OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.FRENCH))
}.getOrDefault(iso.take(10))

/** Connexion, création de compte (e-mail + pseudo + mot de passe + conditions), mot de passe oublié ; une fois connecté : mon compte. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(vm: AppViewModel, thenBack: Boolean) {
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
    val create = mode == "create"
    androidx.activity.compose.BackHandler(enabled = me == null && mode != "login") { mode = "login"; error = null; info = null }
    val ok = !busy && "@" in email && (mode == "reset" || password.length >= (if (create) Community.PASSWORD_MIN else 1)) && (!create || (pseudo.trim().length >= 3 && terms))
    fun go() {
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
                    true -> { vm.say("Bienvenue ${c.account?.pseudo ?: ""} !"); if (thenBack && c.account?.needsTerms == false) vm.back() else me = c.account }
                    false -> { info = "Compte créé : ouvre le lien reçu par e-mail, puis connecte-toi."; mode = "login" }
                }
            }.onFailure { error = friendly(it) }
            busy = false
        }
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(when { me != null -> "Mon compte"; create -> "Créer un compte"; mode == "reset" -> "Mot de passe oublié"; else -> "Se connecter" }) },
            navigationIcon = { IconButton(onClick = { if (me == null && mode != "login") { mode = "login"; error = null } else vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            me?.let { account -> MyAccount(vm, account) { me = c.account }; return@Column }
            if (mode != "reset") {
                Segmented(listOf("login" to "J'ai un compte", "create" to "Je n'en ai pas"), mode) { mode = it; error = null; info = null }
                Text("Facultatif : Nutrifood marche sans compte. Il sert à retrouver tes données sur un autre appareil, et à partager ou noter des recettes.", fontSize = 14.sp, lineHeight = 19.sp, color = muted)
            } else Text("Écris ton e-mail : tu recevras un lien pour choisir un nouveau mot de passe.", fontSize = 14.sp, lineHeight = 19.sp, color = muted)
            OutlinedTextField(email, { email = it.trim(); error = null }, label = { Text("E-mail") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            if (create) OutlinedTextField(pseudo, { pseudo = it.take(24); error = null }, label = { Text("Pseudo (visible par tous)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text("3 lettres au moins") })
            if (mode != "reset") OutlinedTextField(password, { password = it; error = null }, label = { Text("Mot de passe") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                supportingText = if (create) ({ Text("${Community.PASSWORD_MIN} caractères au moins") }) else null,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            if (create) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { terms = !terms }, verticalAlignment = Alignment.Top) {
                Checkbox(terms, { terms = it })
                Text("J'accepte les conditions d'utilisation et la politique de confidentialité (v${Community.TERMS_VERSION}) : adresse IP de connexion gardée 12 mois pour la sécurité, " +
                    "recettes et commentaires publiés visibles par tous sous mon pseudo, contenus signalés modérés, compte et données effaçables à tout moment.", fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 12.dp))
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 14.sp, lineHeight = 19.sp) }
            info?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, lineHeight = 19.sp) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(onClick = { go() }, enabled = ok, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Text(if (busy) "Un instant…" else when (mode) { "create" -> "Créer mon compte"; "reset" -> "Envoyer le lien"; else -> "Me connecter" })
            }
            if (mode == "login") TextButton(onClick = { mode = "reset"; error = null; info = null }) { Text("Mot de passe oublié ?") }
        }
    }
}

@Composable
private fun MyAccount(vm: AppViewModel, me: Community.Account, onChanged: () -> Unit) {
    val c = vm.app.community
    val scope = rememberCoroutineScope()
    var connections by remember { mutableStateOf<List<Community.Connection>?>(null) }
    var showConnections by remember { mutableStateOf(false) }
    var editPseudo by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val c2 = MaterialTheme.colorScheme
    NutriCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Person, androidx.compose.ui.graphics.Color(0xFF858C99), 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(me.pseudo + when (me.role) { "admin" -> " · admin"; "moderator" -> " · modération"; else -> "" }, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(me.email, fontSize = 13.sp, lineHeight = 17.sp, color = c2.onSurfaceVariant)
            }
            if (editPseudo == null) TextButton(onClick = { editPseudo = me.pseudo }) { Text("Changer") }
        }
        editPseudo?.let { p ->
            OutlinedTextField(p, { editPseudo = it.take(24) }, label = { Text("Nouveau pseudo") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { editPseudo = null }) { Text("Annuler") }
                TextButton(enabled = p.trim().length >= 3 && p.trim() != me.pseudo && !busy, onClick = {
                    busy = true
                    scope.launch { runCatching { c.setPseudo(p) }.onSuccess { editPseudo = null; onChanged(); vm.say("Pseudo changé") }.onFailure { vm.say(friendly(it)) }; busy = false }
                }) { Text("Enregistrer") }
            }
        }
        Text("Ton e-mail n'est jamais affiché : seul ton pseudo apparaît sur tes recettes et commentaires.", fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
        if (me.banned) Text("Compte suspendu jusqu'au ${date(me.bannedUntil!!)}" + (me.banReason?.let { " : $it" } ?: "") + ". Tu peux lire les recettes, mais pas publier, noter ni commenter.",
            color = MaterialTheme.colorScheme.error, fontSize = 13.sp, lineHeight = 17.sp)
        if (me.needsTerms) {
            Text("Les conditions d'utilisation ont changé : accepte-les pour publier, noter et commenter.", fontSize = 13.sp, lineHeight = 17.sp)
            Button(enabled = !busy, onClick = {
                busy = true
                scope.launch { runCatching { c.acceptTerms() }.onSuccess { onChanged(); vm.say("Merci !") }.onFailure { vm.say(friendly(it)) }; busy = false }
            }) { Text("J'accepte") }
        }
    }
    NutriCard { SyncSection(vm) }
    MenuCard {
        MenuRow(Icons.Rounded.Groups, Nutri.teal(), "Mes recettes publiées", "Celles que je partage avec la communauté") { vm.openCommunity(mine = true) }
    }
    NutriCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Historique des connexions", fontWeight = FontWeight.SemiBold)
                Text("Pour vérifier que personne d'autre n'utilise ton compte : date, appareil, adresse IP (gardées 12 mois)", fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 3.dp))
            }
            if (connections?.isEmpty() == true) Text("Aucune connexion notée.", fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
    fun leave(everywhere: Boolean) {
        busy = true
        scope.launch {
            runCatching { c.logout(everywhere) }
                .onSuccess { vm.app.sync.disable(); vm.say(if (everywhere) "Déconnecté de tous les appareils" else "Déconnecté"); onChanged() }
                .onFailure { vm.say(friendly(it)) }
            busy = false
        }
    }
    TextButton(enabled = !busy, onClick = { leave(false) }, modifier = Modifier.fillMaxWidth()) { Text("Se déconnecter") }
    TextButton(enabled = !busy, onClick = { leave(true) }, modifier = Modifier.fillMaxWidth()) { Text("Se déconnecter de tous les appareils") }
    DangerButton("Supprimer mon compte", Icons.Rounded.Delete, Modifier.fillMaxWidth()) { deleting = true }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (deleting) Alert(danger = true, onDismissRequest = { if (!busy) deleting = false }, title = { Text("Supprimer mon compte ?") },
        text = { Text("Ton compte, tes recettes publiées, leurs photos, tes j'aime, notes, commentaires, connexions notées et la copie de tes données seront effacés du serveur. Tout reste sur cet appareil. Irréversible.") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { runCatching { vm.app.sync.erase() }; c.deleteAccount() }.onSuccess { vm.say("Compte supprimé"); deleting = false; onChanged() }.onFailure { vm.say(friendly(it)) }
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
                fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, { v -> if (v) explain = true else { sync.disable(); on = false; vm.say("Envoi arrêté : tes données restent sur cet appareil") } }, enabled = !busy)
    }
    if (on) {
        Text(when {
            sync.lastError != null -> "Pas envoyé : ${sync.lastError}"
            sync.last != null -> "À jour · " + date(sync.last!!)
            else -> "Envoi en attente"
        }, fontSize = 12.sp, lineHeight = 16.sp, color = if (sync.lastError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = !busy, onClick = { run("Données envoyées") { sync.push(); sync.lastError?.let { throw java.io.IOException(it) } } }) { Text("Envoyer maintenant") }
            TextButton(enabled = !busy, onClick = { erasing = true }) { Text("Effacer du serveur", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (explain) Alert(onDismissRequest = { explain = false }, title = { Text("Envoyer mes données ?") },
        text = {
            Column {
                Text("Une copie de tes données (ce que tu manges, ton poids, ton profil…) sera gardée sur le serveur de Nutrifood (Supabase, en Europe), liée à ton compte.")
                Text("Seul ton compte peut la lire par l'appli et le site. L'hébergeur du service peut techniquement y accéder : n'active pas si tu ne le souhaites pas.", fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
                Text("Tu peux arrêter et effacer cette copie à tout moment, ici même.", fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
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
    if (erasing) Alert(danger = true, onDismissRequest = { erasing = false }, title = { Text("Effacer mes données du serveur ?") },
        text = { Text("La copie de tes données sur le serveur (et ses versions précédentes) sera effacée et l'envoi arrêté. Tout reste sur cet appareil.") },
        confirmButton = { TextButton(onClick = { erasing = false; run("Tes données ont été effacées du serveur") { sync.erase() } }) { Text("Effacer", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { erasing = false }) { Text("Annuler") } })
}
