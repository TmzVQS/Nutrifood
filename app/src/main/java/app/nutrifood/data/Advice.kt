package app.nutrifood.data

import kotlin.math.roundToInt

/** Un conseil : bon point, attention, ou à éviter. */
data class Tip(val level: Level, val text: String) {
    enum class Level { GOOD, WARN, BAD }
}

/** Index des aliments Ciqual par mot : retrouver l'aliment d'un ingrédient en quelques microsecondes. */
class CiqualIndex(val foods: List<CiqualFood>) {
    private val byWord: Map<String, List<CiqualFood>> = LinkedHashMap<String, MutableList<CiqualFood>>().also { m ->
        foods.forEach { f -> f.words.toSet().forEach { w -> m.getOrPut(w) { ArrayList() } += f } }
    }
    private val keys = byWord.keys.toList()
    /** Mots connus des aliments, dans l'ordre de la table. */
    val words: List<String> get() = keys
    fun knows(w: String) = w in byWord
    fun named(name: String): CiqualFood? = byName[name]

    private val memo = java.util.concurrent.ConcurrentHashMap<String, Set<CiqualFood>>()

    /** Aliments dont un mot vaut [w] (ou le prolonge de 2 lettres au plus : « pomme » → « pommes »), mémorisé par mot. */
    private fun with(w: String): Set<CiqualFood> = memo.getOrPut(w) {
        keys.filter { Ciqual.wordMatches(it, w) }.flatMap { byWord.getValue(it) }.toSet()
    }

    /** Même résultat que [Ciqual.bestMatch], beaucoup plus vite. */
    private val byName = foods.associateBy { it.name }
    private val matches = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<CiqualFood>>()

    fun bestMatch(ingredient: String): CiqualFood? {
        val q = Text.ingredientWords(ingredient)
        if (q.isEmpty()) return null
        return matches.getOrPut(q.joinToString(" ")) {
            val name = Aliases.find(q)
            val core = Aliases.core(q)
            java.util.Optional.ofNullable(if (name == Aliases.UNKNOWN) null else byName[name] ?: Ciqual.best(core.flatMap { with(it) }.toSet(), core))
        }.orElse(null)
    }
}

/** Valeurs d'une portion d'une recette (estimées une fois pour toutes les recettes). */
data class RecipeFacts(val kcal: Double?, val proteins: Double?, val carbs: Double?, val fat: Double?, val reliable: Boolean, val allergens: Set<Allergen>,
                       val vegetarian: Boolean, val vegan: Boolean)

