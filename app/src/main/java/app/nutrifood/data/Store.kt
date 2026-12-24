package app.nutrifood.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.nutrifood.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.zip.GZIPInputStream

/** Recettes : celles incluses (Wikilivres) et celles ajoutées (à la main, depuis un lien, depuis un fichier). */
class RecipeStore(private val context: Context) {
    private val ownFile = File(context.filesDir, "mes_recettes.json")
    private val prefs = context.getSharedPreferences("recettes", Context.MODE_PRIVATE)

    private val builtIn: List<Recipe> by lazy {
        context.assets.open("recipes.dat").use { GZIPInputStream(it).bufferedReader().readText() }.let { RecipeJson.decodeAll(it) }
    }

    private val _own = MutableStateFlow<List<Recipe>>(emptyList())
    private val _all = MutableStateFlow<List<Recipe>?>(null)
    /** Toutes les recettes (null pendant le premier chargement). */
    val all: StateFlow<List<Recipe>?> = _all.asStateFlow()

    @Volatile private var indexCache: Pair<List<Recipe>, List<RecipeSearch.Indexed>>? = null
    /** Index de recherche (recalculé seulement quand la liste change). */
    fun index(list: List<Recipe>): List<RecipeSearch.Indexed> {
        indexCache?.let { (l, ix) -> if (l === list) return ix }
        return list.map { RecipeSearch.Indexed(it) }.also { indexCache = list to it }
    }

    val vocabulary: List<String> by lazy { RecipeSearch.vocabulary(builtIn) }

    @Volatile private var lexiconCache: Pair<List<Recipe>, Lexicon>? = null
    /** Mots connus des recettes, pour la recherche par phrase (calculés à la première phrase). */
    fun lexicon(list: List<Recipe>): Lexicon {
        lexiconCache?.let { (l, x) -> if (l === list) return x }
        runCatching { RecipeTraits.load(context.assets.open("etapes.dat").use { GZIPInputStream(it).bufferedReader().readText() }) }
        return Lexicon(list, vocabulary).also { lexiconCache = list to it }
    }

    /** Anciens identifiants de recettes retirées comme doublons → recette gardée. */
    private val aliases: Map<String, String> by lazy {
        runCatching { JSONObject(context.assets.open("recipes-alias.json").use { it.bufferedReader().readText() }) }
            .map { o -> o.keys().asSequence().associateWith { o.getString(it) } }.getOrDefault(emptyMap())
    }
    private fun favs(): Set<String> = prefs.getStringSet("fav", emptySet()).orEmpty().map { aliases[it] ?: it }.toSet()

    private val _favorites = MutableStateFlow(favs())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private val loading = kotlinx.coroutines.sync.Mutex()

    suspend fun load() = withContext(Dispatchers.IO) { loading.withLock { loadOnce() } }

    /** Relit mes recettes et mes favoris (après une restauration). */
    @Synchronized
    fun reload() {
        ownRead = true
        _favorites.value = favs()
        _own.value = runCatching { RecipeJson.decodeAll(ownFile.readText()) }.getOrDefault(emptyList())
        if (_all.value != null) publish()
    }

    /** Fichier de mes recettes (sauvegarde). */
    val ownRecipesFile: File get() = ownFile

    private fun loadOnce() {
        if (_all.value != null) return
        readOwn()
        publish()
    }

    private var ownRead = false
    /** Mes recettes, lues avant toute écriture : un fichier ouvert dès le lancement ne doit jamais les remplacer. */
    @Synchronized
    private fun readOwn() {
        if (ownRead) return
        ownRead = true
        _own.value = runCatching { RecipeJson.decodeAll(ownFile.readText()) }.getOrDefault(emptyList())
    }

    // Même verrou que setOverrides : des corrections arrivées pendant le chargement ne sont jamais perdues
    @Synchronized
    private fun publish() {
        val own = _own.value
        val ids = own.map { it.id }.toSet()
        val fixes = overrides
        val base = if (fixes.isEmpty()) builtIn else builtIn.map { r -> fixes[r.id]?.let { corrected(r, it) } ?: r }
        // Clé de tri calculée une fois par recette (pas à chaque comparaison : 30 fois plus rapide)
        _all.value = (own + base.filter { it.id !in ids }).map { Text.norm(it.title) to it }.sortedBy { it.first }.map { it.second }
    }

    // ------------------------------------------------------------------ corrections acceptées (communauté)

    private val overridesFile = File(context.filesDir, "corrections.json")
    /** Corrections acceptées des recettes de base : id → { data : champs remplacés, photo : adresse }. */
    @Volatile private var overrides: Map<String, JSONObject> = readOverrides(runCatching { overridesFile.readText() }.getOrNull())

    private fun readOverrides(text: String?): Map<String, JSONObject> = runCatching {
        val a = JSONArray(text ?: "[]")
        (0 until a.length()).map { a.getJSONObject(it) }.associateBy { it.getString("recipe") }
    }.getOrDefault(emptyMap())

