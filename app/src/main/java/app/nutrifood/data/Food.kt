package app.nutrifood.data

import kotlin.math.roundToInt

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Valeurs nutritionnelles pour 100 g (null : inconnue). */
data class Nutrients(
    val kcal: Double? = null, val proteins: Double? = null, val carbs: Double? = null, val sugars: Double? = null,
    val fat: Double? = null, val saturated: Double? = null, val fiber: Double? = null, val salt: Double? = null,
) {
    /** Pour [grams] g. */
    fun times(grams: Double): Nutrients {
        val f = grams / 100.0
        return Nutrients(kcal?.times(f), proteins?.times(f), carbs?.times(f), sugars?.times(f), fat?.times(f), saturated?.times(f), fiber?.times(f), salt?.times(f))
    }

    operator fun plus(o: Nutrients) = Nutrients(add(kcal, o.kcal), add(proteins, o.proteins), add(carbs, o.carbs), add(sugars, o.sugars),
        add(fat, o.fat), add(saturated, o.saturated), add(fiber, o.fiber), add(salt, o.salt))

    private fun add(a: Double?, b: Double?) = if (a == null && b == null) null else (a ?: 0.0) + (b ?: 0.0)

    fun toJson(): JSONObject = JSONObject().apply {
        kcal?.let { put("kcal", it) }; proteins?.let { put("p", it) }; carbs?.let { put("g", it) }; sugars?.let { put("s", it) }
        fat?.let { put("l", it) }; saturated?.let { put("ags", it) }; fiber?.let { put("f", it) }; salt?.let { put("sel", it) }
    }

    companion object {
        fun fromJson(o: JSONObject?): Nutrients {
            if (o == null) return Nutrients()
            fun d(k: String) = if (o.has(k) && !o.isNull(k)) o.optDouble(k).takeIf { !it.isNaN() } else null
            return Nutrients(d("kcal"), d("p"), d("g"), d("s"), d("l"), d("ags"), d("f"), d("sel"))
        }
    }
}

/** Un aliment de la table Ciqual (ANSES). */
data class CiqualFood(val code: String, val name: String, val english: String, val group: String, val per100: Nutrients) {
    val words: List<String> by lazy { Text.words(name) }
}

object Ciqual {
    fun parse(tsv: String): List<CiqualFood> = tsv.lineSequence().drop(1).filter { it.isNotBlank() }.mapNotNull { l ->
        val c = l.split('\t')
        if (c.size < 12) return@mapNotNull null
        fun d(i: Int) = c[i].takeIf { it.isNotBlank() }?.toDoubleOrNull()
        CiqualFood(c[0], c[1], c[2], c[3], Nutrients(d(4), d(5), d(6), d(7), d(8), d(9), d(10), d(11)))
    }.toList()

    /**
     * Aliments dont le nom contient les mots tapés (début de mot). Le premier mot du nom compte le
     * plus (« banane » → « Banane, pulpe, crue » avant « Gâteau à la banane »), puis les plus courts.
     */
    fun search(foods: List<CiqualFood>, query: String, limit: Int = 50): List<CiqualFood> {
        val q = Text.words(query)
        if (q.isEmpty()) return emptyList()
        return foods.asSequence().filter { f -> q.all { w -> f.words.any { it.startsWith(w) } } }
            .sortedWith(compareBy<CiqualFood>({ if (it.words.firstOrNull()?.startsWith(q[0]) == true) 0 else 1 },
                { if (raw(it.name)) 0 else 1 }, { it.name.length }))
            .take(limit).toList()
    }

    /** Parmi les aliments qui correspondent : celui qui commence par le mot cherché, puis l'aliment de base, puis le nom le plus court. */
    fun pick(hits: List<CiqualFood>, part: List<String>): CiqualFood = hits.minWith(compareBy<CiqualFood>({ if (it.words.firstOrNull() == part[0]) 0 else 1 },
        { if (raw(it.name)) 0 else 1 }, { it.name.length }, { it.code }))

    /** « cru », « nature » : l'aliment de base plutôt qu'une préparation. */
    private fun raw(name: String) = Regex("""\b(cru|crue|nature|frais|fraîche|entier)\b""", RegexOption.IGNORE_CASE).containsMatchIn(name)

