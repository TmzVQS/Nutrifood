package app.nutrifood

import app.nutrifood.data.Ciqual
import app.nutrifood.data.CiqualIndex
import app.nutrifood.data.RecipeFactsFormat
import app.nutrifood.data.RecipeJson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * assets/valeurs.dat : valeurs, allergènes et régime des recettes incluses, calculés ici plutôt que sur le téléphone.
 * Après un changement des recettes, des aliments ou du calcul, le refaire avec :
 *   MAJ_VALEURS=1 ./gradlew :app:testDebugUnitTest --tests "*ValeursTest"
 */
class ValeursTest {
    private fun asset(name: String) = GZIPInputStream(File("src/main/assets/$name").inputStream()).bufferedReader().use { it.readText() }

    @Test fun valeursLivreesAJour() {
        val index = CiqualIndex(Ciqual.parse(asset("ciqual.dat")))
        val expected = RecipeJson.decodeAll(asset("recipes.dat")).associate { it.id to RecipeFactsFormat.encode(RecipeFactsFormat.compute(it, index)).toString() }
        val file = File("src/main/assets/valeurs.dat")
        if (System.getenv("MAJ_VALEURS") == "1") {
            val o = expected.toSortedMap().entries.joinToString(",", "{", "}") { (id, v) -> JSONObject.quote(id) + ":" + v }
            GZIPOutputStream(file.outputStream()).bufferedWriter().use { it.write(o) }
        }
        val actual = JSONObject(asset("valeurs.dat"))
        assertEquals("valeurs.dat n'est plus à jour : voir l'en-tête de ValeursTest", expected, actual.keys().asSequence().associateWith { actual.getJSONArray(it).toString() })
        // Relu tel qu'écrit
        actual.keys().forEach { id -> assertEquals(actual.getJSONArray(id).toString(), RecipeFactsFormat.encode(RecipeFactsFormat.decode(actual.getJSONArray(id))).toString()) }
    }
}
