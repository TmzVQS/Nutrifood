package app.nutrifood

import app.nutrifood.data.Activity
import app.nutrifood.data.Advice
import app.nutrifood.data.Sex
import app.nutrifood.data.Sync
import app.nutrifood.data.Targets
import app.nutrifood.data.Allergen
import app.nutrifood.data.Ciqual
import app.nutrifood.data.CiqualIndex
import app.nutrifood.data.Diet
import app.nutrifood.data.DietWords
import app.nutrifood.data.Dietary
import app.nutrifood.data.Goal
import app.nutrifood.data.Profile
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeFacts
import app.nutrifood.data.RecipeFactsFormat
import app.nutrifood.data.RecipeJson
import app.nutrifood.data.RecipeNutrition
import app.nutrifood.data.Weights
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.zip.GZIPInputStream

/**
 * Audit « comme un vrai utilisateur » sur les vraies données livrées : ce qui est affiché doit être vrai.
 * Chaque cas ici est un bug trouvé une fois, qui ne doit pas revenir.
 */
class AuditTest {
    companion object {
        private fun asset(name: String) = GZIPInputStream(File("src/main/assets/$name").inputStream()).bufferedReader().use { it.readText() }
        val recipes: List<Recipe> by lazy { RecipeJson.decodeAll(asset("recipes.dat")) }
        val foods by lazy { Ciqual.parse(asset("ciqual.dat")) }
        val facts: Map<String, RecipeFacts> by lazy {
            val o = JSONObject(asset("valeurs.dat"))
            o.keys().asSequence().associateWith { RecipeFactsFormat.decode(o.getJSONArray(it)) }
        }
        val byId by lazy { recipes.associateBy { it.id } }
    }

    private fun profiles(): List<Pair<String, Profile>> =
        listOf("aucun" to Profile(), "végétarien" to Profile(diet = Diet.VEGETARIAN), "végétalien" to Profile(diet = Diet.VEGAN)) +
            Allergen.entries.map { it.name to Profile(allergies = setOf(it)) }

    @Test fun recipeCount() {
        assertEquals(6572, recipes.size)
        // Retirées exprès (placenta, cannabis, tortue, aileron de requin, chien…)
        listOf("en-placenta-stew", "en-cannabutter", "en-space-cake", "en-green-turtle-soup", "en-shark-fin-soup", "en-grilled-dog", "cari-tortue")
            .forEach { assertTrue(it, it !in byId) }
    }

    /** Synchro : un téléphone à l'heure en retard envoie une date « plus ancienne » ; l'autre appareil doit quand même la reprendre. */
    @Test fun syncSeesChangesFromLateClock() {
        val known = "2026-12-18T12:05:00.12+00:00"
        assertTrue(Sync.changedElsewhere("2026-12-18T11:55:15.653+00:00", known))
        assertTrue(Sync.changedElsewhere(known, null))
        assertTrue(!Sync.changedElsewhere(known, known))
    }

