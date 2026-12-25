package app.nutrifood.data

import java.util.Locale

/**
 * Poids d'une ligne d'ingrédient. Les tables servent aussi au site (copiées dans web/js/weights.gen.js par build-data.mjs) ;
 * le code de [read] a son jumeau dans web/js/core.js (« Weights »). Tout se lit en minuscules et sans accents.
 */
object Weights {
    /** « motif | grammes | v » : v = volume (en ml d'eau, à corriger par la densité). Le premier motif qui va gagne. « ? » = quantité inconnue. */
    private val UNITS = """
(kg|kilos?|kilogrammes?|kilograms?)\b\.? | 1000
(g|gr|grs|grammes?|grams?)\b\.? | 1
mg\b | 0.001
(livres?|lbs?)\b | 455
(onces?|oz)\b | 28
dag\b | 10
(l|litres?)\b | 1000 | v
(dl|decilitres?)\b | 100 | v
(cl|centilitres?)\b | 10 | v
(ml|millilitres?)\b | 1 | v
(cuill?(ere|iere|er|eree)?s?\.? ?(bien )?(rase|pleine|bombee|comble|genereuse|bonne|remplie)?s? ?(a ?)?(soupe|table)s?( (bien )?(rase|pleine|bombee|comble|remplie|nivelee|metrique|tassee)s?)?|c\.? ?a ?(soupe|table)|c\.? ?a ?s\b\.?|c\.? ?s\b\.?|cas\b|tablespoons?\b|tbsp\b) | 15 | v
(cuill?(ere|iere|er|eree)?s?\.? ?(bien )?(rase|pleine|bombee|comble|genereuse|bonne|remplie)?s? ?(a ?)?(cafe|the|dessert)s?( (bien )?(rase|pleine|bombee|comble|remplie|nivelee|metrique|tassee)s?)?|c\.? ?a ?(cafe|the)|c\.? ?a ?c\b\.?|c\.? ?c\b\.?|cac\b|teaspoons?\b|tsp\b|a (cafe|the) (?=de|d')) | 5 | v
cuill?(ere|er|eree)s? a moka | 2 | v
cuill?(ere|iere|er|eree)s?\b | 10 | v
(verres?|tasses?) a (cafe|the|liqueur) | 80 | v
verres?( a \w+)?\b | 200 | v
(tasses?|bols?|mugs?)\b | 240 | v
(pincees?|pointes?( de couteau)?|touches?|soupcons?)\b | 0.5
gouttes?\b | 0.05
(traits?|filets?) (?=d'huile|de vinaigre|de citron|de jus|de lait|de sauce|de vin|de sirop|de miel) | 8
filets? (?=d'anchois?) | 4
noix (?=de beurre|de margarine|de saindoux) | 10
noisettes? (?=de beurre) | 5
poignees? | 30
gousses? (?=de vanille) | 2
gousses? (?=de cardamome) | 0.2
(gousses?|dents?)\b | 5
tetes? (?=d'ail) | 45
(bottes?|bouquets?) (?=de (petites? |jeunes? )?(radis|asperge|carotte|poireau|navet|epinard|blette|brocoli|chou)) | 400
(bottes?|bouquets?)\b | 25
batons? (?=de cannelle) | 3
batons? (?=de beurre) | 113
(batons?|tiges?|branches?|cotes?) (?=de celeri) | 40
(tiges?|batons?) (?=de (citronnelle|rhubarbe)) | 15
tranches? (?=(\w+ )?(de|d') ?pain) | 35
tranches? (?=(\w+ )?de jambon) | 40
tranches? (?=(\w+ |\w+ \w+ )?de (bacon|lard|pancetta|poitrine fumee|prosciutto|speck|chorizo|salami|saucisson)) | 15
tranches? (?=(\w+ )?de (fromage|cheddar|gruyere|emmental|provolone|mozzarella|gouda)) | 25
tranches? (?=(\w+ )?de (boeuf|porc|veau|dinde|agneau|gigot|foie|saumon|poisson|viande|roti)) | 100
tranches?\b | 30
(sachets?|paquets?|enveloppes?) (?=(\w+ )?(de levure|de sucre vanille|de vanille|de gelatine|de safran)) | 9
sachets? (?=(\w+ )?(de|d') ?(legumes?|nouilles?|pates|riz|frites?|epinards?|petits pois|haricots?|crevettes?|tortillas?|fruits?|gnocchis?|raviolis?)) | 450
sachets? (?=(\w+ )?de chips) | 150
sachets? (?=(\w+ )?de (pepites|chocolat|amandes|noix|noisettes|raisins secs)) | 100
sachets? (?=(de |d')) | 10
(boites?|conserves?) (?=(\w+ )?(de thon|de sardines?)) | 140
(boites?|conserves?) (?=(\w+ )?d'anchois) | 45
(boites?|tubes?|conserves?) (?=(\w+ )?(de concentre|de pate de tomate|de puree de tomate)) | 140
(boites?|bocal|bocaux|conserves?)\b | 400
pots?\b | 125
(bouteilles?)\b | 750 | v
canettes? (?=de (biere|soda|coca|cola)|d'eau) | 330 | v
briques?\b | 200 | v
paquets? (?=de (spaghetti|pates|macaroni|nouilles|tagliatelle|penne)) | 500
paquets? (?=de (pate |biscuits? a la cuillere)) | 230
miches?\b | 500
(petits? )?(cubes?|tablettes?) (?=de (bouillon|consomme|maggi)) | 10
tablettes? (?=de chocolat) | 100
(carres?) (?=de chocolat) | 8
feuilles? (?=de gelatine) | 2
feuilles? (?=de (brick|brik)) | 17
feuilles? (?=de (filo|phyllo|pate)) | 20
feuilles? (?=de lasagne) | 20
feuilles? (?=de (chou|blette|bananier)) | 25
feuilles?\b | 1
(clous?|grains?|baies?|graines?|capsules?|filaments?|stigmates?) (?=de|d') | 0.1
etoiles?\b | 1
cm\b | 5
(branches?|brins?|brindilles?|tiges?)\b | 2
zestes?\b | 3
boules? (?=de mozzarella) | 125
boules? (?=de glace) | 55
rondelles?\b | 10
(bandelettes?|lamelles?|lanieres?|copeaux?) | 3
(paquets?|barquettes?|mesures?|volumes?|doses?|parts?|parties?|portions?|poches?|caisses?|filets? de peche) (?=(de|d')) | ?
"""

