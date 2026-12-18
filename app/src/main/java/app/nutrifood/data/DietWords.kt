package app.nutrifood.data

/**
 * Mots qui trahissent un allergène, de la viande ou du miel dans une ligne d'ingrédient. Une seule table pour l'appli et
 * le site : web/tools/build-data.mjs la copie dans web/js/dietwords.gen.js. Après un changement : MAJ_VALEURS=1 (ValeursTest),
 * puis build-data.
 * « CLÉ: a, b » = mots ou suites de mots (sans accents, au singulier) ; « CLÉ!: … » = ce qui y ressemble sans en être.
 * En cas de doute, mieux vaut signaler à tort qu'oublier.
 */
object DietWords {
    const val MEAT = "MEAT"
    const val HONEY = "HONEY"

    private val SOURCE = """
GLUTEN: farine, ble, froment, pain, pate, semoule, couscous, boulgour, boulghour, bulgur, orge, seigle, epeautre, kamut, freekeh, triticale, avoine, muesli, chapelure, panure, panko, breadcrumb, biscuit, biscotte, brioche, baguette, ciabatta, focaccia, pita, naan, chapati, lavash, matza, matzo, matzah, crouton, crostini, toast, bun, bagel, bretzel, pretzel, muffin, croissant, cookie, cracker, speculoo, gateau, genoise, cake, spaghetti, spaghettini, macaroni, penne, fusilli, tagliatelle, tagliolini, farfalle, linguine, vermicelle, vermicelli, rigatoni, ravioli, raviole, tortellini, tortelloni, cannelloni, fettuccine, fettuccini, bucatini, orecchiette, ditalini, trofie, conchiglie, pappardelle, orzo, crozet, knodel, gnocchi, lasagne, nouille, noodle, ramen, udon, soba, wonton, gyoza, tortilla, crepe, gaufre, phyllo, filo, feuille brick, seitan, gluten, malt, biere, stout, sauce soja, shoyu, hoisin, teriyaki, miso, guinness, nudel, fideua, pennette, coquillette, fond tarte, oreo, graham, quenelle, brick, brik, kadaif, kadayif, tempura, bechamel, mornay, vegemite, crumble, worcestershire, worcester, maultaschen, galette maria, galleta, vainilla, pavesini, savoiardi, ostie, hostie, rougag, melange pancake, preparation pancake, injera, scone, bao, strudel, streusel, tarte feuilletee, quiche
GLUTEN!: sucre semoule, pate arachide, pate amande, pate curry, pate tomate, pate sesame, pate piment, pate crevette, pate haricot, pate tamarin, pate fruit, pate datte, pate anchois, pate noisette, pate soja, pate achiote, pate riz, farine riz, farine mais, farine sarrasin, farine ble noir, farine chataigne, farine pois chiche, farine manioc, farine coco, farine tapioca, farine soja, farine millet, farine teff, farine quinoa, farine lentille, farine sorgho, farine igname, farine amande, ble noir, semoule mais, semoule riz, tortilla mais, nouille riz, vermicelle riz, galette riz
MILK: lait, beurre, creme, fromage, yaourt, yogourt, yoghourt, yogur, yogurt, lactose, lactoserum, babeurre, buttermilk, milk, butter, cream, cheese, leche, ghee, smen, mozzarella, mozzarelle, muzzarella, fiordilatte, burrata, bocconcini, stracciatella, parmesan, parmezan, parmigiano, parmeggiano, parmigiana, grana, pecorino, gruyere, emmental, emmenthal, emmentaler, comte, beaufort, feta, mascarpone, ricotta, cacioricotta, caciotta, caciocavallo, cacio, scamorza, provola, provolone, provolon, stracchino, crescenza, taleggio, fontina, asiago, gorgonzola, montasio, bitto, casera, castelmagno, roquefort, bleu auvergne, fourme ambert, stilton, reblochon, raclette, tomme, cantal, salers, laguiole, morbier, munster, maroille, livarot, epoisse, vacherin, brie, camembert, coulommier, chaource, chevre, crottin, brousse, brocciu, saint marcellin, saint nectaire, cancoillotte, gouda, edam, mimolette, maasdammer, leerdammer, appenzell, appenzeller, sbrinz, tilsit, schabziger, bierkase, limburger, bryndza, halloumi, paneer, panir, chenna, kashkaval, kefalotyri, graviera, cheddar, colby, monterey, cotija, oaxaca, velveeta, manchego, mahon, idiazabal, queso, quesillo, cuajada, skyr, faisselle, petit suisse, quark, boursin, philadelphia, philadelphie, kefir, lassi, ayran, labneh, smetana, khoa, khoya, dahi, ayib, ackawi, ashta, chantilly, bechamel, besciamella, caseine, pesto, nutella, toffee, dulce leche, cesar, chocolat blanc, mornay, lemon curd, kinder, ferrero, cool whip, gex, sainte maure, cajeta, manjar, fleurette, ranch, melange pancake, preparation pancake
MILK!: beurre cacahuete, beurre arachide, beurre amande, beurre noix, beurre cajou, beurre sesame, beurre cacao, beurre karite, beurre coco, beurre vegetal, beurre vegan, lait coco, lait amande, lait soja, lait avoine, lait riz, lait cajou, lait noisette, lait vegetal, lait vegetalien, lait vegan, creme coco, creme soja, creme avoine, creme riz, creme cajou, creme vegetale, creme vegetalienne, creme vegan, creme tartre, creme balsamique, creme cassis, cream tartar, yaourt soja, yaourt coco, yaourt vegetal, yaourt vegetalien, fromage vegan, fromage vegetal, fromage vegetalien, fromage tete, fromage porc, beurre escargot, mozzarella vegan, parmesan vegan, parmesan vegetalien, chevre sauvage, viande chevre, fleurette brocoli, fleurette chou, fleurette romanesco
EGGS: oeuf, egg, mayonnaise, mayo, meringue, albumen, sabayon, aioli, ailoli, sauce tartare, hollandaise, bearnaise, creme anglaise, creme patissiere, custard, macaron, genoise, savoiardi, biscuit cuillere, brioche, pandoro, panettone, cesar, lemon curd, remoulade, quenelle, crepe, gaufre, surimi, nougat, melange pancake, preparation pancake, vainilla, pavesini
EGGS!: mayonnaise vegan, mayonnaise vegetalienne, mayonnaise vegetale, mayo vegan, oeuf lompe, oeuf lump, oeuf saumon, oeuf truite, oeuf cabillaud, oeuf poisson, oeuf capelan, farine crepe
NUTS: noix, amande, noisette, cajou, cashew, pistache, pecan, macadamia, praline, pralin, nougat, frangipane, massepain, marzipan, amaretti, gianduja, nutella, turron, touron, orgeat, marcona, mandorle, badam, macaron, frangelico, amaretto, ferrero, pesto, dukkah, duqqa, ajo blanco, fruits a coque, fruit a coque
NUTS!: noix coco, noix muscade, noix saint jacques, noix veau, noix porc, noix jambon, noix boeuf, noix palme, noix kola, noix beurre, noix ginkgo, gite noix, noix lavage, amande mer, courge noix beurre
PEANUTS: arachide, cacahuete, cacahuate, peanut, satay
SOY: soja, soy, soya, shoyu, tofu, miso, edamame, tempeh, tempe, tamari, natto, nattomoto, okara, yuba, doenjang, doubanjiang, gochujang, hoisin, teriyaki, ponzu, tausi, kecap, kinako, tvp, sillao, proteine vegetale texturee, proteine texturee
FISH!: bar pomme, bar noix, bar framboise, nanaimo bar, fumet boi, fumet hickory, fumet liquide, fumet hickory liquide
FISH: poisson, saumon, salmon, thon, tuna, cabillaud, morue, anchois, anchoi, anchoa, anchovy, sardine, pilchard, maquereau, mackerel, makerel, truite, omble, colin, lieu jaune, lieu noir, merlu, merluza, merluche, merlan, hareng, herring, kipper, rollmop, dorade, daurade, pagre, pageot, pagelle, bar, loup mer, filet loup, perche, perchaude, sandre, brochet, carpe, tanche, silure, barbotte, barbue, tilapia, panga, fletan, halibut, turbot, sole, limande, plie, carrelet, raie, lotte, baudroie, rascasse, scorpene, sebaste, rouget, grondin, mulet, saint pierre, congre, anguille, murene, lamproie, eglefin, aiglefin, haddock, espadon, bonite, katsuobushi, dashi, niboshi, marlin, mahi mahi, vivaneau, snapper, merou, barracuda, requin, petite roussette, filet roussette, saumonette, eperlan, eulachon, sprat, capelan, stockfish, stoccafisso, baccala, bacalao, bacalhau, mojama, caviar, lump, tarama, poutargue, boutargue, bottarga, esturgeon, surimi, kanikama, nuoc mam, nam pla, garum, colatura, worcestershire, worcester, bouillabaisse, fruit mer, bonga, dryfish, lutefisk, gianchetti, pescado, pesce, kamaboko, dentex, brandade, gefilte, platessa, chinchard, fumet, cesar, machoiron, capitaine, gobie, oeuf lompe, oeuf lump, missoltini, lingue
CRUSTACEANS: crevette, shrimp, scampi, gambas, gamba, crabe, crab, tourteau, araignee mer, centolla, homard, langouste, langoustine, ecrevisse, crayfish, craiefish, cigale mer, krill, crustace, bisque, fruit mer, bagoong, terasi, belacan, kerupuk, surimi, kanikama, squille, cigale
MOLLUSCS: moule, huitre, calmar, calamar, calamari, chipiron, encornet, seiche, sepia, sepionet, poulpe, pieuvre, pulpo, palourde, clam, vongole, coque, coquille, coquillage, saint jacques, petoncle, praire, bulot, bigorneau, buccin, ormeau, lambi, telline, couteau mer, escargot, limace, encre seiche, fruit mer, cholga, choro, chorito
MOLLUSCS!: moule tarte, moule gateau, moule cake, moule pain, moule muffin, moule bundt, seul moule, pomme terre coque, moule croute, moule rond, moule carre, moule manque, moule charlotte, moule silicone, moule demontable, moule beurre, beurre moule, farine moule, sucre moule, huile moule, chapelure moule, graisser moule, beurrer moule, fariner moule, moule 20, moule 22, moule 24, moule 26, coque pizza, coque biscuit, coque chocolat, coque pain, coque noix, noix coque, fruit coque, oeuf coque, pistache coque, arachide coque, cacahuete coque, coquille oeuf, oeuf coquille, coquille noix, noix coquille, coquille tarte, coquille taco, coquille pate, forme coquille, pate coquille, forme coquille, coquille taco, coquille cannoli, coquille penne, coquille ou penne, debris coquille, en coquille, coquille tarte, coquille boulette, autre coquille
SESAME: sesame, tahini, tahin, tahina, houmous, hummus, halva, gomasio, goma dare, furikake, shichimi, gingely, dukkah, duqqa, zaatar, zahtar
MUSTARD: moutarde, mustard, dijon, sarson, piccalilli, mayonnaise, cesar, remoulade, savora, vinaigrette, sauce tartare
CELERY: celeri, celery, mirepoix, cube bouillon, bouillon cube, cube maggi, maggi, bouillon legume, court bouillon
SULPHITES: vin, vinaigre, sulfite, champagne, prosecco, cava, marsala, madere, porto, xere, jerez, sherry, vermouth, cidre, wine, vinegar, riesling, chablis, muscadet, chianti, beaujolais, abricot sec, abricot seche, sultanine, vinaigrette
LUPIN: lupin
MEAT: viande, volaille, poulet, poularde, poule, chapon, coq, cappone, pollo, chicken, turkey, canard, caneton, magret, aiguillette, confit oie, oie, dinde, dindon, dindonneau, pintade, caille, pigeon, ramier, faisan, perdrix, perdri, perdreau, autruche, gesier, giblet, boeuf, beef, bovin, buffle, bison, veau, taureau, bifteck, steak, entrecote, rumsteck, rumpsteak, rosbif, roastbeef, flanchet, paleron, macreuse, bavette, gite noix, gite boeuf, jarret, brisket, sirloin, onglet, tournedos, aloyau, pastrami, porc, porcelet, cochon, cerdo, pork, ham, gammon, sanglier, marcassin, plat cote, cote levee, cotelette, surcotelette, travers porc, echine, jambon, jambonneau, lard, lardo, lardon, bacon, panceta, pancetta, poitrine fumee, ventreche, guanciale, speck, prosciutto, coppa, bresaola, bressaola, bresi, capicola, salami, salame, salamelle, salamella, soppressata, pepperoni, nduja, mortadelle, mortadella, chorizo, choricero, longaniza, longganisa, linguica, saucisse, saucisson, sausage, salchichon, salsiccia, lucanica, luganega, kielbasa, kolbasz, kolbassa, krakauer, bratwurst, knackwurst, wurst, knack, knacki, cervelas, merguez, sucuk, morcilla, butifarra, boudin, andouille, andouillette, chipolata, hot dog, charcuterie, rillette, pate foie, pate campagne, foie, rognon, abat, tripe, gras double, panse, caillette, ris veau, cervelle, langue boeuf, langue veau, moelle, os, couenne, chicharron, saindoux, strutto, lstrutto, manteca, suif, crepine, gelatine, aspic, museau, carcasse, hachis, gigot, escalope, schnitzel, poitrine, filet mignon, cuisse, pilon, aile, agneau, mouton, cabri, chevreau, viande chevre, chevreuil, cerf, venaison, gibier, lievre, lapin, castor, ragondin, dromadaire, iguane, crocodile, grenouille, biltong, charqui, jerky, kebab, spam, bovril, viandox, corned, demi glace, fond brun, insecte, criquet, guimauve, marshmallow, chamallow, presure, cochenille, carmin, jamon, diot, coquelet, faux filet, oreille, joue, sang, fourmi, chenille, tortue, kassler, kasseler, missoltini, pot feu, cheval, galantine, cassoulet, chili con carne, yakitori
MEAT!: pois pigeon, dal pigeon, haricot pigeon, lait caille, creme caille, fromage caille, yaourt caille, caille soja, caille lait, caille fromage, caille paneer, oeuf caille, oeuf poule, oeuf poulet, oeuf canard, oeuf oie, tomate coeur boeuf, tomate boeuf, gelatine agar, yeux grenouille, pied mouton, gelatine vegetale, substitut viande, substitut poulet, similicarne, bacon imitation, imitation bacon, fausse charcuterie, steak soja, saucisse soja, aile papillon, mozzarella buffle, lait buffle, graisse buffle, aspic vegetal, haricot lard, racine guimauve, presure microbienne, oreille mais, oreille bois, oreille judas, oreille aman, orange sang, sang orange, a cheval, cassoulet vegetarien, cassoulet vegetal, cassoulet vegan
HONEY: miel, honey
"""

