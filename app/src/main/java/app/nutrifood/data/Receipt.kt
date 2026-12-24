package app.nutrifood.data

/**
 * Articles d'un ticket de caisse, à partir du texte lu sur la photo : proposés à cocher pour le placard, jamais ajoutés seuls.
 * Coché seulement si le nom de l'aliment est écrit (ou une abréviation sans ambiguïté) au début de l'article, avec son prix.
 */
object Receipt {
    /** [raw] : ce qui est écrit ; [name] : nom proposé pour le placard ; [note] : pourquoi ce n'est pas coché d'office. */
    data class Item(val raw: String, val name: String, val checked: Boolean, val note: String?)
    /** [aside] : lignes écartées (magasin, total, paiement, remises, non alimentaire), montrées sur demande. */
    data class Result(val items: List<Item>, val aside: List<String>)

    private val linking = setOf("de", "d", "du", "des", "la", "le", "l", "les", "a", "au", "aux", "en", "et")

    /** Nom pour le placard | façons de l'écrire sur un ticket. Le premier mot reconnu l'emporte (« yaourt fraise » est un yaourt). */
    private const val FOODS = """
Lait | lait, lait entier, lait demi ecreme, lait ecreme, lt demi ecreme, lt entier, lt 1/2 ecreme, lait 1/2 ecr, lait uht, lt demi ecr, lt ecr, lt ecreme, lait ecr
Lait de coco | lait coco, creme coco
Yaourt | yaourt, yaourts, yaourth, yrt, yt, yao, yog, yogourt, activia, danette, skyr
Fromage blanc | fromage blanc, from blanc, from blc, frge blanc, fge blanc, faisselle
Petit-suisse | petit suisse, petits suisses, pts suisses
Beurre | beurre, beur, beurre doux, beurre demi sel, beurre 1/2 sel
Margarine | margarine
Crème fraîche | creme fraiche, crème, creme, crm fraiche, cr fraiche, creme epaisse, creme liquide, crem liq, creme fluide
Fromage | fromage, from, fromg, frge, fge, fromage rape, raclette, boursin, kiri, vache qui rit, babybel
Emmental | emmental, emment, emmental rape, emm rape, emmenthal
Gruyère | gruyere
Comté | comte
Camembert | camembert, camemb
Brie | brie
Roquefort | roquefort
Chèvre | buche chevre, fromage chevre, chevre, buche de chevre
Mozzarella | mozzarella, mozza, mozzarela
Parmesan | parmesan, parmigiano, grana padano
Feta | feta
Mascarpone | mascarpone
Ricotta | ricotta
Œufs | oeuf, oeufs, oeuf frais, oeufs plein air, ufs, oeufs bio
Pain | pain, pain complet, baguette, bag tradition, baguettes, pain campagne, boule campagne
Pain de mie | pain mie, pain de mie, p mie
Brioche | brioche, brioches
Biscottes | biscotte, biscottes
Farine | farine, far ble, farine ble
Levure | levure, levure chimique, levure boulanger
Sucre | sucre, sucre poudre, sucre roux, sucre glace, cassonade
Sucre vanillé | sucre vanille
Sel | sel, sel fin, gros sel
Poivre | poivre
Huile d'olive | huile olive, huile d olive, hle olive, h olive
Huile de tournesol | huile tournesol, hle tournesol
Huile | huile
Vinaigre | vinaigre, vinaigre balsamique, vinaigre cidre
Moutarde | moutarde
Mayonnaise | mayonnaise, mayo
Ketchup | ketchup
Sauce soja | sauce soja, sce soja
Sauce tomate | sauce tomate, sce tomate, sauce tom, coulis tomate, puree tomate, passata, sauce bolognaise
Concentré de tomate | concentre tomate, conc tomate, dble concentre
Pâtes | pates, spaghetti, spaghettis, spag, coquillettes, coquillette, penne, tagliatelles, tagliatelle, macaroni, macaronis, fusilli, farfalle, torsades, tortellini, pates fraiches, linguine
Lasagnes | lasagnes, lasagne
Gnocchis | gnocchi, gnocchis
Riz | riz, riz basmati, riz long, riz thai, riz rond
Semoule | semoule, couscous graine, couscous
Boulgour | boulgour, boulghour
Quinoa | quinoa
Lentilles | lentilles, lentille, lentilles vertes, lentilles corail
Pois chiches | pois chiches, pois chiche
Haricots rouges | haricots rouges, haricot rouge, har rouges
Haricots blancs | haricots blancs, haricot blanc
Haricots verts | haricots verts, haricot vert, har verts, har vert, hv, haricots vts, haric verts
Petits pois | petits pois, petit pois, pts pois
Maïs | mais, mais doux
Flocons d'avoine | flocons avoine, flocon avoine
Céréales | cereales, muesli, corn flakes, cornflakes, granola
Pommes de terre | pommes de terre, pomme de terre, pdt, p de terre, pom de terre, pommes terre, p d t
Patate douce | patate douce, patates douces
Tomates | tomates, tomate, tom grappe, tom cerise, tom ronde, tomate cerise
Tomates pelées | tomates pelees, tomate pelee, tom pelees, tomates concassees
Carottes | carottes, carotte, carot
Oignons | oignons, oignon, oign jaune, oign rouge
Échalotes | echalotes, echalote, echal
Ail | ail
Poireaux | poireaux, poireau
Courgettes | courgettes, courgette, courg
Aubergines | aubergines, aubergine
Poivrons | poivrons, poivron
Concombre | concombre, concomb
Salade | salade, laitue, batavia, mache, roquette, salade verte, iceberg
Endives | endives, endive
Épinards | epinards, epinard, epin
Brocolis | brocolis, brocoli
Chou-fleur | chou fleur, choux fleurs, ch fleur
Chou | chou, chou rouge, chou blanc
Champignons | champignons, champignon, champ paris, champig
Avocats | avocats, avocat
Radis | radis
Betteraves | betteraves, betterave
Potiron | potiron, potimarron, butternut, courge
Céleri | celeri
Fenouil | fenouil
Navets | navets, navet
Persil | persil
Basilic | basilic
Coriandre | coriandre
Menthe | menthe
Gingembre | gingembre
Pommes | pommes, pomme, pom golden, pom gala, pomme gala, pomme golden, golden, pink lady
Poires | poires, poire
Bananes | bananes, banane, ban
Oranges | oranges, orange
Clémentines | clementines, clementine, mandarines, mandarine, clem
Citrons | citrons, citron
Citrons verts | citrons verts, citron vert
Pamplemousse | pamplemousse, pamplemousses
Fraises | fraises, fraise
Framboises | framboises, framboise
Myrtilles | myrtilles, myrtille
Raisin | raisin, raisins
Raisins secs | raisins secs, raisin sec
Kiwis | kiwis, kiwi
Mangue | mangue, mangues
Ananas | ananas
Melon | melon
Pastèque | pasteque
Pêches | peches, peche
Nectarines | nectarines, nectarine
Abricots | abricots, abricot
Cerises | cerises, cerise
Prunes | prunes, prune
Compote | compote, compotes, cpte pomme
Poulet | poulet, plt, filet poulet, filets poulet, esc poulet, escalope poulet, cuisse poulet, blc poulet, blanc poulet, aig poulet
Dinde | dinde, esc dinde, escalope dinde
Canard | canard, magret, magret canard
Steak haché | steak hache, steaks haches, stk hache, stk hch, steack hache, steak hach, viande hachee, vde hachee, bf hache, boeuf hache
Bœuf | boeuf, steak, entrecote, bavette, bourguignon, roti boeuf
Veau | veau
Porc | porc, cote porc, roti porc, filet mignon, echine
Agneau | agneau, gigot
Jambon | jambon, jamb, jbn, jambon blanc, jamb blc, jambon sup
Jambon cru | jambon cru, jamb cru, jambon sec
Lardons | lardons, lardon, allumettes fumees
Bacon | bacon
Saucisses | saucisses, saucisse, knacki, knack, chipolatas, chipo, merguez
Saucisson | saucisson
Chorizo | chorizo
Thon | thon, thon naturel
Saumon | saumon, pave saumon
Saumon fumé | saumon fume, saum fume
Cabillaud | cabillaud, dos cabillaud
Sardines | sardines, sardine
Maquereaux | maquereaux, maquereau
Crevettes | crevettes, crevette
Moules | moules
Surimi | surimi
Poisson pané | poisson pane, colin pane, poisson panes
Tofu | tofu
Chocolat | chocolat, choc noir, choc lait, tab choc, choc patissier
Cacao | cacao, chocolat poudre, nesquik
Pâte à tartiner | nutella, pate tartiner, pate a tartiner
Miel | miel
Confiture | confiture, conf fraise, conf abricot, confit fraise
Café | cafe, cafe moulu
Thé | the, the vert, the noir, infusion, tisane
Amandes | amandes, amande, amandes effilees, poudre amande
Noix | noix, cerneaux noix
Noisettes | noisettes, noisette
Noix de cajou | cajou, noix cajou
Cacahuètes | cacahuetes, cacahuete
Noix de coco râpée | noix coco, coco rapee
Olives | olives, olive
Cornichons | cornichons, cornichon
Pâte feuilletée | pate feuilletee, pate feuill, pte feuil, pate feuil
Pâte brisée | pate brisee, pte brisee
Pâte sablée | pate sablee
Pâte à pizza | pate pizza, pate a pizza
Bouillon | bouillon, bouillon cube, kub
Curry | curry
Paprika | paprika
Cumin | cumin
Cannelle | cannelle
Herbes de Provence | herbes provence, herbes de provence
Jus d'orange | jus orange, jus d orange, pur jus orange
Jus de fruits | jus, jus pomme, jus multifruits, nectar
"""
    /** Plats, encas et boissons tout prêts : de la nourriture, mais rarement un ingrédient de recette. Proposés sans être cochés. */
    private val READY = words("pizza, quiche, soupe, veloute, chips, glace, glaces, sorbet, biscuit, biscuits, bisc, cookies, gateau, gateaux, madeleines, bonbons, bonb, sandwich, taboule, carottes rapees, " +
        "nuggets, cordon bleu, croque, lasagnes bolog, hachis, paella, crepes, crepe, gaufres, tarte, tartelette, eclair, croissant, croissants, pain chocolat, pains chocolat, pain au chocolat, pains au chocolat, viennoiserie, frites, " +
        "coca, cola, soda, limonade, orangina, ice tea, sirop, eau, cristaline, evian, volvic, badoit, perrier, biere, vin, cidre, champagne, whisky, rhum, sauce, sce, vinaigrette, houmous, guacamole, tarama, terrine, pate campagne, " +
        "rillettes, mousse, flan, creme dessert, creme brulee, dessert, barre, barres, cereal bar, surgele, plat cuisine, poelee, nouilles, ramen, puree, coquille st jacques")
    /** Ce qui ne se mange pas, où que ce soit dans la ligne (« gel douche amande », « croquettes chat poulet »). */
    private val NOT_FOOD = words("sac, sacs, sachet caisse, cabas, lessive, assouplissant, adoucissant, shampooing, shampoing, shamp, shp, apres shampooing, gel douche, gel dche, gd, douche, savon, deodorant, deo, dentifrice, dentif, " +
        "brosse, brosses, bross, rasoir, rasoirs, mousse raser, coton, cotons, mouchoir, mouchoirs, papier, pap toil, pq, ph, essuie, essuie tout, sopalin, eponge, eponges, liquide vaisselle, liq vaiss, liq vais, vaisselle, vaiss, " +
        "lave vaisselle, tablettes lv, javel, nettoyant, nett, degraissant, detartrant, desodorisant, wc, poubelle, poub, film etirable, film alimentaire, alu, aluminium, cuisson papier, piles, pile, ampoule, ampoules, bougie, bougies, " +
        "couches, couche, lingettes, lingette, serviettes hygieniques, serv hyg, tampons, chat, chats, chien, chiens, croquettes, croq, litiere, patee, journal, magazine, livre, cahier, stylo, timbre, timbres, carte cadeau, bouquet, " +
        "plante, terreau, chaussettes, collants, tee shirt, creme mains, creme main, creme visage, creme solaire, creme jour, creme nuit, lait corps, lait corporel, lait demaquillant, demaquillant, maquillage, vernis, parfum, pansements, pansement, " +
        "doliprane, jouet, consigne, eco participation, eco part, barquette alu, gants, cirage, insecticide, anti moustique, preservatifs, bain bouche, verre a, assiettes, gobelets, serviettes papier, serviette, allumettes cuisine, charbon bois, essence, gazole")
    private fun words(s: String) = s.split(',').map { key(it) }.filter { it.isNotEmpty() }

