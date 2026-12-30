package app.nutrifood.data

/** Une unité proposée : code, nom sur le bouton, écrit au singulier, écrit au pluriel. */
class FormUnit(val code: String, val label: String, val one: String, val many: String)

/**
 * « Ajouter une recette », la partie sans écran : une quantité, une unité et un nom deviennent « 200 g de farine » (et
 * l'inverse, pour modifier), un minuteur choisi s'écrit dans l'étape « … (10 min) », là où le mode cuisine le retrouve.
 * Jumeau de web/js/recipe-form.js : à garder identiques (mêmes cas dans RecipeFormTest et verif-site.mjs).
 */
object RecipeForm {
    val units = listOf(
        FormUnit("", "à l'unité", "", ""), FormUnit("g", "grammes", "g", "g"), FormUnit("kg", "kilos", "kg", "kg"), FormUnit("ml", "ml", "ml", "ml"),
        FormUnit("cl", "cl", "cl", "cl"), FormUnit("l", "litres", "litre", "litres"),
        FormUnit("cs", "cuillères à soupe", "cuillère à soupe", "cuillères à soupe"), FormUnit("cc", "cuillères à café", "cuillère à café", "cuillères à café"),
        FormUnit("verre", "verres", "verre", "verres"), FormUnit("pincee", "pincées", "pincée", "pincées"),
    )
    private val fine = setOf("g", "ml", "cl")
    /** Le h de haricot ne s'élide pas. */
    private val hardH = Regex("^(haricot|hareng|homard|houmous|hachis|hach|harissa|halloumi|halva|hollandaise|hot)")
    private val article = Regex("^(?:de la |de l['’]\\s?|du |des |de |d['’]\\s?)", RegexOption.IGNORE_CASE)
    private val otherUnit = Regex("^(?:g|gr|grammes?|kg|kilos?|ml|cl|dl|l|litres?|cuill\\S*|c\\.|cas|cac|verres?|pinc[ée]es?)(?:\\s|\\.|$)", RegexOption.IGNORE_CASE)
    private val spaces = Regex("\\s+")
    private val quantityLine = Regex("""^(\d+ \d/\d|\d+/\d+|\d+(?:[.,]\d+)?|[½¼¾⅓⅔])\s(.+)$""")
    private val timed = Regex("""^(.*\S) \((?:(\d+) h(?: (\d\d))?|(\d+) min)\)(\.?)$""")
    private val bullet = Regex("""^(?:[-•*·]\s*|\d+[.)]\s+)""")

    private fun upper(s: String) = s.replaceFirstChar { it.uppercase() }
    private fun lower(s: String) = if (s.length > 1 && s[0].isUpperCase() && (s[1].isLowerCase() || s[1] in " '’")) s.replaceFirstChar { it.lowercase() } else s
    private fun of(n: String): String {
        val w = Text.norm(n)
        return if (w.isNotEmpty() && (w[0] in "aeiou" || w[0] == 'h' && !hardH.containsMatchIn(w))) "d'$n" else "de $n"
    }

    /** « 200 », « g », « Farine » → « 200 g de farine ». Sans quantité : le nom seul, ou la phrase déjà complète. */
    fun ingredient(qty: String, unit: String, name: String): String {
        val raw = name.trim().replace(spaces, " ")
        if (raw.isEmpty()) return ""
        val bare = raw.replaceFirst(article, "").ifEmpty { raw }
        val q = qty.trim().replace(spaces, " ")
        val v = Quantities.parse(q) ?: 0.0
        if (v <= 0) return upper(bare)
        val u = units.firstOrNull { it.code == unit } ?: units[0]
        val n = lower(bare)
        return if (u.code.isEmpty()) "$q $n" else "$q ${if (v >= 2) u.many else u.one} ${of(n)}"
    }

    data class Ingredient(val qty: String, val unit: String, val name: String)

    /** L'inverse, pour modifier une ligne ; une ligne écrite autrement reste entière dans le nom. */
    fun readIngredient(line: String): Ingredient {
        val free = Ingredient("", "", line)
        val (q, rest) = quantityLine.find(line)?.destructured ?: return free
        var out: Ingredient? = null
        for (u in units.drop(1)) for (w in listOf(u.many, u.one))
            if (out == null && rest.startsWith("$w d")) out = Ingredient(q, u.code, rest.drop(w.length + 1).let { if (it.startsWith("de ")) it.drop(3) else it.removePrefix("d'") })
        if (out == null && !otherUnit.containsMatchIn(rest)) out = Ingredient(q, "", rest)
        return out?.takeIf { ingredient(it.qty, it.unit, it.name) == line } ?: free
    }

    /** Boutons − et + de la quantité : 10 g par 10 g puis 50, une cuillère à la fois. Vide en dessous du minimum. */
    fun bump(qty: String, unit: String, dir: Int): String {
        val v = Quantities.parse(qty.trim()) ?: 0.0
        val n = when {
            unit == "cl" -> v + 5 * dir
            unit in fine -> { val at = if (dir > 0) v else v - 1; v + (if (at < 50) 10 else if (at < 500) 50 else 100) * dir }
            dir > 0 -> if (v < 1) (if (v < 0.5 && v > 0) 0.5 else 1.0) else v + 1
            else -> if (v > 1) maxOf(v - 1, 0.5) else if (v > 0.5) 0.5 else 0.0
        }
        return if (n > 0) Quantities.format(n) else ""
    }

    /** Étape avec son minuteur (en minutes) : « Laisser cuire (10 min). » Rien à ajouter si la phrase le dit déjà. */
    fun step(text: String, minutes: Int): String {
        val t = text.trim().replace(spaces, " ")
        if (t.isEmpty() || minutes <= 0 || minutes * 60 in Quantities.durations(t)) return t
        val dot = t.length > 1 && t.endsWith('.') && t[t.length - 2] != '.'
        return "${if (dot) t.dropLast(1) else t} (${Quantities.formatDuration(minutes * 60)})${if (dot) "." else ""}"
    }

    /** L'inverse : la phrase, et le minuteur ajouté à la fin (0 s'il n'y en a pas). */
    fun readStep(line: String): Pair<String, Int> {
        val m = timed.find(line)?.groupValues ?: return line to 0
        val text = m[1] + m[5]
        val minutes = if (m[4].isNotEmpty()) m[4].toIntOrNull() ?: 0 else (m[2].toIntOrNull() ?: 0) * 60 + (m[3].toIntOrNull() ?: 0)
        return if (step(text, minutes) == line) text to minutes else line to 0
    }

    /** Boutons − et + du minuteur. */
    fun bumpMinutes(m: Int, dir: Int): Int {
        val at = if (dir > 0) m else m - 1
        return (m + (if (at < 10) 1 else if (at < 60) 5 else 15) * dir).coerceIn(1, 24 * 60)
    }

    /** Texte collé : une ligne par ingrédient ou par étape, sans les numéros ni les puces ; « # Pâte » reste un titre. */
    fun pasted(text: String): List<Step> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        .map { if (it.startsWith("#")) Step(it.trimStart('#', ' '), true) else Step(it.replaceFirst(bullet, "")) }.filter { it.text.isNotEmpty() }
}
