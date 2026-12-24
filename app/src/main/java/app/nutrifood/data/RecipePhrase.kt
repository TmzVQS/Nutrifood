package app.nutrifood.data

import java.util.Locale

/** Ce qu'une phrase demande. [id] sert à retirer la puce ; IGNORED et UNKNOWN sont montrés mais ne trient rien. */
data class Criterion(val type: String, val key: String, val label: String, val parts: List<Part> = emptyList()) {
    val id: String get() = "$type:$key"
    val applied: Boolean get() = type != "IGNORED" && type != "UNKNOWN"
    /** Un ingrédient ou un mot voulu : mot exact, début de mot (en cours de frappe) ou famille (« fromage »). */
    data class Part(val word: String? = null, val group: String? = null, val prefix: String? = null) { val query by lazy { RecipeSearch.Query(word.orEmpty()) } }
    val query by lazy { RecipeSearch.Query(key) }
}

/** Mots connus des recettes : ingrédients (du plus courant au plus rare) et noms de plats. Calculé une fois. */
class Lexicon(recipes: List<Recipe>, vocabulary: List<String> = RecipeSearch.vocabulary(recipes)) {
    internal val phrases = LinkedHashMap<String, String>()
    internal val words = LinkedHashMap<String, Int>()
    private val shown = HashMap<String, String>()
    internal val origins = HashMap<String, String>()
    private val fixes = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<String>>()

    init {
        fun word(w: String) { if (w !in words) words[w] = words.size }
        for (v in vocabulary) {
            val w = Text.words(v)
            if (w.isEmpty() || w.size > 4) continue
            phrases.putIfAbsent(w.joinToString(" "), v)
            w.forEach(::word)
        }
        for (r in recipes) for (t in listOfNotNull(r.title, r.altTitle)) for (x in t.lowercase(Locale.FRENCH).split(SEPARATORS)) {
            val w = Text.words(x)
            if (w.size != 1 || w[0].length < 2) continue
            shown.putIfAbsent(w[0], x); word(w[0])
        }
        RecipePhrase.items.keys.forEach { k -> k.split(' ').forEach(::word) }
        for (r in recipes) for (o in r.origins) origins.putIfAbsent(Text.singular(Text.norm(o)), o)
    }

    fun label(w: List<String>): String = phrases[w.joinToString(" ")] ?: w.joinToString(" ") { phrases[it] ?: shown[it] ?: it }
    /** « petit_dejeuner » → « petit déjeuner ». */
    fun accented(raw: String) = raw.split('_').joinToString(" ") { shown[it] ?: it }
    fun startsWith(p: String) = words.keys.any { it.startsWith(p) }

    /** Le mot connu le plus proche d'un mot mal écrit (une lettre d'écart, deux pour un mot long), ou null. */
    fun fix(word: String): String? {
        if (word.length < 4 || word.any { it.isDigit() }) return null
        return fixes.getOrPut(word) {
            val max = if (word.length >= 8) 2 else 1
            var best: String? = null; var score = Long.MAX_VALUE
            fun look(w: String, rank: Int) {
                if (w.length < 4 || w[0] != word[0] || kotlin.math.abs(w.length - word.length) > max) return
                val d = distance(word, w, max)
                if (d > max) return
                val s = d * 1_000_000L + rank
                if (s < score) { score = s; best = w }
            }
            RecipePhrase.fixes.forEachIndexed { i, w -> look(w, i) }
            RecipePhrase.items.keys.forEach { if (' ' !in it) look(it, 500) }
            var i = 1000
            for (w in words.keys) look(w, i++)
            java.util.Optional.ofNullable(best)
        }.orElse(null)
    }

    companion object {
        private val SEPARATORS = Regex("""[^\p{L}\d]+""")

        /** Lettres à changer pour passer d'un mot à l'autre (deux lettres inversées comptent pour une) ; au-delà de [max] : max + 1. */
        fun distance(a: String, b: String, max: Int): Int {
            var p2 = IntArray(0); var p1 = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val row = IntArray(b.length + 1); row[0] = i
                var low = i
                for (j in 1..b.length) {
                    var v = minOf(p1[j] + 1, row[j - 1] + 1, p1[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, p2[j - 2] + 1)
                    row[j] = v; if (v < low) low = v
                }
                if (low > max) return max + 1
                p2 = p1; p1 = row
            }
            return p1[b.length]
        }
    }
}