object Advice {
    /** Conseils sur un produit selon mon profil. */
    fun product(p: Product, profile: Profile): List<Tip> {
        val out = ArrayList<Tip>()
        val (has, traces) = Dietary.productAlerts(p, profile.allergies)
        if (has.isNotEmpty()) out += Tip(Tip.Level.BAD, "Contient : " + has.joinToString(", ") { it.label.lowercase() } + " (tes allergies)")
        if (traces.isNotEmpty()) out += Tip(Tip.Level.WARN, "Peut contenir des traces de " + traces.joinToString(", ") { it.label.lowercase() })
        if (profile.diet == Diet.VEGAN && p.vegan == false) out += Tip(Tip.Level.BAD, "Pas végétalien")
        if (profile.diet == Diet.VEGETARIAN && p.vegetarian == false) out += Tip(Tip.Level.BAD, "Pas végétarien")
        val n = p.per100
        val kcal = n.kcal; val prot = n.proteins; val sug = n.sugars; val fat = n.fat; val fib = n.fiber; val salt = n.salt
        when (profile.goal) {
            Goal.LOSE -> {
                if (kcal != null && kcal >= 400) out += Tip(Tip.Level.WARN, "Très calorique (${kcal.roundToInt()} kcal/100 g) : petite portion pour perdre du poids")
                if (sug != null && Levels.sugars(sug) == Levels.Level.HIGH) out += Tip(Tip.Level.WARN, "Riche en sucres (${sug.roundToInt()} g/100 g) : à limiter pour perdre du poids")
                if (fat != null && Levels.fat(fat) == Levels.Level.HIGH) out += Tip(Tip.Level.WARN, "Riche en graisses (${fat.roundToInt()} g/100 g)")
                if (fib != null && fib >= 6) out += Tip(Tip.Level.GOOD, "Riche en fibres : rassasiant")
                if (prot != null && prot >= 12 && (kcal ?: 999.0) < 250) out += Tip(Tip.Level.GOOD, "Riche en protéines et peu calorique : rassasiant")
            }
            Goal.MUSCLE -> {
                if (prot != null && prot >= 15) out += Tip(Tip.Level.GOOD, "Riche en protéines (${prot.roundToInt()} g/100 g) : bon pour prendre du muscle")
                else if (prot != null && kcal != null && kcal > 0 && prot * 4 / kcal >= 0.25) out += Tip(Tip.Level.GOOD, "Bonne part de protéines")
                if (sug != null && Levels.sugars(sug) == Levels.Level.HIGH) out += Tip(Tip.Level.WARN, "Riche en sucres : plutôt après l'entraînement, en petite quantité")
            }
            Goal.MAINTAIN -> {
                if (fib != null && fib >= 6) out += Tip(Tip.Level.GOOD, "Riche en fibres")
                if (sug != null && Levels.sugars(sug) == Levels.Level.HIGH) out += Tip(Tip.Level.WARN, "Riche en sucres : à garder occasionnel")
            }
        }
        if (salt != null && Levels.salt(salt) == Levels.Level.HIGH) out += Tip(Tip.Level.WARN, "Très salé (${"%.1f".format(java.util.Locale.FRENCH, salt)} g/100 g)")
        if (p.nova == 4) out += Tip(Tip.Level.WARN, "Ultra-transformé (NOVA 4) : à consommer moins souvent")
        if (p.palmOil == true) out += Tip(Tip.Level.WARN, "Contient de l'huile de palme")
        when (p.nutriScore) {
            "a", "b" -> out += Tip(Tip.Level.GOOD, "Bonne qualité nutritionnelle (Nutri-Score ${p.nutriScore.uppercase()})")
            "d", "e" -> if (out.none { it.level != Tip.Level.GOOD }) out += Tip(Tip.Level.WARN, "Qualité nutritionnelle faible (Nutri-Score ${p.nutriScore.uppercase()})")
        }
        // À éviter d'abord, puis attention, puis bons points (GOOD < WARN < BAD)
        return out.sortedByDescending { it.level.ordinal }
    }

    /** Groupes Ciqual qui ne sont pas des aliments « à acheter pour mieux manger ». */
    private val skipGroups = setOf("aides culinaires et ingrédients divers", "matières grasses", "aliments infantiles", "glaces et sorbets", "produits sucrés")

    /** Aliments à privilégier selon l'objectif (sans mes allergènes ni ce que mon régime exclut). */
    fun foods(foods: List<CiqualFood>, profile: Profile, limit: Int = 30): List<CiqualFood> {
        val ok = foods.filter { eligible(it, profile) }
        val n = { f: CiqualFood -> f.per100 }
        val ranked = when (profile.goal) {
            Goal.MUSCLE -> ok.filter { (n(it).proteins ?: 0.0) >= 15 }.sortedByDescending { (n(it).proteins ?: 0.0) / (n(it).kcal ?: 1.0) }
            Goal.LOSE -> ok.filter { (n(it).kcal ?: 999.0) <= 130 && ((n(it).fiber ?: 0.0) >= 3 || (n(it).proteins ?: 0.0) >= 10) }
                .sortedByDescending { ((n(it).proteins ?: 0.0) + 2 * (n(it).fiber ?: 0.0)) / (n(it).kcal ?: 1.0) }
            Goal.MAINTAIN -> ok.filter { (n(it).fiber ?: 0.0) >= 5 && (n(it).sugars ?: 0.0) < 15 }.sortedByDescending { n(it).fiber ?: 0.0 }
        }
        // Variété : un seul aliment par premier mot (pas dix sortes de thon)
        return ranked.distinctBy { it.words.firstOrNull() }.take(limit)
    }

