package app.nutrifood

import app.nutrifood.data.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/** Vraies recettes, vrais aliments, une seule fois pour tous les tests de phrases. */
object PhraseData {
    private fun text(n: String) = GZIPInputStream(File("src/main/assets/$n").inputStream()).bufferedReader().readText()
    val recipes = RecipeJson.decodeAll(text("recipes.dat"))
    val index = recipes.map { RecipeSearch.Indexed(it) }
    val lex = Lexicon(recipes)
    val foods = CiqualIndex(Ciqual.parse(text("ciqual.dat")))
    val facts: Map<String, RecipeFacts> = JSONObject(text("valeurs.dat")).let { o -> o.keys().asSequence().associateWith { RecipeFactsFormat.decode(o.getJSONArray(it)) } }
    val fact = { r: Recipe -> facts.getValue(r.id) }
    fun search(q: String, vararg removed: String) = RecipePhrase.search(index, q, lex, fact, removed.toList())
    fun ids(q: String) = RecipePhrase.parse(q, lex).map { it.id }
}

/** L'appli et le site comprennent la même chose : référence écrite ici (MAJ_PHRASES=1), relue par web/tools/verif-site.mjs. */
class PhraseParityTest {
    @Test fun sameAsReference() {
        val dir = File("../web/tools")
        val lines = { n: String -> File(dir, n).readLines().filter { it.isNotBlank() && !it.startsWith("#") } }
        val out = JSONObject()
        out.put("recettes", JSONObject().apply {
            lines("phrases-recettes.txt").forEach { q ->
                val r = PhraseData.search(q)
                val order = (r.named.map { "n" + it.id } + r.sure.map { "s" + it.id + r.notes[it.id].orEmpty() } + r.unsure.map { "u" + it.id + r.notes[it.id].orEmpty() }).joinToString("\n")
                put(q, JSONArray(listOf(RecipePhrase.parse(q, PhraseData.lex).joinToString(" | ") { it.id + "=" + it.label }, r.named.size, r.sure.size, r.unsure.size, sha(order))))
            }
        })
        out.put("repas", JSONObject().apply {
            lines("phrases-repas.txt").forEach { q ->
                put(q, JSONArray(listOf(MealPhrase.looksLikeMeal(q), MealPhrase.parse(q, PhraseData.foods).joinToString(" | ") { l ->
                    listOf(l.state.name.lowercase(), l.text, l.food?.name ?: "-", l.grams?.let { Quantities.format(it) } ?: "-", l.portion ?: "-", l.note ?: "-").joinToString("~")
                })))
            }
        })
        val file = File(dir, "phrases-ref.json")
        if (System.getenv("MAJ_PHRASES") == "1") file.writeText(out.toString(1))
        val ref = JSONObject(file.readText())
        for (k in listOf("recettes", "repas")) for (q in out.getJSONObject(k).keys()) assertEquals("$k : $q", ref.getJSONObject(k).optJSONArray(q)?.toString(), out.getJSONObject(k).getJSONArray(q).toString())
    }
    private fun sha(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
}
