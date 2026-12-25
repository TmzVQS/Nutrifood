package app.nutrifood.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.nutrifood.ocr.LabelReader
import app.nutrifood.data.Text
import app.nutrifood.data.Receipt
import app.nutrifood.data.MealPhrase
import app.nutrifood.NutrifoodApp
import app.nutrifood.ai.MealVision
import app.nutrifood.data.BackupFormat
import app.nutrifood.data.BackupWorker
import app.nutrifood.data.Ciqual
import app.nutrifood.data.EntryInfo
import app.nutrifood.data.Stats
import app.nutrifood.data.CiqualFood
import app.nutrifood.data.JournalEntry
import app.nutrifood.data.Habit
import app.nutrifood.data.Micro
import app.nutrifood.data.Micros
import app.nutrifood.data.MenuPlanner
import app.nutrifood.data.RecipeSearch
import app.nutrifood.data.Health
import app.nutrifood.widget.DayWidgets
import app.nutrifood.data.Meals
import app.nutrifood.data.Levels
import app.nutrifood.data.Nutrients
import app.nutrifood.data.OpenFoodFacts
import app.nutrifood.data.Planned
import app.nutrifood.data.Pli
import app.nutrifood.carnet.Carnet
import app.nutrifood.carnet.AppInfo as CarnetApp
import app.nutrifood.data.Profile
import app.nutrifood.data.Targets
import app.nutrifood.data.Product
import app.nutrifood.data.Quantities
import app.nutrifood.data.Recipe
import app.nutrifood.data.ReportPdf
import app.nutrifood.data.Reports
import app.nutrifood.data.RecipeNutrition
import app.nutrifood.data.ShoppingItem
import app.nutrifood.data.ShopsWorker
import app.nutrifood.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate

/** Écrans au-dessus des onglets. */
sealed interface Screen {
    data class RecipeView(val id: String) : Screen
    data class Cook(val id: String, val servings: Int, val base: Int) : Screen
    data class ProductView(val barcode: String) : Screen
    data class AddFood(val day: LocalDate, val meal: Int) : Screen
    /** Vérifier un repas écrit en une phrase (lignes dans [AppViewModel.mealLines]) avant de l'ajouter au journal. */
    data class MealCheck(val day: LocalDate, val meal: Int) : Screen
    /** Vérifier ce qui a été lu sur un ticket de caisse ([AppViewModel.receipt]) avant de l'ajouter au placard. */
    data object ReceiptCheck : Screen
    data class EditRecipe(val id: String?) : Screen
    /** Proposer une correction (texte ou photo) d'une recette de base ou de la communauté. */
    data class Suggest(val id: String) : Screen
    data object Pantry : Screen
    data object Week : Screen
    data object MyRecipes : Screen
    /** Recettes partagées ; [mine] : seulement les miennes. */
    data class Community(val mine: Boolean = false) : Screen
    /** Une recette partagée, en pleine page (l'objet est dans [AppViewModel.shared]). */
    data class SharedRecipe(val id: String) : Screen
    /** Connexion ou mon compte ; [thenBack] : revenir d'où l'on vient une fois connecté (publier, noter, corriger). */
    data class Account(val thenBack: Boolean = false) : Screen
    /** Scanner un produit pour un repas précis, depuis « Ajouter un aliment ». */
    data class ScanFor(val day: LocalDate, val meal: Int) : Screen
    data object Settings : Screen
    data object Profile : Screen
    data object Advice : Screen
    data object Stats : Screen
    data object Micros : Screen
    data object Backup : Screen
    data object Help : Screen
    data object Stores : Screen
    /** Ajouter un produit inconnu à Open Food Facts, ou [edit] : corriger la fiche d'un produit connu. */
    data class OffAdd(val barcode: String, val edit: Boolean = false) : Screen
}

enum class Tab(val label: String) { JOURNAL("Journal"), RECIPES("Recettes"), SHOPPING("Courses"), MORE("Profil"), SCAN("Scanner") }

/** Recettes de la communauté déjà chargées, avec la recherche et le tri choisis. */
class SharedList {
    val items = mutableStateListOf<app.nutrifood.net.Community.Shared>()
    var query by mutableStateOf("")
    var sort by mutableStateOf(app.nutrifood.net.Community.Sort.RECENT)
    var end by mutableStateOf(false)
    /** Recherche, tri et compte auxquels [items] correspond. */
    var loaded: String? = null
    fun reset(mine: Boolean) {
        items.clear(); query = ""; end = false; loaded = null
        sort = if (mine) app.nutrifood.net.Community.Sort.MINE else app.nutrifood.net.Community.Sort.RECENT
    }
    fun update(s: app.nutrifood.net.Community.Shared) { val i = items.indexOfFirst { it.id == s.id }; if (i >= 0) items[i] = s }
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val app = application as NutrifoodApp
    val db get() = app.db
    val recipes get() = app.recipes
    val updater: Updater get() = app.updater

