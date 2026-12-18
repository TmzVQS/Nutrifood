package app.nutrifood.data

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Vitamines et minéraux : ce que je mange en moyenne par rapport aux repères de l'ANSES, et de quoi combler ce
 * qui manque (aliments et recettes, sans mes allergènes et dans mon régime).
 */
object Micros {
    /** Repères d'un adulte (ANSES 2021, RNP sinon apport satisfaisant), selon le sexe et l'âge. */
    fun reference(p: Profile): Map<Micro, Double> {
        val man = p.sex == Sex.MALE
        val age = p.age ?: 30
        return mapOf(
            // Fer : 11 mg, 16 mg pour une femme avant 50 ans (pertes menstruelles)
            Micro.IRON to if (man || age >= 50) 11.0 else 16.0,
            Micro.CALCIUM to if (age < 25) 1000.0 else 950.0,
            Micro.MAGNESIUM to if (man) 420.0 else 360.0,
            Micro.ZINC to if (man) 11.0 else 8.9,
            Micro.POTASSIUM to 3500.0,
            Micro.IODINE to 150.0,
            Micro.VIT_D to 15.0,
            Micro.VIT_B12 to 4.0,
            Micro.FOLATE to 330.0,
            Micro.VIT_C to 110.0,
            Micro.VIT_A to if (man) 750.0 else 650.0,
        )
    }

    /** Moyenne par jour, et sur combien de jours elle repose. */
    data class Intake(val days: Int, val perDay: Map<Micro, Double>)

    /**
     * Moyenne de chaque vitamine et minéral sur les jours notés. [fill] retrouve les valeurs d'une ligne qui n'en a pas
     * (notée avant la version 2.0 : aliment Ciqual, recette). Un jour ne compte que si on connaît les valeurs d'au moins
     * 60 % de ses calories ; le reste du jour est estimé dans la même proportion (il n'y a pas de chiffre exact).
     */
    fun average(entries: List<JournalEntry>, fill: (JournalEntry) -> Map<Micro, Double>?): Intake? {
        val byDay = entries.groupBy { it.day }
        val totals = HashMap<Micro, Double>()
        var days = 0
        for ((_, list) in byDay) {
            val kcal = list.sumOf { it.values.kcal ?: 0.0 }
            if (kcal < 600) continue   // jour à peine noté : il fausserait la moyenne
            var knownKcal = 0.0
            val sum = HashMap<Micro, Double>()
            for (e in list) {
                val m = e.values.micro.ifEmpty { fill(e).orEmpty() }
                if (m.isEmpty()) continue
                knownKcal += e.values.kcal ?: 0.0
                m.forEach { (k, v) -> sum.merge(k, v, Double::plus) }
            }
            val share = knownKcal / kcal
            if (share < 0.6) continue
            days++
            sum.forEach { (k, v) -> totals.merge(k, v / share, Double::plus) }
        }
        if (days == 0) return null
        return Intake(days, totals.mapValues { it.value / days })
    }

    /** Part du repère (1 = 100 %), triée du plus manquant au mieux couvert. */
    fun gaps(i: Intake, ref: Map<Micro, Double>): List<Pair<Micro, Double>> =
        ref.map { (m, r) -> m to (i.perDay[m] ?: 0.0) / r }.sortedBy { it.second }

    /** Portion habituelle d'un aliment (g) : ce qu'on en mange vraiment, pas 100 g de thym. */
    fun portion(f: CiqualFood): Double = when {
        f.group.startsWith("fruits, légumes") && Regex("""\b(noix|amande|noisette|graine|cajou|pistache|sésame|lin|chia|tournesol|courge)\b""", RegexOption.IGNORE_CASE).containsMatchIn(f.name) -> 30.0
        f.group.startsWith("produits laitiers") && Regex("""fromage|emmental|comté|parmesan|gruyère|roquefort|camembert""", RegexOption.IGNORE_CASE).containsMatchIn(f.name) && !Regex("blanc|frais", RegexOption.IGNORE_CASE).containsMatchIn(f.name) -> 30.0
        f.group.startsWith("produits laitiers") -> 125.0
        f.group.startsWith("viandes, œufs, poissons") && Regex("""^(œuf|oeuf)""", RegexOption.IGNORE_CASE).containsMatchIn(f.name) -> 100.0
        f.group.startsWith("viandes, œufs, poissons") -> 120.0
        f.group.startsWith("produits céréaliers") -> 150.0
        f.group.startsWith("fruits, légumes") -> 150.0
        else -> 100.0
    }

