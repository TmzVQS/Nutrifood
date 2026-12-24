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
    /** assets/etapes.dat : ce que disent les étapes des recettes incluses (refait avec MAJ_PHRASES=1). */
    @Test fun stepsUpToDate() {
        val expected = PhraseData.recipes.map { RecipeSearch.Indexed(it) }.associate { it.recipe.id to RecipeTraits.read(it).encode() }.toSortedMap()
        val file = File("src/main/assets/etapes.dat")
        if (System.getenv("MAJ_PHRASES") == "1") java.util.zip.GZIPOutputStream(file.outputStream()).bufferedWriter().use { w -> expected.forEach { (id, v) -> w.write("$id,$v\n") } }
        val text = GZIPInputStream(file.inputStream()).bufferedReader().readText()
        assertEquals("etapes.dat n'est plus à jour : relancer avec MAJ_PHRASES=1", expected, text.lines().filter { it.isNotEmpty() }.associate { it.substringBefore(',') to it.substringAfter(',') })
        RecipeTraits.load(text)
        try { PhraseData.recipes.forEach { val ix = RecipeSearch.Indexed(it); assertEquals(RecipeTraits.read(ix).encode(), RecipeTraits.of(ix).encode()) } } finally { RecipeTraits.load("") }
    }

    /** La lecture rapide des mots donne exactement l'ancien résultat. */
    @Test fun normUnchanged() {
        fun old(s: String): String {
            val t = s.lowercase(java.util.Locale.FRENCH).replace("œ", "oe").replace("æ", "ae").replace('’', '\'')
            return java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim()
        }
        var n = 0
        for (r in PhraseData.recipes) for (s in listOfNotNull(r.title, r.altTitle) + r.ingredients.map { it.text } + r.steps.map { it.text }) { assertEquals(old(s), Text.norm(s)); n++ }
        for (f in PhraseData.foods.foods) assertEquals(old(f.name), Text.norm(f.name))
        for (s in listOf("", " ", "É", "e\u0301", "ß ﬁ Ⅳ ½ ²", "🍕a🍕", "İi", "ا\u064B x", "a\u20DDb")) assertEquals(old(s), Text.norm(s))
        println("Normalisation : $n textes identiques")
    }
    private fun sha(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
}

class RecipePhraseTest {
    private val d = PhraseData
    private fun understood(q: String, vararg ids: String) = assertEquals(q, ids.toSet(), d.ids(q).toSet())

    @Test fun directivePhrases() {
        understood("un truc chaud et rapide sans four", "TIME:30", "HOT:", "NOTOOL:OVEN")
        understood("dessert sans œufs en moins de 20 min", "TIME:20", "KIND:Dessert", "ALLERGY:EGGS")
        understood("végétarien avec des lentilles", "VEGETARIAN:", "WANT:lentille")
    }

    @Test fun negations() {
        understood("sans gluten ni lait", "ALLERGY:GLUTEN", "ALLERGY:MILK")
        understood("pas de viande", "VEGETARIAN:")
        understood("sans œufs et avec du chocolat", "ALLERGY:EGGS", "WANT:chocolat")
        understood("sans oignon, un plat chaud", "EXCLUDE:oignon", "HOT:", "KIND:Plat")
        understood("sans crustacés mais avec du poisson", "ALLERGY:CRUSTACEANS", "WANT:POISSON")
        understood("je déteste le concombre, une salade", "EXCLUDE:concombre", "WANT:salade")
        understood("pas froid", "HOT:")
        understood("plat pas chaud", "COLD:", "KIND:Plat")
    }

    @Test fun accentsAndTypos() {
        for (q in listOf("sans oeufs", "sans œufs", "SANS OEUFS", "sans oeuf", "sans œuf")) understood(q, "ALLERGY:EGGS")
        for (q in listOf("végétarien rapide", "vegetarien rapide", "végétarien rapidd")) understood(q, "VEGETARIAN:", "TIME:30")
        understood("sans arachydes", "ALLERGY:PEANUTS")
    }