    /** Recette de base avec sa correction : titre, présentation, ingrédients, étapes, conseils ou photo remplacés. */
    private fun corrected(r: Recipe, o: JSONObject): Recipe = runCatching {
        val merged = RecipeJson.encode(r)
        o.optJSONObject("data")?.let { d -> d.keys().forEach { k -> if (k in setOf("t", "d", "i", "s", "tip")) merged.put(k, d.get(k)) } }
        // Les lignes d'ingrédients inchangées gardent leurs aliments reconnus (placard, valeurs nutritionnelles)
        val keys = r.lines.filter { !it.header && it.keys.isNotEmpty() }.associate { it.text to it.keys }
        merged.optJSONArray("i")?.let { a -> for (n in 0 until a.length()) a.optJSONObject(n)?.let { l ->
            if (l.has("x") && !l.has("k")) keys[l.getString("x")]?.let { l.put("k", JSONArray(it)) } } }
        RecipeJson.decode(merged).copy(id = r.id, source = r.source, image = o.optString("photo").ifBlank { null } ?: r.image)
    }.getOrDefault(r)

    /** Nouvelle liste de corrections (lue sur le serveur) : gardée pour le hors-connexion, appliquée tout de suite. */
    @Synchronized
    fun setOverrides(list: JSONArray) {
        val text = list.toString()
        if (runCatching { overridesFile.readText() }.getOrNull() == text) return
        overridesFile.writeText(text)
        overrides = readOverrides(text)
        if (_all.value != null) publish()
    }

    /** Empreinte des corrections d'ingrédients : les valeurs des recettes sont recalculées quand elles changent. */
    val overridesStamp: Int get() = overrides.entries.sumOf { (id, o) -> (id + (o.optJSONObject("data")?.optJSONArray("i")?.toString() ?: "")).hashCode() }

    /** Vrai si la correction change les ingrédients (les valeurs livrées avec l'appli ne valent plus). */
    fun ingredientsCorrected(id: String): Boolean = overrides[id]?.optJSONObject("data")?.has("i") == true

    /** Vrai si la recette de base a été corrigée grâce à la communauté. */
    fun isCorrected(id: String): Boolean = id in overrides

    fun get(id: String): Recipe? = (aliases[id] ?: id).let { i -> _all.value?.firstOrNull { it.id == i } }

    fun toggleFavorite(id: String) {
        val s = _favorites.value.toMutableSet().apply { if (!add(id)) remove(id) }
        prefs.edit().putStringSet("fav", s).apply(); _favorites.value = s
    }

    /** Ajoute ou remplace des recettes à soi. Renvoie le nombre ajouté. */
    @Synchronized
    fun saveOwn(list: List<Recipe>): Int {
        readOwn()
        val incoming = list.map { it.copy(own = true) }
        val ids = incoming.map { it.id }.toSet()
        _own.value = _own.value.filter { it.id !in ids } + incoming
        writeOwn(); publish()
        return incoming.size
    }

    @Synchronized
    fun deleteOwn(id: String) {
        readOwn()
        _own.value = _own.value.filter { it.id != id }
        writeOwn(); publish()
    }

    fun ownRecipes(): List<Recipe> = _own.value

    private fun writeOwn() {
        val tmp = File(ownFile.parentFile, ownFile.name + ".tmp")
        tmp.writeText(RecipeJson.encodeAll(_own.value))
        if (!tmp.renameTo(ownFile)) { ownFile.delete(); tmp.renameTo(ownFile) }
    }

    /** Recettes d'un fichier (export de Nutrifood, ou recettes tirées de livres). */
    fun parseFile(text: String): List<Recipe> {
        val t = text.trim()
        val arr = if (t.startsWith("{")) JSONObject(t).optJSONArray("recettes") ?: JSONArray().put(JSONObject(t)) else JSONArray(t)
        return RecipeJson.decodeAll(arr.toString()).map { r -> if (r.source == r.title) r.copy(source = null) else r }
    }

    /** Lit une recette publiée sur une page web (Marmiton, 750g, blogs…). */
    suspend fun fromWeb(url: String): Recipe = withContext(Dispatchers.IO) {
        val html = Http.client.newCall(Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36")
            .header("Accept-Language", "fr-FR,fr;q=0.9").build()).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("La page ne répond pas (${r.code}).")
            r.body.string()
        }
        WebRecipe.fromHtml(html, url) ?: throw java.io.IOException("Pas de recette lisible sur cette page.")
    }
}

/** Calcul et format des valeurs par portion, allergènes et régime d'une recette. */
object RecipeFactsFormat {
    /** À augmenter quand le calcul (RecipeNutrition, Dietary) change : valeurs de mes recettes refaites, et valeurs.dat à refaire (ValeursTest). */
    const val CALC_VERSION = 7

    fun compute(r: Recipe, index: CiqualIndex): RecipeFacts {
        val e = RecipeNutrition.estimate(r, index)
        return RecipeFacts(e.perServing.kcal, e.perServing.proteins, e.perServing.carbs, e.perServing.fat,
            e.reliable, Dietary.allergensOf(r), Dietary.fits(r, Diet.VEGETARIAN), Dietary.fits(r, Diet.VEGAN))
    }

