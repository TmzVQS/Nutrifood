package app.nutrifood

import app.nutrifood.data.Quantities
import app.nutrifood.data.RecipeForm
import org.junit.Assert.assertEquals
import org.junit.Test

/** Mêmes cas que web/tools/verif-site.mjs : l'appli et le site doivent écrire les mêmes phrases. */
class RecipeFormTest {
    @Test fun ingredients() {
        for ((q, u, n, want) in listOf(
            listOf("200", "g", "Farine", "200 g de farine"), listOf("3", "", "œufs", "3 œufs"), listOf("2", "cs", "huile d'olive", "2 cuillères à soupe d'huile d'olive"),
            listOf("1", "cc", "de la cannelle", "1 cuillère à café de cannelle"), listOf("250", "g", "haricots verts", "250 g de haricots verts"),
            listOf("1/2", "l", "eau", "1/2 litre d'eau"), listOf("1,5", "kg", "œufs", "1,5 kg d'œufs"), listOf("", "g", "sel", "Sel"), listOf("", "", "du poivre", "Poivre"),
            listOf("", "", "200 g de beurre", "200 g de beurre"), listOf("1", "pincee", "Sel", "1 pincée de sel"), listOf("4", "", "BN", "4 BN"), listOf("3", "g", "  ", ""),
        )) assertEquals(want, RecipeForm.ingredient(q, u, n))
    }

    @Test fun readBack() {
        for ((line, q, u, n) in listOf(
            listOf("200 g de farine", "200", "g", "farine"), listOf("2 cuillères à soupe d'huile d'olive", "2", "cs", "huile d'olive"), listOf("3 œufs", "3", "", "œufs"),
            listOf("1 sachet de levure", "1", "", "sachet de levure"), listOf("1/2 litre d'eau", "1/2", "l", "eau"), listOf("Sel", "", "", "Sel"),
            listOf("20 cl de crème", "20", "cl", "crème"), listOf("1 l de lait", "", "", "1 l de lait"), listOf("200g farine", "", "", "200g farine"), listOf("2 à 3 carottes", "", "", "2 à 3 carottes"),
        )) {
            if (line != "2 à 3 carottes") assertEquals(RecipeForm.Ingredient(q, u, n), RecipeForm.readIngredient(line))
            val r = RecipeForm.readIngredient(line)
            assertEquals(line, RecipeForm.ingredient(r.qty, r.unit, r.name))
        }
    }

    @Test fun timers() {
        for ((t, m, want) in listOf(Triple("Laisser cuire.", 10, "Laisser cuire (10 min)."), Triple("Au four", 90, "Au four (1 h 30)"), Triple("Reposer", 60, "Reposer (1 h)"), Triple("Au frais", 65, "Au frais (1 h 05)"))) {
            assertEquals(want, RecipeForm.step(t, m))
            assertEquals(t to m, RecipeForm.readStep(want))
            assertEquals(listOf(m * 60), Quantities.durations(want))
        }
        assertEquals("Cuire 10 minutes", RecipeForm.step("Cuire 10 minutes", 10))
        assertEquals("Mélanger", RecipeForm.step(" Mélanger ", 0))
        assertEquals("Mélanger" to 0, RecipeForm.readStep("Mélanger"))
    }

    @Test fun buttons() {
        assertEquals(listOf("10", "50", "100", "600", "40", ""), listOf(RecipeForm.bump("", "g", 1), RecipeForm.bump("40", "g", 1), RecipeForm.bump("50", "g", 1), RecipeForm.bump("500", "g", 1), RecipeForm.bump("50", "g", -1), RecipeForm.bump("10", "g", -1)))
        assertEquals(listOf("1", "2", "1/2", "", "1"), listOf(RecipeForm.bump("", "", 1), RecipeForm.bump("1", "cs", 1), RecipeForm.bump("1", "", -1), RecipeForm.bump("1/2", "", -1), RecipeForm.bump("1/2", "", 1)))
        assertEquals(listOf(10, 15, 75, 60, 10, 9, 1), listOf(RecipeForm.bumpMinutes(9, 1), RecipeForm.bumpMinutes(10, 1), RecipeForm.bumpMinutes(60, 1), RecipeForm.bumpMinutes(75, -1), RecipeForm.bumpMinutes(15, -1), RecipeForm.bumpMinutes(10, -1), RecipeForm.bumpMinutes(1, -1)))
        assertEquals(listOf("Pâte" to true, "200 g de farine" to false, "Mélanger" to false, "3 œufs" to false), RecipeForm.pasted("# Pâte\n- 200 g de farine\n\n1. Mélanger\n3 œufs").map { it.text to it.header })
    }
}