    /** Photos : jamais une carte, un bâtiment, un tableau, une personne ou un animal vivant à la place du plat. */
    @Test fun photosShowFood() {
        val notFood = listOf(
            "Schwarzwald_-_Deutsche_Mittelgebirge", "Bannock01.png", "Hallstatt_LaTene", "Sehnde_Rathaus", "Nowy_Swiat",
            "Oryctolagus_cuniculus", "Barca_pescespada", "Arion_rufus", "St.-Jerome-In-His-Study", "Annibale_Carracci",
            "Arisa_-_Conferenza", "Neustädter_Kirche", "IMG_Lymanda_kirik", "Junge_Fichtenzapfen", "Skmisro", "Tree_of_Baobab",
            "Ville_de_Millas", "39_Welsh_Row", "Menemen,_İzmir", "Kabalagala_slum", "A_lumberjack", "Wrapping_börek",
            "Mont_Blanc_depuis", "Pithiviers_place", "Mustering_camp", "FourBeggars", "Kurma_Avatar", "Roses_des_Sables",
            "Bandiera_tricolore", "C._H._Greenblatt", "Vampirs", "Snejanka-Cave", "Romería_de_Olvera", "Bourbon_and_Custard",
            "Apéritif_Pommeau", "Skippy_Creamy", "Swiss_-_Vinaigrette", "Frühling_blühender", "Kennedy_Town",
        )
        val bad = recipes.filter { r -> r.image != null && notFood.any { r.image!!.contains(it) } }.map { "${it.id} ${it.image}" }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** Idées du jour : jamais un de mes allergènes, jamais ce que mon régime exclut, jamais une préparation de base. */
    @Test fun dailyIdeasRespectEveryProfile() {
        for ((name, base) in profiles()) for (goal in Goal.entries) {
            val p = base.copy(goal = goal)
            for (d in 0 until 10) {
                val list = Advice.recipes(recipes, facts, p, if (goal == Goal.LOSE) 600.0 else 1000.0, if (goal == Goal.MUSCLE) 110.0 else 40.0,
                    LocalDate.of(2026, 12, 1).plusDays(d.toLong()), "audit$d")
                assertTrue("$name $goal : aucune idée", list.size >= 10)
                for ((r, _) in list) {
                    val found = Dietary.allergensOf(r)
                    assertTrue("$name : ${r.id} contient ${found intersect p.allergies}", (found intersect p.allergies).isEmpty())
                    assertTrue("$name : ${r.id} ne convient pas", Dietary.fits(r, p.diet))
                    assertTrue("${r.id} n'est pas un repas", r.kinds.none { it in setOf("Base", "Dessert", "Boisson", "Sauce", "Pain") })
                }
            }
        }
    }

    /** Aliments conseillés : ni lingue, ni galantine, ni fromage pour un végétalien ; pas de thé en feuilles ni de légumes secs crus. */
    @Test fun adviceFoodsAreTrue() {
        val meat = Regex("""lingue|galantine|cheval|yakitori|rosette|chili con carne|cassoulet|palette|jambon|poulet|boeuf|bœuf|poisson|thon""", RegexOption.IGNORE_CASE)
        val cheese = Regex("""fromage|tomme|tome |brie|camembert|parmesan|emmental|edam|livarot|pont l|abondance|neufch|fourme|t[êe]te de moine""", RegexOption.IGNORE_CASE)
        for ((name, base) in profiles()) for (goal in Goal.entries) {
            val list = Advice.foods(foods, base.copy(goal = goal))
            assertTrue("$name $goal : liste vide", list.size >= 10)
            for (f in list) {
                val n = f.name
                assertTrue("$name : « $n » est une boisson", "boissons" !in f.group)
                assertTrue("$name : « $n » sec ou cru", !Regex("""\bs[eè]c(he)?s?\b|\bcrue?s?\b|feuille|moulu|farine""", RegexOption.IGNORE_CASE).containsMatchIn(n))
                if (base.diet != Diet.ALL) assertTrue("$name : « $n »", !meat.containsMatchIn(n) || Regex("végétal|soja|seitan", RegexOption.IGNORE_CASE).containsMatchIn(n))
                if (base.diet == Diet.VEGAN) assertTrue("$name : « $n »", !cheese.containsMatchIn(n) && !n.lowercase().startsWith("oeuf") && f.group != "produits laitiers et assimilés")
                val a = base.allergies.firstOrNull()
                if (a != null) assertTrue("$name : « $n »", a !in Advice.foodAllergens(f))
            }
        }
        // Les allergènes que le nom seul ne disait pas
        val fruitsACoque = foods.first { it.name.startsWith("Fruits à coques") }
        assertTrue(Allergen.NUTS in Advice.foodAllergens(fruitsACoque))
        assertTrue(Allergen.FISH in Advice.foodAllergens(foods.first { it.name.startsWith("Julienne ou lingue") }))
        assertTrue(Allergen.MILK in Advice.foodAllergens(foods.first { it.name.startsWith("Tome des Bauges") || it.name.startsWith("Abondance") }))
    }

    /** Les étiquettes « Végétarien », « Végétalien », « Sans gluten » ne contredisent jamais l'analyse des ingrédients. */
    @Test fun labelsNeverContradictIngredients() {
        for (r in recipes) {
            val shown = Dietary.shownTags(r)
            if ("Végétalien" in shown) assertTrue(r.id, Dietary.fits(r, Diet.VEGAN))
            if ("Végétarien" in shown) assertTrue(r.id, Dietary.fits(r, Diet.VEGETARIAN))
            if ("Sans gluten" in shown) assertTrue(r.id, Allergen.GLUTEN !in Dietary.allergensOf(r))
        }
    }

    /** Mots trouvés en lisant les listes par allergène. */
    @Test fun dietWordsFromTheAudit() {
        fun has(line: String, key: String) = key in DietWords.find(line)
        listOf("Maultaschen", "200 g de biscuits Pavesini", "galletas María", "1 paquet de préparation pour pancakes", "1 injera", "4 scones").forEach { assertTrue(it, has(it, "GLUTEN")) }
        assertTrue(has("Pavesini", "EGGS"))
        assertTrue(has("1 kg de viande de cheval", "MEAT"))
        assertTrue(!has("Anges à cheval", "MEAT"))
        assertTrue(has("Fruits à coques et cacahuète", "NUTS"))
        assertTrue(has("Julienne ou lingue, cuite", "FISH"))
        assertTrue(has("1 boîte de chili con carne", "MEAT"))
        // Allergène des étapes ramené dans la liste d'ingrédients
        mapOf("en-stuffed-grilled-chicken-breasts" to Allergen.GLUTEN, "es-brazo-gitano-de-yemas" to Allergen.SULPHITES,
            "it-olive-all-ascolana" to Allergen.SULPHITES, "en-kare-kare-oxtail-and-vegetables-in-peanut-sauce" to Allergen.FISH,
            "nems" to Allergen.FISH, "poisson-au-guazzetto" to Allergen.FISH)
            .forEach { (id, a) -> byId[id]?.let { assertTrue("$id sans $a", a in Dietary.allergensOf(it)) } }
        // Titres qui promettaient du beurre de cacahuète absent des ingrédients
        listOf("en-choco-nutty-pie", "en-nutty-buddy-chocolate-cookie-bars").forEach { id ->
            byId[id]?.let { assertTrue(it.title, "cacahu" !in it.title.lowercase() || Allergen.PEANUTS in Dietary.allergensOf(it)) }
        }
    }

    /** Textes : pas de restes de traduction, de balises ou de signatures, pas d'intertitres vides. */
    @Test fun recipeTextsAreClean() {
        val bad = Regex("""<[a-z/]|jpg\||\bImmediately\b|Abkürzungen|arômetique|seins de poulet|tissu à fromage|Ressaisissez|Déglaquez|noix de musque|^0 (g|ml|cl)\b|^\s*:""")
        val problems = ArrayList<String>()
        for (r in recipes) {
            r.lines.forEach { l ->
                if (bad.containsMatchIn(l.text)) problems += "${r.id} ingrédient : ${l.text}"
                if (!l.header && l.text.trimEnd().endsWith(":")) problems += "${r.id} ingrédient finit par « : » : ${l.text}"
            }
            r.steps.forEach { s ->
                if (bad.containsMatchIn(s.text)) problems += "${r.id} étape : ${s.text.take(80)}"
                if (!s.header && Regex("""^(Étape|Step|Schritt|Paso|Passo) ?\d+\.?$""").matches(s.text.trim())) problems += "${r.id} étape vide"
            }
            if (r.steps.lastOrNull()?.header == true) problems += "${r.id} finit par un intertitre"
            if (r.lines.lastOrNull()?.header == true) problems += "${r.id} ingrédients finissent par un intertitre"
            if (r.ingredients.isEmpty() || r.steps.none { !it.header }) problems += "${r.id} vide"
        }
        assertTrue(problems.take(30).joinToString("\n"), problems.isEmpty())
    }

    /** Valeurs plausibles : aucune portion absurde parmi les recettes affichées avec des chiffres. */
    @Test fun noAbsurdValues() {
        val shown = facts.filter { (id, f) -> f.reliable && f.kcal != null && id in byId }
        shown.forEach { (id, f) ->
            assertTrue("$id ${f.kcal} kcal", f.kcal!! in (if (byId[id]!!.kinds.any { it in setOf("Sauce", "Boisson") }) 1.0 else 10.0)..1500.0)
            f.proteins?.let { assertTrue("$id protéines $it", it * 4 <= f.kcal!! * 1.05 + 5) }
        }
        val sorted = shown.values.mapNotNull { it.kcal }.sorted()
        assertTrue("médiane ${sorted[sorted.size / 2]}", sorted[sorted.size / 2] in 200.0..500.0)
    }

    /** Quantités écrites après le nom, poids d'une pièce entière. */
    @Test fun quantitiesAfterTheName() {
        assertEquals(600.0, Weights.read("Farine de blé (type 55) : 600 g").grams)
        assertEquals(90.0, Weights.read("Purée de tomate (tomate naturelle écrasée, sans pépins) 90 g").grams)
        assertEquals(1000.0, Weights.read("1 bavette de bœuf de 1 kg").grams)
        assertEquals(1400.0, Weights.read("1 petit caneton de 1,4 kg").grams)
        assertEquals(300.0, Weights.read("1 rouleau de mozzarella, env. 300 g").grams)
    }

    /** L'ingrédient principal sans quantité : pas de chiffres plutôt que des chiffres faux (pommes de terre frites à 5 kcal). */
    @Test fun mainIngredientWithoutQuantityIsNotReliable() {
        val index = CiqualIndex(foods)
        listOf("en-sindhi-fried-potatoes", "en-mushy-peas", "en-north-indian-fermented-bread-batooru").forEach { id ->
            assertTrue(id, !RecipeNutrition.estimate(byId.getValue(id), index).reliable)
        }
        // Mais pas pour un assaisonnement ou l'huile en tête de liste
        listOf("de-paella-marisco", "chili-con-carne").forEach { id -> byId[id]?.let { assertTrue(id, RecipeNutrition.estimate(it, index).reliable) } }
        // Pois secs : valeurs du pois sec, pas des petits pois surgelés
        assertTrue((facts.getValue("en-boiled-yellow-split-peas").kcal ?: 0.0) > 50)
    }

    /** Objectifs recalculés à la main (Mifflin-St Jeor). */
    @Test fun targetsMatchHandCalculation() {
        fun t(sex: Sex, age: Int, h: Int, w: Double, a: Activity, g: Goal) = Targets.compute(Profile(sex, age, h, w, a, g))!!
        // 10×60 + 6,25×165 − 5×30 − 161 = 1 320 ; ×1,375 = 1 815 ; −500 = 1 315
        t(Sex.FEMALE, 30, 165, 60.0, Activity.LIGHT, Goal.LOSE).let { assertEquals(1320, it.kcal); assertEquals(108, it.proteins); assertEquals(44, it.fat); assertEquals(122, it.carbs) }
        // Petite dépense (1 052 kcal) : l'objectif « perdre » ne la dépasse jamais
        t(Sex.FEMALE, 70, 150, 45.0, Activity.SEDENTARY, Goal.LOSE).let { assertEquals(1050, it.kcal) }
        // 150 kg, 1,80 m : protéines au poids de référence (IMC 25 = 81 kg), pas 270 g
        t(Sex.MALE, 40, 180, 150.0, Activity.LIGHT, Goal.LOSE).let { assertEquals(146, it.proteins); assertEquals(2840, it.kcal) }
        t(Sex.FEMALE, 55, 160, 62.0, Activity.SEDENTARY, Goal.LOSE).let { assertEquals(1200, it.kcal) }
        // Ado : pas de régime, l'objectif reste la dépense
        assertEquals(t(Sex.MALE, 14, 165, 70.0, Activity.LIGHT, Goal.MAINTAIN).kcal, t(Sex.MALE, 14, 165, 70.0, Activity.LIGHT, Goal.LOSE).kcal)
        assertTrue("1 200" !in Targets.loseNote(Profile(Sex.FEMALE, 30, 165, 60.0, Activity.LIGHT, Goal.LOSE)))
    }
}