    /** L'aliment Ciqual le plus proche d'un ingrédient de recette (« farine » → « Farine de blé tendre… »), ou null. */
    fun bestMatch(foods: List<CiqualFood>, ingredient: String): CiqualFood? {
        val q = Text.ingredientWords(ingredient)
        if (q.isEmpty()) return null
        Aliases.find(q)?.let { name -> foods.firstOrNull { it.name == name }?.let { return it } }
        return best(foods.filter { f -> q.any { w -> f.words.any { wordMatches(it, w) } } }, q)
    }

    /** Un mot de l'aliment vaut le mot cherché, ou le prolonge de 2 lettres au plus (« pomme » → « pommes »). */
    fun wordMatches(foodWord: String, w: String) = foodWord == w || foodWord.startsWith(w) && foodWord.length - w.length <= 2

    /** Plats tout prêts et aliments pour bébé : seulement si rien d'autre ne va. */
    private fun prepared(f: CiqualFood) = f.group == "entrées et plats composés" || f.group == "aliments infantiles" ||
        Regex("""\b(préemballée?s?|enrichie?s?)\b""", RegexOption.IGNORE_CASE).containsMatchIn(f.name)

    /**
     * Le meilleur aliment pour les mots [q] d'un ingrédient : le plus de mots en commun (et un bonus si le nom de
     * l'aliment commence par l'un d'eux), puis celui qui commence par le premier mot de l'ingrédient (« sucre en
     * poudre » → « Sucre blanc », pas « Cacao, poudre sucrée »), puis l'aliment simple et cru, au nom le plus court.
     */
    fun best(candidates: Collection<CiqualFood>, q: List<String>): CiqualFood? {
        if (candidates.isEmpty() || q.isEmpty()) return null
        fun matched(f: CiqualFood) = q.count { w -> f.words.any { wordMatches(it, w) } }
        fun starts(f: CiqualFood) = f.words.firstOrNull()?.let { fw -> q.any { wordMatches(fw, it) } } == true
        fun score(f: CiqualFood) = matched(f) + (if (starts(f)) 1 else 0)
        // Le premier mot de l'ingrédient doit s'y trouver, sauf s'il n'est nulle part (« tranche de jambon »)
        val withHead = candidates.filter { f -> f.words.any { wordMatches(it, q[0]) } }
        val pool = withHead.ifEmpty { candidates }
        return pool.minWith(compareBy<CiqualFood>({ -score(it) },
            { if (it.words.firstOrNull()?.let { fw -> wordMatches(fw, q[0]) } == true) 0 else 1 },
            { if (prepared(it)) 1 else 0 }, { if (raw(it.name)) 0 else 1 },
            { it.words.count { fw -> q.none { w -> wordMatches(fw, w) } } }, { it.name.length }, { it.code }))
    }
}

