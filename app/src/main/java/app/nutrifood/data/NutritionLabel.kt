package app.nutrifood.data

import java.text.Normalizer

/**
 * Tableau nutritionnel lu en photo (texte rendu par l'OCR) → valeurs pour 100 g. On prend la première colonne
 * (« pour 100 g » sur les emballages européens) et on se méfie des erreurs de lecture : « O,4 » pour 0,4,
 * « 1,2 9 » pour 1,2 g, kJ et kcal sur deux lignes, sodium au lieu du sel.
 */
object NutritionLabel {
    data class Result(val per100: Nutrients, val found: Int) {
        /** Au moins l'énergie et deux autres valeurs : assez pour proposer de remplir. */
        val usable: Boolean get() = per100.kcal != null && found >= 3
    }

    private fun plain(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

    /** Le « o » ou « O » lu à la place d'un zéro, à côté d'un chiffre ou d'une virgule. */
    private fun fixDigits(s: String): String = s
        .replace(Regex("""(?<=[\d,.])[oO]|[oO](?=[,.]\d)"""), "0")
        .replace(Regex("""(?<=\d)\s*[,.]\s*(?=\d)"""), ".")

    private val number = Regex("""<?\s*(\d{1,4}(?:\.\d{1,3})?)""")

    private class Field(val key: String, val label: Regex, val not: Regex? = null)

    private val fields = listOf(
        Field("fat", Regex("""matieres?\s+grasses|lipides|graisses"""), Regex("""satur""")),
        Field("sat", Regex("""satur""")),
        Field("carbs", Regex("""glucides|hydrates\s+de\s+carbone"""), Regex("""sucres|polyols|amidon""")),
        Field("sugars", Regex("""sucres"""), Regex("""ajoutes""")),
        Field("fiber", Regex("""fibres""")),
        Field("prot", Regex("""proteines""")),
        Field("salt", Regex("""\bsel\b""")),
        Field("sodium", Regex("""\bsodium\b""")),
    )

    fun parse(text: String): Result {
        val lines = text.lines().map { fixDigits(plain(it)).trim() }.filter { it.isNotBlank() }
        val all = lines.joinToString("\n")
        // Énergie : la première valeur en kcal, sinon en kJ
        val kcal = Regex("""(\d{1,4}(?:\.\d)?)\s*k\s*ca[l1i]""").find(all)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it in 0.0..950.0 }
            ?: Regex("""(\d{1,4}(?:\.\d)?)\s*k\s*j""").find(all)?.groupValues?.get(1)?.toDoubleOrNull()?.let { it / 4.184 }?.takeIf { it in 0.0..950.0 }
        val v = HashMap<String, Double>()
        for (f in fields) {
            for ((i, l) in lines.withIndex()) {
                val m = f.label.find(l) ?: continue
                if (f.not?.containsMatchIn(l) == true) continue
                // Le nombre juste après le nom, sinon le premier de la ligne suivante (tableau lu colonne par colonne)
                val after = l.substring(m.range.last + 1)
                val n = number.find(after)?.groupValues?.get(1)?.toDoubleOrNull()
                    ?: lines.getOrNull(i + 1)?.takeIf { next -> fields.none { it.label.containsMatchIn(next) } }?.let { number.find(it)?.groupValues?.get(1)?.toDoubleOrNull() }
                if (n != null) { v[f.key] = n; break }
            }
        }
        // Lecture impossible à croire : écartée (plus de 100 g pour 100 g, saturés > lipides, sucres > glucides)
        fun ok(k: String, max: Double = 100.0) = v[k]?.takeIf { it in 0.0..max }
        val fat = ok("fat"); val carbs = ok("carbs")
        val sat = ok("sat")?.takeIf { fat == null || it <= fat + 0.05 }
        val sugars = ok("sugars")?.takeIf { carbs == null || it <= carbs + 0.05 }
        val salt = ok("salt", 50.0) ?: ok("sodium", 20.0)?.let { it * 2.5 }
        val n = Nutrients(kcal, ok("prot"), carbs, sugars, fat, sat, ok("fiber", 60.0), salt)
        val found = listOf(n.kcal, n.proteins, n.carbs, n.sugars, n.fat, n.saturated, n.fiber, n.salt).count { it != null }
        return Result(n, found)
    }
}
