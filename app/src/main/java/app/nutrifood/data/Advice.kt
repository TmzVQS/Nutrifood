package app.nutrifood.data

import kotlin.math.roundToInt

/** Un conseil : bon point, attention, ou à éviter. */
data class Tip(val level: Level, val text: String) {
    enum class Level { GOOD, WARN, BAD }
}

/** Index des aliments Ciqual par mot : retrouver l'aliment d'un ingrédient en quelques microsecondes. */
class CiqualIndex(val foods: List<CiqualFood>) {
    private val byWord: Map<String, List<CiqualFood>> = HashMap<String, MutableList<CiqualFood>>().also { m ->
        foods.forEach { f -> f.words.toSet().forEach { w -> m.getOrPut(w) { ArrayList() } += f } }
    }
    private val keys = byWord.keys.toList()

    private val memo = java.util.concurrent.ConcurrentHashMap<String, Set<CiqualFood>>()

    /** Aliments dont un mot vaut [w] (ou le prolonge de 2 lettres au plus : « pomme » → « pommes »), mémorisé par mot. */
    private fun with(w: String): Set<CiqualFood> = memo.getOrPut(w) {
        keys.filter { it == w || it.startsWith(w) && it.length - w.length <= 2 }.flatMap { byWord.getValue(it) }.toSet()
    }

    /** Même résultat que [Ciqual.bestMatch], beaucoup plus vite. */
    private val byName = foods.associateBy { it.name }
    private val matches = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<CiqualFood>>()

    fun bestMatch(ingredient: String): CiqualFood? {
        val q = Text.ingredientWords(ingredient)
        if (q.isEmpty()) return null
        return matches.getOrPut(q.joinToString(" ")) {
            val alias = Aliases.find(q)?.let { byName[it] }
            java.util.Optional.ofNullable(alias ?: Ciqual.best(q.flatMap { with(it) }.toSet(), q))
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
        val ok = foods.filter { f ->
            f.group !in skipGroups && !f.group.startsWith("boissons") && (f.per100.kcal ?: 0.0) > 0 &&
                Dietary.allergensIn(listOf(f.name)).none { it in profile.allergies } && Dietary.fitsDiet(listOf(f.name), emptyList(), profile.diet) &&
                !Regex("""\bcrue?s?\b|poudre|déshydraté|lyophilisé""", RegexOption.IGNORE_CASE).containsMatchIn(f.name)
        }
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

    /** Ce qui ne fait pas un repas, même riche en protéines : pas dans les idées. */
    private val notAMeal = setOf("Boisson", "Sauce", "Dessert", "Pain")
    private val notAMealWords = setOf("epice", "sauce", "marinade", "biere", "bouillon", "fumet", "fond", "lait", "leche", "vinaigrette", "confiture", "gateau", "biscuit",
        "cookie", "croissant", "sorbet", "glace", "pain", "sirop", "liqueur", "boisson", "dip", "assaisonnement", "assaisonne", "beurre", "yaourt", "dessert", "mousse", "muffin", "smoothie")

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
}
