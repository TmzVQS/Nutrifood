package app.nutrifood

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.nutrifood.data.Activity
import app.nutrifood.data.Allergen
import app.nutrifood.data.EntryInfo
import app.nutrifood.data.Goal
import app.nutrifood.data.Goals
import app.nutrifood.data.JournalEntry
import app.nutrifood.data.Nutrients
import app.nutrifood.data.Profile
import app.nutrifood.data.ReportPdf
import app.nutrifood.data.Reports
import app.nutrifood.data.Sex
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** Dessine un relevé d'un mois d'exemple et vérifie qu'il s'ouvre (le PDF reste dans les fichiers de l'appli de test). */
@RunWith(AndroidJUnit4::class)
class ReportPdfTest {
    @Test fun monthReport() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val from = LocalDate.of(2026, 11, 1)
        val menu = listOf(
            Triple(0, "Flocons d'avoine", Nutrients(370.0, 13.0, 59.0, 1.0, 7.0, 1.3, 10.0, 0.02)) to 60.0,
            Triple(0, "Lait demi-écrémé", Nutrients(46.0, 3.3, 4.8, 4.8, 1.6, 1.0, 0.0, 0.1)) to 200.0,
            Triple(0, "Banane", Nutrients(90.0, 1.1, 20.0, 15.0, 0.3, 0.1, 2.6, 0.0)) to 120.0,
            Triple(1, "Poulet rôti", Nutrients(190.0, 27.0, 0.0, 0.0, 9.0, 2.5, 0.0, 0.3)) to 150.0,
            Triple(1, "Riz basmati cuit", Nutrients(130.0, 2.7, 28.0, 0.1, 0.3, 0.1, 0.4, 0.0)) to 200.0,
            Triple(1, "Haricots verts", Nutrients(30.0, 1.8, 3.6, 1.5, 0.2, 0.0, 3.0, 0.0)) to 150.0,
            Triple(2, "Soupe de légumes", Nutrients(40.0, 1.2, 6.0, 2.5, 1.2, 0.3, 1.5, 0.6)) to 350.0,
            Triple(2, "Pain complet", Nutrients(240.0, 9.0, 41.0, 3.0, 3.0, 0.6, 7.0, 1.1)) to 60.0,
            Triple(2, "Comté", Nutrients(410.0, 27.0, 0.0, 0.0, 34.0, 21.0, 0.0, 0.8)) to 30.0,
            Triple(3, "Yaourt nature", Nutrients(60.0, 4.0, 5.0, 5.0, 3.0, 2.0, 0.0, 0.1)) to 125.0,
            Triple(3, "Carré de chocolat noir", Nutrients(550.0, 7.0, 33.0, 28.0, 42.0, 25.0, 11.0, 0.0)) to 20.0,
        )
        val entries = ArrayList<JournalEntry>()
        for (i in 0 until 30) {
            val d = from.plusDays(i.toLong())
            if (i % 7 == 5) continue // un jour non noté par semaine
            menu.forEachIndexed { k, (t, g) ->
                if ((i + k) % 5 == 0 && k > 2) return@forEachIndexed
                val grams = g * (0.8 + ((i * 7 + k * 3) % 9) / 10.0)
                entries += JournalEntry(0, d, t.first, t.second, grams, t.third.times(grams), "ciqual:$k")
            }
            if (i % 6 == 2) entries += JournalEntry(0, d, 1, "Tajine de légumes (×1,5)", 0.0, Nutrients(620.0, 18.0, 70.0, 14.0, 28.0, 5.0, 12.0, 2.4), "recette:x")
        }
        val profile = Profile(Sex.FEMALE, 34, 168, 66.0, Activity.LIGHT, Goal.LOSE, allergies = setOf(Allergen.entries.first()))
        val r = Reports.build(entries, listOf(from.minusDays(4) to 67.2, from.plusDays(14) to 66.4, from.plusDays(28) to 65.9),
            from, from.plusDays(29), from.plusDays(29), profile, Goals.Values(1750, 119, 180, 58),
            { e -> if (e.source?.startsWith("recette:") == true) EntryInfo(recipe = true, cuisine = "Maghreb")
                else EntryInfo(group = if (e.name in setOf("Banane", "Haricots verts", "Soupe de légumes")) "fruits, légumes, légumineuses et oléagineux" else "produits céréaliers",
                    fruitVeg = e.name in setOf("Banane", "Haricots verts", "Soupe de légumes")) },
            name = "Camille", notes = "Course à pied deux fois par semaine. Ballonnements après le dîner certains soirs.")
        val f = File(ctx.getExternalFilesDir(null), "releve-test.pdf")
        f.outputStream().use { ReportPdf.write(r, it) }
        PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)).use { assertTrue(it.pageCount >= 3) }
    }
}