    /** Jamais le contraire de ce qui est écrit : un allergène refusé n'est jamais transformé en ingrédient voulu, et ce qui n'est pas compris est montré. */
    @Test fun refusedIsNeverWanted() {
        val words = listOf("gluten", "lait", "lactose", "œufs", "arachide", "cacahuètes", "soja", "poisson", "crustacés", "moules", "sésame", "moutarde", "céleri", "noix", "amandes", "fruits à coque", "lupin", "sulfites", "blé", "beurre de cacahuète", "lait entier", "pâte d'amande")
        val forms = listOf("sans %s", "un plat sans %s", "pas de %s", "dessert sans %s rapide", "ni %s ni viande", "allergique : sans %s", "un truc chaud sans %s", "sans aucun %s")
        for (w in words) for (f in forms) {
            val q = f.format(w); val c = RecipePhrase.parse(q, d.lex)
            assertTrue("$q → ${c.map { it.id }}", c.any { it.type == "ALLERGY" })
            assertTrue("$q → ${c.map { it.id }}", c.none { it.type == "WANT" && it.key != "viande" })
        }
    }

    /** Chaque recette proposée « sans X » : X absent des ingrédients, du titre, du nom traduit et des étapes, dans le doute exclue. */
    @Test fun allergensAreExcluded() {
        for ((q, a) in mapOf("sans gluten s'il te plaît" to "GLUTEN", "un plat sans lait" to "MILK", "dessert sans œufs" to "EGGS", "un plat sans arachide" to "PEANUTS", "un plat sans fruits à coque" to "NUTS",
            "un plat sans soja" to "SOY", "un plat sans poisson" to "FISH", "un plat sans crustacés" to "CRUSTACEANS", "un plat sans moules" to "MOLLUSCS", "un plat sans sésame" to "SESAME", "un plat sans moutarde" to "MUSTARD", "un plat sans céleri" to "CELERY")) {
            val r = d.search(q); assertTrue(q, r.sure.size + r.unsure.size > 50)
            assertTrue(q, RecipePhrase.warnings(r.criteria).any { "garantie" in it })
            for (x in r.sure + r.unsure) {
                assertFalse("$q → ${x.title}", d.fact(x).allergens.any { it.name == a })
                assertFalse("$q → ${x.title}", x.ingredients.any { a in DietWords.find(it.text) } || a in DietWords.findInTitle(x.title))
            }
        }
    }

    /** Four, durée : rien d'affirmé quand la recette ne le dit pas. */
    @Test fun doubtIsSaid() {
        val r = d.search("un truc chaud et rapide sans four")
        val oven = Regex("\\b(enfourn|au four|prechauff)")
        for (x in r.sure) assertFalse(x.title, x.steps.any { oven.containsMatchIn(Text.norm(it.text).replace("micro ondes", "")) && "sans four" !in Text.norm(it.text) && "petit four" !in Text.norm(it.text) && "micro" !in Text.norm(it.text) })
        for (x in r.sure) if (x.minutes != null) assertTrue(x.title, x.minutes!! <= 30) else assertTrue(x.title, "d'après les étapes" in r.notes.getValue(x.id))
        for (x in r.unsure) assertTrue(x.title, listOf("non indiquée", "pas précisé").any { it in r.notes.getValue(x.id) })
    }

    /** Un nom simple donne exactement la même liste qu'avant : tous les titres de recettes, et leurs premiers mots. */
    @Test fun plainNamesUnchanged() {
        val r = java.util.Random(7); var phrases = 0
        val sample = d.recipes.filter { r.nextInt(12) == 0 }
        for (x in sample) for (q in setOf(x.title, x.title.split(' ').first(), x.title.lowercase())) {
            val s = d.search(q)
            assertEquals(q, RecipeSearch.byName(d.index, q).map { it.id }, s.named.map { it.id })
            assertTrue("$q perdu", x.id in s.named.map { it.id } || Text.norm(q).isEmpty() || RecipeSearch.byName(d.index, q).isEmpty())
            if (s.phrase) phrases++
        }
        println("Noms simples : ${sample.size} titres, $phrases lus aussi comme une phrase")
        for (q in listOf("tarte aux pommes", "riz au lait", "poulet au citron", "pizza", "soupe", "quiche lorraine", "gratin de courgettes", "ratatouille", "")) assertFalse(q, d.search(q).phrase)
    }

