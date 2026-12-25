package app.nutrifood.ui

import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Edit
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import app.nutrifood.data.Levels
import app.nutrifood.data.Meals
import app.nutrifood.data.Product
import coil3.compose.AsyncImage
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** Analyse des images de la caméra : un code lu deux fois de suite à l'identique est validé. */
private class BarcodeAnalyzer(private val onCode: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val decoder = app.nutrifood.data.BarcodeDecoder()
    private var last: String? = null
    private var count = 0
    private var at = 0L

    override fun analyze(image: ImageProxy) {
        // 10 images par seconde suffisent pour lire un code ; 30 faisaient chauffer le téléphone pour rien
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - at < 95) { image.close(); return }
        at = now
        try {
            val plane = image.planes[0]
            val buf = plane.buffer
            val data = ByteArray(buf.remaining()).also { buf.get(it) }
            val text = decoder.decode(data, image.width, image.height, plane.rowStride, image.imageInfo.rotationDegrees)
            if (text != null) {
                if (text == last) { if (++count == 2) onCode(text) } else { last = text; count = 1 }
            }
        } catch (_: Exception) {
            // image illisible : on passe à la suivante
        } finally {
            image.close()
        }
    }
}

@Composable
fun ScanScreen(vm: AppViewModel, target: Screen.ScanFor? = null) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    var manual by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    // Rien de lu après un moment : conseils
    var slow by remember { mutableStateOf(false) }
    // Oublié sur cet écran : la caméra s'éteint au bout d'une minute et demie (batterie, chauffe)
    var paused by remember { mutableStateOf(false) }
    val here = vm.current == target   // la caméra s'éteint dès qu'un autre écran passe devant
    LaunchedEffect(allowed, here, paused) {
        slow = false
        if (allowed && here && !paused) { kotlinx.coroutines.delay(10_000); slow = true; kotlinx.coroutines.delay(80_000); torch = false; paused = true }
    }
    val history = remember(vm.revision) { vm.db.products(favFirst = true) }
    val c = MaterialTheme.colorScheme

    val green = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF2C9A4B), Color(0xFF14602B)))
    TitledList("Scanner", again = vm.tabAgain) {
        item(key = "camera") {
            if (target != null) TopAppBar(title = { Text(Meals.names[target.meal]) }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
            else ScreenTitle("Scanner")
            Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(26.dp)).background(if (allowed && !paused) androidx.compose.ui.graphics.SolidColor(Color.Black) else green), contentAlignment = Alignment.Center) {
                if (allowed && paused) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text("Caméra en pause pour économiser la batterie", color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    WhitePill("Reprendre") { paused = false }
                }
                else if (allowed && here) CameraPreview(torch) {
                    runCatching { context.getSystemService(android.os.Vibrator::class.java)?.vibrate(android.os.VibrationEffect.createOneShot(60, 120)) }
                    vm.onBarcode(it)
                }
                else if (!allowed) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                    Icon(Icons.Rounded.QrCodeScanner, null, Modifier.size(54.dp), tint = Color.White)
                    Text("Nutrifood a besoin de la caméra pour lire les codes-barres. Les images restent sur le téléphone.", color = Color.White, fontSize = 15.sp, lineHeight = 20.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(vertical = 14.dp))
                    WhitePill("Autoriser la caméra") { ask.launch(Manifest.permission.CAMERA) }
                }
                // Cadre de visée, et lampe
                if (allowed && !paused) {
                    Box(Modifier.fillMaxWidth(0.75f).height(110.dp).border(3.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(20.dp)))
                    Box(Modifier.align(Alignment.BottomEnd).padding(12.dp).size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (torch) Color.White else Color.Black.copy(.45f))
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { torch = !torch }, contentAlignment = Alignment.Center) {
                        Icon(if (torch) Icons.Rounded.FlashlightOff else Icons.Rounded.FlashlightOn, if (torch) "Éteindre la lampe" else "Allumer la lampe", tint = if (torch) Color.Black else Color.White)
                    }
                }
            }
            Text(if (slow) "Rien de lu pour l'instant : approche le code (10 à 20 cm), tiens-le bien droit dans le cadre, et allume la lampe s'il fait sombre. Tu peux aussi taper les chiffres."
                else "Vise le code-barres d'un produit : sa fiche s'ouvre toute seule.", fontSize = 15.sp, lineHeight = 20.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = if (slow) c.primary else c.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 14.dp))
            TextButton(onClick = { manual = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 48.dp)) { OneLine("Taper les chiffres du code-barres") }
        }
        if (history.isNotEmpty() && target == null) {
            item(key = "deja") { Section("Déjà scannés") }
            itemsIndexed(history, key = { _, x -> x.first.barcode }) { i, (p, fav) ->
                ProductRow(p, fav, i == 0, i == history.lastIndex) { vm.push(Screen.ProductView(p.barcode)) }
            }
        }
    }
    if (manual) {
        var code by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { manual = false }, title = { Text("Code-barres") },
            text = {
                OutlinedTextField(code, { v -> code = v.filter { it.isDigit() }.take(13) }, label = { Text("8 ou 13 chiffres sous le code") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = code.length >= 8 && !Levels.validBarcode(code),
                    supportingText = { if (code.length >= 8 && !Levels.validBarcode(code)) Text("Ce code n'est pas valable : vérifie les chiffres") })
            },
            confirmButton = { TextButton(enabled = Levels.validBarcode(code), onClick = { manual = false; vm.onBarcode(code) }) { Text("Voir le produit") } })
    }
}

