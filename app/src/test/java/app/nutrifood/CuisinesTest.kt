package app.nutrifood

import app.nutrifood.data.Cuisines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class CuisinesTest {
    private val assets = File("src/main/assets")
    private val counts by lazy {
        val a = org.json.JSONArray(GZIPInputStream(File(assets, "recipes.dat").inputStream()).reader().readText())
        (0 until a.length()).mapNotNull { a.getJSONObject(it).optJSONArray("o")?.optString(0)?.ifEmpty { null } }.groupingBy { it }.eachCount()
    }

    /** Toute cuisine des recettes a son pays (ou sa région), et tout pays a son drapeau dessiné. */
    @Test fun complete() {
        assertEquals(emptySet<String>(), counts.keys - Cuisines.all.keys)
        assertEquals(emptySet<String>(), Cuisines.all.keys - counts.keys)
        val flags = File(assets, "drapeaux.txt").readLines().associate { it.substringBefore('\t') to it.split('\t').drop(1) }
        for (c in Cuisines.all.values) c.iso?.let { iso ->
            assertTrue(iso, flags[iso].orEmpty().isNotEmpty())
            flags.getValue(iso).forEach { assertTrue("$iso $it", it.matches(Regex("\\*?[0-9A-F]{6} [Mm].*"))) }
        }
        assertEquals(Cuisines.all.size, Cuisines.all.values.map { it.place }.toSet().size)
    }

    /** Neuf pays différents, avec drapeau et assez de recettes ; le même tirage garde les mêmes, un autre en change. */
    @Test fun random() {
        val seen = HashSet<String>()
        for (seed in 0L until 200) {
            val p = Cuisines.pick(counts, seed, 9)
            assertEquals(9, p.map { it.iso }.toSet().size)
            assertTrue(p.all { it.iso != null && counts.getValue(it.name) >= Cuisines.MIN && it.tone != Cuisines.of("inconnue").tone })
            assertEquals(p, Cuisines.pick(counts, seed, 9))
            seen += p.take(6).map { it.name }
        }
        assertTrue("${seen.size} pays montrés", seen.size > 50)
        assertEquals("Ma région", Cuisines.of("ma région").place)
    }
}