/** Un produit d'Open Food Facts. */
data class Product(
    val barcode: String,
    val name: String,
    val brand: String?,
    val quantity: String?,
    val image: String?,
    val nutriScore: String?,     // a…e
    val nova: Int?,              // 1…4
    val per100: Nutrients,
    val ingredients: String?,
    val allergens: List<String>,
    val additives: List<String>,
    val categories: List<String>, // étiquettes Open Food Facts (« en:yogurts »), de la plus générale à la plus précise
    val servingGrams: Double?,
    val allergenTags: List<String> = emptyList(), // « en:milk »
    val traces: List<String> = emptyList(),       // traces éventuelles, « en:nuts »
    val ecoScore: String? = null,                 // Green-Score : a-plus, a…f
    val palmOil: Boolean? = null,
    val vegan: Boolean? = null,
    val vegetarian: Boolean? = null,
) {
    companion object {
        private val allergenNames = mapOf(
            "gluten" to "gluten", "milk" to "lait", "eggs" to "œufs", "nuts" to "fruits à coque", "peanuts" to "arachides",
            "soybeans" to "soja", "fish" to "poisson", "crustaceans" to "crustacés", "molluscs" to "mollusques", "celery" to "céleri",
            "mustard" to "moutarde", "sesame-seeds" to "sésame", "sulphur-dioxide-and-sulphites" to "sulfites", "lupin" to "lupin",
        )

        /** Lit la réponse « product » de l'API Open Food Facts (null si le produit est inconnu). */
        fun fromOff(barcode: String, root: JSONObject): Product? {
            if (root.optInt("status", 0) != 1) return null
            val p = root.optJSONObject("product") ?: return null
            val n = p.optJSONObject("nutriments") ?: JSONObject()
            fun d(k: String) = if (n.has(k) && !n.isNull(k)) n.optDouble(k).takeIf { !it.isNaN() } else null
            fun tags(k: String) = p.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
            val kcal = d("energy-kcal_100g") ?: d("energy_100g")?.let { it / 4.184 }
            val name = listOf("product_name_fr", "product_name", "generic_name_fr", "generic_name").map { p.optString(it).trim() }.firstOrNull { it.isNotBlank() }
            return Product(
                barcode = barcode,
                name = name ?: "Produit $barcode",
                brand = p.optString("brands").split(',').firstOrNull()?.trim()?.ifBlank { null },
                quantity = p.optString("quantity").ifBlank { null },
                image = listOf("image_front_url", "image_url").map { p.optString(it) }.firstOrNull { it.startsWith("http") },
                nutriScore = p.optString("nutriscore_grade").lowercase(Locale.ROOT).takeIf { it in setOf("a", "b", "c", "d", "e") },
                nova = p.optInt("nova_group").takeIf { it in 1..4 },
                per100 = Nutrients(kcal, d("proteins_100g"), d("carbohydrates_100g"), d("sugars_100g"), d("fat_100g"),
                    d("saturated-fat_100g"), d("fiber_100g"), d("salt_100g")),
                ingredients = (p.optString("ingredients_text_fr").ifBlank { p.optString("ingredients_text") }).trim().ifBlank { null },
                allergens = tags("allergens_tags").map { it.substringAfter(':') }.map { allergenNames[it] ?: it.replace('-', ' ') }.distinct(),
                additives = tags("additives_tags").map { it.substringAfter(':').uppercase(Locale.ROOT) },
                categories = tags("categories_tags"),
                servingGrams = p.optDouble("serving_quantity").takeIf { !it.isNaN() && it > 0 },
                allergenTags = tags("allergens_tags"), traces = tags("traces_tags"),
                ecoScore = (p.optString("ecoscore_grade").ifBlank { p.optString("environmental_score_grade") }).lowercase(Locale.ROOT).takeIf { it in setOf("a-plus", "a", "b", "c", "d", "e", "f") },
                palmOil = tags("ingredients_analysis_tags").let { t -> when { "en:palm-oil" in t -> true; "en:palm-oil-free" in t -> false; else -> null } },
                vegan = tags("ingredients_analysis_tags").let { t -> when { "en:vegan" in t -> true; "en:non-vegan" in t -> false; else -> null } },
                vegetarian = tags("ingredients_analysis_tags").let { t -> when { "en:vegetarian" in t -> true; "en:non-vegetarian" in t -> false; else -> null } },
            )
        }

        fun toJson(p: Product): JSONObject = JSONObject().apply {
            put("b", p.barcode); put("name", p.name); p.brand?.let { put("brand", it) }; p.quantity?.let { put("qty", it) }
            p.image?.let { put("img", it) }; p.nutriScore?.let { put("ns", it) }; p.nova?.let { put("nova", it) }
            put("n", p.per100.toJson()); p.ingredients?.let { put("ing", it) }
            put("all", JSONArray(p.allergens)); put("add", JSONArray(p.additives)); put("cat", JSONArray(p.categories))
            p.servingGrams?.let { put("serv", it) }
            put("allt", JSONArray(p.allergenTags)); put("tr", JSONArray(p.traces)); p.ecoScore?.let { put("eco", it) }
            p.palmOil?.let { put("palm", it) }; p.vegan?.let { put("vegan", it) }; p.vegetarian?.let { put("veg", it) }
        }

        fun fromJson(o: JSONObject): Product {
            fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
            return Product(o.getString("b"), o.getString("name"), o.optString("brand").ifBlank { null }, o.optString("qty").ifBlank { null },
                o.optString("img").ifBlank { null }, o.optString("ns").ifBlank { null }, o.optInt("nova").takeIf { it in 1..4 },
                Nutrients.fromJson(o.optJSONObject("n")), o.optString("ing").ifBlank { null }, list("all"), list("add"), list("cat"),
                o.optDouble("serv").takeIf { !it.isNaN() }, list("allt"), list("tr"), o.optString("eco").ifBlank { null },
                if (o.has("palm")) o.optBoolean("palm") else null, if (o.has("vegan")) o.optBoolean("vegan") else null,
                if (o.has("veg")) o.optBoolean("veg") else null)
        }
    }
}

