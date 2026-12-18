package app.nutrifood.data

import java.time.LocalDate
import kotlin.math.abs

/**
 * Menu de la semaine composé par l'appli : chaque repas libre reçoit la recette qui va le mieux, compte tenu
 * - des objectifs (calories et protéines de ce repas, une part de l'objectif du jour),
 * - des allergies et du régime (jamais une recette qui ne convient pas),
 * - du placard (recettes qui utilisent ce qu'on a),
 * - de ce qui a manqué ces derniers jours (vitamines et minéraux sous 70 % du repère),
 * - du temps de préparation (limite choisie ; durée estimée d'après les étapes si la recette ne la donne pas),
 * - de la variété (jamais deux fois la même recette, ni deux plats du même nom de suite).
 * Le tirage dépend de la semaine et d'une graine : « Une autre semaine » donne un autre menu, toujours aussi adapté.
 * Calcul en mémoire seulement, en une fraction de seconde (pas de réseau).
 */
object MenuPlanner {
    /** Repas planifiables : déjeuner et dîner (les livres de recettes ont peu de petits-déjeuners). Part de l'objectif du jour. */
    val mealShare = mapOf(1 to 0.35, 2 to 0.30)

    data class Options(
        val meals: Set<Int> = setOf(1, 2),
        val servings: Int = 2,
        /** Minutes au plus (null : peu importe). */
        val maxMinutes: Int? = null,
        val usePantry: Boolean = true,
        val seed: Int = 0,
    )

    data class Slot(val day: LocalDate, val meal: Int)

    /** Ce qu'il faut savoir d'une recette pour la noter (préparé une fois). */
    class Candidate(val recipe: Recipe, val facts: RecipeFacts, val micros: Map<Micro, Double>, val pantry: Double, val minutes: Int) {
        val family: String = Text.words(recipe.title).firstOrNull().orEmpty()
        /** Variantes d'un même plat (« Riz sauté thaï aux cacahuètes » et sa version végétalienne) : une seule par semaine. */
        val dish: String = Text.words(recipe.title.substringBefore('(')).take(3).joinToString(" ")
        /** Viande ou poisson principal (variété sur la semaine), null pour un plat sans. */
        val main: String? = mainOf(recipe)
    }

    private val mains = listOf(
        "volaille" to Regex("""\b(poulet|poule|volaille|dinde|chicken|canard|pintade|coquelet)\b"""),
        "bœuf" to Regex("""\b(boeuf|bœuf|veau|steak|bavette|beef)\b"""),
        "porc" to Regex("""\b(porc|saucisses?|jambon|lardons?|chorizo|pork|sausage)\b"""),
        "agneau" to Regex("""\b(agneau|mouton|lamb)\b"""),
        "poisson" to Regex("""\b(poisson|thon|saumon|cabillaud|morue|merlu|sardines?|maquereau|truite|colin|lieu|fish)\b"""),
        "fruits de mer" to Regex("""\b(crevettes?|moules?|calamars?|seiches?|poulpe|coquilles?|crabe|langoustines?)\b"""),
        // Sans viande aussi, pas trois fois les mêmes légumineuses
        "lentilles" to Regex("""\b(lentilles?|lentils?|dal|dahl|dhal|masoor)\b"""),
        "pois chiches" to Regex("""\b(pois chiches?|chickpeas?|garbanzos?|besan|houmous|falafels?)\b"""),
        "haricots" to Regex("""\b(haricots? (rouges?|blancs?|noirs?|secs?)|flageolets?|kidney|black beans?|feves?)\b"""),
        "soja" to Regex("""\b(tofu|tempeh|soja|soy|seitan)\b"""),
        "œufs" to Regex("""\b(oeufs?|œufs?|eggs?|omelettes?|frittata)\b"""),
    )

    fun mainOf(r: Recipe): String? {
        val t = Text.norm(r.title)
        mains.firstOrNull { it.second.containsMatchIn(t) }?.let { return it.first }
        val first = r.ingredients.take(3).joinToString(" ") { Text.norm(it.text) }
        return mains.firstOrNull { it.second.containsMatchIn(first) }?.first
    }

    /** Pas des plats : tartinades, trempettes, garnitures… même sans type dans la recette. */
    private val notADish = Regex("""\b(tartinade|trempette|dip|garniture|farce|pate a tartiner|condiment|chutney|marinade|beignets?|fritters?|pakoras?|pakodas?|bhajis?|samoussas?|samosas?|snacks?|amuse.bouches?|chips)\b""")

    /** Durée d'une recette : celle qu'elle donne, sinon les durées citées dans les étapes plus 3 minutes par étape. */
    fun minutes(r: Recipe): Int = r.minutes ?: (r.steps.filter { !it.header }.sumOf { st -> Quantities.durations(st.text).maxOrNull() ?: 0 } / 60 +
        3 * r.steps.count { !it.header } + 5)

    private val notAMeal = setOf("Boisson", "Sauce", "Dessert", "Pain", "Base", "Accompagnement")

