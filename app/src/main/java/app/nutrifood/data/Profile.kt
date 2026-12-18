package app.nutrifood.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

enum class Sex(val label: String) { FEMALE("Femme"), MALE("Homme") }

enum class Activity(val label: String, val detail: String, val factor: Double) {
    SEDENTARY("Sédentaire", "Assis la plupart du temps, peu de sport", 1.2),
    LIGHT("Peu actif", "Marche, sport 1 à 3 fois par semaine", 1.375),
    MODERATE("Actif", "Sport 3 à 5 fois par semaine", 1.55),
    ACTIVE("Très actif", "Sport presque tous les jours", 1.725),
    ATHLETE("Sportif intensif", "Entraînement intense ou métier physique", 1.9),
}

enum class Goal(val label: String) { LOSE("Perdre du poids"), MAINTAIN("Garder mon poids"), MUSCLE("Prendre du muscle") }

enum class Diet(val label: String) { ALL("Tout"), VEGETARIAN("Végétarien"), VEGAN("Végétalien") }

/** Les 14 allergènes à déclarer en Europe. */
enum class Allergen(val label: String, val off: List<String>) {
    GLUTEN("Gluten", listOf("gluten")),
    MILK("Lait", listOf("milk")),
    EGGS("Œufs", listOf("eggs")),
    NUTS("Fruits à coque", listOf("nuts")),
    PEANUTS("Arachides", listOf("peanuts")),
    SOY("Soja", listOf("soybeans")),
    FISH("Poisson", listOf("fish")),
    CRUSTACEANS("Crustacés", listOf("crustaceans")),
    MOLLUSCS("Mollusques", listOf("molluscs")),
    SESAME("Sésame", listOf("sesame-seeds")),
    MUSTARD("Moutarde", listOf("mustard")),
    CELERY("Céleri", listOf("celery")),
    SULPHITES("Sulfites", listOf("sulphur-dioxide-and-sulphites")),
    LUPIN("Lupin", listOf("lupin")),
}

data class Profile(
    val sex: Sex? = null, val age: Int? = null, val heightCm: Int? = null, val weightKg: Double? = null,
    val activity: Activity = Activity.LIGHT, val goal: Goal = Goal.MAINTAIN, val diet: Diet = Diet.ALL,
    val allergies: Set<Allergen> = emptySet(),
    /** Objectifs recalculés à chaque changement du profil (désactivé dès qu'on les règle à la main). */
    val autoGoals: Boolean = true,
    /** Recettes contenant un de mes allergènes : cachées (sinon seulement signalées). */
    val hideAllergenRecipes: Boolean = true,
) {
    val complete: Boolean get() = sex != null && age != null && heightCm != null && weightKg != null

    fun toJson(): JSONObject = JSONObject().apply {
        sex?.let { put("sex", it.name) }; age?.let { put("age", it) }; heightCm?.let { put("h", it) }; weightKg?.let { put("w", it) }
        put("act", activity.name); put("goal", goal.name); put("diet", diet.name); put("all", JSONArray(allergies.map { it.name }))
        put("auto", autoGoals); put("hide", hideAllergenRecipes)
    }

    companion object {
        fun fromJson(o: JSONObject): Profile = Profile(
            sex = o.optString("sex").let { s -> Sex.entries.firstOrNull { it.name == s } },
            age = o.optInt("age").takeIf { it > 0 }, heightCm = o.optInt("h").takeIf { it > 0 },
            weightKg = o.optDouble("w").takeIf { !it.isNaN() && it > 0 },
            activity = o.optString("act").let { s -> Activity.entries.firstOrNull { it.name == s } } ?: Activity.LIGHT,
            goal = o.optString("goal").let { s -> Goal.entries.firstOrNull { it.name == s } } ?: Goal.MAINTAIN,
            diet = o.optString("diet").let { s -> Diet.entries.firstOrNull { it.name == s } } ?: Diet.ALL,
            allergies = o.optJSONArray("all")?.let { a -> (0 until a.length()).mapNotNull { i -> Allergen.entries.firstOrNull { it.name == a.optString(i) } }.toSet() }.orEmpty(),
            autoGoals = o.optBoolean("auto", true), hideAllergenRecipes = o.optBoolean("hide", true),
        )
    }
}

/** Calcul des objectifs du jour à partir du profil. */
object Targets {
    /** Ce que veut dire l'objectif « perdre du poids » pour cette personne (le plancher change tout pour une petite dépense). */
    fun loseNote(p: Profile): String {
        val t = tdee(p) ?: return ""
        val floor = if (p.sex == Sex.MALE) 1500 else 1200
        return when {
            (p.age ?: 18) < 18 -> "Avant 18 ans, pas de régime sans l'avis d'un médecin : l'objectif est ta dépense, pour bien grandir."
            t <= floor -> "Ta dépense est déjà sous $floor kcal : manger moins serait risqué. L'objectif est donc ta dépense ; pour perdre, bouge davantage et parles-en à un médecin."
            t - 500 < floor -> "On ne descend pas sous $floor kcal par jour : la perte sera plus lente que 0,5 kg par semaine. Bouger davantage aide."
            else -> "Pour perdre environ 0,5 kg par semaine : 500 kcal de moins, et beaucoup de protéines pour garder le muscle."
        }
    }

    /** Métabolisme de base (formule de Mifflin-St Jeor, la plus utilisée par les diététiciens). */
    fun bmr(p: Profile): Double? {
        val w = p.weightKg ?: return null; val h = p.heightCm ?: return null; val a = p.age ?: return null; val s = p.sex ?: return null
        return 10 * w + 6.25 * h - 5 * a + if (s == Sex.MALE) 5 else -161
    }

    /** Dépense du jour (métabolisme × activité). */
    fun tdee(p: Profile): Double? = bmr(p)?.times(p.activity.factor)