    var tab by mutableStateOf(Tab.JOURNAL)
    /** Onglet touché alors qu'on y est déjà : l'écran revient à son début. */
    var tabAgain by mutableStateOf(0)
        private set
    fun selectTab(t: Tab) { if (t == tab) tabAgain++ else tab = t }
    /** Apparence choisie : « auto » (suit le téléphone), « light » ou « dark ». */
    var theme by mutableStateOf((application as NutrifoodApp).prefs.getString("theme", "auto") ?: "auto")
        private set
    fun chooseTheme(t: String) { theme = t; app.prefs.edit().putString("theme", t).apply() }
    /** Liste des recettes partagées : gardée ici pour la retrouver telle quelle en revenant d'une recette. */
    val shared = SharedList()
    fun openCommunity(mine: Boolean = false) { shared.reset(mine); push(Screen.Community(mine)) }
    val stack = mutableStateListOf<Screen>()
    val current: Screen? get() = stack.lastOrNull()

    /** Vient d'être installée (jamais mise à jour) et bienvenue pas encore montrée. */
    fun needsWelcome(): Boolean = !app.prefs.getBoolean("welcomed", false) &&
        runCatching { app.packageManager.getPackageInfo(app.packageName, 0).let { it.firstInstallTime == it.lastUpdateTime } }.getOrDefault(false)