/** Repères pour 100 g (seuils de l'agence britannique des aliments, utilisés aussi en France). */
object Levels {
    enum class Level { LOW, MEDIUM, HIGH }

    fun fat(v: Double) = level(v, 3.0, 17.5)
    fun saturated(v: Double) = level(v, 1.5, 5.0)
    fun sugars(v: Double) = level(v, 5.0, 22.5)
    fun salt(v: Double) = level(v, 0.3, 1.5)
    private fun level(v: Double, low: Double, high: Double) = when { v <= low -> Level.LOW; v > high -> Level.HIGH; else -> Level.MEDIUM }

    /** Code-barres EAN-13 / EAN-8 / UPC-A valide (chiffre de contrôle). */
    fun validBarcode(code: String): Boolean {
        if (!code.all { it.isDigit() } || code.length !in setOf(8, 12, 13)) return false
        val digits = code.map { it - '0' }
        val body = digits.dropLast(1).reversed()
        val sum = body.withIndex().sumOf { (i, d) -> if (i % 2 == 0) d * 3 else d }
        return (10 - sum % 10) % 10 == digits.last()
    }
}

/** Estimation des valeurs nutritionnelles d'une recette, ingrédient par ingrédient (approximative). */
object RecipeNutrition {
    /** Poids moyen d'une pièce, quand la recette compte les ingrédients (« 2 œufs »). */
    private val pieces = mapOf(
        "jaune" to 18.0, "blanc oeuf" to 35.0, "feuille" to 1.0, "oeuf" to 55.0, "oignon" to 100.0, "echalote" to 30.0, "gousse" to 5.0, "ail" to 5.0, "tomate" to 120.0, "pomme" to 150.0,
        "banane" to 120.0, "citron" to 100.0, "orange" to 180.0, "carotte" to 80.0, "pomme terre" to 150.0, "courgette" to 200.0,
        "aubergine" to 250.0, "poivron" to 150.0, "poireau" to 150.0, "concombre" to 300.0, "avocat" to 170.0, "poire" to 170.0,
        "yaourt" to 125.0, "tranche" to 30.0, "filet" to 150.0, "escalope" to 120.0, "cuisse" to 200.0, "steak" to 120.0,
        "branche" to 2.0, "brin" to 1.0, "pincee" to 0.5, "sachet" to 10.0, "botte" to 100.0,
    )
    private val units = listOf(
        Regex("""^(kg|kilos?)\b""") to 1000.0, Regex("""^(g|gr|grammes?)\b""") to 1.0, Regex("""^mg\b""") to 0.001,
        Regex("""^(l|litres?)\b""") to 1000.0, Regex("""^(dl|décilitres?)\b""") to 100.0, Regex("""^(cl|centilitres?)\b""") to 10.0,
        Regex("""^(ml|millilitres?)\b""") to 1.0,
        // Formes longues d'abord : sinon « c. à soupe » s'arrête à « c. à s » et laisse « oupe d'huile »
        Regex("""^(cuillères? à soupe|cuil+(?:\.|ères?|ère)?\s*à\s*soupe|c\.?\s*à\s*soupe|c\.?\s*à\s*s\.?|cs\b)""") to 15.0,
        Regex("""^(cuillères? à café|cuil+(?:\.|ères?|ère)?\s*à\s*café|c\.?\s*à\s*café|c\.?\s*à\s*c\.?|cc\b)""") to 5.0,
        Regex("""^(verres?)\b""") to 200.0, Regex("""^(tasses?|bols?)\b""") to 240.0, Regex("""^(pincées?)\b""") to 0.5,
        Regex("""^(noix)\b""") to 10.0, Regex("""^(gousses?)\b""") to 5.0, Regex("""^(tranches?)\b""") to 30.0,
        Regex("""^(sachets?)\b""") to 10.0, Regex("""^(boîtes?)\b""") to 400.0, Regex("""^(pots?)\b""") to 125.0,
    )