    /** Mots d'un article, sans accents, au singulier (« PÂTES » reste distinct de « PÂTE »). */
    private fun split(s: String) = Text.norm(s.replace("œ", "oe").replace("Œ", "OE")).split(' ').filter { it.isNotEmpty() && it !in linking }.map { if (it == "pates") it else Text.singular(it) }
    private fun key(s: String) = split(s).joinToString(" ")
    private val foods: Map<String, String> = LinkedHashMap<String, String>().also { m ->
        FOODS.trim().lines().forEach { l -> val (name, w) = l.split(" | "); w.split(',').forEach { m.putIfAbsent(key(it), name) } }
    }
    private val foodWords = foods.keys.filter { ' ' !in it && it.length >= 5 }
    /** Mots courts où une seule lettre mal lue change tout : jamais cochés d'office quand ils ne sont pas seuls en tête. */
    private val ambiguous = setOf("from", "hv", "ban", "plt", "the", "mai", "comte", "golden", "orange", "champ", "epin", "uf", "sel", "ail", "menthe", "olive", "noix", "coco", "choc", "jus", "peche", "cafe", "cremes")
    /** Marques et mots de présentation qui peuvent précéder l'aliment. */
    private val before = words("u, bio, u bio, carrefour, crf, crf bio, auchan, leclerc, casino, monoprix, lidl, intermarche, itm, marque repere, reflets france, president, herta, fleury michon, fleury, danone, nestle, bonduelle, panzani, barilla, " +
        "lustucru, uncle bens, william saurin, d aucy, cassegrain, andros, bonne maman, elle vire, lactel, candia, yoplait, la laitiere, bjorg, alpro, saint eloi, st eloi, simpl, eco, eco+, pouce, filet, filets, lot, lots, bte, boite, paquet, pqt, " +
        "sachet, sct, bocal, brique, brq, bouteille, blle, barq, barquette, vrac, pf, le gaulois, loue, charal, bigard, petit navire, connetable, labeyrie, delpeyrat, mamie nova, st michel, harrys, jacquet, tribal, ferrero, lindt, milka, " +
        "poulain, cote d or, lu, bn, amora, maille, lesieur, puget, isigny, st moret, caprice, entremont, richesmonts, galbani, findus, picard, igloo, marie, sodebo, frais, fraiche, tradition, origine france, france, x, g, kg, cl, ml, l").flatMap { it.split(' ') }.toSet()