    @Test fun chipsCanBeRemoved() {
        val q = "dessert sans œufs en moins de 20 min"
        val all = d.search(q); val less = d.search(q, "TIME:20")
        assertTrue(less.sure.size > all.sure.size); assertTrue(less.criteria.none { it.type == "TIME" })
        val none = d.search(q, *d.ids(q).toTypedArray())
        assertTrue(none.phrase && none.sure.isEmpty() && none.criteria.isEmpty())
    }

    @Test fun oddInputNeverFails() {
        for (q in listOf("", " ", "?", "sans", "sans sans", "ni", "avec", "et et et", "d'", "'", "99999999999999 min", "en 0 min", "1/0", "🍕 sans 🧀", "a".repeat(3000), "sans " + "lait ".repeat(300), "\n\t", "%s \\ [ ( *", "sans d'", "avec du", "kcal", "999999999999 kcal"))
            d.search(q)
    }

    @Test fun fastEnough() {
        val fresh = d.recipes.map { RecipeSearch.Indexed(it) }
        val qs = listOf("un truc chaud et rapide sans four", "sans gluten et sans lait", "végétarien avec des lentilles", "plat protéiné avec du poulet", "dessert léger")
        val ms = (listOf(qs[0]) + qs).map { q -> val t = System.nanoTime(); RecipePhrase.search(fresh, q, d.lex, d.fact); (System.nanoTime() - t) / 1_000_000 }
        println("Recherche sur ${fresh.size} recettes : première ${ms[0]} ms, puis ${ms.drop(1)} ms")
        assertTrue("$ms", ms[0] < 5000 && ms.drop(1).all { it < 1500 })
    }
}

class MealPhraseTest {
    private val d = PhraseData
    private fun parse(q: String) = MealPhrase.parse(q, d.foods)

    @Test fun directiveMeal() {
        val l = parse("2 œufs, une tranche de pain et un café")
        assertEquals(listOf(110.0, 35.0, 100.0), l.map { it.grams }); assertTrue(l.all { it.state == MealPhrase.State.OK })
    }

    @Test fun everyFoodOfTheTableExists() = MealPhrase.foodNames.forEach { assertNotNull(it, d.foods.named(it)) }

    /** Ce qui n'est pas reconnu est montré, avec le texte écrit ; ce qui est nié n'est pas compté. */
    @Test fun nothingIsDroppedOrGuessed() {
        val l = parse("un gloubiboulga, 2 pommes, pas de dessert")
        assertEquals(listOf(MealPhrase.State.UNKNOWN, MealPhrase.State.OK, MealPhrase.State.NOT), l.map { it.state })
        assertEquals("un gloubiboulga", l[0].text); assertNull(l[0].food); assertNull(l[0].grams)
        assertEquals(MealPhrase.State.UNKNOWN, parse("pâtes au beurre").single().state)
        assertEquals(MealPhrase.State.QUANTITY, parse("du riz").single().state)
        assertEquals("une pomme", parse("je n'ai pas mangé de pain mais une pomme")[1].text)
    }

    @Test fun quantities() {
        for ((q, g) in mapOf("100 g de riz" to 100.0, "riz : 150 g" to 150.0, "0,5 l de lait" to 500.0, "33 cl de bière" to 330.0, "1,5 L d'eau" to 1500.0, "café x2" to 200.0, "2x café" to 200.0, "une banane et demie" to 180.0,
            "la moitié d'une pizza" to 200.0, "½ avocat" to 70.0, "une demi baguette" to 125.0)) assertEquals(q, g, parse(q).single().grams!!, 0.5)
        for (q in listOf("99999 bananes", "1000 kg de riz")) assertNull(q, parse(q).single().grams)
    }

    @Test fun simpleSearchesStaySimple() {
        for (q in listOf("pomme", "riz", "pomme de terre", "lasagnes", "poulet rôti", "yaourt nature", "gratin de courgettes", "")) assertFalse(q, MealPhrase.looksLikeMeal(q))
        for (q in listOf("2 œufs, une tranche de pain et un café", "une pomme", "pain et fromage", "100 g de riz", "riz 100 g")) assertTrue(q, MealPhrase.looksLikeMeal(q))
    }