    fun push(s: Screen) { stack += s }
    fun back(): Boolean = if (stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); true } else false

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()
    fun say(m: String) { _messages.tryEmit(m) }

    /** Change à chaque modification de la base : les écrans relisent. */
    var revision by mutableStateOf(0)
        private set
    /** Retour dans l'appli : relire ce que le widget a pu changer (eau), sans rien renvoyer. */
    fun reread() { revision++ }

    fun changed() { revision++; syncSoon(); DayWidgets.refresh(app); healthSoon() }

    // ------------------------------------------------------------------ Santé Connect

    private var healthJob: kotlinx.coroutines.Job? = null
    /** Repas envoyés à Santé Connect 5 s après le dernier changement (seulement les jours modifiés). */
    private fun healthSoon() {
        if (!app.health.writeMeals) return
        healthJob?.cancel()
        healthJob = viewModelScope.launch { kotlinx.coroutines.delay(5000); runCatching { app.health.pushMeals(db) } }
    }

    /** Activité du jour (Santé Connect) : au plus toutes les 15 min, l'appli ouverte. Le budget du jour et le widget suivent. */
    fun refreshActivity(force: Boolean = false) = viewModelScope.launch {
        val changed = runCatching { app.health.refreshActivity(app.profile.profile.value, force) }.getOrDefault(false)
        if (changed) { revision++; DayWidgets.refresh(app) }
    }

    /** Calories du jour : l'objectif, plus le bonus d'activité s'il est activé. */
    fun kcalBudget(day: LocalDate): Int = app.goals.values.value.kcal + app.health.bonusKcal(day)

    // ------------------------------------------------------------------ mes données sur mon compte (facultatif)

    private var syncJob: kotlinx.coroutines.Job? = null
    /** Après un changement : la copie du compte est envoyée 4 s plus tard (les changements rapprochés partent ensemble). */
    private fun syncSoon() {
        val s = app.sync
        if (!s.on || s.applying) return
        s.markDirty()
        syncJob?.cancel()
        syncJob = viewModelScope.launch { kotlinx.coroutines.delay(4000); s.push() }
    }
    /** Reprend la copie du compte si elle a changé ailleurs (à l'ouverture, au retour dans l'appli). */
    private var pulling = false
    fun syncPull() = viewModelScope.launch {
        if (pulling || !app.sync.on) return@launch
        pulling = true
        val replaced = try { app.sync.pull() } finally { pulling = false }
        if (replaced) { afterRestore(); say("Données reprises de ton compte (modifiées ailleurs)") }
    }
    /** Après une reprise des données du compte : écrans relus, sans renvoyer la copie. */
    suspend fun afterRestore() { withContext(Dispatchers.IO) { app.facts.invalidate(); runCatching { app.facts.ensure() } }; revision++; DayWidgets.refresh(app) }
    /** En quittant l'appli : envoie la copie (aussi les réglages, profil et objectifs, qui ne passent pas par changed()). */
    fun syncFlush() {
        if (app.sync.on && !app.sync.applying) { syncJob?.cancel(); viewModelScope.launch { app.sync.pushIfChanged() } }
        if (app.health.writeMeals) { healthJob?.cancel(); viewModelScope.launch { runCatching { app.health.pushMeals(db) } } }
    }

    init {
        viewModelScope.launch { recipes.load() }
        viewModelScope.launch(Dispatchers.Default) { runCatching { app.foods.all } } // préchargé pour la recherche
        // Valeurs, allergènes et régime de chaque recette (calculés une fois, puis gardés)
        viewModelScope.launch { runCatching { app.facts.ensure() } }
        if (app.prefs.getBoolean("autoUpdate", !updater.fromStore)) viewModelScope.launch { updater.check() }
        // Compte de la communauté : profil à jour (pseudo, rôle, suspension) et visite notée
        viewModelScope.launch { app.community.opened() }
        // Corrections acceptées des recettes de base (gardées pour le hors-connexion)
        if (app.community.available) viewModelScope.launch {
            runCatching {
                val before = recipes.overridesStamp
                recipes.setOverrides(app.community.overrides())
                if (recipes.overridesStamp != before) { app.facts.invalidate(); app.facts.ensure() }   // ingrédients corrigés : valeurs à refaire
            }
        }
    }

    // ------------------------------------------------------------------ recettes

    fun recipe(id: String): Recipe? = recipes.get(id)

    /** Ajoute les ingrédients (à la bonne quantité) à la liste de courses. */
    fun addToShopping(r: Recipe, lines: List<String>, factor: Double) = viewModelScope.launch(Dispatchers.IO) {
        val n = db.addShopping(lines.map { Quantities.scale(it, factor) }, r.title)
        if (n > 0) ShopsWorker.enqueue(app)
        withContext(Dispatchers.Main) {
            changed()
            say(when (n) { 0 -> "Déjà dans la liste de courses"; 1 -> "1 ingrédient ajouté aux courses"; else -> "$n ingrédients ajoutés aux courses" })
        }
    }

    /** Valeurs d'une portion (estimation à partir des ingrédients). */
    suspend fun nutrition(r: Recipe): RecipeNutrition.Estimate = withContext(Dispatchers.Default) { RecipeNutrition.estimate(r, app.foods.index) }

    fun ateRecipe(r: Recipe, day: LocalDate, meal: Int, portions: Double) = viewModelScope.launch {
        val e = nutrition(r)
        withContext(Dispatchers.IO) {
            db.addEntry(day, meal, r.title + if (portions != 1.0) " (×${Quantities.format(portions)})" else "", 0.0,
                e.perServing.times(100.0 * portions), "recette:${r.id}")
        }
        changed(); say("Ajouté au journal")
    }

    /** Recherche « avec mes ingrédients » demandée depuis le placard. */
    var pantrySearch by mutableStateOf<List<String>?>(null)

    /** Lien de recette reçu par « Partager » (importé à l'ouverture). */
    var sharedLink by mutableStateOf<String?>(null)

    /** Importe un fichier de recettes (.json). */
    suspend fun importFile(uri: android.net.Uri) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val text = app.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() } ?: error("Fichier illisible")
                val list = recipes.parseFile(text)
                if (list.isEmpty()) error("Aucune recette dans ce fichier")
                recipes.saveOwn(list)
            }
        }
        result.onSuccess { n -> say(if (n == 1) "1 recette importée" else "$n recettes importées") }
            .onFailure { say("Import impossible : ${it.message}") }
    }

    fun saveRecipe(r: Recipe) = viewModelScope.launch { saveRecipeNow(r) }

    private fun refreshFacts() { app.facts.invalidate(); viewModelScope.launch { runCatching { app.facts.ensure() } } }

    /** Enregistre et attend que la recette soit dans la liste (pour l'ouvrir juste après). */
    suspend fun saveRecipeNow(r: Recipe) { withContext(Dispatchers.IO) { recipes.saveOwn(listOf(r)) }; say("Recette enregistrée"); refreshFacts() }

    fun deleteRecipe(id: String) = viewModelScope.launch(Dispatchers.IO) { recipes.deleteOwn(id) }

    suspend fun importFromWeb(url: String): Result<Recipe> = runCatching { recipes.fromWeb(url) }

    // ------------------------------------------------------------------ produits

    /** Fiche d'un produit : celle gardée si on l'a déjà vu, puis mise à jour depuis Open Food Facts. */
    suspend fun product(barcode: String, refresh: Boolean): Result<Product?> = withContext(Dispatchers.IO) {
        val cached = db.product(barcode)
        if (cached != null && !refresh) return@withContext Result.success(cached)
        runCatching { OpenFoodFacts.product(barcode) }.map { p ->
            if (p != null) db.saveProduct(p)
            p ?: cached
        }.recoverCatching { if (cached != null) cached else throw it }
    }

    /** Repas pour lequel on scanne (null : simple curiosité, depuis l'onglet Scanner). */
    val scanTarget: Screen.ScanFor? get() = stack.lastOrNull { it is Screen.ScanFor } as? Screen.ScanFor
    /** Produit scanné noté dans le repas choisi : retour direct au journal. */
    fun closeScan() { while (stack.isNotEmpty() && current !is Screen.AddFood) back(); back() }

    fun onBarcode(code: String) {
        if (!Levels.validBarcode(code)) { say("Code-barres illisible, réessaie"); return }
        if (current !is Screen.ProductView) push(Screen.ProductView(code))
    }

    suspend fun better(p: Product): Result<List<Product>> = runCatching { OpenFoodFacts.better(p) }

    // ------------------------------------------------------------------ journal

    var day by mutableStateOf(LocalDate.now())
    /** Le jour en cours (suit la date si l'appli est restée ouverte la nuit). */
    var openedOn by mutableStateOf(LocalDate.now())
        private set
    /** Tiré une fois par téléphone : deux personnes n'ont pas les mêmes idées de recettes. */
    val ideasSeed: String by lazy {
        app.prefs.getString("idees", null) ?: java.util.UUID.randomUUID().toString().take(8).also { app.prefs.edit().putString("idees", it).apply() }
    }

    /** Pays montrés dans « Cuisines du monde » : tirés à chaque ouverture de l'appli, puis inchangés tant qu'on s'y promène. */
    val cuisineSeed = kotlin.random.Random.nextLong()

    /** Appli laissée ouverte la nuit : si le journal montrait « aujourd'hui » (ou cette semaine), il suit la date. */
    fun followToday() {
        val now = LocalDate.now()
        if (now == openedOn) return
        if (day == openedOn) day = now
        if (weekStart == openedOn.with(DayOfWeek.MONDAY)) weekStart = now.with(DayOfWeek.MONDAY)
        openedOn = now
    }

    fun addFood(day: LocalDate, meal: Int, name: String, grams: Double, per100: Nutrients, source: String?) = viewModelScope.launch(Dispatchers.IO) {
        db.addEntry(day, meal, name, grams, per100.times(grams), source)
        withContext(Dispatchers.Main) { changed(); say("Ajouté au journal") }
    }

    fun deleteEntry(e: JournalEntry) = viewModelScope.launch(Dispatchers.IO) {
        db.deleteEntry(e.id); withContext(Dispatchers.Main) { changed() }
    }

    fun updateEntry(e: JournalEntry) = viewModelScope.launch(Dispatchers.IO) { db.updateEntry(e); withContext(Dispatchers.Main) { changed() } }

    fun restoreEntry(e: JournalEntry) = viewModelScope.launch(Dispatchers.IO) { db.restoreEntry(e); withContext(Dispatchers.Main) { changed() } }

    /** Recopie le même repas d'un autre jour (« comme hier »). */
    fun copyMeal(from: LocalDate, to: LocalDate, meal: Int) = viewModelScope.launch(Dispatchers.IO) {
        val items = db.entries(from).filter { it.meal == meal }
        if (items.isNotEmpty()) db.addEntries(to, meal, items)
        withContext(Dispatchers.Main) { changed(); say(if (items.isEmpty()) "Rien à recopier" else "${Meals.names[meal]} recopié (${items.size} aliment${if (items.size > 1) "s" else ""})") }
    }

    fun habits(): List<Habit> = db.habits()

    /** Garde les aliments d'un repas pour les rajouter d'un geste. */
    fun saveHabit(name: String, meal: Int, items: List<JournalEntry>) = viewModelScope.launch(Dispatchers.IO) {
        db.saveHabit(name.trim().take(60), meal, items)
        withContext(Dispatchers.Main) { changed(); say("Repas habituel enregistré") }
    }

    fun useHabit(h: Habit, day: LocalDate, meal: Int) = viewModelScope.launch(Dispatchers.IO) {
        db.addEntries(day, meal, h.items); db.usedHabit(h.id)
        withContext(Dispatchers.Main) { changed(); say("« ${h.name} » ajouté") }
    }

    fun deleteHabit(h: Habit) = viewModelScope.launch(Dispatchers.IO) { db.deleteHabit(h.id); withContext(Dispatchers.Main) { changed() } }

    // ------------------------------------------------------------------ eau

    fun water(day: LocalDate): Int = db.water(day)
    fun setWater(day: LocalDate, glasses: Int) { db.setWater(day, glasses.coerceIn(0, 40)); changed() }

    /** Repas écrit en une phrase, en cours de vérification : rien n'est enregistré avant [saveMeal]. */
    val mealLines = mutableStateListOf<MealPhrase.Line>()
    fun checkMeal(day: LocalDate, meal: Int, text: String) = viewModelScope.launch {
        val lines = withContext(Dispatchers.Default) { MealPhrase.parse(text, app.foods.index) }
        mealLines.clear(); mealLines += lines
        push(Screen.MealCheck(day, meal))
    }
    /** Ajoute au journal les lignes complètes, en une fois, puis revient au journal. */
    fun saveMeal(day: LocalDate, meal: Int) {
        val items = mealLines.mapNotNull { l -> val f = l.food; val g = l.grams; if (f == null || g == null) null else JournalEntry(0, day, meal, f.name, g, f.per100.times(g), "ciqual:${f.code}") }
        if (items.isEmpty()) return
        mealLines.clear()
        while (current is Screen.MealCheck || current is Screen.AddFood) back()
        viewModelScope.launch(Dispatchers.IO) {
            db.addEntries(day, meal, items)
            withContext(Dispatchers.Main) { changed(); say(if (items.size == 1) "Ajouté au journal" else "${items.size} aliments ajoutés au journal") }
        }
    }

    // ------------------------------------------------------------------ ticket de caisse

    /** Lignes lues sur le ticket, en cours de vérification : rien n'entre au placard avant [saveReceipt]. */
    val receipt = mutableStateListOf<Receipt.Item>()
    var receiptAside by mutableStateOf<List<String>>(emptyList())
    var readingReceipt by mutableStateOf(false)
        private set
    /** Lit le ticket sur le téléphone ; la photo est effacée aussitôt, quoi qu'il arrive. */
    fun readReceipt(photo: java.io.File) {
        if (readingReceipt) return
        readingReceipt = true
        viewModelScope.launch {
            val r = try {
                runCatching { LabelReader.text(app, photo, receipt = true)?.let { Receipt.parse(it) } }.getOrNull()
            } finally { withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { photo.delete() }; readingReceipt = false }
            if (r == null || r.items.isEmpty()) { say("Aucun article lu. Reprends la photo bien à plat, de près et nette."); return@launch }
            val have = db.pantry().map { t -> Text.norm(t) }.toSet()
            receipt.clear(); receipt += r.items.map { x -> if (Text.norm(x.name) in have) x.copy(checked = false, note = "déjà au placard") else x }
            receiptAside = r.aside
            if (current is Screen.Pantry) push(Screen.ReceiptCheck)
        }
    }
    fun saveReceipt() {
        val names = receipt.filter { it.checked && it.name.isNotBlank() }.map { it.name.trim() }
        receipt.clear(); receiptAside = emptyList()
        if (current is Screen.ReceiptCheck) back()
        viewModelScope.launch(Dispatchers.IO) {
            names.forEach { db.addPantry(it) }
            withContext(Dispatchers.Main) { changed(); say(if (names.size == 1) "1 aliment ajouté au placard" else "${names.size} aliments ajoutés au placard") }
        }
    }

    fun searchFoods(q: String): List<CiqualFood> = Ciqual.search(app.foods.all, q)

    suspend fun guessMeal(b: Bitmap): List<MealVision.Guess> = withContext(Dispatchers.Default) { app.vision.guess(b) }

    fun foodByCode(code: String): CiqualFood? = app.foods.all.firstOrNull { it.code == code }

    // ------------------------------------------------------------------ courses, placard, semaine

    fun shopping(): List<ShoppingItem> = db.shopping()
    fun addShopping(text: String) { db.addShopping(listOf(text), null); changed(); ShopsWorker.enqueue(app) }
    fun toggle(item: ShoppingItem) { db.setChecked(item.id, !item.checked); changed() }
    fun deleteShopping(item: ShoppingItem) { db.deleteShopping(item.id); changed() }
    fun clearChecked() { db.clearChecked(); changed() }
    fun clearShopping() { db.clearShopping(); changed() }

    fun pantry(): List<String> = db.pantry()
    fun addPantry(name: String) { db.addPantry(name); changed() }
    fun removePantry(name: String) { db.removePantry(name); changed() }

    var weekStart by mutableStateOf(LocalDate.now().with(DayOfWeek.MONDAY))
    fun plan(): List<Planned> = db.plan(weekStart, weekStart.plusDays(6))
    fun addPlan(day: LocalDate, meal: Int, recipe: Recipe, servings: Int) { db.addPlan(day, meal, recipe.id, servings); changed(); say("Ajouté à la semaine") }
    fun deletePlan(p: Planned) { db.deletePlan(p.id); changed(); if (weekShoppingAuto) refreshWeekShopping() }

    // ------------------------------------------------------------------ menu de la semaine composé par l'appli

    /** Liste de courses tenue à jour avec le menu de la semaine (après un menu composé par l'appli). */
    var weekShoppingAuto: Boolean
        get() = app.prefs.getBoolean("semaineCourses", true)
        set(v) { app.prefs.edit().putBoolean("semaineCourses", v).apply() }

    var menuOptions by mutableStateOf(MenuPlanner.Options(servings = app.prefs.getInt("semainePersonnes", 2),
        maxMinutes = app.prefs.getInt("semaineMinutes", 0).takeIf { it > 0 }))
        private set

    private suspend fun planner(opt: MenuPlanner.Options): Triple<List<MenuPlanner.Candidate>, Map<Micro, Double>, Map<Micro, Double>> = withContext(Dispatchers.Default) {
        recipes.load()
        val facts = app.facts.ensure()
        val index = recipes.index(recipes.all.value.orEmpty())
        val profile = app.profile.profile.value
        val refs = Micros.reference(profile)
        val intake = runCatching { microIntake(14) }.getOrNull()
        Triple(MenuPlanner.candidates(index, facts, app.facts.micros(), profile, db.pantry(), opt), MenuPlanner.gaps(intake, refs), refs)
    }

    /** Compose les repas libres de la semaine affichée (ce qui est déjà prévu est gardé). */
    fun composeWeek(opt: MenuPlanner.Options) = viewModelScope.launch {
        menuOptions = opt
        app.prefs.edit().putInt("semainePersonnes", opt.servings).putInt("semaineMinutes", opt.maxMinutes ?: 0).apply()
        val week = weekStart
        val n = withContext(Dispatchers.IO) {
            val (cands, gaps, refs) = planner(opt)
            val existing = db.plan(week, week.plusDays(6))
            val free = (0..6).flatMap { d -> opt.meals.map { m -> MenuPlanner.Slot(week.plusDays(d.toLong()), m) } }
                .filter { s -> existing.none { it.day == s.day && it.meal == s.meal } && s.day >= LocalDate.now() }
            val taken = existing.map { MenuPlanner.Slot(it.day, it.meal) to it.recipeId }
            val chosen = MenuPlanner.plan(free, cands, app.goals.values.value, gaps, refs, taken, "${ideasSeed}|$week|${opt.seed}")
            chosen.forEach { (slot, c) -> db.addPlan(slot.day, slot.meal, c.recipe.id, opt.servings) }
            chosen.size
        }
        changed()
        if (weekShoppingAuto) refreshWeekShopping()
        say(when (n) { 0 -> "Tous les repas de la semaine sont déjà prévus (ou passés)"; 1 -> "1 repas proposé"; else -> "$n repas proposés" })
    }

    /** Une autre recette pour ce repas, sans toucher au reste de la semaine. */
    fun replacePlanned(p: Planned) = viewModelScope.launch {
        val week = weekStart
        val opt = menuOptions.copy(seed = (System.currentTimeMillis() % 100000).toInt())
        val ok = withContext(Dispatchers.IO) {
            val (cands, gaps, refs) = planner(opt)
            val others = db.plan(week, week.plusDays(6)).filter { it.id != p.id }
            val slot = MenuPlanner.Slot(p.day, p.meal)
            val pick = MenuPlanner.plan(listOf(slot), cands.filter { it.recipe.id != p.recipeId }, app.goals.values.value, gaps, refs,
                others.map { MenuPlanner.Slot(it.day, it.meal) to it.recipeId }, "${ideasSeed}|$week|${opt.seed}")[slot]
            if (pick != null) db.replacePlan(p.id, pick.recipe.id)
            pick != null
        }
        changed()
        if (weekShoppingAuto) refreshWeekShopping()
        if (!ok) say("Pas d'autre recette qui convienne")
    }

    /** Courses de la semaine refaites d'après le menu : lignes non cochées remplacées, ce qui est au placard laissé de côté. */
    fun refreshWeekShopping() = viewModelScope.launch(Dispatchers.IO) {
        val week = weekStart
        val tag = "Semaine du ${java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.FRENCH).format(week)} · "
        db.deleteShoppingFrom(tag)
        val have = RecipeSearch.prepare(db.pantry())
        var n = 0
        for (p in db.plan(week, week.plusDays(6)).filter { it.day >= LocalDate.now() }) {
            val r = recipes.get(p.recipeId) ?: continue
            val ix = RecipeSearch.Indexed(r)
            val skip = RecipeSearch.inPantry(ix, have)
            val f = p.servings.toDouble() / RecipeNutrition.base(r, nutrition(r)).count
            n += db.addShopping(r.ingredients.filterIndexed { i, _ -> i !in skip }.map { Quantities.scale(it.text, f) }, tag + r.title)
        }
        if (n > 0) ShopsWorker.enqueue(app)
        withContext(Dispatchers.Main) { changed() }
    }

    /** Liste de courses de toute la semaine (quantités ajustées au nombre de personnes prévu). */
    fun weekToShopping() = viewModelScope.launch(Dispatchers.IO) {
        var n = 0
        for (p in plan()) {
            val r = recipes.get(p.recipeId) ?: continue
            val f = p.servings.toDouble() / RecipeNutrition.base(r, nutrition(r)).count
            n += db.addShopping(r.ingredients.map { Quantities.scale(it.text, f) }, r.title)
        }
        withContext(Dispatchers.Main) { changed(); say(if (n == 0) "Rien de nouveau à ajouter" else "$n ingrédients ajoutés aux courses") }
    }

    // ------------------------------------------------------------------ profil, objectifs, conseils

    /** Enregistre le profil ; objectifs recalculés si le calcul automatique est actif. */
    fun setProfile(p: Profile) {
        val before = app.profile.profile.value.weightKg
        app.profile.set(p)
        // Historique du poids (pour suivre son évolution dans les statistiques)
        p.weightKg?.let { w -> if (w != before || db.weights().isEmpty()) viewModelScope.launch(Dispatchers.IO) { db.setWeight(LocalDate.now(), w) } }
        if (p.autoGoals) Targets.compute(p)?.let { app.goals.set(it) }
    }

    val healthPermissions = setOf(
        androidx.health.connect.client.permission.HealthPermission.getReadPermission(androidx.health.connect.client.records.WeightRecord::class),
        androidx.health.connect.client.permission.HealthPermission.getReadPermission(androidx.health.connect.client.records.HeightRecord::class),
    )

    /** Envoyer mes repas, et lire mon activité : demandées seulement quand on active l'option. */
    val healthWritePermissions = setOf(Health.WRITE)
    val healthActivityPermissions = setOf(Health.READ_ACTIVE, Health.READ_STEPS)

    fun setHealthWrite(on: Boolean, granted: Set<String>? = null) {
        if (on && granted != null && Health.WRITE !in granted) { say("Autorisation refusée : les repas ne sont pas envoyés."); return }
        app.health.writeMeals = on; revision++
        if (on) viewModelScope.launch { runCatching { app.health.pushMeals(db) }.onFailure { say("Santé Connect : ${it.message}") }; say("Les repas des 7 derniers jours sont dans Santé Connect") }
    }

    fun setHealthActivity(on: Boolean, granted: Set<String>? = null) {
        if (on && granted != null && healthActivityPermissions.none { it in granted }) { say("Autorisation refusée : l'activité n'est pas lue."); return }
        app.health.useActivity = on; revision++
        DayWidgets.refresh(app)
        if (on) refreshActivity(force = true)
    }

    fun healthAvailable(): Boolean = androidx.health.connect.client.HealthConnectClient.getSdkStatus(app) == androidx.health.connect.client.HealthConnectClient.SDK_AVAILABLE

    fun healthPermissionContract() = androidx.health.connect.client.PermissionController.createRequestPermissionResultContract()

    /** Dernier poids et dernière taille enregistrés dans Santé Connect. */
    suspend fun importFromHealth(granted: Set<String>) {
        if (!granted.containsAll(healthPermissions)) { say("Autorisation refusée : rien n'a été importé."); return }
        val result = runCatching {
            val client = androidx.health.connect.client.HealthConnectClient.getOrCreate(app)
            val range = androidx.health.connect.client.time.TimeRangeFilter.after(java.time.Instant.now().minus(java.time.Duration.ofDays(3650)))
            val w = client.readRecords(androidx.health.connect.client.request.ReadRecordsRequest(androidx.health.connect.client.records.WeightRecord::class, range))
                .records.maxByOrNull { it.time }?.weight?.inKilograms
            val h = client.readRecords(androidx.health.connect.client.request.ReadRecordsRequest(androidx.health.connect.client.records.HeightRecord::class, range))
                .records.maxByOrNull { it.time }?.height?.inMeters
            w to h
        }
        result.onSuccess { (w, h) ->
            if (w == null && h == null) { say("Aucun poids ni taille dans Santé Connect."); return }
            val p = app.profile.profile.value
            setProfile(p.copy(weightKg = w?.let { Math.round(it * 10) / 10.0 } ?: p.weightKg, heightCm = h?.let { Math.round(it * 100).toInt() } ?: p.heightCm))
            say(listOfNotNull(w?.let { "poids ${Math.round(it * 10) / 10.0} kg" }, h?.let { "taille ${Math.round(it * 100)} cm" }).joinToString(" et ", "Importé : "))
        }.onFailure { say("Lecture de Santé Connect impossible : ${it.message}") }
    }

    // ------------------------------------------------------------------ sauvegarde

    /** Écrit une sauvegarde complète dans le fichier choisi. */
    fun exportBackup(uri: android.net.Uri) = viewModelScope.launch(Dispatchers.IO) {
        val r = runCatching { app.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(app.backup.export().toByteArray()) } }
        withContext(Dispatchers.Main) { say(if (r.isSuccess) "Sauvegarde enregistrée" else "Sauvegarde impossible : ${r.exceptionOrNull()?.message?.take(120)}") }
    }

    /** Lit une sauvegarde (sans rien changer) : son contenu, à confirmer. */
    suspend fun readBackup(uri: android.net.Uri): Result<BackupFormat.Content> = withContext(Dispatchers.IO) {
        runCatching { BackupFormat.decode(app.contentResolver.openInputStream(uri)!!.use { it.bufferedReader().readText() }) }
    }

    fun restoreBackup(c: BackupFormat.Content) = viewModelScope.launch(Dispatchers.IO) {
        val r = runCatching { app.backup.restore(c) }
        if (r.isSuccess) { app.facts.invalidate(); runCatching { app.facts.ensure() } }
        withContext(Dispatchers.Main) { changed(); say(if (r.isSuccess) "Sauvegarde restaurée" else "Restauration impossible : ${r.exceptionOrNull()?.message?.take(120)}") }
    }

    /** Dossier des sauvegardes automatiques (null pour les arrêter). */
    fun setBackupFolder(uri: android.net.Uri?) {
        val old = app.backup.folder
        if (old != null && old != uri) runCatching {
            app.contentResolver.releasePersistableUriPermission(old, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        if (uri != null) app.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        app.backup.folder = uri
        BackupWorker.schedule(app, uri != null)
        if (uri != null) backupNow() else changed()
    }

    fun backupNow() = viewModelScope.launch(Dispatchers.IO) {
        val r = runCatching { app.backup.saveToFolder() }
        withContext(Dispatchers.Main) { changed(); say(if (r.isSuccess) "Sauvegardé dans le dossier" else "Sauvegarde impossible : ${r.exceptionOrNull()?.message?.take(120)}") }
    }

    // ------------------------------------------------------------------ statistiques

    /** Infos utiles aux statistiques sur chaque ligne du journal (aliment Ciqual, recette, produit). */
    fun entryInfo(): (JournalEntry) -> EntryInfo {
        val foods = app.foods.all
        val byCode = foods.associateBy { it.code }
        val byName = foods.associateBy { it.name.lowercase() }
        val products = HashMap<String, Product?>()
        return { e ->
            val src = e.source.orEmpty()
            when {
                src.startsWith("recette:") -> EntryInfo(recipe = true, cuisine = recipes.get(src.removePrefix("recette:"))?.origins?.firstOrNull())
                src.startsWith("produit:") -> products.getOrPut(src) { db.product(src.removePrefix("produit:")) }.let { p ->
                    EntryInfo(nutriScore = p?.nutriScore, nova = p?.nova)
                }
                else -> (byCode[src.removePrefix("ciqual:")] ?: byName[e.name.lowercase()])?.let { f ->
                    EntryInfo(group = f.group, fruitVeg = Stats.isFruitVeg(f))
                } ?: EntryInfo()
            }
        }
    }

    // ------------------------------------------------------------------ relevé pour un nutritionniste

    /** Ce qu'on met dans le relevé PDF. */
    data class ReportRequest(val from: LocalDate, val to: LocalDate, val name: String, val notes: String, val detail: Boolean)

    private fun buildReport(q: ReportRequest) = Reports.build(db.allEntries(), db.weights(), q.from, q.to, LocalDate.now(),
        app.profile.profile.value, app.goals.values.value, entryInfo(), q.name, q.notes, q.detail, entryMicros(), db.waterByDay(q.from, q.to))

    /**
     * Vitamines et minéraux d'une ligne notée avant la 2.0 (ou sans eux) : retrouvés d'après l'aliment Ciqual, la recette
     * ou le produit d'où elle vient. Hors du fil principal.
     */
    fun entryMicros(): (JournalEntry) -> Map<Micro, Double>? {
        val foods = app.foods.all
        val byCode = foods.associateBy { it.code }
        val byName = foods.associateBy { it.name.lowercase() }
        val micros by lazy { app.facts.micros() }
        val facts = app.facts.facts.value
        val products = HashMap<String, Product?>()
        return { e ->
            val src = e.source.orEmpty()
            fun scaled(per100: Map<Micro, Double>, grams: Double) = per100.mapValues { it.value * grams / 100 }.takeIf { it.isNotEmpty() }
            when {
                src.startsWith("recette:") -> {
                    val id = src.removePrefix("recette:")
                    val per = micros[id]; val kcal = facts?.get(id)?.kcal
                    if (per == null || kcal == null || kcal <= 0) null else { val f = (e.values.kcal ?: 0.0) / kcal; per.mapValues { it.value * f } }
                }
                src.startsWith("produit:") -> if (e.grams <= 0) null else products.getOrPut(src) { db.product(src.removePrefix("produit:")) }?.per100?.micro?.let { scaled(it, e.grams) }
                e.grams > 0 -> (byCode[src.removePrefix("ciqual:")] ?: byName[e.name.lowercase()])?.per100?.micro?.let { scaled(it, e.grams) }
                else -> null
            }
        }
    }

    /** Vitamines et minéraux des [days] derniers jours, par rapport à mes repères. */
    suspend fun microIntake(days: Int): Micros.Intake? = withContext(Dispatchers.Default) {
        runCatching { app.facts.ensure() }
        val to = LocalDate.now(); val from = to.minusDays(days.toLong() - 1)
        val entries = db.entriesBetween(from, to)
        Micros.average(entries, entryMicros())
    }

    private fun writeReport(q: ReportRequest, out: java.io.OutputStream) = ReportPdf.write(buildReport(q), out)

    /** Le relevé et ses courbes, pour un ordinateur Carnet (appelé hors du fil principal). */
    fun carnetOutgoing(q: ReportRequest): Carnet.Outgoing {
        val r = buildReport(q)
        val pdf = java.io.ByteArrayOutputStream().also { ReportPdf.write(r, it) }.toByteArray()
        return Carnet.Outgoing(CarnetApp.NAME, "Relevé ${Carnet.period(q.from, q.to)}", q.from, q.to, Reports.fileName(q.from, q.to), pdf,
            Carnet.dataJson(CarnetApp.series(r)))
    }

    /** Le relevé dans un fichier temporaire, prêt à partager (null si impossible). */
    suspend fun reportToShare(q: ReportRequest): android.net.Uri? = withContext(Dispatchers.IO) {
        val r = runCatching {
            val dir = java.io.File(app.cacheDir, "releves").apply { deleteRecursively(); mkdirs() }
            val f = java.io.File(dir, Reports.fileName(q.from, q.to))
            f.outputStream().use { writeReport(q, it) }
            androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".files", f)
        }
        r.exceptionOrNull()?.let { e -> withContext(Dispatchers.Main) { say("Relevé impossible : ${e.message?.take(120)}") } }
        r.getOrNull()
    }

    /** Le relevé chiffré (format .pli) : le fichier à envoyer, et le lien qui l'ouvre. */
    suspend fun reportSealed(q: ReportRequest): Pair<android.net.Uri, String>? = withContext(Dispatchers.IO) {
        val r = runCatching {
            val pdf = java.io.ByteArrayOutputStream().also { writeReport(q, it) }.toByteArray()
            val name = Reports.fileName(q.from, q.to)
            val sealed = Pli.seal(name, pdf)
            val dir = java.io.File(app.cacheDir, "releves").apply { deleteRecursively(); mkdirs() }
            val f = java.io.File(dir, "$name.pli").apply { writeBytes(sealed.bytes) }
            androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".files", f) to sealed.link
        }
        r.exceptionOrNull()?.let { e -> withContext(Dispatchers.Main) { say("Relevé impossible : ${e.message?.take(120)}") } }
        r.getOrNull()
    }

    fun saveReport(q: ReportRequest, uri: android.net.Uri) = viewModelScope.launch(Dispatchers.IO) {
        val r = runCatching { app.contentResolver.openOutputStream(uri, "wt")!!.use { writeReport(q, it) } }
        withContext(Dispatchers.Main) { say(if (r.isSuccess) "Relevé enregistré" else "Relevé impossible : ${r.exceptionOrNull()?.message?.take(120)}") }
    }

    // ------------------------------------------------------------------ mises à jour

    fun checkUpdate() = viewModelScope.launch { updater.check() }
    fun installUpdate(r: Updater.Release) = viewModelScope.launch { updater.downloadAndInstall(r) }
}
