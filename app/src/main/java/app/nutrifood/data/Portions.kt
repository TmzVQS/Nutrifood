package app.nutrifood.data

/** Quantités proposées d'un geste : peu de gens connaissent le poids de ce qu'ils mangent. */
object Portions {
    val GRAMS = listOf(30.0, 50.0, 100.0, 150.0, 200.0, 300.0)
    // Seulement les aliments vendus ou mangés à la pièce (pas le jus, la compote, la farine ou les chips du même nom)
    private val WHOLE = Regex("""\b(crue?s?|pulpe|peau|dure?s?|coque|plat|croissant|crepe|biscotte|yaourt)\b""")
    private val NOT = Regex("""\b(jus|compote|farine|puree|sechee?s?|seche?s?|poudre|huile|confiture|chips|sirop|nectar|surgelee?s?|rapee?s?|blanc|jaune|graine|germe)\b""")

    /** Poids d'une pièce (« 1 banane ≈ 120 g »), null si l'aliment ne se compte pas. */
    fun piece(name: String): Double? {
        val n = Weights.plain(name)
        if (!WHOLE.containsMatchIn(n) || NOT.containsMatchIn(n)) return null
        val r = Weights.read("1 " + n.substringBefore(',').substringBefore(" ou ").trim())
        return r.grams?.takeIf { !r.volume && it in 25.0..300.0 }
    }
}
