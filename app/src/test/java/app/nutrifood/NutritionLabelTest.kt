package app.nutrifood

import app.nutrifood.data.NutritionLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lecture d'un tableau nutritionnel : texte tel que le rend Tesseract (fichier lu sur une vraie image), puis des lectures abîmées. */
class NutritionLabelTest {
    @Test fun realOcrOutput() {
        val text = javaClass.classLoader!!.getResource("etiquette-ocr.txt").readText()
        val r = NutritionLabel.parse(text)
        assertTrue(r.usable)
        assertEquals(372.0, r.per100.kcal!!, 0.01)
        assertEquals(2.0, r.per100.fat!!, 0.01)
        assertEquals(0.4, r.per100.saturated!!, 0.01)
        assertEquals(76.0, r.per100.carbs!!, 0.01)
        assertEquals(18.0, r.per100.sugars!!, 0.01)
        assertEquals(5.5, r.per100.fiber!!, 0.01)
        assertEquals(9.0, r.per100.proteins!!, 0.01)
        assertEquals(0.85, r.per100.salt!!, 0.01)
    }

    @Test fun damagedReading() {
        val r = NutritionLabel.parse("""
            VALEURS NUTRITIONNELLES pour 100g
            Energie 1569kJ
            372 kcal
            Matieres grasses O,9 9
            dont acides gras satures 0 , 2g
            Glucides
            12,5 g
            dont sucres 4,1g
            Proteines 3.2 g
            Sodium 0,4 g
        """.trimIndent())
        assertEquals(372.0, r.per100.kcal!!, 0.01)
        assertEquals(0.9, r.per100.fat!!, 0.01)
        assertEquals(0.2, r.per100.saturated!!, 0.01)
        assertEquals(12.5, r.per100.carbs!!, 0.01)
        assertEquals(4.1, r.per100.sugars!!, 0.01)
        assertEquals(3.2, r.per100.proteins!!, 0.01)
        assertEquals(1.0, r.per100.salt!!, 0.01)   // sodium × 2,5
        assertNull(r.per100.fiber)
    }

    @Test fun kjOnlyAndNonsense() {
        val r = NutritionLabel.parse("Énergie 418 kJ\nLipides 3 g\nGlucides 15 g\ndont sucres 40 g\nProtéines 2 g")
        assertEquals(99.9, r.per100.kcal!!, 0.1)
        assertNull("sucres > glucides : faux", r.per100.sugars)
        assertFalse(NutritionLabel.parse("Bonjour, ceci n'est pas une étiquette").usable)
    }
}
