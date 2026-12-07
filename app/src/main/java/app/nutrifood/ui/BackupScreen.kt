package app.nutrifood.ui

import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.ui.Alignment
import androidx.compose.material3.Switch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nutrifood.data.BackupFormat
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Sauvegarder toutes mes données dans un fichier ou un dossier, et les restaurer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(vm: AppViewModel) {
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val backup = vm.app.backup
    @Suppress("UNUSED_VARIABLE") val rev = vm.revision // relire le dossier et la date après chaque action
    var pending by remember { mutableStateOf<BackupFormat.Content?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { vm.exportBackup(it) } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { vm.readBackup(uri).onSuccess { pending = it }.onFailure { vm.say(it.message ?: "Fichier illisible") } }
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runCatching { vm.setBackupFolder(uri) }.onFailure { vm.say("Dossier inaccessible : ${it.message}") }
    }
    val when_ = DateTimeFormatter.ofPattern("d MMMM yyyy 'à' HH:mm", Locale.FRENCH)

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Sauvegarde") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Tout ce que tu as saisi : journal (depuis le début), courses, placard, semaine, produits scannés, pesées, tes recettes, favoris, profil et objectifs. " +
                "Un seul fichier .json, lisible, à garder où tu veux (dossier du téléphone, carte SD, Nextcloud, Proton Drive…).", fontSize = 14.sp, color = c.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp))

            // Sauvegarde automatique : état, actions, réglage du soir
            NutriCard {
                val dir = backup.folder
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(if (dir != null) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, if (dir != null) c.primary else Nutri.carbs())
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Sauvegarde automatique", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (dir == null) "Pas encore activée" else "Activée · ${backup.folderName() ?: "dossier choisi"}", fontSize = 13.sp,
                            color = if (dir == null) Nutri.carbs() else c.primary)
                    }
                }
                if (dir == null) {
                    Text("Choisis un dossier : Nutrifood y écrira une sauvegarde chaque jour, toute seule.", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                    Button(onClick = { folder.launch(null) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Icon(Icons.Rounded.CreateNewFolder, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Choisir un dossier")
                    }
                } else {
                    Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp)).background(c.surfaceContainer).padding(12.dp)) {
                        Text(if (backup.lastAuto > 0) "Dernière sauvegarde : " + when_.format(Instant.ofEpochMilli(backup.lastAuto).atZone(ZoneId.systemDefault()))
                            else "Pas encore de sauvegarde", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Fichier d'aujourd'hui : ${BackupFormat.fileName(LocalDate.now())}", fontSize = 12.5.sp, color = c.onSurfaceVariant)
                        backup.lastError?.let { Text("Dernier essai raté : $it", fontSize = 13.sp, color = c.error, modifier = Modifier.padding(top = 4.dp)) }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.backupNow() }, modifier = Modifier.weight(1f)) { Text("Sauvegarder") }
                        OutlinedButton(onClick = { folder.launch(dir) }, modifier = Modifier.weight(1f)) { Text("Changer de dossier") }
                    }
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    var evening by remember { mutableStateOf(app.nutrifood.data.Freshness.eveningEnabled(ctx)) }
                    HorizontalDivider(color = c.outlineVariant, modifier = Modifier.padding(vertical = 10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Vérifier aussi vers 23 h 50", fontWeight = FontWeight.Medium)
                            Text("Pour que les repas du soir soient dans la sauvegarde du jour", fontSize = 13.sp, color = c.onSurfaceVariant)
                        }
                        Switch(evening, { evening = it; app.nutrifood.data.Freshness.setEvening(ctx, it, app.nutrifood.data.EveningReceiver::class.java) })
                    }
                    DangerButton("Arrêter la sauvegarde automatique", Icons.Rounded.Block, Modifier.fillMaxWidth().padding(top = 12.dp)) { vm.setBackupFolder(null) }
                }
            }

            // Comment ça marche
            NutriCard(color = c.surfaceContainer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.HelpOutline, null, tint = c.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Comment ça marche", fontWeight = FontWeight.SemiBold)
                }
                listOf(
                    "Un fichier par jour, rangé dans le dossier choisi par année, mois et semaine (2026 › 12 - Décembre › Semaine 49…).",
                    "Toutes les 6 heures, même Nutrifood fermée, l'appli regarde si tu as changé quelque chose (repas, pesée, courses…). Si oui, le fichier du jour est remplacé par une version à jour ; sinon, rien n'est écrit (pas de batterie gaspillée).",
                    "Le fichier du jour est toujours créé, même si tu n'as rien noté.",
                    "Chaque fichier contient tout ton journal, et chaque repas garde son jour : un repas d'hier noté aujourd'hui compte bien pour hier, et un jour sans sauvegarde (téléphone éteint) ne fait rien perdre.",
                    "Les 14 derniers fichiers sont gardés, les plus anciens effacés.",
                ).forEach { line ->
                    Row(Modifier.padding(top = 8.dp)) {
                        Box(Modifier.padding(top = 7.dp).size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.primary))
                        Spacer(Modifier.width(10.dp))
                        Text(line, fontSize = 13.5.sp, color = c.onSurfaceVariant)
                    }
                }
            }

            // À la main et restauration
            NutriCard {
                Text("Sauvegarder à la main", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Un fichier, à l'endroit que tu choisis (Proton Drive, carte SD…).", fontSize = 13.sp, color = c.onSurfaceVariant)
                OutlinedButton(onClick = { save.launch(BackupFormat.fileName(LocalDate.now())) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(Icons.Rounded.Save, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Enregistrer une sauvegarde…")
                }
                HorizontalDivider(color = c.outlineVariant, modifier = Modifier.padding(vertical = 14.dp))
                Text("Restaurer", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Remplace les données de Nutrifood par celles d'une sauvegarde (par exemple sur un nouveau téléphone). Tu verras d'abord ce qu'elle contient.",
                    fontSize = 13.sp, color = c.onSurfaceVariant)
                OutlinedButton(onClick = { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(Icons.Rounded.Restore, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Restaurer une sauvegarde…")
                }
            }
            Text("Les recettes incluses, les photos et les valeurs calculées ne sont pas dans la sauvegarde : elles viennent avec l'appli.",
                fontSize = 12.5.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 24.dp))
        }
    }
    pending?.let { p ->
        val date = runCatching { java.time.LocalDateTime.parse(p.created).format(when_) }.getOrDefault(p.created)
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("Restaurer cette sauvegarde ?") },
            text = {
                Column {
                    Text("Faite le $date", fontWeight = FontWeight.Medium)
                    Text(BackupFormat.summary(p), modifier = Modifier.padding(top = 6.dp))
                    Text("Tes données actuelles seront remplacées (une copie est gardée dans l'appli).", color = c.error, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                }
            },
            confirmButton = { TextButton(onClick = { vm.restoreBackup(p); pending = null }) { Text("Restaurer") } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Annuler") } })
    }
}

@Composable
private fun Head(t: String) = Text(t, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