    private val price = Regex("""(?<![\d.,])-? ?\d{1,3} ?[.,] ?\d{2}(?!\d| ?%| ?kg| ?[gl]\b| ?[mc]l\b)(?: ?(?:€|e\b|eur\b|euros?\b))?""", RegexOption.IGNORE_CASE)
    private val misread = Regex("""\s{3,}(?=\S*\d)[^\p{L}]{2,9}(?:€|e)?\W*$""")
    private val negative = Regex("""(?:^|\s)[-–—] ?\d{1,3} ?[.,] ?\d{2}\b""")
    /** Poids ou nombre et prix à l'unité, sur la ligne qui suit l'article : « 0,845 kg x 1,99 €/kg », « 2 x 1,15 ». */
    private val detail = Regex("""^\W*(?:\d+(?:[.,]\d+)? ?(?:kg|g|l|pi[eè]ces?|u)?\s*[x×*à@]\s*\d+[.,]\s?\d{2}.*|\d+[.,]\d{3} ?kg.*|(?:prix|soit|dont)\b.*\d[.,]\d{2}.*)$""", RegexOption.IGNORE_CASE)
    private val total = Regex("""^(?:\*+ ?)?(?:total|tota1|t0tal|net a payer|a payer|reste a payer|montant (?:du|a|total|ttc)|sous total)\b(?! (?:frais|fruits|boucherie))""")
    private val payment = Regex("""\b(?:cb|carte (?:bancaire|bleue|bancair)|visa|mastercard|especes?|rendu|cheque|ticket resto|ticket restaurant|tickets? rest|titres? resto|sans contact|paiement|debit|autorisation)\b""")
    private val discount = Regex("""\b(?:remise|reduction|reduc|promo(?:tion)?|bon (?:de )?(?:reduction|achat)|avantage|fidelite|cagnott\w*|rabais|offert|immediat\w*|economies?)\b""")
    private val admin = Regex("""\b(?:tva|siret|siren|tel|telephone|ticket|caisse|caissier\w*|hotesse|merci|visite|bientot|horaires?|ouvert|magasin|articles?|nombre|date|heure|www|http|rue|avenue|bd|boulevard|cedex|facture|client|points|solde|taux|ttc|ht|numero|sas|sarl|hypermarche|supermarche|market|rcs|capital|vendeur|operateur|duplicata|garantie|echange|rembours\w*)\b""")
    private val euros = Regex("""\beuros?\b|€""")
    private val letters = Regex("""\p{L}{3}""")
    private val quantity = Regex("""\b\d+(?:[.,]\d+)? ?(?:kg|g|gr|l|cl|ml|pcs?|pi[eè]ces?|tr|tranches?|x|%|mg)\b|\bx ?\d+\b|\b\d+ ?x ?\d*\b|\b\d+\b|%""", RegexOption.IGNORE_CASE)

