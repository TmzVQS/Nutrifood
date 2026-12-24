package app.nutrifood.data

/**
 * Un repas noté en une phrase (« 2 œufs, une tranche de pain et un café »), sans modèle ni Internet. Jumeau de web/js/phrase.js.
 * Rien n'est deviné : sans correspondance de tous les mots, l'aliment est à choisir ; sans quantité connue, elle est demandée.
 */
object MealPhrase {
    enum class State {
        /** Aliment et quantité connus. */ OK,
        /** Aliment reconnu, quantité à donner. */ QUANTITY,
        /** Aliment à choisir. */ UNKNOWN,
        /** Écrit comme non mangé (« pas de dessert »). */ NOT,
    }

    /** [text] : ce qui est écrit ; [portion] : « 1 tranche » quand le poids vient d'une portion courante. */
    data class Line(val text: String, val food: CiqualFood?, val grams: Double?, val portion: String?, val note: String?, val state: State)

    private class Piece(val grams: Double, val label: String)
    private class Eaten(val food: String, val piece: Piece?, val units: Map<String, Double>)

    private val small = setOf("de", "d", "du", "des", "la", "le", "l", "les", "a", "au", "aux", "en")
    private fun one(w: String) = if (w == "sans") w else Text.singular(w)
    /** Mots d'un aliment tel qu'on le dit ; « sans » compte (« coca sans sucre » n'est pas « coca sucré »). */
    private fun words(s: String) = Text.norm(s).split(' ').filter { it.isNotEmpty() && it !in small }.map(::one)
    private fun key(s: String) = words(s).joinToString(" ")

    private val pieceSize = Regex("""^([\d.]+) (.+)$""")
    private val eaten = LinkedHashMap<String, Eaten>().also { m ->
        PhraseWords.EATEN.trim().lines().forEach { l ->
            val (names, food, sizes) = l.split(" | ").let { Triple(it[0], it[1], it[2]) }
            val units = HashMap<String, Double>(); var piece: Piece? = null
            sizes.split(';').map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { i, x ->
                val p = pieceSize.find(x)
                if (p != null) { if (i == 0) piece = Piece(p.groupValues[1].toDouble(), p.groupValues[2]) }
                else x.split(' ').let { units[it[0]] = it[1].toDouble() }
            }
            names.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { m[key(it)] = Eaten(food, piece, units) }
        }
    }
    private val eatenWords = eaten.keys.flatMapTo(LinkedHashSet()) { it.split(' ') }
    /** Aliments Ciqual cités par la table (vérifiés par les tests). */
    val foodNames: Set<String> get() = eaten.values.mapTo(LinkedHashSet()) { it.food }

    private val units = Regex("""^(tasses?|mugs?|bols?|verres?|assiettes?|parts?|portions?|pots?|morceaux?|bouts?|tranches?|canettes?|bouteilles?|pintes?|coupes?|barquettes?|carres?|tablettes?|barres?|pailles?|sachets?|poignees?|grappes?|quarts?|boules?|cornets?|gourdes?|filets?|noix|noisettes?|plaquettes?|rondelles?|paves?|boites?|paquets?)\b""")
    /** Précisions qui ne changent pas l'aliment. */
    private val harmless = setOf("chaud", "chaude", "froid", "froide", "nature", "maison", "frai", "frais", "fraiche", "petit", "petite", "grand", "grande", "gro", "gros", "grosse", "bon", "bonne", "bio",
        "cuit", "cuite", "tiede", "mur", "mure", "moyen", "moyenne", "beau", "belle", "autre", "eau", "vapeur", "roti", "rotie", "grille", "grillee", "entier", "entiere")
    private val lead = Regex("""^(?:(?:alors|donc|bon|bonjour|ce|cet|cette|au|a|pour|le|la(?! moitie)|mon|matin|midi|soir|aujourd'hui|gouter|petit[ -]dejeuner|petit[ -]dej|dejeuner|diner|souper|repas|j'ai|j ai|je|on|a|ai|viens de|me suis|suis|mange|manger|pris|prendre|bu|boire|avale|grignote|aussi|encore|juste|seulement|puis|ensuite|enfin|environ|fait|c'etait|il y avait|avec|et)(?![a-z0-9'])[ :]*)+""")
    private val accents = mapOf("poignee" to "poignée", "carre" to "carré", "pave" to "pavé", "boite" to "boîte")
    private val notEatenLine = Regex("""^(?:pas |sans |aucune? |rien\b|ni |je n'ai pas |j'ai pas |on n'a pas |sauf )|\bn'ai (?:pas|rien)\b|\bj'ai (?:pas|rien)\b""")
    private val split = Regex(""" (?:et(?! demi| quart)|avec|puis|ainsi que|suivie? d[eu']s?|accompagnee?s? d[eu']s?|dans|plus|mais(?= (?:une? |des |du |de la |quand meme |aussi |juste |\d))) | (?:(?<=tartine )|(?<=tartines ))(?:de |d'|au |a la |a l'|a )(?!pain)|[;+\n&]|,(?!\d)|\.(?!\d)""")
    private val twoLetters = Regex("[a-z]{2}"); private val letter = Regex("[a-z]"); private val sign = Regex("[a-z0-9]")
    private val startsCounted = Regex("""^ *(?:j'ai |\d|[½¼¾]|(?:une?|deux|trois|quatre|cinq|six|demi|quelques) )""")
    private val endsCounted = Regex("""[a-z] ?[(:]? ?\d+(?:[.,]\d+)? ?(?:kg|g|gr|grammes?|l|cl|ml|dl)\)? *$|[a-z] ?x ?\d+ *$""")

