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
        // Relu tel qu'écrit (vitamines et minéraux : microsLivresAJour)
        actual.keys().forEach { id -> assertEquals(actual.getJSONArray(id).toString(), RecipeFactsFormat.encode(RecipeFactsFormat.decode(actual.getJSONArray(id))).toString()) }
    }

    /** assets/micros.dat : vitamines et minéraux par part des recettes aux valeurs fiables (refait avec MAJ_VALEURS=1). */
    @Test fun microsLivresAJour() {
        val index = CiqualIndex(Ciqual.parse(asset("ciqual.dat")))
        val expected = RecipeJson.decodeAll(asset("recipes.dat")).mapNotNull { r ->
            val e = app.nutrifood.data.RecipeNutrition.estimate(r, index)
            if (!e.reliable || e.perServing.micro.isEmpty()) null else r.id to app.nutrifood.data.Micros.encodeRow(e.perServing.micro).toString()
        }.toMap()
        val file = File("src/main/assets/micros.dat")
        if (System.getenv("MAJ_VALEURS") == "1") {
            val o = expected.toSortedMap().entries.joinToString(",", "{", "}") { (id, v) -> JSONObject.quote(id) + ":" + v }
            GZIPOutputStream(file.outputStream()).bufferedWriter().use { it.write(o) }
        }
        val actual = JSONObject(asset("micros.dat"))
        fun read(a: org.json.JSONArray) = app.nutrifood.data.Micros.decodeRow(a)
        assertEquals("micros.dat n'est plus à jour : voir l'en-tête de ValeursTest", expected.mapValues { read(org.json.JSONArray(it.value)) },
            actual.keys().asSequence().associateWith { read(actual.getJSONArray(it)) })
    }
}