@Composable
private fun WhitePill(label: String, onClick: () -> Unit) =
    Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 24.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, color = Color(0xFF19713A), fontWeight = FontWeight.SemiBold)
    }

@Composable
private fun CameraPreview(torch: Boolean, onCode: (String) -> Unit) {
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    // Mode « compatible » (TextureView) : avec un SurfaceView, l'aperçu reste noir dans un cadre arrondi de Compose
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            provider = future.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                    .setResolutionStrategy(androidx.camera.core.resolutionselector.ResolutionStrategy(android.util.Size(1280, 720),
                        androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
                .build()
                .also { it.setAnalyzer(executor, BarcodeAnalyzer { code -> view.post { onCode(code) } }) }
            runCatching {
                provider?.unbindAll()
                camera = provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { provider?.unbindAll() }; executor.shutdown() }
    }
    AndroidView({ view }, Modifier.fillMaxSize())
}

@Composable
fun NutriScoreBadge(grade: String?, size: Int = 34) {
    val colors = mapOf("a" to Color(0xFF038141), "b" to Color(0xFF85BB2F), "c" to Color(0xFFFECB02), "d" to Color(0xFFEE8100), "e" to Color(0xFFE63E11))
    val g = grade ?: return
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(8.dp)).background(colors[g] ?: Color.Gray), contentAlignment = Alignment.Center) {
        Text(g.uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size / 2).sp)
    }
}