    /** « 2 tranches », « 3 pommes de terre ». */
    private fun counted(n: Double, unit: String): String {
        val u = accents[unit] ?: unit
        return Quantities.format(n) + " " + if (n < 2) u else u.split(" de ").mapIndexed { i, x ->
            if (i > 0) x else x.split(' ').joinToString(" ") { y -> if (y.endsWith("s") || y.endsWith("x") || y.endsWith("z")) y else if (y.endsWith("eau")) y + "x" else y + "s" }
        }.joinToString(" de ")
    }

    /** Une phrase décrit-elle plusieurs aliments, ou une quantité ? (sinon : la recherche habituelle) */
    fun looksLikeMeal(text: String): Boolean {
        val t = " " + Weights.plain(text) + " "
        val parts = t.split(split).filter { twoLetters.containsMatchIn(it) }
        return parts.size > 1 || (parts.size == 1 && startsCounted.containsMatchIn(parts[0]) && Text.words(parts[0]).isNotEmpty() && t.trim().length > 4) || endsCounted.containsMatchIn(t)
    }

    private val quotes = Regex("""["«»“”]""")
    private val twice = Regex("""(\d+) ?x (?=\p{L})""")

    /** Découpe un repas en aliments, dans l'ordre où ils sont écrits. */
    fun parse(text: String, foods: CiqualIndex): List<Line> {
        val soft = twice.replace(Weights.soft(" " + quotes.replace(text, " ") + " "), "$1 ")
        val plain = Weights.plain(soft)
        // Mêmes positions dans le texte avec accents (affiché) et sans (lu)
        val same = soft.length == plain.length
        val out = ArrayList<Line>()
        var at = 0
        fun push(a: Int, b: Int) {
            val raw = plain.substring(a, b); val shown = (if (same) soft.substring(a, b) else raw).trim().replace("oeuf", "œuf")
            if (sign.containsMatchIn(raw)) out += lines(raw.trim(), shown, foods)
        }
        for (m in split.findAll(" $plain ")) { push(at, maxOf(at, m.range.first - 1)); at = m.range.last }
        push(minOf(at, plain.length), plain.length)
        return out
    }

    private val lastTwo = Regex("^(.*?)([a-z]+) ([a-z]+)$")
    /** Une ligne, ou deux quand deux aliments se suivent sans rien entre eux (« steak frites »). */
    private fun lines(raw: String, shown: String, foods: CiqualIndex): List<Line> {
        val l = line(raw, shown, foods) ?: return emptyList()
        val two = if (l.state == State.UNKNOWN) lastTwo.find(raw) else null
        if (two != null && key(two.groupValues[2]) in eaten && key(two.groupValues[3]) in eaten) {
            val at = raw.length - two.groupValues[3].length; val t = if (shown.length == raw.length) shown else raw
            val a = line(raw.substring(0, at - 1), t.substring(0, at - 1), foods); val b = line(raw.substring(at), t.substring(at), foods)
            if (a?.food != null && b?.food != null) return listOf(a, b)
        }
        return listOf(l)
    }