    fun encode(f: RecipeFacts): JSONArray {
        fun n(v: Double?): Any = if (v == null) JSONObject.NULL else Math.round(v * 100) / 100.0
        return JSONArray().put(n(f.kcal)).put(n(f.proteins)).put(n(f.carbs)).put(n(f.fat)).put(f.reliable)
            .put(f.allergens.sorted().joinToString(",") { it.name }).put(f.vegetarian).put(f.vegan)
    }

    fun decode(a: JSONArray): RecipeFacts {
        fun d(i: Int) = if (a.isNull(i)) null else a.getDouble(i)
        return RecipeFacts(d(0), d(1), d(2), d(3), a.getBoolean(4),
            a.getString(5).split(',').mapNotNull { n -> Allergen.entries.firstOrNull { it.name == n } }.toSet(), a.getBoolean(6), a.getBoolean(7))
    }

    /** Tout ce dont dépend le calcul : la valeur gardée est refaite quand ça change. */
    fun stamp(r: Recipe): Int = listOf(CALC_VERSION, r.title, r.servings, r.kinds, r.tags, r.ingredients.map { it.text to it.keys }).hashCode()
}

/**
 * Valeurs par portion, allergènes et régime de chaque recette. Celles des recettes incluses sont calculées à la
 * fabrication de l'appli (assets/valeurs.dat) : sur le téléphone, ça prenait plusieurs minutes à plein régime.
 * Seules mes recettes et celles corrigées par la communauté sont calculées ici, puis gardées dans un fichier.
 */
class RecipeFactsStore(private val context: Context, private val recipes: RecipeStore, private val foods: Foods) {
    private val _facts = MutableStateFlow<Map<String, RecipeFacts>?>(null)
    val facts: StateFlow<Map<String, RecipeFacts>?> = _facts.asStateFlow()
    private val mutex = kotlinx.coroutines.sync.Mutex()

    suspend fun ensure(): Map<String, RecipeFacts> = mutex.withLock {
        _facts.value?.let { return it }
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            recipes.load()
            val list = recipes.all.value.orEmpty()
            val map = HashMap<String, RecipeFacts>()
            runCatching {
                val o = JSONObject(context.assets.open("valeurs.dat").use { GZIPInputStream(it).bufferedReader().readText() })
                o.keys().forEach { id -> map[id] = RecipeFactsFormat.decode(o.getJSONArray(id)) }
            }
            val mine = list.filter { it.own || it.id !in map || recipes.ingredientsCorrected(it.id) }
            if (mine.isNotEmpty()) {
                val file = File(context.filesDir, "mes-valeurs.json")
                val kept = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
                val out = JSONObject()
                var computed = false
                mine.forEach { r ->
                    val stamp = RecipeFactsFormat.stamp(r)
                    val known = kept.optJSONObject(r.id)?.takeIf { it.optInt("e") == stamp }?.let { k -> runCatching { RecipeFactsFormat.decode(k.getJSONArray("v")) }.getOrNull() }
                    val f = known ?: RecipeFactsFormat.compute(r, foods.index).also { computed = true }
                    map[r.id] = f
                    out.put(r.id, JSONObject().put("e", stamp).put("v", RecipeFactsFormat.encode(f)))
                }
                if (computed) runCatching {
                    val tmp = File(file.parentFile, file.name + ".tmp")
                    tmp.writeText(out.toString())
                    tmp.renameTo(file)
                }
            }
            File(context.filesDir, "recettes-valeurs.json").delete() // ancien fichier de toutes les valeurs
            _facts.value = map
            map
        }
    }

    /** Une recette ajoutée ou modifiée : ses valeurs sont recalculées. */
    fun invalidate() { _facts.value = null; ownMicros = null }

    /** Vitamines et minéraux par part des recettes incluses (micros.dat, lu seulement quand on en a besoin). */
    private val builtInMicros: Map<String, Map<Micro, Double>> by lazy {
        runCatching {
            val o = JSONObject(context.assets.open("micros.dat").use { GZIPInputStream(it).bufferedReader().readText() })
            o.keys().asSequence().associateWith { Micros.decodeRow(o.getJSONArray(it)) }
        }.getOrDefault(emptyMap())
    }
    @Volatile private var ownMicros: Map<String, Map<Micro, Double>>? = null

    /** Toutes les recettes : celles livrées, plus les miennes et les corrigées (calculées ici, peu nombreuses). À appeler hors du fil principal. */
    fun micros(): Map<String, Map<Micro, Double>> {
        val own = ownMicros ?: recipes.all.value.orEmpty().filter { it.own || recipes.ingredientsCorrected(it.id) }.mapNotNull { r ->
            RecipeNutrition.estimate(r, foods.index).takeIf { it.reliable && it.perServing.micro.isNotEmpty() }?.let { r.id to it.perServing.micro }
        }.toMap().also { ownMicros = it }
        return if (own.isEmpty()) builtInMicros else builtInMicros + own
    }
}