    /** Poids comestible moyen d'une pièce (« 2 œufs », « 3 blancs de poulet »). Suite de mots au singulier ; la première trouvée gagne. */
    private val PIECES = """
jaune oeuf=18, jaune=18, blanc oeuf=35, oeuf caille=10, oeuf cane=70, oeuf=55, cube bouillon=10, bouillon cube=10
oignon nouveau=20, oignon vert=20, petit oignon=30, oignon grelot=15, ciboule=15, cebette=15, echalote=30, oignon=100, tete ail=45, ail=5
tomate cerise=12, tomate sechee=5, tomate=120, pomme terre=150, patate douce=250, patate=150, pomme=150, plantain=180, banane=120, citronnelle=15, citron vert=60, lime=60, citron=90, orange=170, clementine=70, mandarine=70, pamplemousse=250
carotte=80, courgette=200, aubergine=250, poivron=150, poireau=150, concombre=300, cornichon=15, avocat=170, poire=170, celeri rave=500, celeri=40, fenouil=230, navet=120, panais=120, radis noir=200, radis=10, betterave=130, endive=120, artichaut=120, laitue=300, salade=300, chou fleur=700, chou rave=200, chou bruxelles=15, chou=900, brocoli=350, potimarron=1000, potiron=2000, citrouille=2000, butternut=1000, courge=1000, igname=800, manioc=400, yuca=400, taro=400, cocoyam=300, epi mais=130, champignon=15, jalapeno=14, piment=8, gingembre=20, olive=4
peche=130, nectarine=130, abricot=40, prune=40, pruneau=8, datte=8, figue seche=15, figue=45, kiwi=80, mangue=250, ananas=800, noix muscade=4, muscade=4, batonnet cannelle=3, baton cannelle=3, melon=600, pasteque=2000, papaye=400, grenade=150, fraise=15, framboise=4, cerise=7, noix coco=350, amande mer=5, amande=1.2, noisette=1.2, marron=12, chataigne=12
yaourt=125, petit suisse=60, crottin=60, buche chevre=180, buche fromage chevre=180, camembert=250
anchois=4, sardine=45, crevette=10, gamba=25, langoustine=30, ecrevisse=30, escargot=8, homard=250, crabe=150, huitre=12, moule=5, coquille saint jacques=25, noix saint jacques=25, calamar=150, calmar=150, seiche=250, poulpe=800, truite=180, maquereau=150, hareng=100, dorade=250, daurade=250, pave saumon=140, darne=160, filet poisson=140
ailette=45, satay=40, morceau poulet=130, piece poulet=130, morceau boeuf=100, morceau porc=100, morceau agneau=100, morceau viande=100, quartier poulet=300, poitrine poulet=150, poitrine dinde=200, poitrine canard=350, poitrine=150, blanc poulet=150, blanc dinde=200, filet poulet=150, haut cuisse=110, cuisse poulet=150, cuisse canard=170, cuisse grenouille=15, cuisse lapin=180, cuisse=150, pilon=70, aile=45, escalope=130, magret=330, aiguillette=40, gesier=40, foie poulet=40, foie volaille=40, poulet=900, poularde=1200, chapon=2000, pintade=800, canard=1300, dinde=4000, oie=2500, caille=110, pigeon=200, lapin=1200, poule=1000, coq=1500
cotelette agneau=60, cote agneau=60, cotelette porc=140, cote porc=140, cotelette=110, cote veau=180, entrecote=220, steak hache=110, steak=150, bifteck=150, paupiette=130, saucisse strasbourg=50, saucisse francfort=50, saucisse cocktail=10, saucisse=100, chipolata=60, merguez=60, boudin=120, andouillette=150, cervela=100, chorizo=200, morcilla=150, hot dog=50, pied porc=250, jarret=400, queue boeuf=1000
tortilla=45, pita=65, pain burger=60, pain hamburger=60, pain hot dog=60, petit pain=50, muffin anglais=60, bagel=90, baguette=250, pain mie=500, biscotte=10, biscuit cuillere=8, biscuit=8, brioche=60, crepe=50, pate feuilletee=230, pate brisee=230, pate sablee=230, pate tarte=230, pate pizza=260, croissant=55, lasagne=20
"""

