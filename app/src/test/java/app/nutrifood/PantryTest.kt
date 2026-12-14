package app.nutrifood

import app.nutrifood.data.RecipeJson
import app.nutrifood.data.RecipeSearch
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class PantryTest {
    private val ix = RecipeJson.decodeAll(GZIPInputStream(File("src/main/assets/recipes.dat").inputStream()).bufferedReader().readText()).map { RecipeSearch.Indexed(it) }

    @Test fun onlyRiceGivesNothingWithOtherFoods() {
        val hits = RecipeSearch.onlyWith(ix, listOf("riz"))
        // Une recette « faisable avec du riz seul » ne doit rien demander d'autre que sel, poivre, eau, huile
        hits.forEach { h -> assertTrue(h.recipe.title, h.missing.isEmpty()) }
        File("build/pantry.txt").writeText("riz seul : ${hits.map { it.recipe.title + " " + it.recipe.ingredients.map { l -> l.text } }}\n")
    }

    @Test fun fullerPantry() {
        val have = listOf("riz", "oignon", "ail", "tomate", "poulet", "beurre", "oeuf", "farine", "lait", "sucre")
        val ready = RecipeSearch.onlyWith(ix, have)
        val almost = RecipeSearch.onlyWith(ix, have, 1)
        assertTrue(ready.isNotEmpty()); assertTrue(almost.size > ready.size)
        File("build/pantry2.txt").writeText("placard garni : ${ready.size} faisables, ${almost.size} à 1 près\n" + ready.take(15).joinToString("\n") { it.recipe.title + " ← " + it.recipe.ingredients.joinToString(" | ") { l -> l.text } })
    }
}