    fun parse(text: String): Result {
        // Colonne des prix à droite d'un grand blanc : même un prix mal lu (« 1, 291€ », « 2}; 10 ») montre que la ligne est un article
        val gaps = HashSet<Int>()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapIndexed { i, l ->
            val blurred = if (price.containsMatchIn(l)) null else misread.find(l)
            if (blurred != null) gaps += i
            (if (blurred != null) l.substring(0, blurred.range.first) else l).replace(Regex("""\s+"""), " ").trim()
        }
        val items = LinkedHashMap<String, Item>(); val aside = ArrayList<String>()
        var after = false
        lines.forEachIndexed { i, line ->
            val n = Text.norm(line)
            if (n.isEmpty()) return@forEachIndexed
            val isDetail = detail.matches(line)
            if (!isDetail && total.containsMatchIn(n)) { after = after || items.isNotEmpty(); aside += line; return@forEachIndexed }
            if (after) { aside += line; return@forEachIndexed }
            if (isDetail) return@forEachIndexed   // le prix de l'article juste au-dessus
            val priced = i in gaps || price.containsMatchIn(line)
            // « BANANES » puis « 0,845 kg x 1,99 €/kg 1,68 » : le prix est sur la ligne suivante
            val pricedBelow = !priced && lines.getOrNull(i + 1)?.let { detail.matches(it) } == true
            val label = price.replace(line, " ").replace(Regex("""[€*#|_~=<>«»"“”]+"""), " ").replace(Regex("""\s+"""), " ").trim(' ', '.', ',', '-', ':', ';', '\'')
            val words = split(quantity.replace(label, " ")).filter { it.any(Char::isLetter) }
            if (negative.containsMatchIn(line) || discount.containsMatchIn(n) || payment.containsMatchIn(n) || !letters.containsMatchIn(label) || words.isEmpty()) { aside += line; return@forEachIndexed }
            if (has(words, NOT_FOOD)) { aside += line; return@forEachIndexed }
            val hit = find(words)
            val hasPrice = priced || pricedBelow
            // Sans prix : titre de rayon, adresse, ou prix mal lu ; gardé seulement si toute la ligne est un aliment connu
            if (!hasPrice && (hit == null || hit.fuzzy || hit.at > 0 || admin.containsMatchIn(n) || euros.containsMatchIn(line))) { aside += line; return@forEachIndexed }
            if (hit == null && admin.containsMatchIn(n)) { aside += line; return@forEachIndexed }
            val ready = hit == null && has(words, READY) || hit != null && READY.any { r -> val p = r.split(' '); (0..hit.lead).any { at -> starts(words.drop(at), p) && (at < hit.lead || p.size >= hit.size) } }
            val item = when {
                ready -> Item(label, pretty(label), false, "tout prêt ou boisson")
                hit == null -> Item(label, pretty(label), false, "pas reconnu")
                hit.fuzzy -> Item(label, hit.name, false, "lecture incertaine")
                !hasPrice -> Item(label, hit.name, false, "prix non lu")
                hit.at > 0 || hit.weak -> Item(label, hit.name, false, "à vérifier")
                else -> Item(label, hit.name, true, null)
            }
            val k = Text.norm(item.name)
            val old = items[k]
            if (old == null || (item.checked && !old.checked)) items[k] = item
        }
        return Result(items.values.toList(), aside)
    }