    /** Taille d'une part, d'après le titre puis le genre : « genre | grammes servis | parts au plus | mots du titre ». */
    private const val DISHES = """
petit gateau | 45 | 60 | biscuit, cookie, biscotti, sable, macaron, madeleine, spritz, speculoos, speculo, meringue, truffe, caramel, fudge, nougat, guimauve, marshmallow, bonbon, praline, confiserie, kourabiedes, melomakarona, makrout, ghribia, rocher, shortbread, keks, platzchen, zimtsterne, galletas, polvorones, mantecados, alfajores, corne gazelle, baklava, loukoum, halva, amaretti, cantucci, brownie, snickerdoodle, gingerbread, gingersnap, barre, carre citron, financier, canele, plätzchen, lebkuchen, florentin, congolais, makroud, brigadeiro, pastilla menthe, buckeye, turron, pate fruit
gateau | 110 | 24 | gateau, cake, tarte, torta, crostata, kuchen, bizcocho, brioche, muffin, cupcake, donut, beigne, beignet, scone, panettone, stollen, torte, cheesecake, pie, strudel, galette roi, pithivier, quatre quart, genoise, buche, chausson, croissant, ensaimada, rosca, roscon, gaufre, crumble, clafoutis, far breton, pain epice, banana bread, pudding, charlotte, tiramisu, buñuelo, bunuelo, churro, pastel nata, kouign, profiterole, eclair, bread pudding, zeppole, struffoli, babka, oreillette, merveille, bugne
pain | 80 | 24 | pain, bread, focaccia, baguette, bagel, bretzel, naan, chapati, roti, tortilla, pita, brot, brotchen, fougasse, injera, pate pizza, pate brisee, pate feuilletee, pate sablee, pate tarte, pate, cracker, gressin, grissini
"""