@Composable
private fun ProductRow(p: Product, fav: Boolean, first: Boolean, last: Boolean, onClick: () -> Unit) {
    GroupRow(first, last, inset = 80.dp, onClick = onClick) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            p.image?.let { AsyncImage(it, null, Modifier.size(52.dp), contentScale = ContentScale.Crop) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, fontSize = 16.sp, lineHeight = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(p.brand, p.quantity, p.per100.kcal?.let { "${it.roundToInt()} kcal/100 g" }).joinToString(" · "),
                fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (fav) Icon(Icons.Rounded.Favorite, "Favori", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        NutriScoreBadge(p.nutriScore, 30)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductScreen(vm: AppViewModel, barcode: String) {
    var refresh by remember { mutableIntStateOf(0) }
    val result by produceState<Result<Product?>?>(null, barcode, refresh) { value = null; value = vm.product(barcode, refresh > 0 || vm.db.product(barcode) == null) }
    val c = MaterialTheme.colorScheme
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val favs = remember(vm.revision) { vm.db.products().filter { it.second }.map { it.first.barcode }.toSet() }
    val p = result?.getOrNull()
    val target = vm.scanTarget   // ouvert depuis un repas du journal : le jour et le repas sont déjà choisis

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Produit") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            actions = {
                if (p != null) {
                    IconButton(onClick = { vm.db.setProductFavorite(barcode, barcode !in favs); vm.changed() }) {
                        if (barcode in favs) Icon(Icons.Rounded.Favorite, "Retirer des favoris", tint = c.tertiary) else Icon(Icons.Rounded.FavoriteBorder, "Favori")
                    }
                    MoreMenu(listOf(
                        MenuItem("Mettre à jour la fiche", Icons.Rounded.Refresh) { refresh++ },
                        MenuItem("Corriger les valeurs", Icons.Outlined.Edit) { vm.push(Screen.OffAdd(barcode, edit = true)) },
                        MenuItem("Retirer de l'historique", Icons.Outlined.Delete, danger = true) { deleting = true },
                    ))
                }
            })
        when {
            result == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            result!!.isFailure -> Column(Modifier.padding(24.dp)) {
                Text("Impossible de lire la fiche : ${app.nutrifood.update.friendly(result!!.exceptionOrNull()!!)}")
                Button(onClick = { refresh++ }, modifier = Modifier.padding(top = 12.dp)) { Text("Réessayer") }
            }
            p == null -> Column(Modifier.padding(24.dp)) {
                Text("Produit inconnu (code $barcode)", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text("Open Food Facts ne connaît pas encore ce produit. Ajoute-le en quelques photos : il sera ensuite disponible pour toi et pour tout le monde.",
                    modifier = Modifier.padding(top = 8.dp))
                Button(onClick = { vm.push(Screen.OffAdd(barcode)) }, modifier = Modifier.padding(top = 12.dp)) {
                    Text("Ajouter ce produit")
                }
                // Le noter tout de suite, sans compte : le tableau nutritionnel lu en photo, sur le téléphone
                var read by remember { mutableStateOf<app.nutrifood.data.NutritionLabel.Result?>(null) }
                val (shoot, busy) = rememberLabelCapture(vm, barcode) { r -> if (r == null) vm.say("Tableau illisible : essaie de plus près, bien à plat et éclairé") else read = r }
                Text("Pour le noter tout de suite dans ton journal :", modifier = Modifier.padding(top = 20.dp), fontSize = 14.sp, lineHeight = 19.sp)
                TextButton(onClick = shoot, enabled = !busy, modifier = Modifier.padding(top = 6.dp)) {
                    Icon(Icons.Rounded.CameraAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Lire le tableau nutritionnel en photo")
                }
                if (busy) ReadingLabel()
                read?.let { r ->
                    LabelProductDialog(barcode, r.per100, onDismiss = { read = null }) { prod ->
                        read = null
                        vm.db.saveProduct(prod); vm.changed(); refresh++
                        vm.say("Produit enregistré sur ton téléphone : tu peux le noter")
                    }
                }
            }
            else -> ProductDetails(vm, p, if (target != null) "Ajouter au ${Meals.names[target.meal].lowercase()}".replace("au collations", "aux collations") else "Ajouter au journal") { adding = true }
        }
    }
    if (adding && p != null) AddProductDialog(p, askMeal = target == null, onDismiss = { adding = false }) { meal, grams ->
        vm.addFood(target?.day ?: LocalDate.now(), target?.meal ?: meal, p.name + (p.brand?.let { " ($it)" } ?: ""), grams, p.per100, "produit:${p.barcode}"); adding = false
        if (target != null) vm.closeScan()
    }
    if (deleting) Alert(danger = true, onDismissRequest = { deleting = false }, title = { Text("Retirer de l'historique ?") },
        confirmButton = { TextButton(onClick = { vm.db.deleteProduct(barcode); vm.changed(); deleting = false; vm.back() }) { Text("Retirer") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Annuler") } })
}

@Composable
private fun ProductDetails(vm: AppViewModel, p: Product, addLabel: String, onAdd: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(168.dp).clip(RoundedCornerShape(26.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                if (p.image != null) AsyncImage(p.image, null, Modifier.size(168.dp).padding(8.dp), contentScale = ContentScale.Fit) else Text("🛒", fontSize = 60.sp)
            }
            val mid = androidx.compose.ui.text.style.TextAlign.Center
            Text(p.name, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, textAlign = mid, modifier = Modifier.padding(top = 14.dp))
            Text(listOfNotNull(p.brand, p.quantity).joinToString(" · "), color = c.onSurfaceVariant, textAlign = mid)
            Text(p.barcode, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
        }
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) { Text(addLabel) }
        MenuCard(inset = 68.dp) {
            InfoRow({ if (p.nutriScore != null) NutriScoreBadge(p.nutriScore, 38) else Mark("?", Color(0xFF8A8A90)) }, if (p.nutriScore != null) "Nutri-Score ${p.nutriScore.uppercase()}" else "Nutri-Score non calculé",
                when (p.nutriScore) { "a" -> "Très bonne qualité nutritionnelle"; "b" -> "Bonne qualité nutritionnelle"; "c" -> "Qualité moyenne"
                    "d" -> "Qualité médiocre : à limiter"; null -> "Pas assez d'informations sur la fiche"; else -> "Mauvaise qualité nutritionnelle : à limiter" })
            p.nova?.let { n -> InfoRow({ Mark("$n", when (n) { 1 -> Color(0xFF038141); 2 -> Color(0xFFB38600); 3 -> Color(0xFFD26A00); else -> Color(0xFFD9442B) }) }, "NOVA $n",
                when (n) { 1 -> "Aliment brut ou peu transformé"; 2 -> "Ingrédient culinaire"; 3 -> "Aliment transformé"; else -> "Ultra-transformé" }) }
            // Autres indicateurs d'Open Food Facts
            p.ecoScore?.let { InfoRow({ Mark("🌍", c.surfaceContainerHigh) }, "Green-Score ${it.replace("-plus", "+").uppercase()}", "Impact environnemental") }
            val extra = listOfNotNull(
                p.palmOil?.let { if (it) "Contient de l'huile de palme" else "Sans huile de palme" },
                when { p.vegan == true -> "Végétalien"; p.vegetarian == true -> "Végétarien"; p.vegetarian == false -> "Non végétarien"; else -> null },
            )
            if (extra.isNotEmpty()) InfoRow({ Mark("🌿", c.surfaceContainerHigh) }, extra.first(), extra.getOrNull(1))
        }
        // Conseils selon mon profil (allergies, régime, objectif)
        val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
        val tips = remember(p, profile) { app.nutrifood.data.Advice.product(p, profile) }
        if (tips.isNotEmpty()) NutriCard(Modifier.padding(top = 14.dp)) {
            Text("Pour toi (${profile.goal.label.lowercase()})", fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
            tips.forEach { TipRow(it) }
        }

        Section0("Pour 100 g")
        MenuCard(inset = 16.dp) {
        NutriLine("Énergie", p.per100.kcal, "kcal", null)
        NutriLine("Matières grasses", p.per100.fat, "g", p.per100.fat?.let { Levels.fat(it) })
        NutriLine("  dont saturées", p.per100.saturated, "g", p.per100.saturated?.let { Levels.saturated(it) })
        NutriLine("Glucides", p.per100.carbs, "g", null)
        NutriLine("  dont sucres", p.per100.sugars, "g", p.per100.sugars?.let { Levels.sugars(it) })
        NutriLine("Fibres", p.per100.fiber, "g", null)
        NutriLine("Protéines", p.per100.proteins, "g", null)
        NutriLine("Sel", p.per100.salt, "g", p.per100.salt?.let { Levels.salt(it) })
        }
        // Valeurs fausses ou manquantes : corrigées sur Open Food Facts, pour soi et pour tout le monde
        TextButton(onClick = { vm.push(Screen.OffAdd(p.barcode, edit = true)) }, modifier = Modifier.padding(top = 10.dp)) {
            Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Valeurs fausses ? Corriger sur Open Food Facts")
        }
        Text("Open Food Facts est l'encyclopédie libre des aliments d'où viennent ces valeurs : ta correction sert à tout le monde.", fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp))
        if (p.allergens.isNotEmpty()) { Section0("Allergènes"); NutriCard { Text(p.allergens.joinToString(", ").replaceFirstChar { it.uppercase() }, color = c.error) } }
        if (p.additives.isNotEmpty()) { Section0("Additifs (${p.additives.size})"); NutriCard { Text(p.additives.joinToString(", ")) } }
        p.ingredients?.let { Section0("Ingrédients"); NutriCard { Text(it, fontSize = 15.sp, lineHeight = 21.sp) } }
        Better(vm, p)
        Text("Données : Open Food Facts (licence ODbL), complétées par ses contributeurs.", fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 20.dp))
    }
}

/** Produits mieux notés de la même catégorie. */
@Composable
private fun Better(vm: AppViewModel, p: Product) {
    if (p.nutriScore == null || p.nutriScore == "a" || p.categories.isEmpty()) return
    var asked by remember(p.barcode) { mutableStateOf(false) }
    if (!asked) { OutlinedButton(onClick = { asked = true }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Voir des produits similaires mieux notés") }; return }
    val result by produceState<Result<List<Product>>?>(null, p.barcode) { value = vm.better(p) }
    Section0("Mieux notés dans la même catégorie")
    val list = result?.getOrNull()
    when {
        result == null -> CircularProgressIndicator(Modifier.padding(8.dp))
        list == null -> Text("Recherche indisponible pour l'instant : ${app.nutrifood.update.friendly(result!!.exceptionOrNull()!!)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        list.isEmpty() -> Text("Aucun produit mieux noté dans cette catégorie.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else -> list.take(10).forEach { b ->
            LinkCard({ vm.push(Screen.ProductView(b.barcode)) }, icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight) {
                NutriScoreBadge(b.nutriScore, 28); Spacer(Modifier.width(10.dp))
                Text(b.name + (b.brand?.let { " · $it" } ?: ""), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Section0(t: String) = Text(t, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 10.dp))

@Composable
private fun NutriLine(label: String, v: Double?, unit: String, level: Levels.Level?) {
    val color = when (level) { Levels.Level.LOW -> Color(0xFF2E9E5B); Levels.Level.MEDIUM -> Color(0xFFE0A100); Levels.Level.HIGH -> Color(0xFFD9442B); null -> Color.Transparent }
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(start = if (label.startsWith(" ")) 32.dp else 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label.trim(), color = if (label.startsWith(" ")) c.onSurfaceVariant else c.onSurface, modifier = Modifier.weight(1f))
        if (level != null) {
            Box(Modifier.size(9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color)); Spacer(Modifier.width(6.dp))
            Text(when (level) { Levels.Level.LOW -> "faible"; Levels.Level.MEDIUM -> "modéré"; Levels.Level.HIGH -> "élevé" }, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
        }
        Text(v?.let { (if (it < 10) "%.1f".format(java.util.Locale.FRENCH, it) else it.roundToInt().toString()) + " $unit" } ?: "—", fontWeight = FontWeight.SemiBold)
    }
}

/** Carré de couleur avec un chiffre ou un signe, au début d'une ligne. */
@Composable
private fun Mark(t: String, color: Color) = Box(Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)).background(color), contentAlignment = Alignment.Center) { OneLine(t, androidx.compose.ui.text.TextStyle(color = Color.White, fontWeight = FontWeight.Bold), 19.sp) }

@Composable
private fun InfoRow(mark: @Composable () -> Unit, title: String, detail: String?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        mark(); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Text(title); if (detail != null) Text(detail, fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Quantité mangée d'un produit (portion indiquée sur l'emballage proposée). */
@Composable
private fun AddProductDialog(p: Product, askMeal: Boolean, onDismiss: () -> Unit, onDone: (Int, Double) -> Unit) {
    var meal by remember { mutableIntStateOf(mealNow()) }
    var grams by remember { mutableStateOf(((p.servingGrams ?: 100.0).roundToInt()).toString()) }
    val g = grams.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 5000 }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ajouter au journal") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(grams, { grams = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(6) }, label = { Text("Quantité (g ou ml)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = { Text(listOfNotNull(p.servingGrams?.let { "Portion : ${it.roundToInt()} g" },
                        g?.let { x -> p.per100.kcal?.let { "≈ ${(it * x / 100).roundToInt()} kcal" } }).joinToString(" · ")) })
                GramChips(g, p.servingGrams, "1 portion") { grams = it.roundToInt().toString() }
                if (askMeal) { GroupLabel("Repas"); Choices(Meals.names.mapIndexed { i, n -> i to n }, meal) { meal = it } }
            }
        },
        confirmButton = { Button(enabled = g != null && g > 0, onClick = { onDone(meal, g!!) }) { Text("Ajouter") } })
}
