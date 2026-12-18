package app.nutrifood.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.nutrifood.data.OffAccount
import app.nutrifood.net.OffContribute
import kotlinx.coroutines.launch
import java.io.File

/**
 * Ajouter à Open Food Facts un produit qu'il ne connaît pas : photos, fiche, valeurs pour 100 g.
 * [edit] : corriger la fiche d'un produit déjà connu (champs préremplis, photos facultatives).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OffAddScreen(vm: AppViewModel, barcode: String, edit: Boolean = false) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val account = remember { OffAccount(context) }
    var user by remember { mutableStateOf(account.user.orEmpty()) }
    var pw by remember { mutableStateOf(account.password.orEmpty()) }
    // Fiche connue (correction), ou produit déjà noté sur le téléphone d'après la photo de son tableau
    val known = remember(barcode, edit) { vm.db.product(barcode) }
    var name by remember { mutableStateOf(known?.name.orEmpty()) }
    var brand by remember { mutableStateOf(known?.brand.orEmpty()) }
    var quantity by remember { mutableStateOf(known?.quantity.orEmpty()) }
    val values = remember {
        fun f(v: Double?) = v?.let { if (it == Math.floor(it)) it.toLong().toString() else "%.2f".format(java.util.Locale.FRENCH, it).trimEnd('0').trimEnd(',') }.orEmpty()
        val n = known?.per100
        mutableStateOf(if (n == null) List(8) { "" } else listOf(f(n.kcal), f(n.fat), f(n.saturated), f(n.carbs), f(n.sugars), f(n.fiber), f(n.proteins), f(n.salt)))
    }
    var sending by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var photosVersion by remember { mutableIntStateOf(0) }

    // Trois photos : devant, ingrédients, tableau nutritionnel (fichiers temporaires)
    val fields = listOf("front_fr" to "Le devant", "ingredients_fr" to "Les ingrédients", "nutrition_fr" to "Le tableau nutritionnel")
    val files = remember { fields.associate { (f, _) -> f to File(context.cacheDir, "off-$barcode-$f.jpg") } }
    var shooting by remember { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok) shooting?.let { files.getValue(it).delete() }
        shooting = null; photosVersion++
    }
    fun shoot(field: String) {
        shooting = field
        camera.launch(FileProvider.getUriForFile(context, context.packageName + ".files", files.getValue(field)))
    }

    val labels = listOf("Énergie (kcal)", "Matières grasses (g)", "dont saturés (g)", "Glucides (g)", "dont sucres (g)", "Fibres (g)", "Protéines (g)", "Sel (g)")
    fun num(i: Int) = values.value[i].replace(',', '.').trim().toDoubleOrNull()
    val ready = user.isNotBlank() && pw.isNotBlank() && name.isNotBlank() && (edit || files.getValue("front_fr").exists()) && num(0) != null && sending == null

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(if (edit) "Corriger sur Open Food Facts" else "Ajouter à Open Food Facts") },
            navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (edit) "Code-barres $barcode. Corrige ce qui est faux en recopiant l'emballage : la fiche sera corrigée pour toi et pour tous les utilisateurs d'Open Food Facts."
                else "Code-barres $barcode. Une fois ajouté, le produit sera disponible pour toi et pour tous les utilisateurs d'Open Food Facts.",
                fontSize = 14.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))

            // 1. Compte
            NutriCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Person, Nutri.teal(), 36.dp); Spacer(Modifier.width(10.dp))
                    Text("1. Ton compte Open Food Facts", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                }
                Text("Gratuit. Tes ajouts sont publics et signés de ton nom d'utilisateur (licence libre ODbL). Le mot de passe reste chiffré sur ce téléphone.",
                    fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                OutlinedTextField(user, { user = it }, label = { Text("Nom d'utilisateur") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                OutlinedTextField(pw, { pw = it }, label = { Text("Mot de passe") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://world.openfoodfacts.org/cgi/user.pl"))) }) {
                    Text("Pas de compte ? En créer un")
                }
            }

            // 2. Photos
            NutriCard {
                Text("2. Les photos", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(if (edit) "Facultatif : une photo du tableau nutritionnel aide Open Food Facts à vérifier ta correction."
                    else "Le devant est obligatoire ; les ingrédients et le tableau aident beaucoup Open Food Facts.", fontSize = 13.sp, color = c.onSurfaceVariant)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fields.forEach { (f, label) ->
                        val file = files.getValue(f)
                        val bmp = remember(photosVersion, f) {
                            if (!file.exists()) null else runCatching {
                                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap()
                            }.getOrNull()
                        }
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { shoot(f) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(14.dp)).background(c.surfaceContainer),
                                contentAlignment = Alignment.Center) {
                                if (bmp != null) Image(bmp, label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                else Icon(Icons.Rounded.CameraAlt, null, tint = c.primary)
                                if (bmp != null) Icon(Icons.Rounded.CheckCircle, null, tint = c.primary, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp))
                            }
                            Text(label, fontSize = 12.sp, maxLines = 2, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }

            // 3. Fiche
            NutriCard {
                Text("3. Le produit", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                OutlinedTextField(name, { name = it }, label = { Text("Nom (ex. Yaourt nature)") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                OutlinedTextField(brand, { brand = it }, label = { Text("Marque") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(quantity, { quantity = it }, label = { Text("Quantité (ex. 4 × 125 g)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }

            // 4. Valeurs nutritionnelles
            NutriCard {
                Text("4. Valeurs pour 100 g", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text("Recopie le tableau de l'emballage (colonne « pour 100 g »), ou lis-le en photo. Laisse vide ce qui n'y est pas.", fontSize = 13.sp, color = c.onSurfaceVariant)
                val (shootLabel, reading) = rememberLabelCapture(vm, barcode) { r ->
                    photosVersion++
                    if (r == null) vm.say("Tableau illisible : essaie de plus près, bien à plat et éclairé")
                    else {
                        fun f(v: Double?) = v?.let { if (it == Math.floor(it)) it.toLong().toString() else "%.2f".format(java.util.Locale.FRENCH, it).trimEnd('0').trimEnd(',') }
                        val n = r.per100
                        val got = listOf(f(n.kcal), f(n.fat), f(n.saturated), f(n.carbs), f(n.sugars), f(n.fiber), f(n.proteins), f(n.salt))
                        values.value = values.value.mapIndexed { i, old -> got[i] ?: old }
                        vm.say("${r.found} valeurs lues : vérifie-les avec l'emballage")
                    }
                }
                TextButton(onClick = shootLabel, enabled = !reading, modifier = Modifier.padding(top = 6.dp)) {
                    Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Lire le tableau en photo")
                }
                if (reading) ReadingLabel()
                labels.chunked(2).forEachIndexed { row, pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEachIndexed { col, label ->
                            val i = row * 2 + col
                            OutlinedTextField(values.value[i], { v -> values.value = values.value.toMutableList().also { it[i] = v } },
                                label = { Text(label, maxLines = 1) }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        }
                    }
                }
            }

            error?.let { Text(it, color = c.error, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 4.dp)) }
            Button(enabled = ready, modifier = Modifier.fillMaxWidth().height(52.dp), onClick = {
                error = null
                scope.launch {
                    try {
                        sending = "Envoi de la fiche…"
                        val p = OffContribute.NewProduct(barcode, name, brand, quantity, num(0), num(1), num(2), num(3), num(4), num(5), num(6), num(7), correction = edit)
                        OffContribute.saveProduct(p, user.trim(), pw)
                        account.save(user, pw)
                        fields.forEach { (f, label) ->
                            val file = files.getValue(f)
                            if (file.exists()) { sending = "Envoi de la photo : ${label.lowercase()}…"; OffContribute.uploadPhoto(barcode, f, file, user.trim(), pw) }
                        }
                        files.values.forEach { it.delete() }
                        if (edit) {
                            // La fiche gardée sur le téléphone est relue avec les nouvelles valeurs
                            vm.product(barcode, refresh = true)
                            vm.say("Merci ! La fiche est corrigée sur Open Food Facts")
                            vm.back(); vm.back(); vm.push(Screen.ProductView(barcode))
                        } else {
                            vm.say("Merci ! Le produit est ajouté à Open Food Facts")
                            vm.back(); vm.back(); vm.push(Screen.ProductView(barcode))
                        }
                    } catch (e: Exception) {
                        error = e.message ?: "Envoi impossible"
                    } finally { sending = null }
                }
            }) {
                if (sending != null) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.onPrimary); Spacer(Modifier.width(10.dp)); Text(sending!!) }
                else { Icon(Icons.Rounded.CloudUpload, null); Spacer(Modifier.width(8.dp)); Text(if (edit) "Envoyer la correction" else "Envoyer à Open Food Facts") }
            }
            if (!ready && sending == null) Text(if (edit) "Il faut au moins : ton compte, le nom et l'énergie (kcal)." else "Il faut au moins : ton compte, la photo du devant, le nom et l'énergie (kcal).",
                fontSize = 12.5.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(24.dp))
        }
    }
}