    class Entry(val key: String, val words: List<String>)

    private val not = HashMap<String, MutableList<List<String>>>()
    private val byFirst: Map<String, List<Entry>> = HashMap<String, MutableList<Entry>>().also { map ->
        SOURCE.trim().lines().forEach { line ->
            val (key, list) = line.split(":", limit = 2)
            list.split(",").map(Text::words).filter { it.isNotEmpty() }.forEach { w ->
                if (key.endsWith("!")) not.getOrPut(key.dropLast(1)) { ArrayList() }.add(w) else map.getOrPut(w[0]) { ArrayList() }.add(Entry(key, w))
            }
        }
    }

    private val plantBased = setOf("vegetal", "vegetale", "vegetarien", "vegetarienne", "vegetalien", "vegetalienne", "vegan", "vegane", "veggie")
    private val animals = setOf(MEAT, "FISH", "CRUSTACEANS", "MOLLUSCS")

    /** Ce que contient une ligne d'ingrédient : noms d'[Allergen], [MEAT] (viande, poisson, fruits de mer) et [HONEY]. */
    fun find(line: String): Set<String> {
        val w = Text.words(line)
        val out = HashSet<String>()
        w.forEachIndexed { i, first ->
            byFirst[first]?.forEach { e ->
                if (e.key in out && (e.key !in animals || MEAT in out)) return@forEach
                if (!Text.matchesAt(w, e.words, i)) return@forEach
                if (not[e.key].orEmpty().any { ex -> ex.indices.any { k -> Text.matchesAt(w, ex, i - k) } }) return@forEach
                // « saucisse végétale », « jambon (végétarien) »
                val end = i + e.words.size
                if (e.key in animals && (end until minOf(end + 2, w.size)).any { w[it] in plantBased }) return@forEach
                out += e.key
                if (e.key in animals) out += MEAT
            }
        }
        return out
    }