    private val times = Regex(""" ?x ?(\d+)$""")
    private val after = Regex("""^([a-z][^\d]*?) ?[(:]? ?(\d+(?:[.,]\d+)? ?(?:kg|g|gr|grammes?|l|cl|ml|dl))\)?$""")
    private val ofUnit = Regex("""^ ?(?:a (?:cafe|the|vin)(?= d))?(?: ?(?:de la |de l'|de |d'|des |du ))?""")
    /** « 200 g de », « 20 cl de », « 2 cuillères à soupe de » : une vraie mesure. */
    private val measured = Regex("""^(?:[~≈]? ?(?:environ )?)?(?:(?:\d+(?:[.,]\d+)?(?: ?/ ?\d+)?|[½¼¾⅓⅔]|une?|deux|trois|quatre|cinq|demi) ?)(?:petite?s? |grande?s? |grosse?s? |bonnes? )?(?:kg|kilos?|g|gr|grs|grammes?|mg|l|litres?|dl|cl|ml|centilitres?|millilitres?|cuill\w*|c\.? ?a ?[sc]|cas|cac|livres?|pincees?)\b""")

    private fun line(raw: String, written: String, foods: CiqualIndex): Line? {
        var shown = written
        if (notEatenLine.containsMatchIn(raw)) return Line(shown, null, null, null, "non compté", State.NOT)
        val head = lead.find(raw)
        var t = if (head != null) raw.substring(head.value.length) else raw
        if (!letter.containsMatchIn(t)) return if (sign.containsMatchIn(t) || head == null) Line(shown, null, null, null, "pas compris", State.UNKNOWN) else null
        times.find(t)?.let { t = it.groupValues[1] + " " + t.substring(0, it.range.first) }
        // « lait entier 250 ml », « riz : 150 g »
        after.find(t)?.let { t = it.groupValues[2] + " de " + it.groupValues[1] }
        if (t != raw && shown.endsWith(t)) shown = t
        else if (head != null && shown.length == raw.length) shown = shown.substring(head.value.length)

        // Quantité, puis ce qu'elle désigne
        val r = Weights.read(t); val count = quantity(t); val weighed = measured.containsMatchIn(t)
        var rest = count.rest; var unit: String? = null
        units.find(rest)?.let { u ->
            val name = ofUnit.replaceFirst(rest.substring(u.value.length), "").trim()
            if (name.isNotEmpty() && key(rest) !in eaten) { unit = Text.singular(u.groupValues[1]); rest = name }
        }
        // « 200 g de riz » : le nom vient de la lecture du poids ; « 2 œufs » : du mot qui suit le nombre
        var hit = match(if (r.counted && r.grams != null && unit == null && weighed) r.name else rest, foods)
        if (hit == null && unit != null) match(count.rest, foods)?.let { hit = it; unit = null }
        val h = hit ?: return Line(shown, null, null, null, "aliment à choisir", State.UNKNOWN)
        val read = r.grams?.let { if (r.volume) it * RecipeNutrition.density(h.food) else it }
        var grams: Double? = null; var portion: String? = null
        val u = unit
        if (weighed && read != null) grams = read
        else if (u != null) {
            val g = h.entry?.units?.get(u)
            if (g != null) { grams = count.n * count.size * g; portion = counted(count.n, u) }
            else if (read != null && !(u == "verre" && r.grams > 0 && !r.volume)) { grams = read; portion = counted(count.n, u) }
        } else if (count.given) {
            val p = h.entry?.piece
            if (p != null) { grams = count.n * count.size * p.grams; portion = counted(count.n, p.label) }
            else if (h.entry == null) onePiece(rest)?.let { grams = count.n * count.size * it; portion = counted(count.n, "pièce") }
        }
        val g = grams?.takeIf { it > 0 && it <= 3000 } ?: return Line(shown, h.food, null, null, h.note, State.QUANTITY)
        return Line(shown, h.food, if (g < 10) Math.round(g * 10) / 10.0 else Math.round(g).toDouble(), portion, h.note, State.OK)
    }

    private fun plainLine(text: String): String { val t = Weights.plain(Weights.soft(quotes.replace(text, " "))).trim(); return lead.find(t)?.let { t.substring(it.value.length) } ?: t }
    /** Le nom seul, sans quantité, pour chercher un aliment à la main (« une part de tarte au citron » → « tarte au citron »). */
    fun searchText(text: String): String {
        val t = plainLine(text)
        if (measured.containsMatchIn(t)) return Weights.read(t).name.trim()
        val rest = quantity(times.replace(t, "")).rest
        val u = units.find(rest) ?: return rest
        return ofUnit.replaceFirst(rest.substring(u.value.length), "").trim().ifEmpty { rest }
    }
    /** Le poids écrit dans la phrase (« 200 g »), pour l'aliment choisi à la main ; null si aucun. */
    fun writtenGrams(text: String, food: CiqualFood): Double? {
        val t = plainLine(text)
        if (!measured.containsMatchIn(t)) return null
        val r = Weights.read(t)
        return r.grams?.let { if (r.volume) it * RecipeNutrition.density(food) else it }?.takeIf { it > 0 && it <= 3000 }
    }

