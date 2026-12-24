package app.nutrifood

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.nutrifood.ui.AddFoodScreen
import app.nutrifood.ui.AppViewModel
import app.nutrifood.ui.CookScreen
import app.nutrifood.ui.EditRecipeScreen
import app.nutrifood.ui.ImportLinkDialog
import app.nutrifood.ui.JournalScreen
import app.nutrifood.ui.MoreScreen
import app.nutrifood.ui.MyRecipesScreen
import app.nutrifood.ui.PantryScreen
import app.nutrifood.ui.ProductScreen
import app.nutrifood.ui.RecipeScreen
import app.nutrifood.ui.RecipesScreen
import app.nutrifood.ui.ScanScreen
import app.nutrifood.ui.Screen
import app.nutrifood.ui.SettingsScreen
import app.nutrifood.ui.ShoppingScreen
import app.nutrifood.ui.Tab
import app.nutrifood.ui.WeekScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        (application as NutrifoodApp).onOpened()
        // Écran tourné ou recréé : le fichier ou le lien a déjà été traité
        if (savedInstanceState == null) handle(intent)
        setContent {
            // Les couleurs de NutriFood (et non celles du fond d'écran, souvent ternes)
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) app.nutrifood.ui.NutriDark else app.nutrifood.ui.NutriLight) { App(vm) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() { super.onStart(); vm.followToday(); vm.updater.onAppVisible(); vm.syncPull(); vm.reread() }
    override fun onStop() { super.onStop(); vm.updater.onAppHidden(); vm.syncFlush() }

    /** « Partager » un lien de recette vers Nutrifood, ouvrir un fichier de recettes, ou un bouton du widget. */
    private fun handle(i: Intent?) {
        i?.getStringExtra(app.nutrifood.widget.DayWidgets.EXTRA_OPEN)?.let { what ->
            vm.followToday()
            vm.stack.clear()
            when (what) {
                "scanner" -> vm.tab = Tab.SCAN
                "recette" -> { vm.tab = Tab.RECIPES; i.getStringExtra("recette")?.let { vm.push(app.nutrifood.ui.Screen.RecipeView(it)) } }
                "repas" -> { vm.tab = Tab.JOURNAL; vm.day = java.time.LocalDate.now(); vm.push(app.nutrifood.ui.Screen.AddFood(java.time.LocalDate.now(), i.getIntExtra("repas", 1))) }
                else -> { vm.tab = Tab.JOURNAL; vm.day = java.time.LocalDate.now() }
            }
            return
        }
        when (i?.action) {
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { t ->
                Regex("""https?://\S+""").find(t)?.value?.let { vm.sharedLink = it; vm.tab = Tab.RECIPES }
            }
            Intent.ACTION_VIEW -> i.data?.let { uri -> lifecycleScope.launch { vm.importFile(uri) } }
        }
    }
}