    /** [lead] : mots de présentation passés ; [at] : mots inconnus avant l'aliment ; [size] : mots du nom reconnu. */
    private class Hit(val name: String, val lead: Int, val at: Int, val size: Int, val fuzzy: Boolean, val weak: Boolean)

    private fun find(words: List<String>): Hit? {
        val lead = words.indexOfFirst { it !in before }.let { if (it < 0) return null else it }
        // Un nom de plusieurs mots peut commencer par un mot de présentation (« filet mignon »)
        for (start in words.indices) for (n in minOf(4, words.size - start) downTo 1) {
            if (start < lead && n == 1) continue
            val k = words.subList(start, start + n).joinToString(" ")
            val name = foods[k] ?: continue
            return Hit(name, start, maxOf(0, start - lead), n, false, k in ambiguous && words.size > start + 1)
        }
        // Une lettre mal lue par l'appareil : proposé, jamais coché
        for (start in lead until minOf(words.size, lead + 2)) {
            val w = words[start]
            if (w.length < 5) continue
            val near = foodWords.firstOrNull { it.length in w.length - 1..w.length + 1 && Lexicon.distance(w, it, 1) <= 1 } ?: continue
            return Hit(foods.getValue(near), start, start - lead, 1, true, true)
        }
        return null
    }

    private fun starts(w: List<String>, p: List<String>) = w.size >= p.size && p.indices.all { w[it] == p[it] }
    private fun has(words: List<String>, list: List<String>) = list.any { k -> val p = k.split(' '); words.indices.any { starts(words.drop(it), p) } }

    /** « PIZZA 4 FROMAGES 380G » → « Pizza 4 fromages ». */
    private fun pretty(label: String): String = Regex("""\b\d+(?:[.,]\d+)? ?(?:kg|g|gr|l|cl|ml)\b""", RegexOption.IGNORE_CASE).replace(label, " ").replace(Regex("""\s+"""), " ").trim().lowercase()
        .replaceFirstChar { it.uppercase() }.take(40).trim()
}