    private class Unit(val re: Regex, val grams: Double?, val volume: Boolean)
    private val units = UNITS.trim().lines().map { l ->
        val c = l.split(" | ").map { it.trim() }
        Unit(Regex("^(?:" + c[0] + ")"), c[1].toDoubleOrNull(), c.getOrNull(2) == "v")
    }
    private class Dish(val grams: Double, val max: Int, val words: List<List<String>>)
    private val dishes = DISHES.trim().lines().map { l ->
        val c = l.split(" | ").map { it.trim() }
        Dish(c[1].toDouble(), c[2].toInt(), c[3].split(",").map { Text.words(it) })
    }
    private val pieces = PIECES.trim().split("\n", ",").map { it.trim().split("=") }.map { Text.words(it[0]) to it[1].toDouble() }

    private const val N = """(\d+ ?[½¼¾⅓⅔]|\d+ \d/\d(?!\d)|\d+(?:[.,]\d+)?(?: ?/ ?\d+)?|[½¼¾⅓⅔⅛⅞])"""
    private val words = mapOf("un" to 1.0, "une" to 1.0, "deux" to 2.0, "trois" to 3.0, "quatre" to 4.0, "cinq" to 5.0, "six" to 6.0, "sept" to 7.0, "huit" to 8.0, "neuf" to 9.0,
        "dix" to 10.0, "douze" to 12.0, "quinze" to 15.0, "vingt" to 20.0, "demi" to 0.5, "demie" to 0.5, "un demi" to 0.5, "une demi" to 0.5, "une demie" to 0.5, "quelques" to 3.0,
        "plusieurs" to 3.0, "une dizaine" to 10.0, "une douzaine" to 12.0, "un quart" to 0.25, "la moitie" to 0.5, "chaque" to 1.0)
    private val WORD = Regex("^(" + words.keys.sortedByDescending { it.length }.joinToString("|") + """)(?: de |[ -]|\b)(?:d'|de )?""")
    private val LEAD = Regex("""^(?:[-•*·] ?|\((?:optionnel|facultatif|eventuellement)\) ?|(?:optionnel|facultatif|eventuellement) ?[:,]? ?|(?:environ|env\.?|a peu pres|soit|encore|jusqu'a|au moins)\b ?|[~≈±+] ?|(?:le|la|les|du|des|de la) (?=\d))+""")
    private val SPLIT = Regex("""^(\d) (\d{3}) ?(g|ml)\b""")
    private val QTY = Regex("^$N ?(?:(?:a|-|–|ou) ?$N)? ?")
    private val PART = Regex("""^(?:de |d')(?:une? )?(?=cuill|tasse|verre|litre|kilo|kg|botte|bouquet|miche|boite|paquet|sachet|poivron|oignon|chou|citron)""")
    private val HALF = Regex("""^ ?et demie?\b""")
    private val PLUS = Regex("^ ?(?:plus|et|\\+) $N ?")
    private val CC = Regex("""^cc\b""")
    private val SIZE = Regex("""^((?:petit|grand|gros|bon|beau|bel|moyen|jeune|belle|grosse|bonne|moyenne|petite|grande|plein|pleine|joli|jolie|beaux)(?:s|es)?) """)
    private val INNER = Regex("""^[a-z' ]{0,30}?(?:de|d'|d'environ|\() ?(?:environ )?$N ?(kg|g|gr|grammes?|ml|cl|dl|l|litres?)\b(?! \d)(?: chacune?s?| chaque)?""")
    private val PAREN = Regex("""\((?:environ |env\. |soit |~ ?|≈ ?)?(\d{1,3}(?: \d{3})+|\d+(?:[.,]\d+)?)(?: ?(?:-|a) ?\d+)? ?(kg|g|gr|grammes?)\b[^)]*\)""")
    private val AFTER = Regex("""^([^\d(:]{3,60}?) ?[:,(–-]* ?(?:environ )?$N ?(kg|g|gr|grammes?|ml|cl|dl|l|litres?)\b""")
    /** « Sucre (4 cuillères à soupe) », « Jaunes d'œufs (7) », « Chou, 1 moyen » : remis dans l'ordre habituel. */
    private val LATER = Regex("""^([^\d(:]{2,60}?[a-z]) ?[:,(–-]* \(?(?:environ )?($N(?: ?(?:a|-|–|ou) ?$N)?)(?= |\)|,|$) ?([^),]*)""")
    private val LATER_SIZE = Regex("""^(?:(petite?s?|grande?s?|gros|grosses?|moyen(?:ne)?s?)\b|(?:unites?|pieces?|entiere?s?)\b|$)""")
    private val JUICE = Regex("""^(?:le )?jus (?:de |d')(?:(\d ?/ ?\d|\d+|[½¼¾])|(un|une|deux|un demi|une demi|demi))?[ -]?(gros |petits? |grands? )?(citron|orange|lime|pamplemousse)s?""")
    private val OF = Regex("""^ ?(?:\. ?)?(?:de la |de l'|de |d'|des |du )?""")

