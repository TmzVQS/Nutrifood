package app.nutrifood.data

import kotlin.math.roundToInt

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Vitamines et minéraux suivis (table Ciqual), avec leur unité et le repère d'un adulte (ANSES, références
 * nutritionnelles 2021 : RNP, sinon apport satisfaisant). [key] : nom court dans le JSON et ciqual.dat.
 */
enum class Micro(val key: String, val label: String, val unit: String, val off: String, val offFactor: Double) {
    IRON("fer", "Fer", "mg", "iron_100g", 1000.0),
    CALCIUM("ca", "Calcium", "mg", "calcium_100g", 1000.0),
    MAGNESIUM("mg", "Magnésium", "mg", "magnesium_100g", 1000.0),
    ZINC("zn", "Zinc", "mg", "zinc_100g", 1000.0),
    POTASSIUM("k", "Potassium", "mg", "potassium_100g", 1000.0),
    IODINE("iode", "Iode", "µg", "iodine_100g", 1_000_000.0),
    VIT_D("vd", "Vitamine D", "µg", "vitamin-d_100g", 1_000_000.0),
    VIT_B12("b12", "Vitamine B12", "µg", "vitamin-b12_100g", 1_000_000.0),
    FOLATE("b9", "Vitamine B9 (folates)", "µg", "vitamin-b9_100g", 1_000_000.0),
    VIT_C("vc", "Vitamine C", "mg", "vitamin-c_100g", 1000.0),
    VIT_A("va", "Vitamine A", "µg", "vitamin-a_100g", 1_000_000.0);

    companion object {
        private val byKey = entries.associateBy { it.key }
        fun of(key: String): Micro? = byKey[key]
    }
}