    /** Aliments qui apportent beaucoup de [m] par portion, permis par mon profil (un par premier mot, pour varier). */
    fun richFoods(foods: List<CiqualFood>, m: Micro, profile: Profile, limit: Int = 8): List<Pair<CiqualFood, Double>> =
        foods.asSequence().filter { (it.per100.micro[m] ?: 0.0) > 0 && (it.per100.kcal ?: 999.0) <= 450 && !enriched.containsMatchIn(it.name) && Advice.eligible(it, profile) }
            .map { it to it.per100.micro.getValue(m) * portion(it) / 100 }
            .sortedByDescending { it.second }.distinctBy { it.first.words.firstOrNull() }.take(limit).toList()

    /** Produits enrichis : leur teneur dépend de la marque. */
    private val enriched = Regex("""enrichi|restauré|complément|levure""", RegexOption.IGNORE_CASE)

    /** Recettes (valeurs fiables) qui apportent le plus de [m] par part, permises par mon profil. */
    fun richRecipes(all: List<Recipe>, facts: Map<String, RecipeFacts>, micros: Map<String, Map<Micro, Double>>, m: Micro, profile: Profile, limit: Int = 6): List<Pair<Recipe, Double>> =
        all.asSequence().mapNotNull { r -> micros[r.id]?.get(m)?.let { v -> Triple(r, facts[r.id], v) } }
            .filter { (r, f, v) -> v > 0 && f != null && f.reliable && (f.kcal ?: 0.0) in 150.0..900.0 && f.allergens.none { it in profile.allergies } &&
                (profile.diet == Diet.ALL || (profile.diet == Diet.VEGETARIAN && f.vegetarian) || (profile.diet == Diet.VEGAN && f.vegan)) && "Base" !in r.kinds && "Sauce" !in r.kinds }
            .sortedByDescending { it.third }.distinctBy { Text.words(it.first.title).firstOrNull() }.take(limit).map { it.first to it.third }.toList()

    /** « 8,2 mg » */
    /** En décimales (« 1,8 mg »), jamais en fractions de cuisine. */
    fun format(m: Micro, v: Double): String = (when {
        v >= 100 -> v.roundToInt().toString()
        v >= 10 -> Math.round(v).toString()
        else -> "%.1f".format(java.util.Locale.FRENCH, v).removeSuffix(",0")
    }) + " " + m.unit

    /** Ce qu'il faut savoir en plus pour certains manques. */
    fun note(m: Micro, p: Profile): String? = when (m) {
        Micro.VIT_B12 -> if (p.diet == Diet.VEGAN) "Sans produit animal, la B12 ne vient que d'un complément : parles-en à ton médecin ou à ton pharmacien." else null
        Micro.VIT_D -> "La vitamine D vient surtout du soleil ; l'hiver, peu d'aliments suffisent. Un médecin peut conseiller un complément."
        Micro.IRON -> if (p.diet != Diet.ALL) "Le fer des végétaux s'absorbe mieux avec de la vitamine C dans le même repas (agrume, poivron, kiwi), et moins avec du thé ou du café." else null
        Micro.IODINE -> "Le sel iodé, les produits de la mer et les laitages en apportent l'essentiel."
        else -> null
    }

    // ------------------------------------------------------------------ valeurs des recettes livrées (micros.dat)

    /** Une ligne de micros.dat : valeurs par part dans l'ordre de [Micro] (null : inconnue). */
    fun decodeRow(a: org.json.JSONArray): Map<Micro, Double> = Micro.entries.mapIndexedNotNull { i, m -> if (a.isNull(i)) null else m to a.getDouble(i) }.toMap()

    fun encodeRow(v: Map<Micro, Double>): org.json.JSONArray = org.json.JSONArray().apply {
        Micro.entries.forEach { m -> put(v[m]?.let { java.math.BigDecimal(it).round(java.math.MathContext(3)).toDouble() } ?: org.json.JSONObject.NULL) }
    }

    /** Jours de [from] à [to] inclus. */
    fun days(from: LocalDate, to: LocalDate): Long = java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1
}