    /** Un aliment qu'on peut conseiller tel quel à cette personne (pas un ingrédient, ni ses allergènes, ni hors de son régime). */
    fun eligible(f: CiqualFood, profile: Profile): Boolean =
        f.group !in skipGroups && "boissons" !in f.group && (f.per100.kcal ?: 0.0) > 0 && !notAdvice.containsMatchIn(f.name) &&
            (!readyMade.containsMatchIn(f.name) && f.group != "entrées et plats composés" || substitute.containsMatchIn(f.name) && profile.diet != Diet.ALL) &&
            foodAllergens(f).none { it in profile.allergies } && foodFits(f, profile.diet)

    /** Pas des aliments à conseiller tels quels : crus, secs (valeurs avant cuisson), poudres, feuilles de thé, café moulu, farines. */
    private val notAdvice = Regex("""\bcrue?s?\b|poudre|déshydraté|lyophilisé|\bs[eè]c(he)?s?\b|\bfeuille\b|moulu|farine|graine entière|pâte (brisée|feuilletée|sablée)|biscuit""", RegexOption.IGNORE_CASE)
    /** Plats tout prêts : leurs allergènes ne se lisent pas dans le nom (sauf les substituts de viande, utiles aux végétariens). */
    private val readyMade = Regex("préemballé|appertisé", RegexOption.IGNORE_CASE)
    private val substitute = Regex("""soja|seitan|tempeh|tofu|v[ée]g[ée]tal|convient aux v""", RegexOption.IGNORE_CASE)
    private val notVegan = Regex("""ne convient pas aux v|fromage|œuf|oeuf""", RegexOption.IGNORE_CASE)
    private val plantMilk = Regex("""v[ée]g[ée]tal|soja|\briz\b|amande|avoine|coco|noisette|cajou""", RegexOption.IGNORE_CASE)
    private const val ANIMAL = "viandes, œufs, poissons et assimilés"
    private const val DAIRY = "produits laitiers et assimilés"

    /** Le nom Ciqual ne dit pas tout (« Julienne ou lingue », « Galantine », « Tomme ») : le groupe complète. */
    fun foodAllergens(f: CiqualFood): Set<Allergen> {
        val found = Dietary.allergensIn(listOf(f.name)).toMutableSet()
        if (f.group == DAIRY && !plantMilk.containsMatchIn(f.name)) found += Allergen.MILK
        return found
    }

    fun foodFits(f: CiqualFood, diet: Diet): Boolean {
        if (diet == Diet.ALL) return true
        if (!Dietary.fitsDiet(listOf(f.name), emptyList(), diet)) return false
        val egg = Regex("""^(œuf|oeuf)""", RegexOption.IGNORE_CASE).containsMatchIn(f.name)
        val plant = substitute.containsMatchIn(f.name) && (diet == Diet.VEGETARIAN || !notVegan.containsMatchIn(f.name))
        return when (f.group) {
            ANIMAL -> plant || (diet == Diet.VEGETARIAN && egg)
            DAIRY -> diet == Diet.VEGETARIAN || plantMilk.containsMatchIn(f.name)
            "entrées et plats composés" -> plant
            else -> true
        }
    }

    /** Ce qui ne fait pas un repas, même riche en protéines : pas dans les idées. */
    private val notAMeal = setOf("Boisson", "Sauce", "Dessert", "Pain", "Base")
    private val notAMealWords = setOf("epice", "sauce", "marinade", "biere", "bouillon", "fumet", "fond", "lait", "leche", "vinaigrette", "confiture", "gateau", "biscuit",
        "cookie", "croissant", "sorbet", "glace", "pain", "sirop", "liqueur", "boisson", "dip", "assaisonnement", "assaisonne", "beurre", "yaourt", "dessert", "mousse", "muffin", "smoothie",
        "farce", "fermente", "fermentee", "natto")