/** Ce que les étapes d'une recette disent (ou pas) : 1 = oui, 0 = pas précisé, -1 = non. */
class RecipeTraits(private val recipe: Recipe, val title: String, val heat: Boolean, val oven: Int, val hot: Int, val cold: Int,
                   /** Durée donnée par la recette ; sinon [cited] : durées citées dans les étapes, si [any]. */
                   val known: Int?, val cited: Int, val any: Boolean, val estimate: Int, found: Set<String>? = null) {
    val text: String by lazy { textOf(recipe) }
    val words: List<String> by lazy { Text.words(text) }
    /** Allergènes cités dans les étapes, sans les mots trompeurs : la pâte, le moule à gâteau, la coque et la coquille. */
    val allergens: Set<String> by lazy { found ?: DietWords.find(words.filter { it !in NOISE }.joinToString(" ")) }

    /** Ligne de assets/etapes.dat. */
    fun encode(): String = listOf(mark(recipe), if (heat) 1 else 0, oven, hot, cold, cited, if (any) 1 else 0, estimate, allergens.sorted().joinToString("+")).joinToString(",")

    companion object {
        /**
         * Étapes des recettes incluses déjà lues sur le Mac (assets/etapes.dat, une ligne « id,… ») : les relire toutes prend plusieurs secondes sur un téléphone.
         * Une recette modifiée (correction, recette à soi) n'a plus la même marque : elle est relue sur place.
         */
        @Volatile private var ready: Map<String, String> = emptyMap()
        fun load(text: String) { ready = text.lines().filter { it.isNotEmpty() }.associate { it.substringBefore(',') to it.substringAfter(',') } }
        private fun mark(r: Recipe) = (r.title + "|" + r.altTitle + "|" + r.kinds + "|" + r.minutes + "|" + r.steps.joinToString("|") { it.text + it.header }).hashCode()
        private fun textOf(r: Recipe) = r.steps.filter { !it.header }.joinToString(" ") { Text.norm(it.text) }
        fun of(ix: RecipeSearch.Indexed): RecipeTraits {
            val c = ready[ix.recipe.id]?.split(',') ?: return read(ix)
            if (c.size != 9 || c[0] != mark(ix.recipe).toString()) return read(ix)
            return RecipeTraits(ix.recipe, ix.titleNorm + " " + ix.altNorm, c[1] == "1", c[2].toInt(), c[3].toInt(), c[4].toInt(), ix.recipe.minutes, c[5].toInt(), c[6] == "1", c[7].toInt(),
                if (c[8].isEmpty()) emptySet() else c[8].split('+').toSet())
        }

        private val NOISE = setOf("pate", "moule", "coque", "coquille")
        private val HEAT = Regex("""\b(cui(?:re|t|te|ts|tes|sez|sson|sent)|bouill\w*|ebullition|mijot\w*|fri(?:re|t|te|ts|tes)|four|enfourn\w*|poel\w*|chauff\w*|rechauff\w*|prechauff\w*|grill\w*|roti\w*|dorer|revenir|sauter|saisir|braise\w*|vapeur|fondre|fondu\w*|feu|brul\w*|toast\w*|torrefi\w*|fremir|fremiss\w*|micro ondes?|casserole)\b""")
        private val BAKE = Regex("""\b(four|fours|enfourn\w*|prechauff\w*|thermostat|th ?\d)\b""")
        private val NOT_BAKE = Regex("""\b(petits? fours?|fours? (?:a )?micro ?ondes?|sans four)\b""")
        private val DEGREES = Regex("""\b(?:1[3-9]0|2[0-5]0|3[0-9]0|4[0-5]0) ?(?:c|f|degre|degres)\b""")
        private val FRYING = Regex("""\b(fri(?:re|ture|teuse|ts?|tes?)|huile|sirop|caramel|thermometre)\b""")
        private val BAKED_TITLE = Regex("""\b(gateaux?|tartes?|tartelettes?|biscuits?|cookies?|pains?|brioches?|pizzas?|quiches?|cakes?|muffins?|gratins?|clafoutis|souffles?|sables?|macarons?|meringues?|madeleines?|focaccias?|torta|crostata|lasagnes?|rotis?|cheesecakes?)\b""")
        private val HOT_SERVE = Regex("""\b(serv\w* (?:\w+ ){0,4}?(?:bien |tres |tout )?(?:chaude?s?|brulante?s?|aussitot|immediatement|tout de suite|fumante?s?|tiedes?)|(?:chaude?s?|aussitot|immediatement) (?:\w+ ){0,2}?serv\w*|deguste\w* (?:\w+ ){0,3}?chaude?s?)\b""")
        private val COLD_SERVE = Regex("""\b(serv\w* (?:\w+ ){0,5}?(?:bien |tres )?(?:froide?s?|frais|fraiches?|glacee?s?|frappee?s?|temperature ambiante)|(?:froide?s?|glacee?s?|refroidi\w*) (?:\w+ ){0,3}?serv\w*|sorbetiere|glacons?|refroidir avant de servir)\b""")
        private val CHILL = Regex("""\b(refrigerat\w*|refriger\w*|frigo|congelateur|congel\w*|refroidir completement)\b""")
        private val COLD_TITLE = Regex("""\b(glaces?|sorbets?|gaspachos?|gazpachos?|froide?s?|carpaccio|tartares?|ceviche|cebiche|granitas?|smoothies?|milk ?shakes?|frappes?|semifreddo|glacee?s?|parfaits?|tiramisus?|cheesecakes?)\b""")
        private val LONG_WAIT = Regex("""\b(toute la nuit|une nuit|la nuit|la veille|le lendemain|plusieurs heures|quelques heures|plusieurs jours|\d+ jours?|une semaine|\d+ semaines?|un mois|\d+ mois)\b""")
        private val HOURS = mapOf("une heure" to 60, "une demi heure" to 30, "demi heure" to 30, "deux heures" to 120, "trois heures" to 180, "quatre heures" to 240, "un quart d heure" to 15)
        private val HOUR_WORDS = Regex("""\b(une demi heure|demi heure|une heure|deux heures|trois heures|quatre heures|un quart d heure)\b""")
        private val KEEPS = Regex("""\b(conserv\w*|se gard\w*|garde\w* jusqu)\b""")
        private val OVEN_TITLE = Regex("""\bau four\b""")
        private val GRILL = Regex("""\bcuire au (?:gril|grill)\b""")

        /** Lit les étapes d'une recette. */
        fun read(ix: RecipeSearch.Indexed): RecipeTraits {
            val r = ix.recipe; val title = ix.titleNorm + " " + ix.altNorm
            val steps = r.steps.filter { !it.header }
            val norms = steps.map { Text.norm(it.text) }
            val text = norms.joinToString(" ")
            val clean = NOT_BAKE.replace(text, " ")
            val heat = HEAT.containsMatchIn(text)
            // Four : cité ; sinon « peut-être » dès qu'une température ou un gâteau cuit laisse un doute
            val oven = if (BAKE.containsMatchIn(clean) || OVEN_TITLE.containsMatchIn(title)) 1
                else if (heat && ((DEGREES.containsMatchIn(clean) && !FRYING.containsMatchIn(clean)) || BAKED_TITLE.containsMatchIn(title) || GRILL.containsMatchIn(clean) || "Pain" in r.kinds)) 0 else -1
            val hotServe = HOT_SERVE.containsMatchIn(text); val iced = COLD_TITLE.containsMatchIn(title)
            val coldServe = COLD_SERVE.containsMatchIn(text); val chilled = CHILL.containsMatchIn(norms.takeLast(2).joinToString(" "))
            val dish = r.kinds.any { it == "Plat" || it == "Soupe" || it == "Accompagnement" }
            val hot = if (hotServe) 1 else if (!heat || iced || coldServe) -1 else if (dish) (if (chilled) 0 else 1) else if (chilled) -1 else 0
            val cold = if (iced) 1 else if (hotServe) -1 else if (coldServe || !heat) 1 else if (dish) (if (chilled) 0 else -1) else if (chilled) 1 else 0
            // Durée : celle de la recette, sinon les durées citées (repos compris)
            var cited = 0; var any = false
            steps.forEachIndexed { i, s ->
                if (KEEPS.containsMatchIn(norms[i])) return@forEachIndexed
                var sec = Quantities.durations(s.text).maxOrNull() ?: 0
                for (m in HOUR_WORDS.findAll(norms[i])) sec = maxOf(sec, HOURS.getValue(m.groupValues[1]) * 60)
                if (LONG_WAIT.containsMatchIn(norms[i])) sec = maxOf(sec, 8 * 3600)
                if (sec > 0) { any = true; cited += sec }
            }
            cited /= 60
            return RecipeTraits(r, title, heat, oven, hot, cold, r.minutes, cited, any, cited + 3 * steps.size + 5)
        }
    }
}

