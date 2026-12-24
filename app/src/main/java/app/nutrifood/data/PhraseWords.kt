package app.nutrifood.data

/**
 * Mots pour comprendre une phrase (« un truc chaud et rapide sans four », « 2 œufs et un café »). Une seule table pour l'appli et
 * le site : web/tools/build-data.mjs la copie dans web/js/phrase.gen.js. La lecture elle-même est dans [RecipePhrase] et [MealPhrase],
 * avec leurs jumeaux dans web/js/phrase.js. Tout est sans accents, en minuscules. Après un changement : MAJ_PHRASES=1 (PhraseParityTest), puis build-data.
 */
object PhraseWords {
    /**
     * PROTEGE : mots qui forment un aliment ou un plat, à ne pas couper (« chocolat chaud » n'est pas une demande de plat chaud).
     * REGLE critère | motif : adjectifs et demandes, dans l'ordre ; ce qui est reconnu est retiré de la phrase.
     * ALLERGENE clé | noms (« * » : ne désigne jamais un aliment voulu) ; GROUPE clé | nom affiché | mots qui le demandent | ingrédients visés ;
     * OUTIL clé | nom | mots | motif cherché dans les étapes ; GENRE clé | mots ; CUISINE origine | autres mots ; VIDE : mots sans information.
     */
    const val SOURCE = """
PROTEGE | noix de saint jacques, coquilles saint jacques, coquille saint jacques, saint jacques, chocolat chaud, chocolats chauds, vin chaud, chevre chaud, chevres chauds, hot dog, cafe glace, the glace, marrons glaces, marron glace, creme glacee, sucre glace, creme fraiche, creme legere, fromage frais, fromages frais, pates fraiches, pate fraiche, basilic frais, poisson frais, saumon frais, oignon frais, ail frais, thon frais, gingembre frais, coriandre fraiche, menthe fraiche, fruits frais, epinards frais, petits fours, petit four, pain d epice, pain d epices, pain perdu, pain de mie, pain de viande, cocotte minute, steak minute, sauce soja, sauce tomate, sauce piquante, fruits de mer, fruit de mer, yaourt grec, yaourt a la grecque, creme anglaise, creme chantilly, creme patissiere, chou chinois, beurre sale, caramel beurre sale, quatre quarts, petits pois, petit pois, petit dejeuner, petits suisses, petit suisse, riz cantonais, soupe au lait, the vert, sale sucre, sucre sale, chaud froid, viande rouge, viandes rouges, viande blanche, viandes blanches, viande de porc, viande de boeuf, viande hachee, viande de veau, viande de cheval, beurre d arachide, matiere grasse, matieres grasses
NEGATION | sans (?:aucune? |la moindre |une )?(?:traces?|gouttes?|pointe|miette) (?:de|d|du|des)|pas (?:le )?droit (?:au|aux|a la|a l|a)|horreur (?:de la|de l|du|des|de|d)|(?:retire[rz]?|enleve[rz]?|supprime[rz]?|remplace[rz]?|bannir|proscrire|arrete[rz]?)(?: le| la| les| l)?|(?:digere|digerons|tolere|tolerons)(?:nt)? (?:tres )?mal(?: (?:le|la|les|l))?
NEGATION | (?:je |j |on |nous |il |elle )?(?:suis |est |sommes )?(?:n )?(?:ai |a |avons )?(?:une? )?(?:tres |fortement |severement |gravement )?(?:all?ergiques?|intoll?erante?s?|intoll?erances?|all?ergies?)(?: (?:severes?|graves?|fortes?|legeres?|alimentaires?|connues?|severement|gravement|fortement|aussi|surtout|notamment|est|sont|c))*(?: (?:a la|a l|aux?|a))?
NEGATION | (?:je |j |on |nous )?(?:n )?(?:aime|aimons|mange|mangeons|supporte|supportons|digere|digerons|veux|veut|ai|a)s? pas(?: de| d| le| la| les| l| du| des)*|(?:je |on )?(?:deteste|hais)
NEGATION | sans (?:aucune?|pas de|du tout de)|(?:pas|jamais|plus) (?:de|d|du|des)|hors|hormis|sauf|excepte|exclure|evite[rz]?|aucune?|zero|sans (?:le |la )?(?:moindre|une? seule?)|(?:prive|depourvu|exempt|denue|interdit)e?s? (?:de|d|du|des)|(?:interdiction|eviction) (?:de|d|du|des)|(?:s|ss|0)(?= (?:gluten|lactose|lait|oeufs?|arachides?|noix|sucre|viande))|non(?= laitiere?s?)|supporten?t? (?:tres )?mal(?: (?:le|la|les|l))?
AVEC | sans (?:oublier|hesiter|faute)|pourquoi pas
REGLE IGNORE | avec ou sans (?:de |d )?[a-z_]+
REGLE IGNORE | (?:sans|pas|ni) (?:trop |tres )(?:epice|piment|relev|piquant)[a-z]*
REGLE IGNORE | pour (?:un |une |les |des |mon |ma |femmes? )?(?:bebes?|enceintes?|diabetiques?|sportifs?)|d (?:hiver|ete|automne|anniversaire)|de printemps|reconfortante?s?|rassasiante?s?|equilibree?s?|saine?s?
REGLE IGNORE | (?:sans|pas) (?:trop|exces) (?:de |d )(?!temps)[a-z_]+|(?:pas|sans|ni) trop sucree?s?|peu sucree?s?|peu de (?!temps|calories|gras|matiere)[a-z_]+
REGLE IGNORE | (?:plus|au moins|minimum) (?:de |d )?(?:\d+ ?(?:h|heures?|min|mn|minutes?)|une heure)(?: \d+)?
REGLE IGNORE | (?:pour )?(?:\d+|une|deux|trois|quatre|cinq|six|huit|dix|douze) (?:personnes?|parts?|convives|portions?)
REGLE IGNORE | (?:pas cheres?|pas chers?|bon marche|economiques?|petit budget|halal|casher|cacher|kasher)
REGLE KCAL | (?:a |de |en |avec )*(?:moins de|max|maximum|sous|pas plus de)? ?(\d{1,4}) ?(?:kcal|calories|cal)(?: (?:max|maximum|par part|par personne))*
REGLE MAXING | (?:avec )?(?:moins de |max |maximum |pas plus de )?(\d{1,2}|trois|quatre|cinq|six) ingredients?(?: (?:max|maximum|seulement|au plus))*
REGLE SIMPLE | (?:avec )?(?:peu d ingredients|pas (?:trop )?complique[es]*|sans prise de tete)|(?:tres |super |hyper |assez )?(?:faciles?|simples?)(?: a (?:faire|preparer|cuisiner))?
REGLE FAST | (?:pas (?:trop |beaucoup )?(?:de |le )temps|pas (?:trop )?longu?e?s?|peu de temps)(?: a (?:faire|preparer))?|(?:tres |super |hyper |assez |plutot |le plus )*(?:rapides?|rapidement|rapido|vite faits?(?: bien faits?)?|vite|express|en vitesse)(?: a (?:faire|preparer|cuisiner))?
REGLE LIGHT | (?:pas (?:trop |tres )?(?:lourde?s?|gras|grasses?|caloriques?))|(?:peu|faibles?|pauvres?|sans (?:trop|beaucoup)) (?:de |d |en )?(?:calories|caloriques?|gras|matieres? grasses?)|(?:tres |super |assez |plutot |un peu )*(?:legere?s?|light|dietetiques?|minceur)
REGLE IGNORE | pas (?:trop |tres |assez )?(?:proteinee?s?|legere?s?|simples?|faciles?|rapides?|vegetarien(?:ne)?s?|vegan[es]*|vegetalien(?:ne)?s?)|(?:non |anti )(?:vegetarien(?:ne)?s?|vegan[es]*|vegetalien(?:ne)?s?)
REGLE PROTEIN | (?<!sans )(?<!pas de )(?:tres |super |bien |hyper )?(?:proteinee?s?|hyperproteinee?s?)|(?:riches?|plein|beaucoup|bourree?s?|max|source) (?:en |de |d |avec )*proteines?|avec (?:beaucoup de |plein de |des |de la )?proteines?
REGLE VEGETARIAN | vegetarien(?:ne)?s? ou (?:vegan[es]*|vegetalien(?:ne)?s?)|(?:vegan[es]*|vegetalien(?:ne)?s?) ou vegetarien(?:ne)?s?
REGLE VEGAN | (?:100 )?(?:vegetalien(?:ne)?s?|vegan[es]*)|sans (?:aucun )?produits? (?:d origine )?anima(?:l|ux)(?:es?)?
REGLE VEGETARIAN | vegetarien(?:ne)?s?|vege|veges|veggie|(?:sans|pas de|ni) viandes?(?: (?:ni|et|ou) (?:de )?poissons?)?
REGLE NOCOOK | sans (?:rien (?:faire )?)?(?:cuisson|cuire)|pas (?:de cuisson|besoin de cuire)|sans (?:rien )?faire cuire
REGLE COLD | (?:pas|non) (?:trop )?chaud(?:e|s|es)?|(?<!pas )(?<!pas trop )(?<!non )(?:bien |plutot |servie?s? )*(?:froid|froide|froids|froides|rafraichissante?s?|glacees?|(?<=truc |chose |de |et |dessert |plat |repas |soupe |boisson |entree |salade |tres |, )(?:fraiches?|frais|glaces?))
REGLE HOT | (?:pas|non) (?:trop )?(?:froid|froide|froids|froides)|(?:bien |plutot |tres |servie?s? |tout )*(?:chaude?s?|rechauffante?s?)|qui (?:me |nous )?rechauffe
REGLE SWEET | (?:un truc|quelque chose|envie|plat|chose|repas|recette) (?:de |d )?sucree?s?|sucrees?
REGLE SALTY | (?:un truc|quelque chose|envie|plat|chose|repas|recette) (?:de |d )?salee?s?|salees?|pas (?:de )?sucree?s?
ALLERGENE GLUTEN | gluten*, ble, froment, farine ble, coeliaque*, celiaque*, cereale gluten*
ALLERGENE MILK | lait, lactose*, laitage, produit laitier, laitier, aplv*, lait vache, lait chevre, lait brebis, proteine lait, caseine*, lactoserum
ALLERGENE EGGS | oeuf, jaune oeuf, blanc oeuf, oeuf cru, oeuf entier, euf, eufs
ALLERGENE NUTS | fruit coque, noix, noisette, amande, pistache, cajou, noix cajou, noix pecan, pecan, macadamia, noix macadamia, fruit sec coque
ALLERGENE NUTS+PEANUTS | fruit sec
ALLERGENE PEANUTS | arachide, cacahuete, cacahouete, beurre cacahuete, beurre arachide, beurre cacahouete, pate arachide, huile arachide
ALLERGENE SOY | soja, soya, sauce soja, tofu, tempeh
ALLERGENE FISH | poisson
ALLERGENE CRUSTACEANS | crustace, crevette, crabe, homard, langoustine, langouste, gambas, gamba, ecrevisse
ALLERGENE CRUSTACEANS+MOLLUSCS | fruit mer
ALLERGENE MOLLUSCS | mollusque, coquillage, saint jacques, noix saint jacques, coquille saint jacques, moule, huitre, calamar, calmar, poulpe, seiche, escargot
ALLERGENE SESAME | sesame, tahini, tahin, graine sesame, huile sesame
ALLERGENE MUSTARD | moutarde
ALLERGENE CELERY | celeri
ALLERGENE SULPHITES | sulfite*
ALLERGENE LUPIN | lupin
GROUPE FROMAGE | Fromage | fromage | fromage, cheese, mozzarella, parmesan, parmigiano, pecorino, grana, gruyere, emmental, emmenthal, comte, beaufort, cantal, feta, ricotta, mascarpone, chevre, roquefort, gorgonzola, bleu auvergne, cheddar, provolone, provola, scamorza, fontina, camembert, brie, reblochon, raclette, tomme, halloumi, paneer, queso, manchego, edam, gouda, burrata, philadelphia, asiago, taleggio, caciocavallo, stracchino, munster, mimolette, cancoillotte
GROUPE PORC | Porc | porc, cochon, charcuterie, viande porc | porc, porcelet, cochon, jambon, jambonneau, lard, lardo, lardon, bacon, pancetta, guanciale, saucisse, saucisson, chorizo, salami, mortadelle, speck, prosciutto, coppa, boudin, andouille, andouillette, rillette, rillon, chair saucisse, saindoux, panceta, longaniza, morcilla, soppressata, nduja, chipolata, cervela, ham, pork, gelatine, poitrine fumee, sobrasada, cotechino, luganega, salsiccia, serrano, bayonne, cappicola, travers, echine, pate foie, pate campagne, tocino, cotenne, couenne
GROUPE ALCOOL | Alcool | alcool, alcoolise | alcool, vin, rhum, biere, cidre, cognac, armagnac, whisky, whiskey, bourbon, vodka, gin, tequila, mezcal, kirsch, calvado, marsala, porto, madere, xere, sherry, champagne, prosecco, cava, liqueur, cointreau, grand marnier, amaretto, kahlua, limoncello, vermouth, martini, pastis, ouzo, sake, mirin, grappa, brandy, eau vie, schnaps, cachaca, pisco, triple sec, stout, guinness, campari, aperol, baileys, chartreuse, absinthe, anisette, sangria, curacao, frangelico, maraschino, aguardiente, noilly, vinho
GROUPE SUCRE | Sucre | sucre, sucre ajoute, miel sucre | sucre, cassonade, vergeoise, miel, sirop, melasse, caramel, confiture, chocolat, bonbon, nutella, sugar, dulce leche, glucose, fructose, lait concentre sucre, gelee groseille, panela, rapadura, marmelade, guimauve, nougat, praline
GROUPE PIMENT | Piment | piment, epice, epicee, pimente, pimentee, piquant, piquante, releve, relevee, harissa | piment, harissa, chili, sriracha, tabasco, cayenne, jalapeno, chipotle, sambal, gochujang, gochugaru, habanero, aji, serrano, pimenton fort, sauce piquante, peperoncino, espelette, wasabi, rocoto, guajillo, ancho, kimchi, piri, chile, poblano, nduja
GROUPE VIANDE | Viande | viande, viande rouge, viande blanche, viande hachee | viande, poulet, boeuf, porc, veau, agneau, mouton, canard, dinde, lapin, jambon, lardon, saucisse, steak, volaille, chevreau, chorizo, bacon, pintade, oie, caille, gibier, cerf, sanglier
GROUPE POISSON | Poisson | poisson | poisson, saumon, thon, cabillaud, morue, truite, sardine, maquereau, colin, lieu, merlu, merlan, dorade, daurade, sole, lotte, bar, tilapia, espadon, hareng, anchois, raie, turbot, haddock, fletan, eglefin, brochet, sandre, perche, anguille, rouget, bonite
GROUPE FRUITS_DE_MER | Fruits de mer | fruit mer | crevette, moule, calamar, calmar, poulpe, seiche, crabe, homard, langoustine, gamba, gambas, palourde, huitre, coquille saint jacques, saint jacques, petoncle, encornet, coque, fruit mer
GROUPE LEGUMES | Légumes | legume, legume vert | legume, courgette, carotte, tomate, aubergine, poivron, poireau, epinard, brocoli, chou, chou fleur, haricot vert, petit pois, navet, courge, potiron, potimarron, celeri, fenouil, blette, betterave, concombre, champignon, asperge, artichaut, endive, panai
GROUPE LEGUMES_SECS | Légumes secs | legume sec, legumineuse | lentille, pois chiche, haricot rouge, haricot blanc, haricot noir, haricot sec, pois casse, feve, flageolet, dal, pinto
GROUPE FRUITS | Fruits | fruit | fruit, pomme, poire, banane, fraise, framboise, cerise, peche, abricot, prune, mangue, ananas, orange, citron, myrtille, kiwi, raisin, figue, melon, pasteque, clementine, mandarine, mure, cassis, groseille, papaye, grenade, nectarine
GROUPE CHAMPIGNONS | Champignons | champignon | champignon, cepe, girolle, morille, shiitake, porcini, chanterelle, pleurote, truffe, bolet, portobello, enoki
GROUPE PATES | Pâtes | pates, pasta, nouille | spaghetti, macaroni, penne, tagliatelle, fusilli, farfalle, linguine, lasagne, nouille, rigatoni, ravioli, fettuccine, fettuccini, bucatini, orecchiette, coquillette, vermicelle, conchiglie, pappardelle, orzo, tortellini, cannelloni, trofie | \bpates\b(?! (?:de |d |a |au |brisee|feuilletee|sablee|filo|phyllo|levee))
GROUPE GRAS | Matière grasse | matiere grasse, gras | huile, beurre, margarine, creme, saindoux, graisse, lard, mayonnaise, ghee, vegetaline, matiere grasse
SANSEFFET | peau, arete, os, noyau, pepin, croute, coquille, couvercle, stress, souci, effort, colorant, conservateur, additif
QUALIFIE | entier, entiere, ecreme, ecremee, demi, concentre, concentree, vegetal, vegetale, frais, fraiche, cru, crue, cuit, cuite, rouge, vert, verte, blanc, blanche, noir, noire, fume, fumee, sec, seche, hache, hachee, rape, rapee, fondu, sale, doux, douce, animal, animale, industriel, entiers, moulu, vache, chevre, brebis
CORRIGE | vegetarien, vegetarienne, vegan, vegetalien, vegetalienne, rapide, rapidement, express, legere, leger, proteine, proteines, froid, froide, chaud, chaude, facile, simple, cuisson, calories, ingredients, minutes, heure, allergique, intolerant, personnes, sucree
OUTIL OVEN | four | four, four traditionnel |
OUTIL MICRO | micro-ondes | micro onde, microonde, four micro onde | micro ?ondes?
OUTIL MIXER | mixeur | mixeur, mixer, blender, robot, robot cuisine, robot patissier, thermomix, batteur | mixeurs?|mixe[rz]?|mixage|mixer|blender|robot|thermomix|batteur|hachoir electrique
OUTIL FRYER | friteuse | friteuse, friture, bain huile | friteuse|friture|bain d huile|huile de friture|frire|frites?
OUTIL PAN | poêle | poele | poeles?|poelez?|poeler
OUTIL POT | cocotte | cocotte, autocuiseur, cocotte_minute | cocottes?|autocuiseur|faitout|marmite
OUTIL WOK | wok | wok | wok
OUTIL STEAM | vapeur | vapeur, cuiseur vapeur | vapeur
OUTIL BBQ | barbecue | barbecue, bbq, plancha, braise | barbecue|plancha|braises?|grill exterieur
OUTIL ICE | sorbetière | sorbetiere, turbine glace | sorbetiere|turbine|machine a glace
OUTIL BREADM | machine à pain | machine pain, map | machine a pain|\bmap\b
OUTIL SLOW | mijoteuse | mijoteuse, slow cooker, multicuiseur | mijoteuse|multicuiseur|slow cooker|crock ?pot
GENRE Dessert | dessert, desert, gouter, douceur, patisserie
GENRE Plat | plat, plat principal, repas, diner, dejeuner, souper, plat unique
GENRE Entrée | entree, aperitif, apero, amuse bouche, amuse gueule
GENRE Soupe | soupe, potage, veloute
GENRE Accompagnement | accompagnement, garniture
GENRE Sauce | sauce
GENRE Pain | pain
GENRE Boisson | boisson, cocktail
CUISINE italienne | italien, italie
CUISINE française | francais, france
CUISINE espagnole | espagnol, espagne
CUISINE américaine | americain
CUISINE indienne | indien, inde
CUISINE mexicaine | mexicain, mexique
CUISINE chinoise | chinois, chine
CUISINE japonaise | japonais, japon
CUISINE thaïlandaise | thai, thaie, thailandais, thailande
CUISINE vietnamienne | vietnamien, vietnam
CUISINE marocaine | marocain, maroc
CUISINE grecque | grec, grece
CUISINE turque | turc, turquie
CUISINE coréenne | coreen, coree
CUISINE britannique | anglais, anglaise
CUISINE allemande | allemand, allemagne
CUISINE portugaise | portugais, portugal
CUISINE algérienne | algerien, algerie
CUISINE provençale | provencal
CUISINE asiatique | asie
VIDE | free, mari, fils, fille, femme, enfant, enfants, rend, rendent, bonjour, salut, merci, vous, specialite, specialites, maison, cuisson, traditionnel, traditionnelle, je, j, ai, on, nous, veux, veut, voudrais, voudrait, aimerais, aimerait, cherche, cherchons, trouve, trouver, donne, propose, besoin, faim, envie, un, une, le, la, les, l, d, de, du, des, truc, trucs, machin, quelque, quelques, chose, choses, recette, recettes, idee, idees, manger, cuisiner, cuisine, faire, preparer, fait, ce, cette, cet, ces, soir, midi, matin, demain, aujourd, hui, weekend, week, end, qui, que, quoi, est, sont, soit, il, elle, y, se, avec, et, ou, mais, a, au, aux, en, dans, moi, me, mon, ma, mes, nos, stp, svp, plait, te, s, si, possible, bon, bonne, bons, bonnes, delicieux, delicieuse, tres, assez, plutot, bien, tout, toute, tous, facon, style, type, genre, base, comme, pour, contenant, contient, utilisant, utiliser, reste, restes, minutes, minute, max, maximum, peut, puis, aussi, vraiment, original, originale, sympa, enfants, enfant, invites, famille, prete, pret, prets, moins, n, ne, pas, c, qu, non, oui, peu, plus, super, sur
"""