    /**
     * Idées de recettes pour ce qu'il reste à manger aujourd'hui : dans les calories restantes, riches
     * en protéines s'il en manque, sans mes allergènes ni ce que mon régime exclut. Les plus adaptées forment une réserve,
     * dont le tirage dépend du jour et de la personne ([seed]) : même liste toute la journée, une autre le lendemain.
     */
    fun recipes(all: List<Recipe>, facts: Map<String, RecipeFacts>, profile: Profile, kcalLeft: Double, proteinLeft: Double, day: java.time.LocalDate, seed: String, limit: Int = 15): List<Pair<Recipe, RecipeFacts>> {
        val budget = kcalLeft.coerceIn(250.0, 900.0)
        val fit = all.mapNotNull { r -> facts[r.id]?.let { r to it } }.filter { (r, f) ->
            f.reliable && f.kcal != null && f.kcal in 120.0..budget && (f.proteins ?: 0.0) <= 80 && f.allergens.none { it in profile.allergies } &&
                (profile.diet == Diet.ALL || (profile.diet == Diet.VEGETARIAN && f.vegetarian) || (profile.diet == Diet.VEGAN && f.vegan)) &&
                r.kinds.none { it in notAMeal } && Text.words(r.title).none { it in notAMealWords }
        }
        val pool = fit.sortedByDescending { (_, f) ->
            val p = f.proteins ?: 0.0
            if (proteinLeft > 15) p * 4 / f.kcal!! else -f.kcal!! / 1000 + p * 4 / f.kcal
        }.take(minOf(300, maxOf(60, fit.size / 4)))
        // Variété : pas plus de deux « Poulet… » ou « Soupe… » à la fois
        val seen = HashMap<String, Int>()
        val (out, rest) = pool.sortedBy { (r, _) -> draw("$seed|$day|${r.id}") }.partition { (r, _) ->
            seen.merge(Text.words(r.title).firstOrNull().orEmpty(), 1, Int::plus)!! <= 2
        }
        return (out + rest).take(limit)
    }

    /** Nombre tiré d'un texte (FNV-1a puis mélange), toujours le même pour le même texte. Comme le site. */
    fun draw(s: String): Long {
        var h = 0x811c9dc5.toInt()
        s.forEach { h = (h xor it.code) * 0x01000193 }
        h = (h xor (h ushr 16)) * 0x85ebca6b.toInt()
        h = (h xor (h ushr 13)) * 0xc2b2ae35.toInt()
        return (h xor (h ushr 16)).toLong() and 0xffffffffL
    }

    /** Écarts de la semaine (moyenne par jour) par rapport aux objectifs, en pourcentage. */
    data class WeekGap(val days: Int, val kcal: Double, val proteins: Double, val carbs: Double, val fat: Double)

    fun week(totals: Collection<Nutrients>, goals: Goals.Values): WeekGap? {
        val days = totals.count { (it.kcal ?: 0.0) > 0 }
        if (days == 0) return null
        fun avg(sel: (Nutrients) -> Double?) = totals.filter { (it.kcal ?: 0.0) > 0 }.sumOf { sel(it) ?: 0.0 } / days
        return WeekGap(days, avg { it.kcal } / goals.kcal - 1, avg { it.proteins } / goals.proteins - 1, avg { it.carbs } / goals.carbs - 1, avg { it.fat } / goals.fat - 1)
    }

    private class Suggestion(val name: String, val diet: Diet, vararg val allergens: Allergen)
    private fun allowed(p: Profile, all: List<Suggestion>) = all.filter { s -> p.diet <= s.diet && s.allergens.none { it in p.allergies } }.map { it.name }