/** Table Ciqual, chargée à la première recherche. */
class Foods(private val context: Context) {
    val all: List<CiqualFood> by lazy {
        context.assets.open("ciqual.dat").use { GZIPInputStream(it).bufferedReader().readText() }.let { Ciqual.parse(it) }
    }
    /** Recherche rapide de l'aliment d'un ingrédient. */
    val index: CiqualIndex by lazy { CiqualIndex(all) }
}

/** Une ligne du journal : ce qu'on a mangé, et ses valeurs pour la quantité mangée. */
data class JournalEntry(val id: Long, val day: LocalDate, val meal: Int, val name: String, val grams: Double, val values: Nutrients, val source: String?)

/** Un repas habituel : plusieurs lignes du journal ajoutées d'un geste (« Mon petit-déj »). */
data class Habit(val id: Long, val name: String, val meal: Int, val items: List<JournalEntry>) {
    val kcal: Double get() = items.sumOf { it.values.kcal ?: 0.0 }

    companion object {
        fun encode(items: List<JournalEntry>): String = JSONArray().apply {
            items.forEach { e -> put(JSONObject().put("n", e.name).put("g", e.grams).put("v", e.values.toJson()).apply { e.source?.let { put("src", it) } }) }
        }.toString()

        fun decode(text: String): List<JournalEntry> = runCatching {
            val a = JSONArray(text)
            (0 until a.length()).map { i -> a.getJSONObject(i).let { o ->
                JournalEntry(0, LocalDate.MIN, 0, o.getString("n"), o.optDouble("g", 0.0), Nutrients.fromJson(o.optJSONObject("v")), o.optString("src").ifBlank { null })
            } }
        }.getOrDefault(emptyList())
    }
}

/** Une ligne de la liste de courses. */
data class ShoppingItem(val id: Long, val text: String, val checked: Boolean, val recipe: String?)

/** Un repas prévu dans la semaine. */
data class Planned(val id: Long, val day: LocalDate, val meal: Int, val recipeId: String, val servings: Int)

object Meals {
    val names = listOf("Petit-déjeuner", "Déjeuner", "Dîner", "Collations")
    val short = listOf("Petit-déj", "Déjeuner", "Dîner", "Collation")

    /** Le repas qu'on est sans doute en train de noter, d'après l'heure. */
    fun byHour(t: java.time.LocalTime): Int = when (t.hour) {
        in 4..10 -> 0
        in 11..14 -> 1
        in 18..23 -> 2
        else -> if (t.hour in 15..17) 3 else 2
    }
}

/** Modifier une ligne du journal : en grammes, ou en portions pour une recette (« Tajine (×1,5) »). */
object EntryEdit {
    private val portionsRe = Regex(""" \(×([0-9]+(?:[.,][0-9]+)?)\)$""")

    /** Nom sans le nombre de portions, et ce nombre (1 s'il n'est pas indiqué). */
    fun portions(name: String): Pair<String, Double> {
        val m = portionsRe.find(name) ?: return name to 1.0
        return name.substring(0, m.range.first) to (m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 1.0)
    }

    /** En grammes si la ligne en a, sinon en portions. */
    fun amount(e: JournalEntry): Double = if (e.grams > 0) e.grams else portions(e.name).second

    fun baseName(e: JournalEntry): String = if (e.grams > 0) e.name else portions(e.name).first

    /** La ligne avec un autre nom, repas et quantité ; les valeurs suivent la quantité. */
    fun apply(e: JournalEntry, name: String, meal: Int, amount: Double): JournalEntry {
        val old = amount(e)
        val values = if (old > 0) e.values.times(100.0 * amount / old) else e.values
        val clean = name.trim().ifEmpty { baseName(e) }
        return if (e.grams > 0) e.copy(name = clean, meal = meal, grams = amount, values = values)
        else e.copy(name = clean + if (amount != 1.0) " (×${Quantities.format(amount)})" else "", meal = meal, values = values)
    }
}

