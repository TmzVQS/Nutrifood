package app.nutrifood

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nutrifood.data.Lexicon
import app.nutrifood.data.RecipeJson
import app.nutrifood.data.RecipePhrase
import app.nutrifood.data.RecipeSearch
import app.nutrifood.data.RecipeTraits
import app.nutrifood.data.RecipeFactsFormat
import app.nutrifood.data.Recipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.zip.GZIPInputStream

/** Recherche par phrase sur Android (expressions régulières différentes de celles du Mac) : temps, et mêmes nombres que la référence. */
@RunWith(AndroidJUnit4::class)
class PhraseSpeedTest {
    @Test fun phrases() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val recipes = RecipeJson.decodeAll(app.assets.open("recipes.dat").use { GZIPInputStream(it).bufferedReader().readText() })
        val index = recipes.map { RecipeSearch.Indexed(it) }
        var t = System.nanoTime(); fun lap() = ((System.nanoTime() - t) / 1_000_000).also { t = System.nanoTime() }
        RecipeTraits.load(app.assets.open("etapes.dat").use { GZIPInputStream(it).bufferedReader().readText() }); val steps = lap()
        val lex = Lexicon(recipes); val words = lap()
        val facts = org.json.JSONObject(app.assets.open("valeurs.dat").use { GZIPInputStream(it).bufferedReader().readText() }).let { o -> o.keys().asSequence().associateWith { RecipeFactsFormat.decode(o.getJSONArray(it)) } }
        val fact = { r: Recipe -> facts.getValue(r.id) }; lap()
        val first = RecipePhrase.search(index, "un truc chaud et rapide sans four", lex, fact); val ms = ArrayList<Long>(); ms += lap()
        for (q in listOf("un truc chaud et rapide sans four", "végétarien avec des lentilles", "un truc chaud avec du poulet", "tarte aux pommes")) { RecipePhrase.search(index, q, lex, fact); ms += lap() }
        android.util.Log.i("ReceiptTest", "étapes $steps ms, mots $words ms, phrases $ms ms")
        assertEquals(385 to 1338, first.sure.size to first.unsure.size)
        assertTrue("$ms", ms.all { it < 4000 })
    }
}