    /**
     * Objectifs : perdre du poids = −500 kcal/jour (environ 0,5 kg par semaine), jamais sous 1 200 (femme) /
     * 1 500 kcal (homme) ; muscle = +300 kcal. Protéines par kg : 1,8 (perte, pour garder le muscle), 1,2
     * (maintien), 2,0 (muscle). Lipides : 30 % des calories. Glucides : le reste.
     */
    fun compute(p: Profile): Goals.Values? {
        val t = tdee(p) ?: return null
        val w = p.weightKg ?: return null
        val floor = if (p.sex == Sex.MALE) 1500.0 else 1200.0
        // Jamais plus que la dépense pour perdre du poids (petite personne âgée : 1 200 kcal serait au-dessus de ce qu'elle brûle)
        val kcal = when (p.goal) { Goal.LOSE -> if ((p.age ?: 18) < 18) t else minOf(maxOf(t - 500, floor), t); Goal.MAINTAIN -> t; Goal.MUSCLE -> t + 300 }
        // Protéines au poids « de référence » (IMC 25) en cas de surpoids : 150 kg ne demandent pas 270 g de protéines
        val ref = p.heightCm?.let { h -> minOf(w, 25.0 * (h / 100.0) * (h / 100.0)) } ?: w
        val protein = ref * when (p.goal) { Goal.LOSE -> 1.8; Goal.MAINTAIN -> 1.2; Goal.MUSCLE -> 2.0 }
        val fat = kcal * 0.30 / 9
        val carbs = ((kcal - protein * 4 - fat * 9) / 4).coerceAtLeast(50.0)
        return Goals.Values(round5(kcal), protein.roundToInt(), carbs.roundToInt(), fat.roundToInt())
    }

    private fun round5(v: Double) = ((v / 10).roundToInt() * 10)

    fun bmi(p: Profile): Double? { val w = p.weightKg ?: return null; val h = (p.heightCm ?: return null) / 100.0; return w / (h * h) }
}

/** Allergènes et régime : dans une recette, un produit, un aliment. */
object Dietary {
    /** Allergènes présents dans des lignes d'ingrédients (mots de [DietWords]). */
    fun allergensIn(lines: List<String>): Set<Allergen> {
        val found = lines.flatMapTo(HashSet()) { DietWords.find(it) }
        return Allergen.entries.filterTo(LinkedHashSet()) { it.name in found }
    }

    fun allergensOf(r: Recipe): Set<Allergen> {
        val title = DietWords.findInTitle(r.title)
        return allergensIn(r.ingredients.map(DietWords::line)) + Allergen.entries.filter { it.name in title }
    }

    fun fits(r: Recipe, diet: Diet): Boolean = diet == Diet.ALL || fitsDiet(r.ingredients.map(DietWords::line), r.tags, diet) &&
        ("Végétarien" in r.tags || "Végétalien" in r.tags || DietWords.findInTitle(r.title).none { it in banned(diet) })

    /**
     * Étiquettes affichées sous le titre. Celles d'origine se trompent parfois (« Sans gluten » avec de la farine,
     * « Végétalien » avec du yaourt) : on ne montre que celles que les ingrédients confirment.
     */
    fun shownTags(r: Recipe): List<String> = r.tags.mapNotNull { t ->
        when (t) {
            "Végétalien" -> if (fits(r, Diet.VEGAN)) t else if (fits(r, Diet.VEGETARIAN)) "Végétarien" else null
            "Végétarien" -> t.takeIf { fits(r, Diet.VEGETARIAN) }
            "Sans gluten" -> t.takeIf { Allergen.GLUTEN !in allergensOf(r) }
            else -> t
        }
    }.distinct()

    private fun banned(diet: Diet) = if (diet == Diet.VEGETARIAN) setOf(DietWords.MEAT) else setOf(DietWords.MEAT, DietWords.HONEY, Allergen.MILK.name, Allergen.EGGS.name)

    /**
     * Compatible avec mon régime ? L'étiquette « Végétarien » d'une recette ne suffit pas si un ingrédient la contredit,
     * sauf s'il est au choix ou facultatif.
     */
    fun fitsDiet(lines: List<String>, tags: List<String>, diet: Diet): Boolean {
        if (diet == Diet.ALL) return true
        val banned = banned(diet)
        val tagged = "Végétalien" in tags || (diet == Diet.VEGETARIAN && "Végétarien" in tags)
        return lines.none { l -> DietWords.find(l).any { it in banned } && !(tagged && DietWords.avoidable(l)) }
    }

    /** Allergènes d'un produit (déclarés ou en traces) qui me concernent. */
    fun productAlerts(p: Product, mine: Set<Allergen>): Pair<Set<Allergen>, Set<Allergen>> {
        fun match(list: List<String>) = mine.filter { a -> list.any { t -> a.off.any { o -> t.substringAfter(':') == o } } }.toSet()
        return match(p.allergenTags) to (match(p.traces) - match(p.allergenTags))
    }
}

/** Profil enregistré. */
class ProfileStore(context: Context) {
    private val sp = context.getSharedPreferences("profil", Context.MODE_PRIVATE)
    private val _profile = MutableStateFlow(runCatching { Profile.fromJson(JSONObject(sp.getString("p", "{}")!!)) }.getOrDefault(Profile()))
    val profile: StateFlow<Profile> = _profile.asStateFlow()
    fun set(p: Profile) { sp.edit().putString("p", p.toJson().toString()).apply(); _profile.value = p }
    /** Relit le profil enregistré (après une restauration). */
    fun reload() { _profile.value = runCatching { Profile.fromJson(JSONObject(sp.getString("p", "{}")!!)) }.getOrDefault(Profile()) }
}