    /**
     * Ce qu'on mange, tel qu'on le dit : « mots | aliment Ciqual | grammes d'un seul | nom de la portion ». Le nom Ciqual est cuit et prêt à
     * manger (« 100 g de riz » se mange cuit). Sans portion : la quantité est demandée.
     */
    const val EATEN = """
cafe, expresso, expresso, cafe noir, cafe allonge, americano, cafe sans sucre, cafe filtre | Café, non instantané, sans sucres ajoutés, prêt à boire | 100 tasse; tasse 100; verre 200; bol 300; mug 250
decafeine, cafe decafeine, deca | Café décaféiné, non instantané, sans sucres ajoutés, prêt à boire | 100 tasse; tasse 100; mug 250
cafe au lait, cafe creme, cappuccino, latte, cafe latte, noisette cafe | Café au lait, café crème ou cappuccino, instantané ou non, sans sucres ajoutés, prêt à boire | 200 tasse; tasse 200; bol 350; mug 300
the, the noir, the sans sucre, the nature | Thé infusé, sans sucres ajoutés | 200 tasse; tasse 200; mug 300; bol 350
the vert | Thé vert, infusé, sans sucres ajoutés | 200 tasse; tasse 200; mug 300; bol 350
tisane, infusion, verveine | Tisane infusée ou infusion, sans sucres ajoutés | 200 tasse; tasse 200; mug 300
chocolat chaud, cacao chaud | Chocolat chaud, boisson instantanée, sucrée, prête à boire (reconstituée avec du lait demi-écrémé) | 250 tasse; tasse 250; bol 350; mug 300
eau, eau plate, eau gazeuse, eau petillante | Eau minérale (aliment moyen) | 200 verre; verre 200; bouteille 500
coca, cola, coca cola, pepsi | Cola, sucré | 330 canette; verre 200; canette 330; bouteille 500
coca zero, coca light, cola zero, cola light, coca sans sucre, pepsi max, cola sans sucre | Cola, sans sucres ajoutés, avec édulcorants | 330 canette; verre 200; canette 330; bouteille 500
limonade | Limonade, sucrée | 200 verre; verre 200
biere, biere blonde | Bière "coeur de marché" (4-5° alcool) | 250 verre; verre 250; canette 330; bouteille 330; pinte 500
biere sans alcool | Bière sans alcool (<1,2° alcool) et sans sucres ajoutés, aromatisée ou non | 250 verre; verre 250; canette 330; bouteille 330
vin rouge, vin | Vin rouge | 125 verre; verre 125
vin blanc | Vin blanc sec | 125 verre; verre 125
rose, vin rose | Vin rosé | 125 verre; verre 125
champagne | Champagne | 125 coupe; coupe 125; verre 125
cidre | Cidre (aliment moyen) | 200 verre; verre 200; bol 200
jus orange | Jus d'orange, pur jus | 200 verre; verre 200
jus pomme | Jus de pomme, pur jus | 200 verre; verre 200
jus raisin | Jus de raisin, pur jus | 200 verre; verre 200
jus fruit | Jus de fruits (aliment moyen) | 200 verre; verre 200
lait, lait demi ecreme | Lait demi-écrémé (aliment moyen) | ; verre 200; bol 300; tasse 200
lait entier | Lait entier (aliment moyen) | ; verre 200; bol 300; tasse 200
pain | Pain (aliment moyen) | ; morceau 40; bout 40
tartine, tartine pain | Pain (aliment moyen) | 35 tartine
baguette, pain blanc, baguette tradition | Pain blanc (par ex. : baguette, boule…) | 250 baguette; morceau 40; bout 40; tranche 20
pain mie | Pain de mie blanc, préemballé | ; tranche 25
pain complet | Pain complet ou intégral (à la farine T150) | ; tranche 35; morceau 40
biscotte | Biscotte classique | 10 biscotte
croissant | Croissant, sans précision (aliment moyen) | 55 croissant
pain chocolat, chocolatine | Pain au chocolat, artisanal | 70 pièce
pain raisin | Pain aux raisins (viennoiserie), artisanal | 100 pièce
brioche | Brioche, sans précision (aliment moyen) | 50 part; tranche 35; part 50
crepe | Crêpe, nature, préemballée, rayon frais | 50 crêpe
cereale, corn flakes | Céréales pour petit déjeuner (aliment moyen) | ; bol 40; portion 40
muesli, granola | Muesli (aliment moyen) | ; bol 50; portion 50
flocon avoine, porridge | Flocons d'avoine bouillis/cuits à l'eau | ; bol 250; assiette 250; portion 250
beurre, beurre doux | Beurre à 80% MG minimum, doux | ; noisette 5; noix 10; plaquette 10; portion 10
confiture | Confiture ou marmelade, tout type de fruits, sans précision sur la teneur en sucres (aliment moyen) | ; portion 20
miel | Miel | ; portion 20
pate tartiner, nutella | Pâte à tartiner chocolat et noisette | ; portion 20
sucre | Sucre blanc | 5 morceau; morceau 5; carre 5; sachet 5
yaourt, yaourt nature, yogourt, yoghourt | Yaourt ou lait fermenté, nature | 125 pot; pot 125
yaourt fruit | Yaourt ou lait fermenté, aux fruits, sucré | 125 pot; pot 125
yaourt grec, yaourt grecque | Yaourt à la grecque nature | 125 pot; pot 125
fromage blanc | Fromage blanc, nature, 2-3% MG | 100 portion; portion 100; pot 100; bol 200
petit suisse | Fromage frais type petit suisse, nature, 10% MG environ | 60 pièce; pot 60
compote, compote pomme | Compote de pomme, sans précision sur la teneur en sucres ni sur le rayon (aliment moyen) | 100 pot; pot 100; gourde 90; portion 100
creme dessert, danette | Crème dessert au chocolat, rayon frais | 125 pot; pot 125
fromage | Fromage (aliment moyen) | ; part 30; portion 30; morceau 30; bout 30; tranche 25
comte | Comté | ; part 30; portion 30; morceau 30; tranche 25
emmental, gruyere | Emmental ou emmenthal | ; part 30; portion 30; morceau 30; tranche 25
camembert | Camembert, sans précision sur le type de lait (pasteurisé ou cru) | ; part 30; portion 30; morceau 30; quart 60
brie | Brie, sans précision | ; part 30; portion 30; morceau 30
oeuf | Oeuf cru | 55 œuf
oeuf dur | Oeuf dur | 50 œuf
oeuf plat, oeuf au plat | Oeuf, au plat, frit, salé | 50 œuf
oeuf coque | Oeuf à la coque | 50 œuf
oeuf brouille | Oeuf brouillé, avec matière grasse | 60 œuf
omelette | Omelette nature, faite maison | ; portion 120; part 120
riz, riz blanc | Riz blanc, cuit, sans sel ajouté | ; assiette 200; bol 200; portion 150; part 150
riz basmati | Riz basmati, cuit, sans sel ajouté | ; assiette 200; bol 200; portion 150; part 150
riz complet | Riz complet, cuit, sans sel ajouté | ; assiette 200; bol 200; portion 150; part 150
pates, pate, spaghetti, macaroni, coquillette, tagliatelle, penne, nouille, spaghettis | Pâtes sèches, standard, cuites, sans sel ajouté | ; assiette 230; bol 230; portion 180; part 180
semoule, couscous semoule | Semoule ou graine de couscous, cuite, sans sel ajouté | ; assiette 200; bol 200; portion 150; part 150
quinoa | Quinoa, bouilli/cuit à l'eau, sans sel ajouté | ; assiette 200; bol 200; portion 150; part 150
boulgour | Boulgour de blé, cuit, sans sel ajouté | ; assiette 200; bol 200; portion 150; part 150
lentille | Lentille, bouillie/cuite à l'eau (aliment moyen) | ; assiette 200; bol 200; portion 150; part 150
pois chiche | Pois chiche, appertisé, égoutté | ; assiette 200; bol 200; portion 150
haricot rouge | Haricot rouge, appertisé, égoutté | ; assiette 200; portion 150
haricot blanc | Haricot blanc, bouilli/cuit à l'eau | ; assiette 200; portion 150
pomme terre, patate | Pomme de terre, cuite (aliment moyen) | 130 pomme de terre; assiette 200; portion 200
frite | Frites de pommes de terre, surgelées, cuites en friteuse | ; assiette 200; portion 150; barquette 150; part 150
puree, puree pomme terre | Purée de pomme de terre (aliment moyen) | ; assiette 250; portion 200; part 200
steak | Boeuf, steak ou bifteck grillé/poêlé | 120 steak
steak hache | Boeuf, steak haché, cuit (aliment moyen) | 100 steak haché
poulet | Poulet, viande et peau rôties/cuites au four | ; portion 130; part 130; morceau 120; assiette 150
blanc poulet, filet poulet, escalope poulet | Poulet, filet sans peau grillé/poêlé | 130 filet; tranche 40; portion 130
cuisse poulet | Poulet, cuisse, viande et peau rôtie/cuite au four | 140 cuisse
escalope dinde, dinde | Dinde, escalope grillée/poêlée | 120 escalope; portion 120
jambon, jambon blanc | Jambon cuit, supérieur | ; tranche 40; portion 40
jambon cru | Jambon cru | ; tranche 15; portion 45
saucisson, saucisson sec | Saucisson sec | ; tranche 6; rondelle 6; portion 30
chipolata | Chipolata cuite | 55 chipolata
merguez | Merguez, boeuf et mouton, cuite | 50 merguez
cote porc | Porc, côte grillée/poêlée | 120 côte
escalope veau | Veau, escalope cuite | 120 escalope
saumon, pave saumon | Saumon, cuit, sans précision (aliment moyen) | 130 pavé; pave 130; portion 130; filet 130
saumon fume | Saumon fumé | ; tranche 35; portion 70
thon, thon boite, boite thon, thon naturel | Thon, au naturel, appertisé, égoutté | ; boite 100; portion 100
cabillaud, dos cabillaud | Cabillaud, cuit, sans précision (aliment moyen) | 130 pavé; pave 130; portion 130; filet 130
poisson pane | Poisson pané, frit | 60 pièce; portion 120
crevette | Crevette, cuite | 8 crevette; portion 100
banane | Banane, chair sans peau, crue | 120 banane
pomme | Pomme, chair et peau, crue | 150 pomme
poire | Poire, chair et peau, crue | 160 poire
orange | Orange, chair sans peau, sans pépins, crue | 160 orange
clementine, mandarine | Clémentine ou mandarine, chair sans peau, sans pépins, crue | 60 pièce
kiwi | Kiwi, chair sans peau, avec pépins, cru | 80 kiwi
peche | Pêche, chair et peau, sans noyau, crue | 130 pêche
nectarine, brugnon | Nectarine ou brugnon, jaune, chair et peau, sans noyau, crue | 130 pièce
abricot | Abricot, dénoyauté, cru | 40 abricot
fraise | Fraise, crue | 12 fraise; bol 150; portion 150; barquette 250
framboise | Framboise, crue | 4 framboise; portion 100; barquette 125
cerise | Ceriser, chair et peau, sans noyau, crue | 7 cerise; portion 125
raisin | Raisin noir, cru | ; grappe 150; portion 125
ananas | Ananas, chair sans peau, cru | ; tranche 80; portion 125
mangue | Mangue, chair sans peau, sans noyau, crue | 250 mangue; portion 125
melon | Melon cantaloup (par ex.: Charentais), chair sans peau, sans pépins, cru | 500 melon; tranche 120; part 120
pasteque | Pastèque, chair sans peau, sans pépins, crue | ; tranche 200; part 200
avocat | Avocat, chair sans peau, sans noyau, cru | 140 avocat
tomate | Tomate sans précision, crue (aliment moyen) | 120 tomate; portion 120
tomate cerise | Tomate cerise, crue | 12 pièce; portion 100
carotte rapee, carottes rapees | Carotte, crue | ; assiette 100; portion 100
carotte | Carotte, crue | 80 carotte; portion 100
concombre | Concombre, chair et peau, cru | 300 concombre; portion 100; assiette 100
courgette | Courgette, chair et peau, cuite | ; portion 150; assiette 200
haricot vert | Haricot vert, cuit | ; assiette 200; portion 150; part 150
brocoli | Brocoli, cuit (aliment moyen) | ; assiette 200; portion 150; part 150
epinard | Épinard, cuit | ; assiette 200; portion 150; part 150
petit pois | Petits pois, cuits | ; assiette 200; portion 150; part 150
champignon | Champignon de Paris ou champignon de couche, sauté/poêlé, sans matière grasse | ; portion 100; assiette 150
salade, salade verte, laitue | Salade verte, crue, sans assaisonnement | ; assiette 50; bol 40; portion 40
soupe, soupe legume, potage | Soupe (aliment moyen) | ; bol 250; assiette 250; portion 250
huile olive | Huile d'olive vierge extra | ; filet 8; portion 10
huile | Huile végétale (aliment moyen) | ; filet 8; portion 10
mayonnaise | Mayonnaise (70% MG min.), préemballée | ; portion 15
ketchup | Ketchup, préemballé | ; portion 15; sachet 10
creme fraiche | Crème 30% MG, épaisse, rayon frais | ; portion 30
chocolat | Chocolat, tablette (aliment moyen) | ; carre 8; tablette 100; barre 25; morceau 8
chocolat noir | Chocolat noir 70 % de cacao environ, de dégustation, tablette | ; carre 8; tablette 100; barre 25; morceau 8
chocolat lait | Chocolat au lait, tablette | ; carre 8; tablette 100; barre 25; morceau 8
chips | Chips de pommes de terre nature ou aromatisées | ; portion 30; poignee 20; paquet 150
amande | Amande, avec peau, sans sel ajouté | 1.2 amande; poignee 30
noix | Noix, cerneau, séchée | 5 noix; poignee 30
noisette | Noisette, sans sel ajouté | 1.2 noisette; poignee 30
cacahuete | Cacahuète, grillée, salée | ; poignee 30; portion 30
pizza | Pizza (aliment moyen) | 400 pizza; part 100; tranche 100; quart 100
hamburger, burger | Hamburger, de restauration rapide | 110 pièce
cheeseburger | Cheeseburger, de restauration rapide | 120 pièce
kebab | Sandwich grec ou kebab, pita, crudités | 350 kebab
sandwich | Sandwich (aliment moyen) | 180 sandwich
jambon beurre, sandwich jambon beurre | Sandwich baguette, jambon beurre, fait maison | 180 sandwich
sushi, maki | Sushi ou maki aux produits de la mer | 25 pièce
quiche, quiche lorraine | Quiche lorraine, préemballée | ; part 150; portion 150
lasagne | Lasagnes ou canellonis à la viande (bolognaise), préemballés | ; part 300; portion 300; assiette 300
ratatouille | Ratatouille cuisinée, préemballée | ; assiette 200; portion 200
couscous | Couscous à la viande, préemballé | ; assiette 350; portion 350; part 350
paella | Paëlla, préemballée | ; assiette 350; portion 350; part 350
gratin dauphinois | Gratin dauphinois, préemballé | ; part 200; portion 200; assiette 200
croque monsieur | Croque-monsieur, préemballé | 130 pièce
taboule | Taboulé ou salade de semoule aux légumes, préemballé | ; assiette 200; portion 150; barquette 200
houmous | Houmous, préemballé | ; portion 50
cookie | Cookie au chocolat, préemballé | 20 cookie
madeleine | Madeleine, pur beurre, préemballée | 25 madeleine
gateau chocolat | Gâteau au chocolat, préemballé | ; part 80; tranche 80; portion 80
tarte pomme | Tarte ou tartelette aux pommes | ; part 120; tranche 120; portion 120
glace, boule glace | Glace ou crème glacée, bac ou pot (aliment moyen) | ; boule 55; pot 100; cornet 70
"""
}