    private val FRYING = Regex("""friture|friteuse|pour frire|à frire|bain d'huile""", RegexOption.IGNORE_CASE)

    data class Part(val line: String, val grams: Double?, val food: CiqualFood?)

    /** Unités de volume (ml, cuillère, tasse…) : leur poids dépend de l'aliment, voir [density]. */
    private val volumeUnits = setOf(3, 4, 5, 6, 7, 8, 9, 10)

    /**
     * Grammes par ml d'un aliment mesuré en volume : une tasse de farine pèse 130 g, pas 240.
     * Les liquides (eau, lait, bouillon, vin…) gardent 1 g/ml.
     */
    fun density(f: CiqualFood): Double {
        val n = Text.norm(f.name)
        fun has(vararg w: String) = w.any { Regex("""\b$it""").containsMatchIn(n) }
        return when {
            has("huile", "matiere grasse") -> 0.92
            has("miel", "sirop", "melasse") -> 1.4
            has("beurre", "saindoux", "margarine") -> 0.95
            has("sel blanc", "sel marin") -> 1.2
            has("sucre glace") -> 0.5
            has("sucre") && !has("cacao", "lait", "yaourt") -> 0.85
            has("farine", "amidon", "fecule", "chapelure", "cacao") -> 0.55
            has("flocon", "avoine") -> 0.4
            has("riz", "semoule", "lentille", "pois", "haricot", "quinoa", "boulgour", "couscous") && has("cru") -> 0.8
            has("rape", "emmental", "parmesan", "gruyere", "cheddar", "mozzarella") -> 0.45
            has("amande", "noisette", "noix", "pignon", "cacahuete", "pistache", "raisin sec", "sesame", "graine") -> 0.6
            has("persil", "coriandre", "basilic", "menthe", "ciboul", "aneth", "epinard", "salade", "laitue", "roquette") -> 0.25
            has("poudre", "seche", "paprika", "cannelle", "cumin", "curcuma", "origan", "thym", "romarin", "muscade", "girofle", "poivre") -> 0.5
            has("levure", "bicarbonate") -> 0.9
            group(f, "fruits, légumes") -> 0.6
            else -> 1.0
        }
    }

    private fun group(f: CiqualFood, prefix: String) = f.group.startsWith(prefix)

    /** Quantité en grammes d'une ligne (« 200 g de farine », « 2 œufs », « 3 c. à soupe d'huile ») et ce qu'elle désigne. */
    fun parseLine(line: String): Pair<Double?, String> = parse(line).let { it.first to it.second }

    /** [parseLine], et si la quantité est un volume (en ml d'eau, à corriger avec [density]). */
    private fun parse(line: String): Triple<Double?, String, Boolean> {
        val t = line.lowercase(Locale.FRENCH).replace('’', '\'').trim()
        val m = Regex("""^(\d+(?:[.,]\d+)?(?:\s*/\s*\d+)?|[½¼¾⅓⅔]|une?|deux|trois|quatre)\s*(?:(?:à|-)\s*(\d+(?:[.,]\d+)?))?\s*""").find(t)
            ?: return Triple(null, t, false)
        val n = when (m.groupValues[1]) { "un", "une" -> 1.0; "deux" -> 2.0; "trois" -> 3.0; "quatre" -> 4.0; else -> Quantities.parse(m.groupValues[1]) } ?: return Triple(null, t, false)
        val count = m.groupValues[2].takeIf { it.isNotBlank() }?.let { Quantities.parse(it)?.let { b -> (n + b) / 2 } } ?: n
        var rest = t.substring(m.range.last + 1)
        var grams: Double? = null
        var volume = false
        // « 480 ml (225 g) de cheddar » : le poids entre parenthèses est plus juste que le volume
        val paren = Regex("""\s*\((\d+(?:[.,]\d+)?)\s*(g|kg)\)""").find(rest)
        val parenGrams = paren?.let { p -> Quantities.parse(p.groupValues[1])?.let { it * (if (p.groupValues[2] == "kg") 1000 else 1) } }
        if (paren != null) rest = rest.removeRange(paren.range)
        for ((i, unit) in units.withIndex()) {
            val (rx, g) = unit
            val u = rx.find(rest) ?: continue
            grams = count * g
            volume = i in volumeUnits
            rest = rest.substring(u.range.last + 1)
            break
        }
        rest = rest.replace(Regex("""^\s*(de |d'|des |du )"""), "").trim()
        if (grams == null) {
            val w = Text.words(rest)
            val key = pieces.keys.firstOrNull { k -> Text.containsPhrase(w, k.split(' ')) }
            grams = key?.let { count * pieces.getValue(it) }
        }
        return Triple(parenGrams ?: grams, rest, volume && parenGrams == null)
    }