    /** Texte et mots-clés d'un ingrédient ; un mot-clé déjà dans le texte (« poulet » pour « œufs de poulet ») n'ajoute rien et tromperait. */
    fun line(l: IngLine): String {
        val w = Text.words(l.text)
        return (listOf(l.text) + l.keys.filterNot { w.containsAll(Text.words(it)) }).joinToString(" ; ")
    }

    private val meatless = Regex("sans viande|seitan|tofu|soja|falafel|agar|v[ée]g[ée]t|vegan|cioccolato|chocolat", RegexOption.IGNORE_CASE)

    /**
     * Le titre trahit parfois ce que la liste d'ingrédients oublie (« Poisson au guazzetto » sans poisson dans la liste).
     * Pas le gluten (« pain de viande », « pain sans gluten »), ni les plats qui imitent la viande.
     */
    fun findInTitle(title: String): Set<String> =
        find(title) - "GLUTEN" - (if (meatless.containsMatchIn(title)) animalKeys else emptySet())
    private val animalKeys = animals + setOf("MILK", "EGGS", HONEY)

    private val optional = Regex("facultati[fv]|optionnel|en option", RegexOption.IGNORE_CASE)
    private val choice = Regex("""(^|\s)ou\s""", RegexOption.IGNORE_CASE)
    private val plant = Regex("légume|vég[ée]ta|vegan|agar|champignon|citron|airelle|tofu|soja|[àa] la place", RegexOption.IGNORE_CASE)
    /** « bouillon de poulet ou de légumes », « jambon (facultatif) » : on peut s'en passer. Pas « viande hachée (bœuf, agneau ou porc) ». */
    fun avoidable(line: String): Boolean = optional.containsMatchIn(line) || (choice.containsMatchIn(line) && plant.containsMatchIn(line))
}