    private val qtyWords = mapOf("un demi" to 0.5, "une demi" to 0.5, "une demie" to 0.5, "demi" to 0.5, "demie" to 0.5, "la moitie" to 0.5, "une moitie" to 0.5, "moitie" to 0.5, "un quart" to 0.25,
        "trois quarts" to 0.75, "une dizaine" to 10.0, "une douzaine" to 12.0, "une vingtaine" to 20.0, "une" to 1.0, "un" to 1.0, "deux" to 2.0, "trois" to 3.0, "quatre" to 4.0, "cinq" to 5.0,
        "six" to 6.0, "sept" to 7.0, "huit" to 8.0, "neuf" to 9.0, "dix" to 10.0, "douze" to 12.0, "quinze" to 15.0, "vingt" to 20.0)
    private val qtyStart = Regex("""^(?:(\d+ ?[½¼¾⅓⅔]|\d+ \d/\d(?!\d)|\d+(?:[.,]\d+)?(?: ?/ ?\d+)?|[½¼¾⅓⅔])|(""" + qtyWords.keys.sortedByDescending { it.length }.joinToString("|") + """)(?![a-z]))[ -]?""")
    private val articles = Regex("""^(?:quelques |de la |de l'|d'une? |d'|de |des |du |la |le |les |l')+""")
    private val sized = Regex("""^(petite?s?|minis?|grande?s?|gros|grosses?|bons?|bonnes?|beaux?|belles?) (?!pois|suisse|dej|beurre|pain|four)""")
    private val half = Regex("""^([a-z' ]+?) et demie?\b""")

    /** Nombre de pièces ; [given] : un nombre est écrit ; [size] : petit ou grand. */
    private class Count(val n: Double, val given: Boolean, val size: Double, val rest: String)
    private fun quantity(t: String): Count {
        var n = 1.0; var given = false; var rest = t
        qtyStart.find(t)?.let { m ->
            val v = if (m.groupValues[1].isNotEmpty()) Quantities.parse(m.groupValues[1]) else qtyWords[m.groupValues[2]]
            if (v != null && v > 0) { n = v; given = true; rest = t.substring(m.value.length) }
        }
        // « la moitié d'une pizza », « un quart de la quiche »
        rest = articles.replaceFirst(rest, "")
        var size = 1.0
        sized.find(rest)?.let { m ->
            val s = m.groupValues[1]
            size = if (s.startsWith("petit") || s.startsWith("mini")) 0.7 else if (s.startsWith("grand") || s.startsWith("gros")) 1.35 else 1.0
            rest = rest.substring(m.value.length)
        }
        half.find(rest)?.let { m -> n += 0.5; rest = m.groupValues[1] + rest.substring(m.value.length) }
        return Count(n, given, size, rest.trim())
    }

    private val notPiece = Regex("""\b(jus|compote|farine|puree|poudre|huile|confiture|chip|sirop|nectar|soupe|salade|tarte|gateau|glace|sorbet|sauce)\b""")
    /** Poids d'une pièce quand le nom commence par elle (« 2 figues »), jamais un mot du milieu (« jus d'orange »). */
    private fun onePiece(name: String): Double? {
        val w = Text.words(name)
        if (notPiece.containsMatchIn(w.joinToString(" "))) return null
        for (k in intArrayOf(2, 1)) if (w.size >= k) {
            val r = Weights.read("1 " + w.take(k).joinToString(" "))
            if (r.grams != null && !r.volume && !units.containsMatchIn(w[0]) && (w.size == k || k == 1 && w.drop(1).all { it in harmless })) return r.grams
        }
        return null
    }

    private class Hit(val food: CiqualFood, val entry: Eaten?, val note: String?)
    private val notReady = Regex("""\b(infantile|nourrisson|bebe|1er age|2e age|croissance|poudre|a reconstituer|deshydrate\w*|seche?s?|sec|a cuire|surgele\w* crue?s?|moulue?|feuille)\b""")
    private val light = Regex("""\b(allegee?s?|reduite?s?|light)\b""")
    private val raw = Regex("""\b(crue?s?)\b""")
    private val cookedVeg = Regex("""\b(patates?|pommes? de terre|haricots?|lentilles?|pois|feves?|manioc|igname|aubergines?|poireaux?|courges?|potirons?|navets?|taro)\b""")
    /** Cru, alors que ça se mange cuit : tout sauf les fruits et les légumes de salade. */
    private fun rawButCooked(f: CiqualFood) = Text.norm(f.name).let { n -> raw.containsMatchIn(n) && (!f.group.startsWith("fruits") || cookedVeg.containsMatchIn(n)) }

