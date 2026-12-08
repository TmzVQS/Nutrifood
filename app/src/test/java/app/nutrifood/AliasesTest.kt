package app.nutrifood

import app.nutrifood.data.Aliases
import app.nutrifood.data.Ciqual
import app.nutrifood.data.CiqualIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class AliasesTest {
    private val foods = Ciqual.parse(GZIPInputStream(File("src/main/assets/ciqual.dat").inputStream()).bufferedReader().readText())
    private val index = CiqualIndex(foods)

    @Test fun everyNameExists() {
        val names = foods.map { it.name }.toSet()
        val missing = Aliases.names - names
        assertTrue("Absents de Ciqual : $missing", missing.isEmpty())
    }

    @Test fun staples() {
        mapOf("sucre en poudre" to "Sucre blanc", "eau" to "Eau du robinet", "eau tiède" to "Eau du robinet", "farine" to "Farine de blé tendre ou froment T65",
            "farine de riz" to null, "sel" to "Sel blanc alimentaire, non iodé, non fluoré (marin, ignigène ou gemme)", "crème fraîche épaisse" to "Crème 30% MG, épaisse, rayon frais",
            "oignon émincé" to "Oignon, cru", "gousses d'ail" to "Ail, cru", "huile" to "Huile végétale (aliment moyen)", "lait de coco" to "Lait de coco",
            "œufs" to "Oeuf cru", "jaunes d'œufs" to "Oeuf, jaune (jaune d'oeuf), cru", "jus de citron" to "Jus de citron, pur jus",
            "pommes de terre" to "Pomme de terre, sans peau, crue", "selle d'agneau" to null,
        ).forEach { (line, name) ->
            val got = index.bestMatch(line)?.name
            if (name != null) assertEquals(line, name, got) else assertTrue("$line → $got", got?.startsWith("Sel blanc") != true && got != "Farine de blé tendre ou froment T65")
            assertEquals(line, got, Ciqual.bestMatch(foods, line)?.name)
        }
    }
}