    private fun number(s: String): Double? = Quantities.parse(s)

    /** Minuscules, sans accents ; même longueur que [soft]. */
    fun plain(s: String): String = Regex("""\p{M}+""").replace(java.text.Normalizer.normalize(soft(s), java.text.Normalizer.Form.NFD), "")
    fun soft(s: String): String = Text.egg(java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFC).lowercase(Locale.FRENCH).replace("œ", "oe").replace("æ", "ae")
        .replace('’', '\'').replace('[', '(').replace(']', ')').replace(Regex("""[\s\u00a0\u202f]+"""), " ").trim())

    private fun unitGrams(u: String) = when { u == "kg" || u == "l" || u.startsWith("litre") -> 1000.0; u == "cl" -> 10.0; u == "dl" -> 100.0; else -> 1.0 }
    private fun isVolume(u: String) = u.endsWith("l") || u.startsWith("litre")

    /** [grams] (ou ml si [volume]), null si la ligne ne le dit pas ; [name] : l'aliment désigné ; [counted] : la ligne donne une quantité. */
    data class Read(val grams: Double?, val name: String, val volume: Boolean, val counted: Boolean)

    /** « 1 bavette de bœuf de 1 kg », « 1 petit caneton de 1,4 kg » : une seule pièce, dont le poids est donné après. */
    private val WHOLE = Regex("""^(?:1|une?) ([^\d]{3,60}?),? (?:de |d'environ |environ |env\.? |pesant (?:environ )?)(\d+(?:[.,]\d+)?) ?(kg|g|gr|grammes?)\b""")

    fun read(line: String): Read {
        val r = readRaw(line)
        if (r.grams != null) return r
        val m = WHOLE.find(plain(line)) ?: return r
        val n = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return r
        return Read(n * (if (m.groupValues[3] == "kg") 1000 else 1), m.groupValues[1].trim(), false, true)
    }

    private fun readRaw(line: String): Read {
        var t = LEAD.replace(plain(line).replace("-a-", " a "), "")
        SPLIT.find(t)?.let { t = t.substring(2) }   // « 1 225 g de riz » : « 1 » vient d'un « 1 tasse (225 g) » mal converti
        JUICE.find(t)?.let { m ->
            val n = m.groupValues[1].ifEmpty { null }?.let(::number) ?: words[m.groupValues[2]] ?: 1.0
            return Read(n * (if (m.groupValues[4] == "orange" || m.groupValues[4] == "pamplemousse") 80 else 40), "jus de " + m.groupValues[4], false, true)
        }
        val q = QTY.find(t)
        val w = if (q == null) WORD.find(t) else null
        if (q == null && w == null) {
            // « farine de blé (type 55) : 600 g » : la parenthèse cachait la quantité
            (AFTER.find(t) ?: AFTER.find(t.replace(Regex("""\([^)]*\)"""), " ").replace(Regex(" {2,}"), " ")))?.let { m ->
                val u = m.groupValues[3]
                return Read(number(m.groupValues[2])?.times(unitGrams(u)), m.groupValues[1].trim(), isVolume(u), true)
            }
            LATER.find(t.replace("(", " (").replace(Regex(" {2,}"), " "))?.let { m ->
                val name = m.groupValues[1].trim(); val n = m.groupValues[2]; val tail = m.groupValues[5].trim()
                val um = units.firstNotNullOfOrNull { it.re.find(tail) }?.value?.trim()
                if (um != null) return read("$n $um de $name")
                LATER_SIZE.find(tail)?.let { z -> if (!Regex("""\b(type|no|farine|t)$""").containsMatchIn(name)) return read("$n ${z.groupValues[1]} $name".replace("  ", " ")) }
            }
            return Read(null, t, false, false)
        }
        var count: Double
        var rest: String
        if (q != null) {
            count = number(q.groupValues[1]) ?: return Read(null, t, false, false)
            q.groupValues[2].ifEmpty { null }?.let(::number)?.let { b -> if (b > count) count = (count + b) / 2 }
            // « 1/4 de cuillère à café », « 1/4 d'une tasse »
            rest = PART.replaceFirst(t.substring(q.value.length), "")
        } else { count = words.getValue(w!!.groupValues[1]); rest = t.substring(w.value.length) }
        // « 300 cc de crème » : centimètres cubes ; « 2 cc » : cuillères à café
        if (count >= 10) rest = CC.replace(rest, "ml")
        val paren = PAREN.find(rest)
        var inParen = paren?.let { p -> number(p.groupValues[1].replace(" ", ""))?.times(unitGrams(p.groupValues[2])) }
        if (paren != null) rest = rest.removeRange(paren.range).replace(Regex(" {2,}"), " ").trim()
        var size = 1.0
        val sized = SIZE.find(rest)
        val bare = if (sized != null) rest.substring(sized.value.length).also { size = if (sized.value.startsWith("petit")) 0.7 else if (Regex("^(gros|grand)").containsMatchIn(sized.value)) 1.35 else 1.0 } else rest
        var grams: Double? = null; var volume = false; var name = bare
        var unit: Unit? = null; var um: MatchResult? = null
        for (u in units) { val m = u.re.find(bare) ?: continue; unit = u; um = m; break }
        name = name.replace(Regex("""^(?:ou plus |de plus )(?:de |d')?"""), "")
        val container = Regex("""^(boite|bocal|bocaux|conserve|paquet|pot|brique|sachet|bouteille|barquette|bloc|plaquette|tablette|canette|tranche|morceau|piece|pave|blanc|steak|filet|contenant|poche|tube|miche|boule)""").containsMatchIn(bare)
        val inner = if (container) INNER.find(bare) else null
        if (inner != null) {
            grams = number(inner.groupValues[1])?.times(count * unitGrams(inner.groupValues[2])); volume = isVolume(inner.groupValues[2])
            name = OF.replaceFirst(bare.substring(inner.value.length).trimStart(' ', ')'), "").ifBlank { bare }
        } else if (unit != null) {
            grams = unit.grams?.times(count); volume = unit.volume
            name = bare.substring(um!!.value.length)
            // « 1 kg 500 de poisson »
            if (unit.grams == 1000.0 && !volume) Regex("""^ ?(\d{3})\b""").find(name)?.let { m -> grams = grams!! + m.groupValues[1].toDouble(); name = name.substring(m.value.length) }
        }
        if (unit != null && inner == null) {
            // « 1 verre et demi de lait »
            HALF.find(name)?.let { m -> grams = grams?.let { it + (unit.grams ?: 0.0) / 2 }; name = name.substring(m.value.length) }
            // « 1 cuillère à soupe plus ½ cuillère à café de sel »
            PLUS.find(name)?.let { m ->
                val after = name.substring(m.value.length)
                units.firstOrNull { it.re.containsMatchIn(after) && it.volume == volume }?.let { u ->
                    grams = grams?.let { it + (u.grams ?: 0.0) * (number(m.groupValues[1]) ?: 0.0) }
                    name = u.re.replaceFirst(after, "")
                }
            }
        }
        name = OF.replaceFirst(name, "").trim()
        if (unit == null && inner == null) {
            val full = Text.words(bare.substringBefore('('))
            // La pièce nommée en premier ; la plus précise (« tomate cerise » avant « tomate »)
            var p: Pair<List<String>, Double>? = null
            for (i in 0 until minOf(full.size, 4)) {
                for (x in pieces) if (Text.matchesAt(full, x.first, i) && (p == null || x.first.size > p.first.size)) p = x
                if (p != null) break
            }
            if (p != null && count <= 200) grams = count * p.second * (if ("oeuf" in p.first || "jaune" in p.first) 1.0 else size)
        }
        if (inParen != null) {
            // « 2 boîtes (400 g) » : chacune ; « 2 boîtes (810 g) » ou « 4 blancs (1 115 g) » : le tout
            val each = ((container || unit == null) && Regex("chacun|chaque").containsMatchIn(paren!!.value)) || (container && count >= 2 && inParen <= 500 && inner == null && Regex("^(boite|bocal|paquet|pot|brique|sachet|barquette|conserve|bouteille)").containsMatchIn(bare))
            if (each) inParen *= count
            grams = inParen; volume = false
        }
        return Read(grams, name, volume, true)
    }

    /** Alcools et sirops servis par petits verres, pas par verres de 25 cl. */
    private val STRONG = setOf("liqueur", "limoncello", "grappa", "rhum", "nocino", "resoli", "rosolio", "sirop", "extrait", "concentre", "vie", "umeshu", "aufgesetzter", "grenadine")

    /** Grammes d'une part, et nombre de parts au plus, quand la recette ne dit pas pour combien elle est. */
    fun dish(recipe: Recipe, sauce: Boolean): Pair<Double, Int> {
        if (sauce) return 30.0 to 80
        val k = recipe.kinds
        val w = Text.words(recipe.title)
        // « Pâte brisée » et « pâté » se partagent en petites parts ; « pâtes aux tomates » est une assiette
        val pasta = Regex("^p[âa]tes\\b", RegexOption.IGNORE_CASE).containsMatchIn(recipe.title)
        if (pasta && "Soupe" !in k) return 380.0 to 12
        if (w.firstOrNull() == "pate" && "Soupe" !in k) return 80.0 to 24
        if ("Boisson" in k && w.any { it in STRONG }) return 40.0 to 40
        if ("Boisson" !in k && "Soupe" !in k) {
            if ("Plat" !in k && "Entrée" !in k) dishes.firstOrNull { d -> d.words.any { Text.containsPhrase(w, it) } }?.let { return it.grams to it.max }
            if ("Pain" in k) return 80.0 to 24
            if ("Dessert" in k) return 130.0 to 24
        }
        if ("Boisson" in k) return 250.0 to 40
        if ("Soupe" in k) return 400.0 to 12
        if ("Entrée" in k || "Accompagnement" in k) return 200.0 to 12
        return 380.0 to 12
    }
}