    /** Aliment dont le nom contient tous les mots, et commence par le premier ; cuit et prêt à manger de préférence. null : rien de sûr. */
    private fun match(name: String, foods: CiqualIndex): Hit? {
        val w = words(name).filter { it != "environ" }
        // « pâtes » et « pâte » ont le même singulier : des pâtes ne sont jamais une pâte à tarte
        val pasta = pastaWord.containsMatchIn(name)
        if (w.isEmpty()) return null
        eaten[w.joinToString(" ")]?.let { e -> return foods.named(e.food)?.let { Hit(it, e, null) } }
        val cut = w.indexOf("sans")
        if (cut > 0) {
            // « yaourt sans sucre » : seulement si l'aliment le dit ; sinon l'aliment simple, et la précision est signalée
            val q = w.drop(cut + 1).joinToString(" ")
            val all = byWords(w.filter { it != "sans" }, foods).filter { f -> "sans precision sur la teneur" !in Text.norm(f.name) && "sans $q" in Text.norm(f.name).split(' ').joinToString(" ", transform = ::one) }
            if (all.isNotEmpty()) return pick(all, w)
            return match(w.take(cut).joinToString(" "), foods)?.let { Hit(it.food, it.entry, "« sans $q » n'est pas pris en compte") }
        }
        val all = byWords(w, foods).filter { !pasta || pastaWord.containsMatchIn(Text.norm(it.name)) }
        if (all.isNotEmpty()) pick(all, w)?.let { return it }
        val plain = w.filter { it !in harmless }
        if (plain.isNotEmpty() && plain.size < w.size) return match(plain.joinToString(" "), foods)
        val fixed = w.map { if (it in eatenWords || foods.knows(it)) it else near(it, foods) ?: return null }
        return if (fixed == w) null else match(fixed.joinToString(" "), foods)?.let { Hit(it.food, it.entry, "lu « ${fixed.joinToString(" ")} »") }
    }

    private val pastaWord = Regex("^pates\\b")
    private fun byWords(w: List<String>, foods: CiqualIndex) = if (w.isEmpty()) emptyList() else foods.foods.filter { f ->
        f.words.isNotEmpty() && f.group != "aliments infantiles" && Ciqual.wordMatches(f.words[0], w[0]) && w.all { x -> f.words.any { Ciqual.wordMatches(it, x) } }
    }

    private fun best(all: List<CiqualFood>, w: List<String>): CiqualFood {
        val lighter = w.any { light.containsMatchIn(it) || it == "sans" }
        val dry = w.any { notReady.containsMatchIn(it) }; val saidRaw = w.any { raw.containsMatchIn(it) }
        return all.minWith(compareBy({ if (!dry && notReady.containsMatchIn(Text.norm(it.name))) 1 else 0 }, { if (!saidRaw && rawButCooked(it)) 1 else 0 }, { if (!lighter && light.containsMatchIn(Text.norm(it.name))) 1 else 0 },
            { f -> f.words.count { it !in w } - (if ("aliment moyen" in f.name) 3 else 0) }, { it.name.length }, { it.code }))
    }

    /** Le meilleur, sauf s'il est cru, sec ou à cuire alors qu'on ne l'a pas dit (« pâtes au beurre » n'est pas une pâte brisée crue). */
    private fun pick(all: List<CiqualFood>, w: List<String>): Hit? {
        val f = best(all, w)
        if (w.none { raw.containsMatchIn(it) || notReady.containsMatchIn(it) } && (notReady.containsMatchIn(Text.norm(f.name)) || rawButCooked(f))) return null
        return Hit(f, null, null)
    }

    private fun near(x: String, foods: CiqualIndex): String? {
        if (x.length < 5) return null
        val max = if (x.length >= 8) 2 else 1
        var win: String? = null; var score = 99
        for (y in eatenWords.asSequence() + foods.words.asSequence()) {
            if (y.length < 4 || y[0] != x[0] || kotlin.math.abs(y.length - x.length) > max) continue
            val d = Lexicon.distance(x, y, max)
            if (d < score && d <= max) { score = d; win = y }
        }
        return win
    }
}