    /** Valeurs d'une portion, et la part des ingrédients reconnus (pour dire si l'estimation est fiable). */
    data class Estimate(val perServing: Nutrients, val servings: Int, val known: Int, val total: Int, val parts: List<Part>) {
        /**
         * Assez d'ingrédients reconnus, et une portion vraisemblable (40 à 2 000 kcal) : sinon une quantité mal
         * écrite dans la recette (« 350 kg de riz ») afficherait des valeurs absurdes. Dans ce cas, rien n'est affiché.
         */
        val reliable: Boolean get() = known >= 2 && known * 2 >= total && (perServing.kcal ?: 0.0) in 40.0..2000.0
    }

    fun estimate(recipe: Recipe, foods: List<CiqualFood>): Estimate = estimate(recipe) { Ciqual.bestMatch(foods, it) }

    fun estimate(recipe: Recipe, index: CiqualIndex): Estimate = estimate(recipe) { index.bestMatch(it) }

    private fun estimate(recipe: Recipe, match: (String) -> CiqualFood?): Estimate {
        val sauce = "Sauce" in recipe.kinds || Regex("""^(huile|ghee|beurre clarifié|mayonnaise|vinaigrette|pesto|confit)""", RegexOption.IGNORE_CASE).containsMatchIn(recipe.title)
        val parts = recipe.ingredients.map { l ->
            val (raw, what, volume) = parse(l.text)
            // La ligne elle-même d'abord (« levure chimique », pas seulement le mot-clé « levure »), puis le mot-clé
            val name = what.replace(Regex("""\([^)]*\)"""), " ").substringBefore(',').trim()
            val food = if (raw != null) match(name) ?: l.keys.firstOrNull()?.let(match) else null
            val g = if (volume && food != null) raw!! * density(food) else raw
            // Bain de friture : la pâte n'en absorbe qu'une petite partie (environ 10 %)
            // Plus de 400 g d'huile ou de graisse hors sauce : c'est aussi un bain de friture (fondue, beignets…)
            val bath = g != null && (FRYING.containsMatchIn(l.text) || (g > 400 && !sauce && food?.name?.let { it.startsWith("Huile") || it.startsWith("Graisse") } == true))
            Part(l.text, if (bath) g!! * 0.1 else g, food)
        }
        val counted = parts.filter { it.grams != null && it.food != null }
        val total = counted.fold(Nutrients()) { acc, p -> acc + p.food!!.per100.times(p.grams!!) }
        // Sans nombre de parts : environ 300 g par part (un gâteau entier n'est pas pour 4), 30 g pour une sauce ou une huile
        val byWeight = (counted.sumOf { it.grams!! } / (if (sauce) 30.0 else 300.0)).roundToInt().coerceIn(2, if (sauce) 40 else 12)
        // « Pour 1 » sur une fournée entière (pâte à tarte, glace, gâteau) : plus de 1 500 kcal par part ne tient pas
        val declared = recipe.servings?.takeIf { (total.kcal ?: 0.0) / it <= 1500 || it >= byWeight }
        val n = (declared ?: byWeight).coerceAtLeast(1)
        return Estimate(total.times(100.0 / n), n, parts.count { it.grams != null && it.food != null }, parts.size, parts)
    }
}