@androidx.compose.runtime.Composable
private fun App(vm: AppViewModel) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }
    // Retour depuis un autre onglet : l'onglet de départ d'abord, puis on quitte
    BackHandler(enabled = vm.stack.isNotEmpty() || vm.tab != Tab.RECIPES) { if (!vm.back()) vm.tab = Tab.RECIPES }
    val current = vm.current
    val stateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    // Marges des barres du système appliquées une seule fois : par les barres du haut des écrans, la barre d'onglets, ou ici
    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (current == null) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
                val icons = mapOf(Tab.RECIPES to Icons.AutoMirrored.Rounded.MenuBook, Tab.SCAN to Icons.Rounded.QrCodeScanner, Tab.JOURNAL to Icons.Rounded.Today,
                    Tab.SHOPPING to Icons.Rounded.ShoppingCart, Tab.MORE to Icons.Rounded.MoreHoriz)
                Tab.entries.forEach { t ->
                    NavigationBarItem(vm.tab == t, { vm.tab = t }, icon = { Icon(icons.getValue(t), null) }, label = { app.nutrifood.ui.OneLine(t.label, androidx.compose.material3.LocalTextStyle.current) },
                        colors = androidx.compose.material3.NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer, selectedTextColor = MaterialTheme.colorScheme.primary))
                }
            }
        },
    ) { pad ->
        // Grand écran (pliant ouvert, tablette) : contenu centré, pas plus large qu'un grand téléphone
        Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
        Box(Modifier.widthIn(max = androidx.compose.ui.unit.Dp(720f)).fillMaxSize().then(
            if (current == null) Modifier.statusBarsPadding()
            else if (current is Screen.RecipeView || current is Screen.Cook) Modifier
            else Modifier.navigationBarsPadding()).imePadding()) {   // le clavier ne cache jamais le bas de l'écran
            // Chaque écran garde son état (recherche, ingrédients, défilement) quand on y revient avec « retour »
            stateHolder.SaveableStateProvider(current?.let { "s${vm.stack.size}:$it" } ?: "tab:${vm.tab}") {
            when (current) {
                null -> when (vm.tab) {
                    Tab.RECIPES -> RecipesScreen(vm)
                    Tab.SCAN -> ScanScreen(vm)
                    Tab.JOURNAL -> JournalScreen(vm, snack)
                    Tab.SHOPPING -> ShoppingScreen(vm)
                    Tab.MORE -> MoreScreen(vm)
                }
                is Screen.RecipeView -> RecipeScreen(vm, current.id)
                is Screen.Cook -> CookScreen(vm, current.id, current.servings, current.base)
                is Screen.ProductView -> ProductScreen(vm, current.barcode)
                is Screen.AddFood -> AddFoodScreen(vm, current.day, current.meal)
                is Screen.MealCheck -> app.nutrifood.ui.MealCheckScreen(vm, current.day, current.meal)
                Screen.ReceiptCheck -> app.nutrifood.ui.ReceiptCheckScreen(vm)
                is Screen.EditRecipe -> EditRecipeScreen(vm, current.id)
                is Screen.Suggest -> app.nutrifood.ui.SuggestScreen(vm, current.id)
                Screen.Pantry -> PantryScreen(vm)
                Screen.Week -> WeekScreen(vm)
                Screen.MyRecipes -> MyRecipesScreen(vm)
                Screen.Settings -> SettingsScreen(vm)
                Screen.Help -> app.nutrifood.ui.HelpScreen(vm)
                Screen.Profile -> app.nutrifood.ui.ProfileScreen(vm)
                Screen.Advice -> app.nutrifood.ui.AdviceScreen(vm)
                Screen.Stores -> app.nutrifood.ui.StoresScreen(vm)
                is Screen.Community -> app.nutrifood.ui.CommunityScreen(vm)
                is Screen.SharedRecipe -> app.nutrifood.ui.SharedRecipeScreen(vm, current.id)
                is Screen.Account -> app.nutrifood.ui.AccountScreen(vm, current.thenBack)
                is Screen.ScanFor -> ScanScreen(vm, current)
                Screen.Stats -> app.nutrifood.ui.StatsScreen(vm)
                Screen.Micros -> app.nutrifood.ui.MicrosScreen(vm)
                Screen.Backup -> app.nutrifood.ui.BackupScreen(vm)
                is Screen.OffAdd -> app.nutrifood.ui.OffAddScreen(vm, current.barcode, current.edit)
            }
            }
        }
        }
    }
    // Premier lancement seulement (pas après une mise à jour : il y a déjà des données ou des favoris)
    var welcome by remember { androidx.compose.runtime.mutableStateOf(vm.needsWelcome()) }
    if (welcome && current == null && vm.sharedLink == null) app.nutrifood.ui.WelcomeDialog(vm) { welcome = false; vm.app.prefs.edit().putBoolean("welcomed", true).apply() }
    vm.sharedLink?.let { link -> ImportLinkDialog(vm, link) { vm.sharedLink = null } }
}