/**
 * Recherche de recettes par phrase (« un truc chaud et rapide sans four »), sans modèle ni Internet : des règles et la table [PhraseWords].
 * Jumeau de web/js/phrase.js, comparé sur les vraies recettes par PhraseParityTest et web/tools/verif-site.mjs.
 */
object RecipePhrase {
    private class Row(val tag: String, val key: String, val body: String)
    private val rows = PhraseWords.SOURCE.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }.map { l ->
        val i = l.indexOf(" | "); val head = l.substring(0, i).trim()
        Row(head.substringBefore(' '), head.substringAfter(' ', "").trim(), l.substring(i + 3).trim())
    }
    private fun of(tag: String) = rows.filter { it.tag == tag }
    private fun list(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    private fun edge(src: String) = Regex("(?<![a-z0-9_])(?:$src)(?![a-z0-9_])")

    private val protect = of("PROTEGE").flatMap { list(it.body) }.sortedWith(compareBy({ -it.length }, { it })).map { edge(it) to it.replace(' ', '_') }
    private class Rule(val key: String, val re: Regex)
    private val rules = of("REGLE").map { Rule(it.key, edge(it.body)) }
    private val headRules = rules.indexOfFirst { it.key != "IGNORE" }
    private val negations = of("NEGATION").map { edge(it.body) }
    private val positives = of("AVEC").map { edge(it.body) }
    private val not = edge("pas")
    private val void = of("VIDE").flatMap { list(it.body) }.toSet()
    private val noEffect = of("SANSEFFET").flatMap { list(it.body) }.map { Text.singular(it) }.toSet()
    /** Mots qui précisent l'aliment refusé (« sans lait entier ») sans rien demander d'autre. */
    private val qualifiers = of("QUALIFIE").flatMap { list(it.body) }.map { Text.singular(it) }.toSet()
    internal val fixes = of("CORRIGE").flatMap { list(it.body) }

    internal class Item(val type: String, val key: String, val abstract: Boolean = false)
    private class Group(val label: String, val queries: List<RecipeSearch.Query>, val raw: Regex?)
    private class Tool(val label: String, val re: Regex?)
    private val groups = HashMap<String, Group>()
    private val tools = HashMap<String, Tool>()
    /** Ce qu'un mot peut désigner : allergène, famille d'aliments, ustensile, genre de recette. */
    internal val items: Map<String, List<Item>> = LinkedHashMap<String, MutableList<Item>>().also { m ->
        fun add(p: String, item: Item) { m.getOrPut(Text.words(p.replace('_', ' ')).joinToString(" ")) { ArrayList() } += item }
        for (r in of("ALLERGENE")) for (p in list(r.body)) add(p.replace("*", ""), Item("ALLERGY", r.key, p.endsWith("*")))
        for (r in of("GROUPE")) {
            val c = r.body.split("|", limit = 4).map { it.trim() }
            groups[r.key] = Group(c[0], list(c[2]).map { RecipeSearch.Query(it) }, c.getOrNull(3)?.takeIf { it.isNotEmpty() }?.let { Regex(it) })
            for (p in list(c[1])) add(p, Item("GROUP", r.key))
        }
        for (r in of("OUTIL")) {
            val c = r.body.split("|", limit = 3).map { it.trim() }
            tools[r.key] = Tool(c[0], c[2].takeIf { it.isNotEmpty() }?.let { Regex("\\b(?:$it)\\b") })
            for (p in list(c[1])) add(p, Item("TOOL", r.key))
        }
        for (r in of("GENRE")) for (p in list(r.body)) add(p, Item("KIND", r.key))
    }
    private val itemMax = items.keys.maxOf { it.split(' ').size }
    private val cuisines = of("CUISINE").flatMap { r -> list(r.body).map { Text.singular(Text.norm(it)) to r.key } }.toMap()

    private val cuisineNames = cuisines.entries.groupBy({ it.value }, { it.key }).mapValues { (k, v) -> v.toSet() + Text.singular(Text.norm(k)) }
    private fun cuisineWords(k: String) = cuisineNames[k] ?: setOf(Text.singular(Text.norm(k)))

    private val small = setOf("de", "d", "du", "des", "la", "le", "l", "les", "a", "au", "aux", "en")
    private val barriers = setOf(",", ";", "~", "et", "ou", "ni", "sans", "avec", "mais", "pour", "puis")
    private fun partitive(pre: List<String>) = "du" in pre || "des" in pre || "au" in pre || "aux" in pre || ("de" in pre && "la" in pre)

    private val numbers = mapOf("une" to 1, "un" to 1, "deux" to 2, "trois" to 3, "quatre" to 4, "cinq" to 5, "six" to 6, "huit" to 8, "dix" to 10, "quinze" to 15, "vingt" to 20,
        "trente" to 30, "quarante" to 40, "quarante cinq" to 45, "cinquante" to 50)
    private val nw = "quarante cinq|" + numbers.keys.filter { it != "quarante cinq" }.joinToString("|")
    private val time = edge("""(?:(?:en|sous|max|maximum|moins|pas plus|pret|prete|de|d|dans|les) )*(?:(\d{1,4}) ?(?:h|heures?)(?: ?(\d{1,2}))?( et demie)?|(\d{1,4}) ?(?:minutes?|min|mn)|($nw) (heures?|minutes?)( et demie)?|(une? demie? heure|demie? heure)|(un quart d heure|quart d heure)|(trois quarts? d heure))(?: (?:minutes?|min|mn|max|maximum|chrono|top|au plus|au maximum|de preparation|de cuisson|en tout))*""")
    private val decimal = Regex("""(\d)[.,](\d)""")
    private val punctuation = Regex("""[,;+.!?\n:()]""")

    /**
     * Mots d'allergie ou d'interdit : dans une telle phrase, un allergène cité est à éviter, quelle que soit la tournure (« œufs interdits »,
     * « allergique aux noix et aux œufs »), sauf après « avec ». Se tromper dans ce sens cache une recette ; dans l'autre, c'est dangereux.
     */
    private val alarmWords = Regex("""\b(?:all?ergi\w*|intoll?eran\w*|anaphyla\w*|[co]{1,2}eliaques?|aplv|interdit\w*|interdiction|eviction|exempte?s?|depourvue?s?|denuee?s?|privee?s?|malades?|dangereu\w*|free)\b""")
    /** … et si rien n'a pu être exclu, il faut le dire. */
    private val illWords = Regex("""\b(?:all?ergi\w*|intoll?eran\w*|anaphyla\w*|interdit\w*|free)\b""")
    private val glued = Regex("""(?<![a-z])sans(?=(?:gluten|lactose|lait|oeufs?|arachides?|noix)(?![a-z]))""")

    /** Minuscules sans accents ; la ponctuation qui sépare devient « , ». */
    private fun flat(s: String) = " " + decimal.replace(s, "$1 $2").split(punctuation).map { Text.norm(it) }.filter { it.isNotEmpty() }.joinToString(" , ") + " "

    private val labels = mapOf("FAST" to "Rapide (30 min au plus)", "HOT" to "Chaud", "COLD" to "Froid", "NOCOOK" to "Sans cuisson", "VEGETARIAN" to "Végétarien", "VEGAN" to "Végétalien",
        "PROTEIN" to "Protéiné (20 g par part)", "SIMPLE" to "Simple (8 ingrédients au plus)", "SWEET" to "Sucré", "SALTY" to "Salé")

    /** Ce que la phrase demande, dans l'ordre où c'est compris. Les fautes de frappe sont corrigées si un mot connu est tout proche. */
    fun parse(text: String, lex: Lexicon): List<Criterion> {
        val typing = text.lastOrNull()?.isLetterOrDigit() == true
        val (first, fixes) = read(flat(text), lex, typing)
        if (fixes.isEmpty()) return first
        var s = flat(text)
        for ((bad, good) in fixes) s = s.replace(" $bad ", " $good ")
        return read(s, lex, typing).first
    }

    private class Entry(val bar: String?, val raw: String, val w: String, val words: List<String>, val pre: List<String>, val last: Boolean)

    private fun String.cap() = replaceFirstChar { it.titlecase(Locale.FRENCH) }

    private fun read(input: String, lex: Lexicon, typing: Boolean): Pair<List<Criterion>, List<Pair<String, String>>> {
        var s = glued.replace(input, "sans ")
        val alarm = alarmWords.containsMatchIn(s); val ill = illWords.containsMatchIn(s)
        val out = ArrayList<Criterion>(); val fixes = ArrayList<Pair<String, String>>()
        fun add(type: String, key: String, label: String, parts: List<Criterion.Part> = emptyList()) { val c = Criterion(type, key, label, parts); if (out.none { it.id == c.id }) out += c }
        fun ignored(t: String) { val v = t.replace('_', ' ').trim(); if (v.isNotEmpty()) add("IGNORED", v, "« $v »") }
        for ((re, w) in protect) s = re.replace(s, w)
        for (re in positives) s = re.replace(s, "avec")
        // Ce qu'on ne sait pas appliquer, avant tout le reste (« plus de 30 min » n'est pas « 30 min »)
        for (r in rules.subList(0, headRules)) s = r.re.replace(s) { m -> ignored(m.value); " ; " }
        // « 1 h 30 », « 20 min », « une demi-heure »
        s = time.replace(s) { m ->
            val g = m.groupValues
            val v = when {
                g[1].isNotEmpty() -> g[1].toInt() * 60 + (g[2].toIntOrNull() ?: 0) + (if (g[3].isNotEmpty()) 30 else 0)
                g[4].isNotEmpty() -> g[4].toInt()
                g[5].isNotEmpty() -> { val hour = g[6].startsWith("h"); numbers.getValue(g[5]) * (if (hour) 60 else 1) + (if (g[7].isNotEmpty() && hour) 30 else 0) }
                g[8].isNotEmpty() -> 30
                g[9].isNotEmpty() -> 15
                else -> 45
            }
            if (v <= 0) return@replace m.value
            add("TIME", "$v", (if (v < 60) "$v min" else "${v / 60} h" + (if (v % 60 > 0) " " + (v % 60).toString().padStart(2, '0') else "")) + " au plus")
            " ; "
        }
        for (r in rules.subList(headRules, rules.size)) s = r.re.replace(s) { m ->
            val a = m.groupValues.getOrNull(1).orEmpty()
            when (r.key) {
                "IGNORE" -> ignored(m.value)
                "KCAL" -> a.toInt().let { if (it >= 50) add("KCAL", "$it", "$a kcal au plus par part") else ignored(m.value) }
                "MAXING" -> (numbers[a] ?: a.toInt()).let { add("MAXING", "$it", "$it ingrédients au plus") }
                "FAST" -> add("TIME", "30", labels.getValue("FAST"))
                "LIGHT" -> add("LIGHT", "", "Léger")
                else -> add(r.key, "", labels.getValue(r.key))
            }
            val neg = m.value.startsWith("sans ") || m.value.startsWith("ni ") || m.value.startsWith("pas de ")
            if (neg && (r.key == "VEGETARIAN" || r.key == "VEGAN")) " ~ " else " ; "
        }
        for (re in negations) s = re.replace(s, " sans ")
        s = not.replace(s, " sans ")

        // Mots qui comptent, avec les petits mots qui les précèdent, et ce qui sépare
        val tokens = s.split(' ').filter { it.isNotEmpty() }; val e = ArrayList<Entry>()
        var pre = ArrayList<String>()
        tokens.forEachIndexed { n, t ->
            if (t in barriers) { e += Entry(t, t, t, emptyList(), pre, false); pre = ArrayList() }
            else if (t in small) pre += t
            else { e += Entry(null, t, Text.singular(t), Text.words(t.replace('_', ' ')), pre, n == tokens.size - 1); pre = ArrayList() }
        }
        fun wordsAt(i: Int, n: Int): List<String>? { val w = ArrayList<String>(); for (k in 0 until n) { val x = e.getOrNull(i + k); if (x == null || x.bar != null || x.words.isEmpty()) return null; w += x.words }; return w }

        var neg = false; var fresh = false; var conn: String? = null; var lastType: String? = null; var afterWith = false; var lastWant = -1
        var i = 0
        while (i < e.size) {
            val x = e[i]
            if (x.bar != null) {
                when (x.bar) {
                    "sans", "ni" -> { neg = true; fresh = true; conn = null; lastWant = -1 }
                    "~" -> { neg = true; fresh = false; lastType = "ALLERGY"; conn = null }
                    ",", "et", "ou" -> if (conn == null || conn == ",") conn = x.bar
                    else -> { neg = false; fresh = false; conn = null; if (x.bar == ";") lastWant = -1 }
                }
                afterWith = x.bar == "avec" || (afterWith && (x.bar == "," || x.bar == "et" || x.bar == "ou"))
                i++; continue
            }
            // Le plus long nom reconnu à partir d'ici
            var size = 0; var its: List<Item>? = null; var phrase: List<String> = emptyList()
            for (n in minOf(4, e.size - i) downTo 1) {
                val w = wordsAt(i, n) ?: continue
                val k = w.joinToString(" ")
                val it = if (w.size <= itemMax && x.raw != "pate") items[k] else null   // « une pâte » n'est pas « des pâtes »
                if (it != null || (k in lex.phrases && !(n == 1 && x.raw in void))) { size = n; its = it; phrase = w; break }
            }
            val allergy = its?.firstOrNull { it.type == "ALLERGY" }
            val origin = if (size <= 1 && its == null) cuisines[x.w] ?: lex.origins[x.w] else null
            if (size == 0 && origin == null && (x.raw in void || x.w in void)) {
                // « sans oignon, un plat chaud » : une autre demande commence
                if (neg && !fresh) neg = false
                afterWith = false; i++; continue
            }
            // Encore dans le « sans … » ?
            if (neg && !fresh) {
                val kind = if (allergy != null) "ALLERGY" else its?.get(0)?.type
                if (kind == "KIND") neg = false
                else if (conn == null) {
                    if (allergy == null && its == null && x.pre.isEmpty() && x.w in qualifiers) { i++; continue }
                    neg = allergy?.abstract == true
                }
                // « allergique aux fraises et aux kiwis » : la liste continue
                else if (ill && ("au" in x.pre || "aux" in x.pre || "a" in x.pre) && its?.any { it.type == "KIND" } != true) neg = true
                else if (partitive(x.pre)) neg = false
                else if (lastType == "TOOL") neg = kind == "TOOL"
                else if (conn == ",") neg = kind == "ALLERGY" || lastType != "ALLERGY"
            }
            // Mot d'allergie quelque part, ou gluten et lactose tout court : jamais une envie
            if (!neg && !afterWith && (allergy?.abstract == true || (alarm && (allergy != null || hiddenAllergy(phrase) != null)))) neg = true
            // « sans lait d'amande », « sans pâte de fruits » : ce qui suit « de » précise ce qu'on refuse
            if (neg) {
                var end = i + maxOf(size, 1)
                while (end < e.size && e[end].bar == null && e[end].words.isNotEmpty() && (e[end].pre == listOf("d") || e[end].pre == listOf("de"))) end++
                if (end > i + maxOf(size, 1)) {
                    val w = e.subList(i, end).flatMap { it.words }; val said = e.subList(i, end).joinToString(" ") { (it.pre.takeIf { p -> it !== x && p.isNotEmpty() }?.joinToString(" ", postfix = " ") ?: "") + it.raw.replace('_', ' ') }
                    val found = hiddenAllergy(w)
                    if (found != null) { for (a in found.split("+")) add("ALLERGY", a, "Sans " + allergenName(a)); lastType = "ALLERGY" }
                    else if (w.all { it in lex.words }) { add("EXCLUDE", w.joinToString(" "), "Sans $said"); lastType = "OTHER" }
                    else { add("UNKNOWN", "sans $said", "« sans $said »"); lastType = "OTHER" }
                    i = end; fresh = false; conn = null; lastWant = -1; continue
                }
            }
            if (size == 0) {
                if (x.raw.all { it.isDigit() }) { add("UNKNOWN", x.raw, "« ${x.raw} »"); i++; fresh = false; conn = null; lastWant = -1; continue }
                if (origin != null && !neg) { add("CUISINE", origin, "Cuisine $origin"); i++; conn = null; lastWant = -1; continue }
                if (neg && x.w in noEffect) { ignored("sans " + x.raw); i++; fresh = false; lastType = "OTHER"; conn = null; continue }
                if ('_' !in x.raw && x.w !in lex.words) {
                    val more = typing && x.last && x.raw.length >= 3 && lex.startsWith(x.raw)
                    val good = if (more) null else lex.fix(x.w)
                    if (good != null) { fixes += x.raw to good; i++; fresh = false; continue }
                    if (more && !neg) add("WANT", x.raw + "…", x.raw.cap() + "…", listOf(Criterion.Part(prefix = x.raw)))
                    else if (!(typing && x.last && x.raw.length < 3)) ((if (neg) "sans " else "") + x.raw).let { add("UNKNOWN", it, "« $it »") }
                    i++; fresh = false; conn = null; lastWant = -1; continue
                }
                size = 1; phrase = x.words
            }
            val tool = its?.firstOrNull { it.type == "TOOL" }; val group = its?.firstOrNull { it.type == "GROUP" }; val kind = its?.firstOrNull { it.type == "KIND" }
            val name = if ('_' in x.raw && phrase.joinToString(" ") !in lex.phrases) lex.accented(x.raw) else lex.label(phrase)
            if (neg) {
                // « sans lait entier » : le lait tout court ; « sans lait de coco » : seulement lui
                val hidden = if (allergy != null) null else hiddenAllergy(phrase)
                if (allergy != null || hidden != null) {
                    for (a in (allergy?.key ?: hidden!!).split("+")) add("ALLERGY", a, "Sans " + allergenName(a))
                    lastType = "ALLERGY"
                } else if (tool != null) { add("NOTOOL", tool.key, "Sans " + tools.getValue(tool.key).label); lastType = "TOOL" }
                else if (group != null) { add("NOGROUP", group.key, "Sans " + groups.getValue(group.key).label.lowercase(Locale.FRENCH)); lastType = "OTHER" }
                else if (phrase[0] in noEffect && size == 1) { ignored("sans " + x.raw); lastType = "OTHER" }
                else { add("EXCLUDE", phrase.joinToString(" "), "Sans $name"); lastType = "OTHER" }
                lastWant = -1
            } else if (tool != null) { add("TOOL", tool.key, tools.getValue(tool.key).label.cap()); lastWant = -1 }
            else if (kind != null && (kind.key == "Dessert" || kind.key == "Plat" || !afterWith && !partitive(x.pre))) { add("KIND", kind.key, kind.key); lastWant = -1 }
            else if (allergy?.abstract == true) { add("UNKNOWN", x.raw, "« ${x.raw} »"); lastWant = -1 }
            else {
                val key = group?.key ?: phrase.joinToString(" ")
                val part = if (group != null) Criterion.Part(group = group.key) else Criterion.Part(word = key)
                val label = if (group != null) groups.getValue(group.key).label else name
                if (conn == "ou" && lastWant >= 0) {
                    val w = out[lastWant]
                    out[lastWant] = Criterion("WANT", w.key + "|" + key, w.label + " ou " + label.lowercase(Locale.FRENCH), w.parts + part)
                } else { add("WANT", key, label.cap(), listOf(part)); lastWant = out.indexOfFirst { it.id == "WANT:$key" } }
            }
            i += size; fresh = false; conn = null
        }
        if (ill && out.none { it.type in setOf("ALLERGY", "EXCLUDE", "NOGROUP") || it.key.startsWith("sans ") }) add("UNKNOWN", "sans allergie", "« allergie »")
        return out to fixes
    }

    private fun allergenName(a: String) = if (a == "MILK") "lait" else Allergen.valueOf(a).label.lowercase(Locale.FRENCH)

    /** « lait entier », « noix de Grenoble » : un ingrédient qui contient l'allergène du mot demandé. */
    private fun hiddenAllergy(phrase: List<String>): String? {
        if (phrase.size < 2) return null
        val found = DietWords.find(phrase.joinToString(" "))
        if (phrase.none { w -> items[w]?.any { it.type == "ALLERGY" } == true }) return null
        return Allergen.entries.map { it.name }.filter { it in found }.joinToString("+").ifEmpty { null }
    }

    private val soft = setOf("WANT", "UNKNOWN", "IGNORED", "CUISINE", "TOOL")
    private val names = setOf("Soupe", "Sauce", "Pain", "Entrée", "Boisson")
    /** La phrase demande plus qu'un nom : sinon la recherche par nom suffit et ne change pas. */
    fun asksMore(criteria: List<Criterion>) = criteria.any { it.type !in soft && !(it.type == "KIND" && it.key in names) }

    /**
     * [named] : recettes dont le nom contient tous les mots (comme avant, dans le même ordre). Puis, si la phrase demande plus qu'un nom :
     * [sure] conviennent, [unsure] conviennent mais une information manque. [notes] : ce qu'il faut savoir, par recette.
     */
    class Result(val criteria: List<Criterion>, val named: List<Recipe>, val sure: List<Recipe>, val unsure: List<Recipe>, val notes: Map<String, String>) {
        /** Une phrase a été comprise (sinon : simple recherche par nom). */
        val phrase: Boolean get() = understood
        internal var understood = false
        /** Des demandes de cette phrase ont été retirées. */
        var reduced = false; internal set
    }

    private fun inTitle(ix: RecipeSearch.Indexed, q: RecipeSearch.Query) = q.foundIn(ix.titleWords) || (ix.altNorm.isNotEmpty() && q.foundIn(ix.altWords))
    private fun inLines(ix: RecipeSearch.Indexed, q: RecipeSearch.Query) = ix.lineWords.any { q.foundIn(it) }
    private fun groupInTitle(ix: RecipeSearch.Indexed, key: String): Boolean {
        val g = groups.getValue(key)
        return g.queries.any { inTitle(ix, it) } || (g.raw != null && (g.raw.containsMatchIn(ix.titleNorm) || g.raw.containsMatchIn(ix.altNorm)))
    }
    private fun inGroup(ix: RecipeSearch.Indexed, key: String): Boolean {
        val g = groups.getValue(key)
        return groupInTitle(ix, key) || g.queries.any { inLines(ix, it) } || (g.raw != null && ix.recipe.ingredients.any { g.raw.containsMatchIn(Text.norm(it.text)) })
    }

    /** Dans le doute, l'allergène est présent : ingrédients et titre (comme partout), nom traduit, et même s'il n'est cité que dans les étapes. */
    fun hasAllergen(a: String, ix: RecipeSearch.Indexed, f: RecipeFacts): Boolean =
        f.allergens.any { it.name == a } || (ix.recipe.altTitle != null && a in DietWords.findInTitle(ix.recipe.altTitle)) || a in ix.traits.allergens

    /** 1 : la recette convient ; -1 : non ; 0 : elle ne le dit pas ([note] : ce qu'il faut savoir). */
    private fun test(c: Criterion, ix: RecipeSearch.Indexed, facts: (Recipe) -> RecipeFacts, light: Int, note: (String) -> Unit): Int {
        val r = ix.recipe
        fun yes(b: Boolean) = if (b) 1 else -1
        return when (c.type) {
            "TIME" -> {
                val t = ix.traits; val max = c.key.toInt()
                when {
                    t.known != null -> if (t.known > max) -1 else { note("${t.known} min"); 1 }
                    t.cited > max -> -1
                    !t.any -> { note("durée non indiquée"); 0 }
                    t.estimate > max -> -1
                    else -> { note("environ ${t.estimate} min d'après les étapes"); 1 }
                }
            }
            "HOT", "COLD" -> (if (c.type == "HOT") ix.traits.hot else ix.traits.cold).also { if (it == 0) note("chaud ou froid : pas précisé") }
            "NOCOOK" -> yes(!ix.traits.heat)
            "VEGETARIAN" -> yes(facts(r).vegetarian)
            "VEGAN" -> yes(facts(r).vegan)
            "LIGHT", "KCAL" -> {
                val f = facts(r); val max = if (c.type == "KCAL") c.key.toInt() else light
                if (!f.reliable || f.kcal == null) { note("calories inconnues"); 0 } else if (f.kcal > max) -1 else { note("≈ ${Math.round(f.kcal)} kcal par part"); 1 }
            }
            "PROTEIN" -> {
                val f = facts(r)
                if (!f.reliable || f.proteins == null) { note("protéines inconnues"); 0 } else if (f.proteins < 20) -1 else { note("≈ ${Math.round(f.proteins)} g de protéines par part"); 1 }
            }
            "SIMPLE" -> yes(r.ingredients.size <= 8)
            "MAXING" -> yes(r.ingredients.size <= c.key.toInt())
            "SWEET" -> yes("Dessert" in r.kinds)
            "SALTY" -> yes("Dessert" !in r.kinds && "Boisson" !in r.kinds)
            "CUISINE" -> yes(c.key in r.origins || cuisineWords(c.key).let { w -> ix.titleWords.any { it in w } || ix.altWords.any { it in w } })
            "TOOL", "NOTOOL" ->
                if (c.key == "OVEN") { if (c.type == "TOOL") yes(ix.traits.oven == 1) else { if (ix.traits.oven == 0) note("four : pas précisé"); -ix.traits.oven } }
                else tools.getValue(c.key).re!!.let { it.containsMatchIn(ix.traits.text) || it.containsMatchIn(ix.traits.title) }.let { yes(it == (c.type == "TOOL")) }
            "ALLERGY" -> yes(!hasAllergen(c.key, ix, facts(r)))
            "EXCLUDE" -> yes(!(inTitle(ix, c.query) || inLines(ix, c.query) || c.query.foundIn(ix.traits.words)))
            "NOGROUP" -> yes(!inGroup(ix, c.key))
            "WANT" -> yes(c.parts.any { p ->
                when {
                    p.prefix != null -> (listOf(ix.titleWords, ix.altWords) + ix.lineWords).any { l -> l.any { it.startsWith(p.prefix) } }
                    p.group != null -> inGroup(ix, p.group)
                    else -> inTitle(ix, p.query) || inLines(ix, p.query)
                }
            })
            else -> 1
        }
    }

    private fun cost(type: String) = when (type) {
        "CUISINE", "SWEET", "SALTY", "SIMPLE", "MAXING" -> 0
        "VEGETARIAN", "VEGAN", "LIGHT", "KCAL", "PROTEIN" -> 1
        "WANT" -> 2; "NOGROUP" -> 3; else -> 4
    }

    /** Recherche « Par nom », comprise comme une phrase quand elle en est une. [removed] : puces retirées. */
    fun search(index: List<RecipeSearch.Indexed>, text: String, lex: Lexicon, facts: (Recipe) -> RecipeFacts, removed: Collection<String> = emptyList()): Result {
        val named = RecipeSearch.byName(index, text)
        val none = Result(emptyList(), named, emptyList(), emptyList(), emptyMap())
        if (text.isBlank()) return none
        val all = parse(text, lex)
        if (named.isNotEmpty() && (Text.norm(text).split(' ').size < 2 || !asksMore(all))) return none
        if (all.none { it.applied }) return none
        val criteria = all.filter { it.id !in removed }
        val active = criteria.filter { it.applied }
        val notes = HashMap<String, String>()
        val kinds = active.filter { it.type == "KIND" }.map { it.key }
        val light = if (kinds.isNotEmpty() && "Plat" !in kinds) 250 else 400
        val wants = active.filter { it.type == "WANT" }
        // Les refus rapides d'abord ; ce qui demande de lire les étapes à la fin
        val order = active.filter { it.type != "KIND" }.sortedBy { cost(it.type) }
        val kindWords = kinds.map { Text.singular(Text.norm(it)) }
        val have = named.mapTo(HashSet()) { it.id }
        val sure = ArrayList<RecipeSearch.Indexed>(); val unsure = ArrayList<RecipeSearch.Indexed>()
        for (ix in index) {
            val r = ix.recipe
            if (r.id in have) {
                // Nom trouvé mais allergène à éviter : on le garde (c'est ce qui est écrit), en le disant
                val bad = active.filter { it.type == "ALLERGY" && hasAllergen(it.key, ix, facts(r)) }.map { allergenName(it.key) }
                if (bad.isNotEmpty()) notes[r.id] = "Attention, contient peut-être : " + bad.joinToString(", ")
                continue
            }
            if (active.isEmpty() || (kinds.isNotEmpty() && kinds.none { it in r.kinds } && kindWords.none { it in ix.titleWords })) continue
            val said = HashMap<String, String>(); var doubt = false
            val ok = order.all { c -> val v = test(c, ix, facts, light) { n -> said[c.id] = n }; if (v == 0) doubt = true; v >= 0 }
            if (!ok) continue
            val note = active.mapNotNull { said[it.id] }.distinct()
            if (note.isNotEmpty()) notes[r.id] = note.joinToString(" · ")
            (if (doubt) unsure else sure) += ix
        }
        fun rank(l: List<RecipeSearch.Indexed>): List<Recipe> = l.map { ix ->
            val hits = wants.count { c -> c.parts.any { p -> when { p.prefix != null -> ix.titleWords.any { it.startsWith(p.prefix) }; p.group != null -> groupInTitle(ix, p.group); else -> inTitle(ix, p.query) } } }
            val meal = if (kinds.isNotEmpty() || ix.recipe.kinds.any { it == "Plat" || it == "Soupe" || it == "Entrée" || it == "Dessert" }) 0 else 1
            val photo = if (ix.recipe.image != null && !ix.recipe.similar) 0 else 1
            val n = ix.recipe.ingredients.size
            ix.recipe to intArrayOf(-hits, meal, photo, if (n < 4) 100 else n)
        }.sortedWith(compareBy({ it.second[0] }, { it.second[1] }, { it.second[2] }, { it.second[3] }, { it.first.id })).map { it.first }
        return Result(criteria, named, rank(sure), rank(unsure), notes).also { it.understood = true; it.reduced = criteria.size < all.size }
    }

    /** Ce qu'il faut dire avant la liste : allergènes sans garantie, exclusions qu'on n'a pas comprises. */
    fun warnings(criteria: List<Criterion>): List<String> = buildList {
        val lost = criteria.filter { it.type == "UNKNOWN" && it.key.startsWith("sans ") }
        if (lost.isNotEmpty()) add(lost.joinToString(", ") { it.label } + " : pas compris. Les recettes peuvent en contenir.")
        if (criteria.any { it.type == "ALLERGY" }) add("Allergènes repérés dans le texte des recettes : ce n'est pas une garantie. Vérifie la recette et les étiquettes.")
    }

    /** Valeurs d'une recette quand elles ne sont pas encore calculées : allergènes et régime seulement. */
    fun bareFacts(r: Recipe) = RecipeFacts(null, null, null, null, false, Dietary.allergensOf(r), Dietary.fits(r, Diet.VEGETARIAN), Dietary.fits(r, Diet.VEGAN))
}
