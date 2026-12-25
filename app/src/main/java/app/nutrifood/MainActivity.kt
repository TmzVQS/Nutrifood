package app.nutrifood

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import app.nutrifood.ui.AppleCurve
import app.nutrifood.ui.FloatingTabs
import app.nutrifood.ui.LocalBottomPad
import app.nutrifood.ui.Messages
import app.nutrifood.ui.SideTabs
import app.nutrifood.ui.glassSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
            val dark = when (vm.theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = androidx.activity.SystemBarStyle.auto(clear, clear) { dark }
                enableEdgeToEdge(bars, bars)
            }
            MaterialTheme(colorScheme = if (dark) app.nutrifood.ui.NutriDark else app.nutrifood.ui.NutriLight, typography = app.nutrifood.ui.NutriType) { App(vm) }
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

/** Où l'on est : la profondeur (pour le sens du glissement), l'écran, l'onglet dessous. */
private class Place(val depth: Int, val screen: Screen?, val tab: Tab) {
    val key: String = screen?.let { "s$depth:$it" } ?: "tab:$tab"
    override fun equals(other: Any?) = other is Place && other.key == key
    override fun hashCode() = key.hashCode()
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@androidx.compose.runtime.Composable
private fun App(vm: AppViewModel) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }
    // Retour depuis un autre onglet : l'onglet de départ d'abord, puis on quitte
    BackHandler(enabled = vm.stack.isNotEmpty() || vm.tab != Tab.JOURNAL) { if (!vm.back()) vm.tab = Tab.JOURNAL }
    val stateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val c = MaterialTheme.colorScheme
    val behind = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val typing = WindowInsets.isImeVisible
    CompositionLocalProvider(LocalContentColor provides c.onBackground) {
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background)) {
    val wide = maxWidth >= 840.dp
    Row(Modifier.fillMaxSize()) {
        if (wide) SideTabs(vm)
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
        // Un écran ouvert arrive de la droite et repart par là, comme une feuille posée sur l'autre
        val here = vm.current?.let { Place(vm.stack.size, it, vm.tab) } ?: Place(0, null, vm.tab)
        AnimatedContent(here, Modifier.fillMaxSize().then(if (vm.current == null && !wide) Modifier.glassSource(behind) else Modifier), contentKey = { it.key }, label = "écran", transitionSpec = {
            val t = tween<androidx.compose.ui.unit.IntOffset>(320, easing = AppleCurve)
            when {
                targetState.depth > initialState.depth -> (slideInHorizontally(t) { it } togetherWith slideOutHorizontally(t) { -it / 4 }).apply { targetContentZIndex = 1f }
                targetState.depth < initialState.depth -> (slideInHorizontally(t) { -it / 4 } togetherWith slideOutHorizontally(t) { it }).apply { targetContentZIndex = -1f }
                else -> EnterTransition.None togetherWith ExitTransition.None
            }.using(null)
        }) { place ->
        val current = place.screen
        // Grand écran (pliant ouvert, tablette) : contenu centré, pas plus large qu'un grand téléphone
        CompositionLocalProvider(LocalBottomPad provides if (current == null && !wide) nav + 88.dp else nav + 24.dp) {
        Box(Modifier.fillMaxSize().background(c.background), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 720.dp).fillMaxSize().then(
            if (current == null) Modifier.statusBarsPadding()
            else if (current is Screen.RecipeView || current is Screen.Cook) Modifier
            else Modifier.navigationBarsPadding()).imePadding()) {   // le clavier ne cache jamais le bas de l'écran
            // Chaque écran garde son état (recherche, ingrédients, défilement) quand on y revient avec « retour »
            stateHolder.SaveableStateProvider(place.key) {
            when (current) {
                null -> when (place.tab) {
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
        }
        if (vm.current == null && !wide && !typing) FloatingTabs(vm, behind, Modifier.align(Alignment.BottomCenter).padding(bottom = maxOf(nav, 10.dp)))
        // Au-dessus de la barre d'onglets, ou des boutons du bas d'une recette
        val low = vm.current == null && !typing && !wide || vm.current is Screen.RecipeView || vm.current is Screen.Cook
        Messages(snack, Modifier.align(Alignment.BottomCenter).imePadding().padding(bottom = if (typing) 8.dp else nav + if (low) 84.dp else 16.dp))
        }
    }
    }
    }
    // Premier lancement seulement (pas après une mise à jour : il y a déjà des données ou des favoris)
    var welcome by remember { androidx.compose.runtime.mutableStateOf(vm.needsWelcome()) }
    if (welcome && vm.current == null && vm.sharedLink == null) app.nutrifood.ui.WelcomeDialog(vm) { welcome = false; vm.app.prefs.edit().putBoolean("welcomed", true).apply() }
    vm.sharedLink?.let { link -> ImportLinkDialog(vm, link) { vm.sharedLink = null } }
}
