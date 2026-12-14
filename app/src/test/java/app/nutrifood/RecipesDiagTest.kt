package app.nutrifood

import app.nutrifood.data.Ciqual
import app.nutrifood.data.CiqualIndex
import app.nutrifood.data.RecipeJson
import app.nutrifood.data.RecipeNutrition
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/** Valeurs nutritionnelles de toutes les recettes : rapport dans build/recipes-diag.txt. */
class RecipesDiagTest {
    @Test fun allRecipes() {
        val foods = Ciqual.parse(GZIPInputStream(File("src/main/assets/ciqual.dat").inputStream()).bufferedReader().readText())
        val index = CiqualIndex(foods)
        val recipes = RecipeJson.decodeAll(GZIPInputStream(File(System.getenv("RECIPES") ?: "src/main/assets/recipes.dat").inputStream()).bufferedReader().readText())
        val est = recipes.map { it to RecipeNutrition.estimate(it, index) }
        val ok = est.filter { it.second.reliable }
        val kcal = ok.mapNotNull { it.second.perServing.kcal }.sorted()
        val out = StringBuilder()
        out.appendLine("recettes ${recipes.size}, valeurs affichées ${ok.size}, médiane ${kcal[kcal.size / 2].toInt()} kcal, p10 ${kcal[kcal.size / 10].toInt()}, p90 ${kcal[kcal.size * 9 / 10].toInt()}")
        // Portions affichées les plus caloriques : vérifier à la main qu'elles sont plausibles
        ok.sortedByDescending { it.second.perServing.kcal }.take(40).forEach { (r, e) ->
            val big = e.parts.filter { it.food != null && it.grams != null }.maxByOrNull { it.food!!.per100.kcal!! * it.grams!! }
            out.appendLine("${e.perServing.kcal!!.toInt()} kcal ×${e.servings} ${r.id} | ${big?.line} → ${big?.food?.name} ${big?.grams?.toInt()} g")
        }
        File("build/recipes-diag.txt").writeText(out.toString())
        assertTrue(out.lines().first(), ok.size * 2 > recipes.size)
    }
}