    /** Recettes possibles pour cette personne : valeurs fiables, un vrai repas, dans son régime, sans ses allergènes. */
    fun candidates(index: List<RecipeSearch.Indexed>, facts: Map<String, RecipeFacts>, micros: Map<String, Map<Micro, Double>>,
                   profile: Profile, pantry: List<String>, opt: Options): List<Candidate> {
        val have = if (opt.usePantry) RecipeSearch.prepare(pantry) else emptyList()
        return index.mapNotNull { ix ->
            val r = ix.recipe
            val f = facts[r.id] ?: return@mapNotNull null
            if (!f.reliable || f.kcal == null || f.kcal < 200 || f.kcal > 1100) return@mapNotNull null
            // Un plat ou une soupe (les recettes livrées le disent ; les miennes n'ont pas toujours de type)
            if (if (r.own) r.kinds.isNotEmpty() && "Plat" !in r.kinds && "Soupe" !in r.kinds else "Plat" !in r.kinds && "Soupe" !in r.kinds) return@mapNotNull null
            if (r.kinds.any { it in notAMeal } || notADish.containsMatchIn(Text.norm(r.title))) return@mapNotNull null
            if (f.allergens.any { it in profile.allergies }) return@mapNotNull null
            if (profile.diet == Diet.VEGETARIAN && !f.vegetarian || profile.diet == Diet.VEGAN && !f.vegan) return@mapNotNull null
            val min = minutes(r)
            if (opt.maxMinutes != null && min > opt.maxMinutes) return@mapNotNull null
            Candidate(r, f, micros[r.id].orEmpty(), RecipeSearch.pantryShare(ix, have), min)
        }
    }

    /**
     * Note d'une recette pour un repas (plus bas = mieux) : écart aux calories visées, protéines manquantes, puis
     * bonus du placard et des vitamines qui manquent, et un petit tirage pour varier d'une semaine à l'autre.
     */
    fun score(c: Candidate, slot: Slot, goals: Goals.Values, gaps: Map<Micro, Double>, refs: Map<Micro, Double>, seed: String): Double {
        val share = mealShare[slot.meal] ?: 0.3
        val kcalTarget = goals.kcal * share
        val protTarget = goals.proteins * share
        val kcal = c.facts.kcal ?: kcalTarget
        var s = abs(kcal - kcalTarget) / kcalTarget * 2.0
        s += ((protTarget - (c.facts.proteins ?: 0.0)) / protTarget).coerceAtLeast(0.0) * 1.5
        s -= c.pantry * 0.8
        // Ce qui a manqué : la recette en apporte une bonne part du repère d'un jour
        gaps.forEach { (m, missing) -> val v = c.micros[m] ?: return@forEach; val r = refs[m] ?: return@forEach; s -= (v / r).coerceAtMost(0.6) * missing * 1.2 }
        s += (Advice.draw("$seed|${slot.day}|${slot.meal}|${c.recipe.id}") % 1000) / 1000.0 * 0.6
        return s
    }

    /**
     * Remplit [slots] (les repas libres) en évitant [taken] (recettes déjà prévues cette semaine). Renvoie la recette
     * choisie pour chaque repas. Jamais deux fois la même recette, ni le même « nom de famille » (Poulet…, Soupe…) deux
     * repas de suite.
     */
    fun plan(slots: List<Slot>, cands: List<Candidate>, goals: Goals.Values, gaps: Map<Micro, Double>, refs: Map<Micro, Double>,
             taken: List<Pair<Slot, String>>, seed: String): Map<Slot, Candidate> {
        val used = taken.map { it.second }.toMutableSet()
        val dishes = cands.filter { it.recipe.id in used }.mapTo(HashSet()) { it.dish }
        val families = HashMap<LocalDate, MutableSet<String>>()
        val mainCount = HashMap<String, Int>()
        cands.filter { it.recipe.id in used }.forEach { c -> taken.filter { it.second == c.recipe.id }.forEach { (s, _) ->
            families.getOrPut(s.day) { HashSet() } += c.family; c.main?.let { m -> families.getOrPut(s.day) { HashSet() } += "#$m"; mainCount.merge(m, 1, Int::plus) } } }
        // Les vitamines déjà bien apportées par les repas choisis comptent moins pour les suivants
        val left = gaps.toMutableMap()
        val out = LinkedHashMap<Slot, Candidate>()
        for (slot in slots.sortedWith(compareBy({ it.day }, { it.meal }))) {
            val near = (-1..1).flatMap { families[slot.day.plusDays(it.toLong())].orEmpty() }.toSet()
            // Même viande ou poisson : pas deux jours de suite, 3 fois par semaine au plus
            val best = cands.asSequence().filter { it.recipe.id !in used && it.dish !in dishes && it.family !in near && (it.main == null || "#${it.main}" !in near && (mainCount[it.main] ?: 0) < 3) }
                .minByOrNull { score(it, slot, goals, left, refs, seed) } ?: cands.filter { it.recipe.id !in used }.minByOrNull { score(it, slot, goals, left, refs, seed) } ?: continue
            out[slot] = best
            used += best.recipe.id
            dishes += best.dish
            families.getOrPut(slot.day) { HashSet() } += best.family
            best.main?.let { families.getOrPut(slot.day) { HashSet() } += "#$it"; mainCount.merge(it, 1, Int::plus) }
            best.micros.forEach { (m, v) -> left[m]?.let { g -> refs[m]?.let { r -> left[m] = (g - v / r / 7).coerceAtLeast(0.0) } } }
        }
        return out
    }

    /** Ce qui manque (0..1) pour les vitamines sous 70 % du repère ces derniers jours. */
    fun gaps(intake: Micros.Intake?, refs: Map<Micro, Double>): Map<Micro, Double> =
        intake?.let { i -> Micros.gaps(i, refs).filter { it.second < 0.7 }.associate { it.first to (1 - it.second) } }.orEmpty()
}