/** Recette lue dans une page web (données « schema.org/Recipe » que publient la plupart des sites de recettes). */
object WebRecipe {
    fun fromHtml(html: String, url: String): Recipe? {
        val scripts = Regex("""<script[^>]*type\s*=\s*["']application/ld\+json["'][^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(html).map { it.groupValues[1].trim() }
        for (s in scripts) {
            val node = runCatching { if (s.startsWith("[")) JSONArray(s) else JSONObject(s) }.getOrNull() ?: continue
            findRecipe(node)?.let { return toRecipe(it, url) }
        }
        return null
    }

    private fun isRecipe(o: JSONObject): Boolean = when (val t = o.opt("@type")) {
        is String -> t.equals("Recipe", true)
        is JSONArray -> (0 until t.length()).any { t.optString(it).equals("Recipe", true) }
        else -> false
    }

    private fun findRecipe(n: Any?): JSONObject? = when (n) {
        is JSONObject -> if (isRecipe(n)) n else findRecipe(n.opt("@graph")) ?: findRecipe(n.opt("mainEntity"))
        is JSONArray -> (0 until n.length()).firstNotNullOfOrNull { findRecipe(n.opt(it)) }
        else -> null
    }

    private fun strings(v: Any?): List<String> = when (v) {
        null -> emptyList()
        is JSONArray -> (0 until v.length()).flatMap { strings(v.opt(it)) }
        is JSONObject -> listOfNotNull(v.optString("url").ifBlank { null } ?: v.optString("name").ifBlank { null })
        else -> listOf(v.toString())
    }

    private fun clean(s: String) = s
        .replace(Regex("<[^>]+>"), " ").replace("&nbsp;", " ").replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"")
        .replace(Regex("&#(\\d+);")) { it.groupValues[1].toInt().toChar().toString() }
        .replace(Regex("\\s+"), " ").trim()

    private fun steps(v: Any?): List<Step> = when (v) {
        null -> emptyList()
        is String -> v.split(Regex("\\n+|(?<=\\.)\\s{2,}")).map { clean(it) }.filter { it.isNotBlank() }.map { Step(it) }
        is JSONArray -> (0 until v.length()).flatMap { steps(v.opt(it)) }
        is JSONObject -> when {
            v.optString("@type").equals("HowToSection", true) ->
                listOfNotNull(v.optString("name").ifBlank { null }?.let { Step(clean(it), header = true) }) + steps(v.opt("itemListElement"))
            else -> listOfNotNull(clean(v.optString("text").ifBlank { v.optString("name") }).ifBlank { null }?.let { Step(it) })
        }
        else -> emptyList()
    }

    /** « PT1H30M » → 90. */
    fun isoMinutes(s: String?): Int? {
        val m = Regex("""P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?""").find(s ?: return null) ?: return null
        val total = (m.groupValues[1].toIntOrNull() ?: 0) * 1440 + (m.groupValues[2].toIntOrNull() ?: 0) * 60 + (m.groupValues[3].toIntOrNull() ?: 0)
        return total.takeIf { it > 0 }
    }

    private fun toRecipe(o: JSONObject, url: String): Recipe? {
        val title = clean(o.optString("name")).ifBlank { return null }
        val ingredients = strings(o.opt("recipeIngredient") ?: o.opt("ingredients")).map { clean(it) }.filter { it.isNotBlank() }
        val st = steps(o.opt("recipeInstructions"))
        if (ingredients.isEmpty() || st.isEmpty()) return null
        val servings = strings(o.opt("recipeYield")).firstNotNullOfOrNull { Regex("""\d+""").find(it)?.value?.toIntOrNull() }
        val kinds = strings(o.opt("recipeCategory")).map { clean(it) }.mapNotNull { c ->
            val n = Text.norm(c)
            when {
                "dessert" in n -> "Dessert"; "plat" in n -> "Plat"; "entree" in n -> "Entrée"; "soupe" in n -> "Soupe"
                "sauce" in n -> "Sauce"; "accompagnement" in n -> "Accompagnement"; "boisson" in n || "cocktail" in n -> "Boisson"
                else -> null
            }
        }.distinct()
        return Recipe(
            id = "web-" + Text.slug(title) + "-" + (url.hashCode().toUInt().toString(36)),
            title = title, kinds = kinds,
            lines = ingredients.map { IngLine(it) }, steps = st, servings = servings,
            description = clean(o.optString("description")).ifBlank { null }?.take(400),
            image = strings(o.opt("image")).firstOrNull { it.startsWith("http") },
            source = url, own = true,
            minutes = isoMinutes(o.optString("totalTime").ifBlank { null }) ?: isoMinutes(o.optString("cookTime").ifBlank { null }),
        )
    }
}