/** Base locale : produits scannés, journal, courses, placard, semaine. */
class Db(context: Context) : SQLiteOpenHelper(context, "nutrifood.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE product (barcode TEXT PRIMARY KEY, json TEXT NOT NULL, seen INTEGER NOT NULL, fav INTEGER DEFAULT 0)")
        db.execSQL("CREATE TABLE journal (id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, meal INTEGER NOT NULL, name TEXT NOT NULL, grams REAL NOT NULL, json TEXT NOT NULL, source TEXT, added INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX journal_day ON journal(day)")
        db.execSQL("CREATE TABLE shopping (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, checked INTEGER DEFAULT 0, recipe TEXT, added INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE pantry (name TEXT PRIMARY KEY, added INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE plan (id INTEGER PRIMARY KEY AUTOINCREMENT, day TEXT NOT NULL, meal INTEGER NOT NULL, recipe TEXT NOT NULL, servings INTEGER NOT NULL)")
        createWeight(db)
        createV3(db)
    }

    /** Repas habituels (plusieurs aliments ajoutés d'un geste) et verres d'eau du jour. */
    private fun createV3(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS habit (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, meal INTEGER NOT NULL, items TEXT NOT NULL, used INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE IF NOT EXISTS water (day TEXT PRIMARY KEY, glasses INTEGER NOT NULL)")
    }

    private fun createWeight(db: SQLiteDatabase) = db.execSQL("CREATE TABLE IF NOT EXISTS weight (day TEXT PRIMARY KEY, kg REAL NOT NULL)")

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createWeight(db)
        if (oldVersion < 3) createV3(db)
    }

    // ------------------------------------------------------------------ sauvegarde

    /** Toutes les lignes d'une table, colonne par colonne (pour la sauvegarde). */
    fun dump(table: String): JSONArray = JSONArray().also { out ->
        readableDatabase.rawQuery("SELECT * FROM $table", null).use { c ->
            while (c.moveToNext()) out.put(JSONObject().apply {
                for (i in 0 until c.columnCount) when (c.getType(i)) {
                    android.database.Cursor.FIELD_TYPE_INTEGER -> put(c.getColumnName(i), c.getLong(i))
                    android.database.Cursor.FIELD_TYPE_FLOAT -> put(c.getColumnName(i), c.getDouble(i))
                    android.database.Cursor.FIELD_TYPE_STRING -> put(c.getColumnName(i), c.getString(i))
                    else -> {}
                }
            })
        }
    }

    /** Remplace le contenu des tables par celui d'une sauvegarde, tout ou rien. */
    fun replaceAll(tables: Map<String, JSONArray>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (t in BackupFormat.TABLES) {
                val rows = tables[t] ?: continue
                val columns = db.rawQuery("SELECT * FROM $t LIMIT 0", null).use { it.columnNames.toSet() }
                db.delete(t, null, null)
                for (i in 0 until rows.length()) {
                    val o = rows.getJSONObject(i)
                    db.insertOrThrow(t, null, ContentValues().apply {
                        o.keys().forEach { k ->
                            if (k !in columns) return@forEach
                            when (val v = o.get(k)) {
                                is Int -> put(k, v.toLong()); is Long -> put(k, v); is Double -> put(k, v); is Number -> put(k, v.toDouble())
                                is Boolean -> put(k, if (v) 1 else 0); JSONObject.NULL -> putNull(k); else -> put(k, v.toString())
                            }
                        }
                    })
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    // ------------------------------------------------------------------ poids

    fun setWeight(day: LocalDate, kg: Double) {
        writableDatabase.insertWithOnConflict("weight", null, ContentValues().apply { put("day", day.toString()); put("kg", kg) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun weights(): List<Pair<LocalDate, Double>> = readableDatabase.rawQuery("SELECT day, kg FROM weight ORDER BY day", null).use { c ->
        val out = ArrayList<Pair<LocalDate, Double>>(); while (c.moveToNext()) out += LocalDate.parse(c.getString(0)) to c.getDouble(1); out
    }

    /** Le journal entre deux jours inclus. */
    fun entriesBetween(from: LocalDate, to: LocalDate): List<JournalEntry> {
        val out = ArrayList<JournalEntry>()
        readableDatabase.rawQuery("SELECT id, day, meal, name, grams, json, source FROM journal WHERE day BETWEEN ? AND ? ORDER BY day, meal, added", arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) out += JournalEntry(c.getLong(0), LocalDate.parse(c.getString(1)), c.getInt(2), c.getString(3), c.getDouble(4),
                Nutrients.fromJson(runCatching { JSONObject(c.getString(5)) }.getOrNull()), c.getString(6))
        }
        return out
    }

    /** Tout le journal (pour les statistiques). */
    fun allEntries(): List<JournalEntry> {
        val out = ArrayList<JournalEntry>()
        readableDatabase.rawQuery("SELECT id, day, meal, name, grams, json, source FROM journal ORDER BY day, meal, added", null).use { c ->
            while (c.moveToNext()) out += JournalEntry(c.getLong(0), LocalDate.parse(c.getString(1)), c.getInt(2), c.getString(3), c.getDouble(4),
                Nutrients.fromJson(runCatching { JSONObject(c.getString(5)) }.getOrNull()), c.getString(6))
        }
        return out
    }

    // ------------------------------------------------------------------ produits

    fun saveProduct(p: Product) {
        val fav = readableDatabase.rawQuery("SELECT fav FROM product WHERE barcode = ?", arrayOf(p.barcode)).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        writableDatabase.insertWithOnConflict("product", null, ContentValues().apply {
            put("barcode", p.barcode); put("json", Product.toJson(p).toString()); put("seen", System.currentTimeMillis()); put("fav", fav)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun product(barcode: String): Product? = readableDatabase.rawQuery("SELECT json FROM product WHERE barcode = ?", arrayOf(barcode)).use {
        if (it.moveToFirst()) runCatching { Product.fromJson(JSONObject(it.getString(0))) }.getOrNull() else null
    }

    /** Produits déjà scannés, les plus récents d'abord (favoris en tête si [favFirst]). */
    fun products(favFirst: Boolean = false): List<Pair<Product, Boolean>> {
        val out = ArrayList<Pair<Product, Boolean>>()
        readableDatabase.rawQuery("SELECT json, fav FROM product ORDER BY ${if (favFirst) "fav DESC, " else ""}seen DESC", null).use { c ->
            while (c.moveToNext()) runCatching { out += Product.fromJson(JSONObject(c.getString(0))) to (c.getInt(1) == 1) }
        }
        return out
    }

    fun setProductFavorite(barcode: String, fav: Boolean) {
        writableDatabase.execSQL("UPDATE product SET fav = ? WHERE barcode = ?", arrayOf<Any>(if (fav) 1 else 0, barcode))
    }

    fun deleteProduct(barcode: String) { writableDatabase.delete("product", "barcode = ?", arrayOf(barcode)) }

    // ------------------------------------------------------------------ journal

    fun addEntry(day: LocalDate, meal: Int, name: String, grams: Double, values: Nutrients, source: String?): Long =
        writableDatabase.insert("journal", null, ContentValues().apply {
            put("day", day.toString()); put("meal", meal); put("name", name); put("grams", grams); put("json", values.toJson().toString())
            put("source", source); put("added", System.currentTimeMillis())
        })

    fun entries(day: LocalDate): List<JournalEntry> {
        val out = ArrayList<JournalEntry>()
        readableDatabase.rawQuery("SELECT id, meal, name, grams, json, source FROM journal WHERE day = ? ORDER BY meal, added", arrayOf(day.toString())).use { c ->
            while (c.moveToNext()) out += JournalEntry(c.getLong(0), day, c.getInt(1), c.getString(2), c.getDouble(3),
                Nutrients.fromJson(JSONObject(c.getString(4))), c.getString(5))
        }
        return out
    }

    /** Totaux de chaque jour entre [from] et [to]. */
    fun totalsByDay(from: LocalDate, to: LocalDate): Map<LocalDate, Nutrients> {
        val out = HashMap<LocalDate, Nutrients>()
        readableDatabase.rawQuery("SELECT day, json FROM journal WHERE day BETWEEN ? AND ?", arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val d = LocalDate.parse(c.getString(0))
                out[d] = (out[d] ?: Nutrients()) + Nutrients.fromJson(JSONObject(c.getString(1)))
            }
        }
        return out
    }

    /** Calories de chaque jour entre [from] et [to] (pour la semaine). */
    fun kcalByDay(from: LocalDate, to: LocalDate): Map<LocalDate, Double> {
        val out = HashMap<LocalDate, Double>()
        readableDatabase.rawQuery("SELECT day, json FROM journal WHERE day BETWEEN ? AND ?", arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) {
                val d = LocalDate.parse(c.getString(0))
                out[d] = (out[d] ?: 0.0) + (Nutrients.fromJson(JSONObject(c.getString(1))).kcal ?: 0.0)
            }
        }
        return out
    }

    fun updateEntry(e: JournalEntry) {
        writableDatabase.update("journal", ContentValues().apply {
            put("meal", e.meal); put("name", e.name); put("grams", e.grams); put("json", e.values.toJson().toString())
        }, "id = ?", arrayOf(e.id.toString()))
    }

    fun deleteEntry(id: Long) { writableDatabase.delete("journal", "id = ?", arrayOf(id.toString())) }

    fun restoreEntry(e: JournalEntry) { addEntry(e.day, e.meal, e.name, e.grams, e.values, e.source) }

    /** Aliments et produits ajoutés récemment au journal (pour les rajouter en un geste). */
    fun recentFoods(limit: Int = 30): List<JournalEntry> {
        val out = ArrayList<JournalEntry>()
        readableDatabase.rawQuery("SELECT id, day, meal, name, grams, json, source FROM journal GROUP BY name ORDER BY MAX(added) DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) out += JournalEntry(c.getLong(0), LocalDate.parse(c.getString(1)), c.getInt(2), c.getString(3), c.getDouble(4),
                Nutrients.fromJson(JSONObject(c.getString(5))), c.getString(6))
        }
        return out
    }

    /** Recopie des lignes (repas d'hier, repas habituel) sur un jour et un repas, en une seule transaction. */
    fun addEntries(day: LocalDate, meal: Int, items: List<JournalEntry>) {
        val db = writableDatabase
        db.beginTransaction()
        try { items.forEach { addEntry(day, meal, it.name, it.grams, it.values, it.source) }; db.setTransactionSuccessful() } finally { db.endTransaction() }
    }

    // ------------------------------------------------------------------ repas habituels

    fun habits(): List<Habit> {
        val out = ArrayList<Habit>()
        readableDatabase.rawQuery("SELECT id, name, meal, items FROM habit ORDER BY used DESC, name COLLATE NOCASE", null).use { c ->
            while (c.moveToNext()) out += Habit(c.getLong(0), c.getString(1), c.getInt(2), Habit.decode(c.getString(3)))
        }
        return out
    }

    fun saveHabit(name: String, meal: Int, items: List<JournalEntry>): Long = writableDatabase.insert("habit", null, ContentValues().apply {
        put("name", name); put("meal", meal); put("items", Habit.encode(items)); put("used", System.currentTimeMillis())
    })

    fun usedHabit(id: Long) { writableDatabase.execSQL("UPDATE habit SET used = ? WHERE id = ?", arrayOf<Any>(System.currentTimeMillis(), id)) }
    fun deleteHabit(id: Long) { writableDatabase.delete("habit", "id = ?", arrayOf(id.toString())) }

    // ------------------------------------------------------------------ eau

    fun water(day: LocalDate): Int = readableDatabase.rawQuery("SELECT glasses FROM water WHERE day = ?", arrayOf(day.toString())).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun setWater(day: LocalDate, glasses: Int) {
        if (glasses <= 0) writableDatabase.delete("water", "day = ?", arrayOf(day.toString()))
        else writableDatabase.insertWithOnConflict("water", null, ContentValues().apply { put("day", day.toString()); put("glasses", glasses) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun waterByDay(from: LocalDate, to: LocalDate): Map<LocalDate, Int> = readableDatabase.rawQuery("SELECT day, glasses FROM water WHERE day BETWEEN ? AND ?",
        arrayOf(from.toString(), to.toString())).use { c -> val m = HashMap<LocalDate, Int>(); while (c.moveToNext()) m[LocalDate.parse(c.getString(0))] = c.getInt(1); m }

    // ------------------------------------------------------------------ courses

    fun shopping(): List<ShoppingItem> {
        val out = ArrayList<ShoppingItem>()
        readableDatabase.rawQuery("SELECT id, text, checked, recipe FROM shopping ORDER BY checked, added", null).use { c ->
            while (c.moveToNext()) out += ShoppingItem(c.getLong(0), c.getString(1), c.getInt(2) == 1, c.getString(3))
        }
        return out
    }

    /** Ajoute des lignes (celles déjà présentes et non cochées ne sont pas doublées). */
    fun addShopping(lines: List<String>, recipe: String?): Int {
        val existing = shopping().filter { !it.checked }.map { Text.norm(it.text) }.toSet()
        var n = 0
        val now = System.currentTimeMillis()
        lines.map { it.trim() }.filter { it.isNotBlank() && Text.norm(it) !in existing }.distinctBy { Text.norm(it) }.forEachIndexed { i, t ->
            writableDatabase.insert("shopping", null, ContentValues().apply { put("text", t); put("recipe", recipe); put("added", now + i) }); n++
        }
        return n
    }

    fun setChecked(id: Long, checked: Boolean) { writableDatabase.execSQL("UPDATE shopping SET checked = ? WHERE id = ?", arrayOf<Any>(if (checked) 1 else 0, id)) }
    fun deleteShopping(id: Long) { writableDatabase.delete("shopping", "id = ?", arrayOf(id.toString())) }
    fun clearChecked() { writableDatabase.delete("shopping", "checked = 1", null) }
    fun clearShopping() { writableDatabase.delete("shopping", null, null) }
    /** Retire les lignes non cochées venues d'une source (ex. le menu d'une semaine). */
    fun deleteShoppingFrom(prefix: String) { writableDatabase.delete("shopping", "checked = 0 AND recipe LIKE ?", arrayOf("$prefix%")) }

    // ------------------------------------------------------------------ placard

    fun pantry(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT name FROM pantry ORDER BY name COLLATE NOCASE", null).use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }

    fun addPantry(name: String) {
        val n = name.trim().ifBlank { return }
        if (pantry().any { Text.norm(it) == Text.norm(n) }) return
        writableDatabase.insert("pantry", null, ContentValues().apply { put("name", n); put("added", System.currentTimeMillis()) })
    }

    fun removePantry(name: String) { writableDatabase.delete("pantry", "name = ?", arrayOf(name)) }

    // ------------------------------------------------------------------ semaine

    fun plan(from: LocalDate, to: LocalDate): List<Planned> {
        val out = ArrayList<Planned>()
        readableDatabase.rawQuery("SELECT id, day, meal, recipe, servings FROM plan WHERE day BETWEEN ? AND ? ORDER BY day, meal", arrayOf(from.toString(), to.toString())).use { c ->
            while (c.moveToNext()) out += Planned(c.getLong(0), LocalDate.parse(c.getString(1)), c.getInt(2), c.getString(3), c.getInt(4))
        }
        return out
    }

    fun addPlan(day: LocalDate, meal: Int, recipe: String, servings: Int): Long =
        writableDatabase.insert("plan", null, ContentValues().apply { put("day", day.toString()); put("meal", meal); put("recipe", recipe); put("servings", servings) })

    fun replacePlan(id: Long, recipe: String) { writableDatabase.execSQL("UPDATE plan SET recipe = ? WHERE id = ?", arrayOf<Any>(recipe, id)) }

    fun deletePlan(id: Long) { writableDatabase.delete("plan", "id = ?", arrayOf(id.toString())) }
}

/** Objectifs du jour. */
class Goals(context: Context) {
    private val appContext = context.applicationContext
    private val sp = context.getSharedPreferences("objectifs", Context.MODE_PRIVATE)
    data class Values(val kcal: Int, val proteins: Int, val carbs: Int, val fat: Int)

    private val _values = MutableStateFlow(Values(sp.getInt("kcal", 2000), sp.getInt("p", 75), sp.getInt("g", 250), sp.getInt("l", 70)))
    val values: StateFlow<Values> = _values.asStateFlow()

    fun set(v: Values) {
        sp.edit().putInt("kcal", v.kcal).putInt("p", v.proteins).putInt("g", v.carbs).putInt("l", v.fat).apply()
        _values.value = v
        app.nutrifood.widget.DayWidgets.refresh(appContext)
    }

    /** Relit les objectifs enregistrés (après une restauration). */
    fun reload() { _values.value = Values(sp.getInt("kcal", 2000), sp.getInt("p", 75), sp.getInt("g", 250), sp.getInt("l", 70)); app.nutrifood.widget.DayWidgets.refresh(appContext) }
}

/** Open Food Facts : fiche d'un produit, et produits mieux notés de la même catégorie. */
object OpenFoodFacts {
    private const val FIELDS = "product_name,product_name_fr,generic_name,generic_name_fr,brands,quantity,image_front_url,image_url,nutriscore_grade," +
        "nova_group,nutriments,ingredients_text,ingredients_text_fr,allergens_tags,additives_tags,categories_tags,serving_quantity,traces_tags,ecoscore_grade,environmental_score_grade,ingredients_analysis_tags"

    private fun get(url: String): JSONObject = Http.client.newCall(Request.Builder().url(url).header("User-Agent", Http.userAgent).build()).execute().use { r ->
        if (r.code == 404) return JSONObject().put("status", 0)
        if (!r.isSuccessful) throw java.io.IOException("Open Food Facts ne répond pas (${r.code}).")
        JSONObject(r.body.string())
    }

    /** Fiche du produit (null : inconnu d'Open Food Facts). */
    suspend fun product(barcode: String): Product? = withContext(Dispatchers.IO) {
        Product.fromOff(barcode, get("https://world.openfoodfacts.org/api/v2/product/$barcode.json?fields=$FIELDS"))
    }

    /**
     * Produits mieux notés (Nutri-Score) de la même catégorie, vendus en France, les plus scannés d'abord.
     * Catégorie la plus précise d'abord ; si elle a trop peu de produits, la catégorie au-dessus.
     */
    suspend fun better(p: Product): List<Product> = withContext(Dispatchers.IO) {
        val grades = "abcde".substringBefore(p.nutriScore ?: "f").toList()
        if (grades.isEmpty()) return@withContext emptyList()
        // Une seule catégorie (pas de mélange) : la plus étroite qui a au moins 15 produits mieux notés. Les catégories
        // minuscules sont souvent mal remplies (Nutella : « confectionary-based-spreads », 11 produits… des confitures).
        var best: Pair<Int, List<Product>>? = null
        for (cat in p.categories.reversed().take(4)) {
            val q = "categories:\"$cat\" AND nutriscore_grade:(${grades.joinToString(" OR ")}) AND countries:\"en:france\""
            val url = "https://search.openfoodfacts.org/search?q=" + java.net.URLEncoder.encode(q, "UTF-8") +
                "&page_size=20&sort_by=-unique_scans_n&fields=code,product_name,brands,nutriscore_grade,image_front_url,quantity"
            val json = get(url)
            val hits = json.optJSONArray("hits") ?: JSONArray()
            val out = LinkedHashMap<String, Product>()
            for (i in 0 until hits.length()) {
                val h = hits.getJSONObject(i)
                val code = h.optString("code"); val name = h.optString("product_name").trim()
                if (code == p.barcode || name.isBlank() || code in out) continue
                val brand = h.optJSONArray("brands")?.optString(0)?.substringAfter(':')?.trim()?.ifBlank { null }
                out[code] = Product(code, name, brand, h.optString("quantity").ifBlank { null }, h.optString("image_front_url").ifBlank { null },
                    h.optString("nutriscore_grade").lowercase().takeIf { it in setOf("a", "b", "c", "d", "e") }, null, Nutrients(), null,
                    emptyList(), emptyList(), emptyList(), null)
            }
            val count = json.optInt("count", Int.MAX_VALUE)
            if (out.size >= 3 && count >= 15 && (best == null || count < best!!.first)) best = count to out.values.sortedBy { it.nutriScore }
        }
        best?.second ?: emptyList()
    }
}

/** Eau bue : en verres de 25 cl. Objectif : 8 verres (2 L de boissons, repère de l'EFSA avec l'eau des aliments). */
object Water {
    const val GLASS_ML = 250
    const val GOAL = 8
    fun liters(glasses: Int): String = Quantities.format(glasses * GLASS_ML / 1000.0)
}