    /** Ce qu'il manque dans la semaine. On ne cite que des aliments permis par le régime et les allergies. */
    fun weekTip(g: WeekGap, p: Profile): Tip {
        val proteins = allowed(p, listOf(Suggestion("œufs", Diet.VEGETARIAN, Allergen.EGGS), Suggestion("poisson", Diet.ALL, Allergen.FISH), Suggestion("viande blanche", Diet.ALL),
            Suggestion("légumineuses", Diet.VEGAN), Suggestion("skyr ou fromage blanc", Diet.VEGETARIAN, Allergen.MILK))) +
            (if (p.diet != Diet.ALL && Allergen.SOY !in p.allergies) listOf("tofu") else emptyList())
        val snack = allowed(p, listOf(Suggestion("fruits secs", Diet.VEGAN, Allergen.NUTS, Allergen.SULPHITES), Suggestion("laitage", Diet.VEGETARIAN, Allergen.MILK),
            Suggestion("pain complet", Diet.VEGAN, Allergen.GLUTEN), Suggestion("banane", Diet.VEGAN)))
        val worst = maxOf(kotlin.math.abs(g.kcal), kotlin.math.abs(g.proteins), kotlin.math.abs(g.carbs), kotlin.math.abs(g.fat))
        return when {
            g.kcal < -0.3 -> Tip(Tip.Level.WARN, "Tu notes beaucoup moins que ton objectif : des repas oubliés dans le journal, ou des portions trop petites ?")
            g.proteins < -0.15 -> Tip(Tip.Level.WARN, "Il te manque des protéines : ${proteins.joinToString(", ")} à chaque repas.")
            p.goal == Goal.LOSE && g.kcal > 0.05 -> Tip(Tip.Level.WARN, "Tu dépasses ton objectif calorique en moyenne : regarde les collations et les boissons sucrées.")
            p.goal == Goal.MUSCLE && g.kcal < -0.1 -> Tip(Tip.Level.WARN, "Tu manges moins que ton objectif : ajoute une collation (${snack.joinToString(", ")}).")
            g.kcal > 0.15 -> Tip(Tip.Level.WARN, "Tu manges plus que ton objectif en moyenne : regarde les portions, les collations et les boissons sucrées.")
            g.kcal < -0.15 -> Tip(Tip.Level.WARN, "Tu manges moins que ton objectif en moyenne : ajoute une collation (${snack.joinToString(", ")}).")
            g.carbs < -0.25 -> Tip(Tip.Level.WARN, "Peu de glucides : féculents complets, fruits et légumineuses donnent de l'énergie.")
            g.fat > 0.25 -> Tip(Tip.Level.WARN, "Beaucoup de lipides : privilégie les cuissons douces et les huiles végétales en petite quantité.")
            g.fat < -0.25 -> Tip(Tip.Level.WARN, "Peu de lipides : un filet d'huile d'olive ou de colza, ou un avocat, en apporte de bons.")
            worst > 0.25 -> Tip(Tip.Level.GOOD, "Tes calories sont proches de ton objectif. Regarde ci-dessus ce qui s'en écarte encore.")
            else -> Tip(Tip.Level.GOOD, "Ta semaine est bien équilibrée par rapport à tes objectifs.")
        }
    }

    fun general(p: Profile): List<String> {
        val nuts = Allergen.NUTS !in p.allergies
        val out = when (p.goal) {
            Goal.LOSE -> listOf("Des légumes à chaque repas (la moitié de l'assiette) : volume et fibres pour peu de calories.",
                "Des protéines à chaque repas pour garder le muscle et tenir jusqu'au repas suivant.",
                "Limite les boissons sucrées, l'alcool et les produits ultra-transformés (NOVA 4).",
                "Vise environ 0,5 kg par semaine : plus vite, on perd aussi du muscle.")
            Goal.MUSCLE -> listOf("Des protéines réparties sur 3 à 4 repas (20 à 40 g à chaque fois).",
                "Un repas avec glucides et protéines dans les heures qui suivent l'entraînement.",
                "Des féculents complets et des bonnes graisses (huile d'olive, ${if (nuts) "noix, " else ""}avocat) pour l'énergie.",
                "Sans musculation régulière, les protéines en plus ne construisent pas de muscle.")
            Goal.MAINTAIN -> listOf("Cinq fruits et légumes par jour, des féculents complets, des légumineuses deux fois par semaine.",
                if (p.diet == Diet.ALL && Allergen.FISH !in p.allergies) "Du poisson deux fois par semaine, dont un gras (sardine, maquereau, saumon)."
                else "Des oméga-3 tous les jours : huile de colza${if (nuts) ", noix" else ""}, graines de lin ou de chia.",
                "Fais-toi plaisir de temps en temps : c'est l'équilibre sur la semaine qui compte.")
        }
        return if (p.diet == Diet.VEGAN) out + "Sans aucun produit animal, un complément de vitamine B12 est nécessaire : parles-en à ton médecin ou à ton pharmacien." else out
    }
}