/** Valeurs nutritionnelles pour 100 g (null : inconnue). [micro] : vitamines et minéraux connus (absents : inconnus). */
data class Nutrients(
    val kcal: Double? = null, val proteins: Double? = null, val carbs: Double? = null, val sugars: Double? = null,
    val fat: Double? = null, val saturated: Double? = null, val fiber: Double? = null, val salt: Double? = null,
    val micro: Map<Micro, Double> = emptyMap(),
) {
    /** Pour [grams] g. */
    fun times(grams: Double): Nutrients {
        val f = grams / 100.0
        return Nutrients(kcal?.times(f), proteins?.times(f), carbs?.times(f), sugars?.times(f), fat?.times(f), saturated?.times(f), fiber?.times(f), salt?.times(f),
            if (micro.isEmpty()) micro else micro.mapValues { it.value * f })
    }

    operator fun plus(o: Nutrients) = Nutrients(add(kcal, o.kcal), add(proteins, o.proteins), add(carbs, o.carbs), add(sugars, o.sugars),
        add(fat, o.fat), add(saturated, o.saturated), add(fiber, o.fiber), add(salt, o.salt),
        if (o.micro.isEmpty()) micro else if (micro.isEmpty()) o.micro else (micro.keys + o.micro.keys).associateWith { (micro[it] ?: 0.0) + (o.micro[it] ?: 0.0) })

    private fun add(a: Double?, b: Double?) = if (a == null && b == null) null else (a ?: 0.0) + (b ?: 0.0)

    fun toJson(): JSONObject = JSONObject().apply {
        kcal?.let { put("kcal", it) }; proteins?.let { put("p", it) }; carbs?.let { put("g", it) }; sugars?.let { put("s", it) }
        fat?.let { put("l", it) }; saturated?.let { put("ags", it) }; fiber?.let { put("f", it) }; salt?.let { put("sel", it) }
        // Vitamines et minéraux arrondis (4 chiffres utiles suffisent) : le journal reste léger
        if (micro.isNotEmpty()) put("m", JSONObject().apply { micro.forEach { (k, v) -> put(k.key, round4(v)) } })
    }

    companion object {
        private fun round4(v: Double): Double = if (v == 0.0) 0.0 else java.math.BigDecimal(v).round(java.math.MathContext(4)).toDouble()

        fun fromJson(o: JSONObject?): Nutrients {
            if (o == null) return Nutrients()
            fun d(k: String) = if (o.has(k) && !o.isNull(k)) o.optDouble(k).takeIf { !it.isNaN() } else null
            val m = o.optJSONObject("m")?.let { mo -> mo.keys().asSequence().mapNotNull { k -> Micro.of(k)?.let { x -> mo.optDouble(k).takeIf { !it.isNaN() }?.let { x to it } } }.toMap() }.orEmpty()
            return Nutrients(d("kcal"), d("p"), d("g"), d("s"), d("l"), d("ags"), d("f"), d("sel"), m)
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
        fun d(i: Int) = c.getOrNull(i)?.takeIf { it.isNotBlank() }?.toDoubleOrNull()
        // Colonnes 12 et suivantes : vitamines et minéraux, dans l'ordre de [Micro]
        val micro = if (c.size <= 12) emptyMap() else Micro.entries.mapIndexedNotNull { j, m -> d(12 + j)?.let { m to it } }.toMap()
        CiqualFood(c[0], c[1], c[2], c[3], Nutrients(d(4), d(5), d(6), d(7), d(8), d(9), d(10), d(11), micro))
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
        val name = Aliases.find(q)
        if (name == Aliases.UNKNOWN) return null
        foods.firstOrNull { it.name == name }?.let { return it }
        val c = Aliases.core(q)
        return best(foods.filter { f -> c.any { w -> f.words.any { wordMatches(it, w) } } }, c)
    }

    /** Un mot de l'aliment vaut le mot cherché, ou s'accorde (« pomme » → « pommes ») ; « poire » n'est pas « poireau ». */
    fun wordMatches(foodWord: String, w: String) = foodWord == w || foodWord.startsWith(w) && foodWord.substring(w.length) in ENDINGS
    private val ENDINGS = setOf("s", "x", "e", "es")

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
        // Le nom de l'aliment commence par le premier mot de l'ingrédient, ou par l'un des suivants (« vrai beurre ») :
        // « charbon de bois » n'est pas du lait
        val first = candidates.filter { f -> f.words.firstOrNull()?.let { wordMatches(it, q[0]) } == true }
        val named = first.ifEmpty { candidates.filter { f -> q.take(3).any { w -> f.words.firstOrNull()?.let { wordMatches(it, w) } == true } } }
        val pool = named.filterNot { prepared(it) }.ifEmpty { named }
        if (pool.isEmpty()) return null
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
                    d("saturated-fat_100g"), d("fiber_100g"), d("salt_100g"),
                    // Vitamines et minéraux (rarement remplis ; en grammes chez Open Food Facts)
                    Micro.entries.mapNotNull { m -> d(m.off)?.takeIf { it >= 0 }?.let { m to it * m.offFactor } }.toMap()),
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
    private val FRYING = Regex("""friture|friteuse|pour frire|à frire|bain d'huile""", RegexOption.IGNORE_CASE)
    private val OPTIONAL = Regex("""facultati|optionnel|servir|accompagn|decor|garni|au gout|selon|a volonte|badigeon|graisser|le moule|la poele|plan de travail|saupoudr|dorure|dorer|parsemer""")
    private val MINOR = Regex("""^(Huile|Beurre à|Matière grasse|Saindoux|Farine|Sucre|Amidon|Crème \d|Miel|Moutarde|Graisse|Chapelure|Levure|Cacao|Parmesan|Emmental ou emmenthal, râpé|Bouillon|Gélatine|Sésame|Mayonnaise|Ketchup|Vin |Rhum|Liqueur|Sirop)|poudre|séché|graine""")
    private val ASIDE = Regex("""\((?!par )[^)]*\)""")
    /** « Riz basmati, cuit » */
    private val COOKED = Regex("""^(riz|pates|lentilles|pois chiches|haricots)\b[^,(]*, (deja |bien |pre)?cuite?s?\b""")
    /** Sans quantité, ne change rien au total : « Ail », « Noix de muscade », « Thym, laurier » */
    private val SEASONING = Regex("""^(quelques |un peu (de |d')|\d+ )?(gousses? d'|gousses |tetes? d')?(ails?|noix de muscade|muscade|safran|thym|romarin|laurier|origan|clous? de girofle|epices?|glacons?|cubes? de glace|persil|sauge|cannelle|cumin|paprika|moutarde|capres)\b""")
    private val SPICE = Regex("""piment|poudre|paprika|pimenton|^huile|concentre|pate de (tomate|curry)|extrait|menthe|estragon|bord du verre""")
    private val MAIN_GROUPS = setOf("", "produits céréaliers", "viandes, œufs, poissons et assimilés", "fruits, légumes, légumineuses et oléagineux")
    private val FAT = Regex("""^(Huile|Matière grasse|Saindoux|Graisse|Beurre|Margarine)""")
    private val FLAVOR = Regex("""bouquet|colorant|epice|levain|levure|presure|arome|feuilles?\b|sachet|bouillon|(?<!en )(?<!en petits )cube|pincee|goutte|zeste|herbe|assaison|poivre|sel\b|papier|brin|branche|baton|clou|gousse|etoile|rub\b|melange|marinade|eau\b|bois|charbon|galanga|racine|tige|fleur|noyau|baie|grains? de|glacon|spray|sumac""")
    private val VERB = Regex("""^(faites|[a-z]{3,}ez)\b""")
    private val STOCK = Regex("""\b(bouillon|fond|fumet|sauce|cube|graisse|gelatine|jus de|arome|extrait|saindoux|concentre|maggi|consomme|boyau|os)\b""")
    private val DRY = Regex("""^(Riz .*cru|Pâtes .*crues|Pâtes ou nouilles.*crues|Vermicelles.*crues|Quinoa, cru|Boulgour de blé, cru|Graine de couscous|Polenta.*cuire|Lentille.*sèche|Pois (chiche|cassé), sec|Haricot.*sec$|Fève, sèche|Semoule de blé dur, crue)""")

    data class Part(val line: String, val grams: Double?, val food: CiqualFood?)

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
            has("confiture") -> 1.3
            has("beurre", "saindoux", "margarine") -> 0.95
            has("sel blanc", "sel marin") -> 1.2
            has("sucre glace") -> 0.5
            has("sucre") && !has("cacao", "lait", "yaourt", "guimauve") -> 0.85
            has("farine", "amidon", "fecule", "chapelure", "cacao sans", "lait en poudre", "pain") -> 0.55
            has("guimauve") -> 0.2
            has("flocon", "avoine crue") -> 0.4
            has("pates seches", "nouilles") -> 0.45
            has("riz blanc cuit", "riz complet cuit") -> 0.75
            has("olive", "croutons?", "cracker", "biscuit", "cereales", "petales", "cafe moulu") && !has("huile") -> 0.5
            has("orge perlee", "sorgho") -> 0.8
            has("feta", "pecorino") -> 0.55
            has("safran", "estragon", "cerfeuil", "sauge", "herbes aromatiques", "agar") -> 0.3
            has("ail cru", "gingembre racine") -> 0.6
            // Viande et jambon en dés : une tasse pèse 140 g
            group(f, "viandes") && !has("oeuf", "hache", "farce", "sang", "bouillon") -> 0.6
            has("riz", "semoule", "polenta", "lentille", "pois", "haricot", "quinoa", "boulgour", "couscous") && has("cru", "sec", "seche", "a cuire") -> 0.8
            has("rape", "emmental", "parmesan", "gruyere", "cheddar", "mozzarella", "fromage aliment moyen", "chair seche") -> 0.45
            has("chocolat") -> 0.65
            has("amande", "noisette", "noix", "pignon", "cacahuete", "pistache", "raisin sec", "sesame", "graine") && !has("boisson", "lait") -> 0.6
            has("persil", "coriandre", "basilic", "menthe", "ciboul", "aneth", "epinard", "salade", "laitue", "roquette") -> 0.25
            has("poudre", "seche", "paprika", "cannelle", "cumin", "curcuma", "origan", "thym", "romarin", "muscade", "girofle", "poivre") -> 0.5
            has("levure", "bicarbonate") -> 0.9
            group(f, "fruits, légumes") && !has("coulis", "puree", "concentre", "jus", "lait") -> 0.6
            else -> 1.0
        }
    }

    private fun group(f: CiqualFood, prefix: String) = f.group.startsWith(prefix)

    /** Quantité en grammes d'une ligne (« 200 g de farine », « 2 œufs ») et ce qu'elle désigne, avec ses accents (affiché dans les courses et les magasins). */
    fun parseLine(line: String): Pair<Double?, String> {
        val r = Weights.read(line)
        val plain = Weights.plain(line); val soft = Weights.soft(line)
        for (n in r.name.length downTo maxOf(1, minOf(r.name.length, 4))) {
            val i = plain.lastIndexOf(r.name.take(n))
            if (i >= 0 && soft.length == plain.length) return r.grams to soft.substring(i).trim()
            if ('(' !in line) break
        }
        return r.grams to r.name
    }

    /** Valeurs d'une portion, et la part des ingrédients reconnus (pour dire si l'estimation est fiable). */
    data class Estimate(val perServing: Nutrients, val servings: Int, val known: Int, val total: Int, val parts: List<Part>,
                        /** Premier ingrédient important (viande, riz, fromage…) que l'on n'a pas su compter. */
                        val missing: String?, private val light: Boolean) {
        /**
         * Assez d'ingrédients reconnus, aucun ingrédient important oublié, et une portion vraisemblable : sinon rien
         * n'est affiché. (Un curry de poulet sans le poulet annonçait 52 kcal.)
         */
        val reliable: Boolean get() = missing == null && known >= 2 && known * 2 >= total &&
            (perServing.kcal ?: 0.0) in (if (light) 5.0 else 80.0)..1200.0 && (perServing.proteins ?: 0.0) <= 110
    }

    fun estimate(recipe: Recipe, foods: List<CiqualFood>): Estimate = estimate(recipe) { Ciqual.bestMatch(foods, it) }

    fun estimate(recipe: Recipe, index: CiqualIndex): Estimate = estimate(recipe) { index.bestMatch(it) }

    private fun estimate(recipe: Recipe, match: (String) -> CiqualFood?): Estimate {
        val sauce = "Sauce" in recipe.kinds || Regex("""^(huile|ghee|beurre clarifié|mayonnaise|vinaigrette|pesto|confit)""", RegexOption.IGNORE_CASE).containsMatchIn(recipe.title)
        val titled = Text.words(recipe.title).filter { it.length >= 4 }.toSet()
        var missing: String? = null
        val parts = recipe.ingredients.mapIndexed { i, l ->
            val r = Weights.read(l.text)
            // La ligne elle-même d'abord (« levure chimique », pas seulement le mot-clé « levure »), puis le mot-clé
            val name = r.name.replace(Regex("""\([^)]*\)"""), " ").substringBefore(',').substringBefore(" ou ").trim()
            val found = if (VERB.containsMatchIn(name)) null else match(if (COOKED.containsMatchIn(r.name)) "$name cuit" else name) ?: l.keys.firstOrNull()?.let(match)
            // « 1 litre de bouillon de cube » : prêt à boire, pas en poudre
            val food = if (r.volume && (r.grams ?: 0.0) >= 60 && found?.name?.endsWith("déshydraté") == true) match("bouillon de legumes") else found
            val one = if (r.volume && food != null) r.grams?.times(density(food)) else r.grams
            val g = if (Regex("par (personne|convive)", RegexOption.IGNORE_CASE).containsMatchIn(l.text.replace(ASIDE, ""))) one?.times(recipe.servings ?: 4) else one
            // Bain de friture : la pâte n'en absorbe qu'une petite partie (environ 10 %)
            // Plus de 400 g d'huile ou de graisse hors sauce : c'est aussi un bain de friture (fondue, beignets…)
            val bath = g != null && (FRYING.containsMatchIn(l.text) || (g > 400 && !sauce && food?.name?.let { it.startsWith("Huile") || it.startsWith("Graisse") } == true))
            if ((g == null || food == null) && missing == null && matters(l.text, g, food, titled, r.counted)) missing = l.text
            // Le premier ingrédient sans quantité (« Farine de blé » d'un pain) : c'est en général le principal
            if (i == 0 && g == null && food != null && missing == null && (food.per100.kcal ?: 0.0) >= 50 && food.group in MAIN_GROUPS && !FAT.containsMatchIn(food.name) && !SPICE.containsMatchIn(Weights.plain(l.text)) && !FRYING.containsMatchIn(l.text) && !FLAVOR.containsMatchIn(Weights.plain(l.text)) &&
                !OPTIONAL.containsMatchIn(Weights.plain(l.text))) missing = l.text
            Part(l.text, if (bath) g!! * 0.1 else g, if (g == null) null else food)
        }
        val counted = parts.filter { it.grams != null && it.food != null }
        val total = counted.fold(Nutrients()) { acc, p -> acc + p.food!!.per100.times(p.grams!!) }
        val wet = "Soupe" in recipe.kinds || "Boisson" in recipe.kinds || sauce
        // Poids dans l'assiette : le riz ou les pâtes gonflent, l'eau de cuisson s'en va
        val weight = counted.sumOf { p ->
            val name = p.food!!.name
            p.grams!! * (if (DRY.containsMatchIn(name)) 2.4 else if (!wet && (name == "Eau du robinet" || name.startsWith("Bouillon"))) 0.2 else 1.0)
        }
        val (portion, most) = Weights.dish(recipe, sauce)
        val kcal = total.kcal ?: 0.0
        // Une part estimée ne dépasse pas 900 kcal : on coupe en plus de parts
        val byWeight = maxOf((weight / portion).roundToInt(), kotlin.math.ceil(kcal / 900).toInt(), 2).coerceAtMost(most)
        // « Pour 1 » sur une fournée entière (pâte à tarte, glace, gâteau) : plus de 1 200 kcal par part ne tient pas
        val declared = recipe.servings?.takeIf { kcal / it <= (if (portion <= 130) 800 else 1200) || it >= byWeight }
        val n = (declared ?: byWeight).coerceAtLeast(1)
        // Sauce, boisson, soupe, entrée, dessert, pain : une petite valeur y est normale ; pas dans un plat
        val light = sauce || (recipe.kinds.isNotEmpty() && "Plat" !in recipe.kinds)
        return Estimate(total.times(100.0 / n), n, counted.size, parts.size, parts, missing, light)
    }

    /** Pour combien sont les quantités affichées, comment on appelle une part, et ce qu'il faut en dire. */
    data class Base(val count: Int, val word: String, val note: String?) {
        fun label(n: Int) = if (n == 1) "1 $word" else "$n ${word}s"
    }

    /** Le nombre de parts du calcul quand il est fiable (le même que celui des valeurs affichées), sinon celui de la recette. */
    fun base(recipe: Recipe, e: Estimate?): Base {
        val said = recipe.servings
        val n = e?.takeIf { it.reliable }?.servings ?: said ?: 4
        return when {
            said == n -> Base(n, "personne", null)
            said != null -> Base(n, "part", "La recette annonce « pour $said », mais ses quantités donnent plutôt environ $n parts.")
            e?.reliable == true -> Base(n, "part", "Nombre de parts non précisé par la recette : environ $n, estimé d'après les quantités.")
            else -> Base(n, "personne", "Nombre de personnes non précisé par la recette : $n par défaut.")
        }
    }

    /** Cet ingrédient non compté change-t-il vraiment le total ? (viande, riz, fromage… ; pas le sel, les herbes ni l'huile de la poêle) */
    private fun matters(line: String, grams: Double?, food: CiqualFood?, titled: Set<String>, counted: Boolean): Boolean {
        val t = Weights.plain(line)
        if (OPTIONAL.containsMatchIn(t)) return false
        if (DietWords.MEAT in DietWords.find(line) && !STOCK.containsMatchIn(t)) return true
        if (grams == null && SEASONING.containsMatchIn(t)) return false
        // L'ingrédient du titre sans quantité (« Grosses pommes de terre » de pommes de terre frites) compte, même peu calorique
        if (food != null) return (food.per100.kcal ?: 0.0) >= 100 && !MINOR.containsMatchIn(food.name) ||
            grams == null && (food.per100.kcal ?: 0.0) >= 40 && !MINOR.containsMatchIn(food.name) && !FLAVOR.containsMatchIn(t) && !SPICE.containsMatchIn(t) && Text.words(line).any { it in titled }
        if (grams != null) return grams >= 60
        // « 2 coquelets », ou les tortellonis d'un plat de tortellonis : on ne sait pas les compter
        return !FLAVOR.containsMatchIn(t) && (counted || Text.words(line).any { it in titled })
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
