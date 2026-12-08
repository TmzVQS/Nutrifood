package app.nutrifood

import app.nutrifood.data.EntryInfo
import app.nutrifood.data.Goals
import app.nutrifood.data.JournalEntry
import app.nutrifood.data.Nutrients
import app.nutrifood.data.Profile
import app.nutrifood.data.Reports
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReportTest {
    private val d1 = LocalDate.of(2026, 12, 1)
    private fun e(day: LocalDate, meal: Int, name: String, grams: Double, kcal: Double, p: Double, g: Double, l: Double) =
        JournalEntry(0, day, meal, name, grams, Nutrients(kcal, p, g, null, l), null)

    private val all = listOf(
        e(d1.minusDays(3), 1, "Pomme", 150.0, 80.0, 0.5, 18.0, 0.3),
        e(d1, 0, "Pain", 60.0, 160.0, 5.0, 30.0, 1.0),
        e(d1, 1, "Tajine (×2)", 0.0, 900.0, 50.0, 80.0, 40.0),
        e(d1, 0, "Pain", 40.0, 110.0, 3.0, 20.0, 1.0),
        e(d1.plusDays(2), 2, "Soupe", 300.0, 120.0, 4.0, 15.0, 4.0),
    )
    private val goals = Goals.Values(2000, 80, 250, 70)

    @Test fun buildsDaysMealsAndFoods() {
        val r = Reports.build(all, listOf(d1.minusDays(10) to 70.0, d1.plusDays(1) to 69.5), d1, d1.plusDays(6), d1.plusDays(3),
            Profile(), goals, { EntryInfo() }, notes = "  Sport 3 fois  ")
        // Les jours s'arrêtent à aujourd'hui
        assertEquals(4, r.days.size)
        assertEquals(listOf(true, false, true, false), r.days.map { it.logged })
        assertEquals(1170.0, r.days[0].total.kcal!!, 1e-9)
        assertEquals(listOf(0, 1), r.days[0].meals.map { it.first })
        // Moyenne sur les jours notés seulement
        assertEquals((1170.0 + 120.0) / 2, r.stats.avg.kcal!!, 1e-9)
        // Pain deux fois, en tête ; le tajine sans son nombre de portions ; la pomme d'avant la période n'y est pas
        assertEquals("Pain", r.foods.first().name)
        assertEquals(2, r.foods.first().times)
        assertTrue(r.foods.any { it.name == "Tajine" })
        assertFalse(r.foods.any { it.name == "Pomme" })
        assertEquals(listOf(d1.plusDays(1) to 69.5), r.weights)
        assertEquals(d1.minusDays(10) to 70.0, r.weightBefore)
        assertEquals("Sport 3 fois", r.notes)
    }

    @Test fun energySplitAndAmounts() {
        val s = Reports.energy(Nutrients(proteins = 25.0, carbs = 50.0, fat = 100.0 / 9))!!
        assertEquals(0.25, s.proteins, 1e-9); assertEquals(0.5, s.carbs, 1e-9); assertEquals(0.25, s.fat, 1e-9)
        assertNull(Reports.energy(Nutrients()))
        assertEquals("150 g", Reports.amount(all[0]))
        assertEquals("2 portions", Reports.amount(all[2]))
        assertEquals("1,5 portion", Reports.amount(JournalEntry(0, d1, 0, "Tajine (×1,5)", 0.0, Nutrients(), null)))
        assertEquals("Nutrifood-releve-2026-12-01-au-2026-12-07.pdf", Reports.fileName(d1, d1.plusDays(6)))
    }

    @Test fun emptyPeriod() {
        val r = Reports.build(emptyList(), emptyList(), d1, d1.plusDays(6), d1.plusDays(6), Profile(), goals, { EntryInfo() })
        assertEquals(7, r.days.size)
        assertTrue(r.foods.isEmpty())
        assertNull(r.energy)
    }
}
