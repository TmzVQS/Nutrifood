package app.nutrifood

import app.nutrifood.data.*
import org.junit.Assert.*
import org.junit.Test

/** « œuf » s'écrit presque toujours « oeuf » : les deux donnent partout le même résultat. */
class OeTest {
    private val spell = listOf<(String) -> String>({ it.replace("œ", "oe") }, { it.replace("œ", "oe").uppercase() }, { it.uppercase() }, { it.replace("œ", "Oe") })
    private fun same(what: String, texts: List<String>, f: (String) -> Any?) { for (t in texts) { val ref = f(t); for (s in spell) assertEquals("$what : ${s(t)}", ref, f(s(t))) } }

    @Test fun sameEverywhere() {
        val foods = PhraseData.foods; val ix = PhraseData.index
        val names = listOf("œuf", "œufs", "bœuf", "œufs durs", "œuf au plat", "blanc d'œuf", "bœuf haché", "cœur de palmier", "rôti de bœuf", "œufs de lump", "œufs brouillés")
        same("recettes par nom", names) { q -> RecipeSearch.byName(ix, q).map { it.id } }
        same("par ingrédient", names) { q -> RecipeSearch.byIngredients(ix, listOf(q)).map { it.recipe.id } }
        same("placard", names) { q -> RecipeSearch.onlyWith(ix, listOf(q, "farine", "sucre", "beurre"), 1).map { it.recipe.id } }
        same("aliments", names) { q -> Ciqual.search(foods.foods, q).map { it.code } }
        same("aliment le plus proche", names) { q -> foods.bestMatch(q)?.code }
        same("poids", names.map { "2 $it" }) { q -> Weights.read(q).grams }
        same("portion", names) { q -> Portions.piece(q) }
        same("allergènes et régime", names.map { "3 $it" }) { q -> DietWords.find(q) }
        same("allergènes du titre", names) { q -> DietWords.findInTitle(q) }
        same("repas", listOf("2 œufs et un café", "2 œufs, une tranche de pain et un café", "trois œufs durs", "150 g de bœuf haché et du riz", "un œuf au plat")) { q ->
            assertTrue(q, MealPhrase.looksLikeMeal(q) || ',' !in q); MealPhrase.parse(q, foods).map { listOf(it.food?.code, it.grams, it.portion, it.state) } }
        same("phrase", listOf("dessert sans œufs en moins de 20 min", "allergique aux œufs", "sans œuf", "avec des œufs", "plat au bœuf rapide", "allergique aux noix et aux œufs", "pas d'œufs ni de lait")) { q ->
            PhraseData.search(q).let { r -> listOf(PhraseData.ids(q), r.named.map { it.id }, r.sure.map { it.id }, r.unsure.map { it.id }) } }
        same("ticket", listOf("œufs plein air 2,50", "bœuf haché 5,20")) { q -> Receipt.parse(q).items.map { it.name } }
    }

    /** Fautes courantes : trouvées comme le mot juste, y compris pour les allergies. */
    @Test fun typos() {
        val foods = PhraseData.foods; val ix = PhraseData.index
        for ((good, bad) in mapOf("oeuf" to listOf("euf", "ouef", "eouf", "oef", "oeuff", "œeuf", "ooeuf"), "oeufs" to listOf("eufs", "ouefs", "eoufs", "oufs", "Œeufs", "OUEFS"),
            "boeuf" to listOf("beuf", "bouef", "beouf", "bœeuf", "Boeuff"))) for (w in bad) {
            assertEquals(w, good, Text.norm(w))
            assertEquals(w, RecipeSearch.byName(ix, good).map { it.id }, RecipeSearch.byName(ix, w).map { it.id })
            assertEquals(w, RecipeSearch.byIngredients(ix, listOf(good)).map { it.recipe.id }, RecipeSearch.byIngredients(ix, listOf(w)).map { it.recipe.id })
            assertEquals(w, Ciqual.search(foods.foods, good).map { it.code }, Ciqual.search(foods.foods, w).map { it.code })
            assertEquals(w, DietWords.find("3 $good"), DietWords.find("3 $w"))
            for (q in listOf("sans %s", "allergique aux %s", "dessert sans %s rapide")) assertEquals(PhraseData.ids(q.format(good)), PhraseData.ids(q.format(w)))
            assertEquals(w, MealPhrase.parse("2 $good et un café", foods).map { it.food?.code to it.grams }, MealPhrase.parse("2 $w et un café", foods).map { it.food?.code to it.grams })
        }
        assertTrue("EGGS" in DietWords.find("3 ouefs"))
        for (w in listOf("neuf", "neufs", "veuf", "ouf", "chef", "bref", "touffe", "pouf", "soufflé", "relief", "Elbeuf")) assertFalse(w, "oeuf" in Text.norm(w))
    }
}