    @Test fun manualChoice() {
        assertEquals("tarte au citron", MealPhrase.searchText("une part de tarte au citron")); assertEquals("xylophone", MealPhrase.searchText("500 g de xylophone"))
        val rice = d.foods.named("Riz blanc, cuit, sans sel ajouté")!!
        assertEquals(500.0, MealPhrase.writtenGrams("500 g de xylophone", rice)!!, 0.1); assertNull(MealPhrase.writtenGrams("un gloubiboulga", rice))
    }

    @Test fun oddInputNeverFails() {
        for (q in listOf("", " ", ",", ",,,", "et", "et et", "x2", "2x", "1/0 pomme", "½", "0", "-", "sans", "a".repeat(2000), "🍎 et 🍌", "2 ".repeat(200), "\"", "l'", "tartine de", "%$#", "une", "un et demi")) parse(q)
    }

    @Test fun fastEnough() {
        parse("riz"); val t = System.nanoTime()
        repeat(20) { parse("2 oeufs, une tranche de pain, 100 g de rizz, un gloubiboulga et un café") }
        val ms = (System.nanoTime() - t) / 20_000_000; println("Repas en une phrase : $ms ms"); assertTrue("$ms", ms < 200)
    }
}

/** Dans une phrase d'allergie ou de refus, l'allergène cité est toujours exclu, jamais demandé. */
class PhraseAllergyTest {
    private val words = listOf(listOf("le lait", "de lait", "au lait", "lait", "MILK"), listOf("les œufs", "d'œufs", "aux œufs", "œufs", "EGGS"), listOf("les noix", "de noix", "aux noix", "noix", "NUTS"),
        listOf("les fruits à coque", "de fruits à coque", "aux fruits à coque", "fruits à coque", "NUTS"), listOf("les arachides", "d'arachides", "aux arachides", "arachides", "PEANUTS"),
        listOf("le gluten", "de gluten", "au gluten", "gluten", "GLUTEN"), listOf("le poisson", "de poisson", "au poisson", "poisson", "FISH"), listOf("les crevettes", "de crevettes", "aux crevettes", "crevettes", "CRUSTACEANS"),
        listOf("les moules", "de moules", "aux moules", "moules", "MOLLUSCS"), listOf("le soja", "de soja", "au soja", "soja", "SOY"), listOf("le sésame", "de sésame", "au sésame", "sésame", "SESAME"),
        listOf("la moutarde", "de moutarde", "à la moutarde", "moutarde", "MUSTARD"), listOf("le céleri", "de céleri", "au céleri", "céleri", "CELERY"))
    private val ways = listOf("sans %4\$s", "je suis allergique %3\$s", "allergie %4\$s", "%4\$s : allergique", "mon fils a une allergie sévère %3\$s", "%1\$s interdit", "%1\$s me rend malade", "exempt %2\$s", "privé %2\$s",
        "je digère mal %1\$s", "je ne supporte pas %1\$s", "je n'ai pas droit %3\$s", "sans traces %2\$s", "on évite %1\$s", "surtout pas %2\$s", "zéro %4\$s", "%4\$s free", "enlève %1\$s", "je ne peux pas manger %2\$s", "j'ai arrêté %1\$s")
    private fun refused(q: String, vararg keys: String) { val ids = PhraseData.ids(q); for (k in keys) assertTrue("« $q » : $ids", "ALLERGY:$k" in ids) }

    @Test fun everyWording() {
        for (w in words) for (t in ways) { val q = t.format(*w.toTypedArray()); for (s in listOf(q, "un dessert, $q", "$q, un plat rapide", "plat chaud $q")) refused(s, w[4]) }
    }
    @Test fun twoAllergens() {
        for (a in words) for (b in words) if (a[4] != b[4]) for (q in listOf("allergique ${a[2]} et ${b[2]}", "allergique ${a[2]}, ${b[2]}, un dessert", "allergies : ${a[3]}, ${b[3]}", "ni ${a[3]} ni ${b[3]}", "pas ${a[1]} ni ${b[1]}")) refused(q, a[4], b[4])
    }
    @Test fun saidWhenNothingExcluded() = assertTrue(PhraseData.ids("dessert pour allergiques").any { it.startsWith("UNKNOWN:sans ") })
}
