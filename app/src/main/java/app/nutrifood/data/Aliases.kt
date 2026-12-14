package app.nutrifood.data

/**
 * Ingrédients de base des recettes → aliment Ciqual exact. Sans cette table, « sucre en poudre » finissait en
 * « Lait concentré sucré » et « 25 cl d'eau » en « Eau de vie » : les mots se ressemblent, pas les calories.
 *
 * Une règle : « tête +mot -mot => Nom Ciqual ». Le premier mot de l'ingrédient doit être la tête, chaque +mot
 * doit s'y trouver, aucun -mot. La première règle qui va gagne : les plus précises d'abord.
 */
object Aliases {
    private class Rule(val head: String, val need: List<String>, val not: List<String>, val name: String)

    private val SOURCE = """
        sucre +glace => Sucre blanc
        sucre +roux => Sucre roux
        sucre +brun => Sucre roux
        sucre +cassonade => Sucre roux
        sucre +vanille => Sucre vanillé
        sucre +vanilline => Sucre vanillé
        sucre => Sucre blanc
        cassonade => Sucre roux
        vergeoise => Sucre roux
        miel => Miel
        sel -celeri => Sel blanc alimentaire, non iodé, non fluoré (marin, ignigène ou gemme)
        fleur +sel => Sel blanc alimentaire, non iodé, non fluoré (marin, ignigène ou gemme)
        poivre -cayenne -poivron => Poivre noir, poudre
        eau +fleur => Eau du robinet
        eau -vie -coco -rose => Eau du robinet
        glacon => Eau du robinet
        farine +levure => Farine de blé tendre ou froment avec levure incorporée
        farine +complete => Farine de blé tendre ou froment T150
        farine -riz -mai -sarrasin -orge -seigle -chataigne -pois -chiche -manioc -amande -coco -avoine -epeautre -teff -matzah -lin -soja -noix -tapioca -lentille -millet -quinoa -masa -besan => Farine de blé tendre ou froment T65
        levure +chimique => Levure chimique ou poudre à lever
        levure +poudre => Levure chimique ou poudre à lever
        levure +fraiche => Levure de boulanger fraîche
        levure +biere => Levure de bière en paillettes
        levure +nutritionnelle => Levure de bière en paillettes
        levure => Levure de boulanger déshydratée
        bicarbonate => Levure chimique ou poudre à lever
        beurre +cacahuete => Beurre de cacahuète ou pâte d'arachide
        beurre +arachide => Beurre de cacahuète ou pâte d'arachide
        beurre +sale -non => Beurre à 80% MG, salé
        beurre +demi => Beurre à 80% MG, demi-sel
        beurre -cacao -karite -pomme -noix -amande -sesame => Beurre à 80% MG minimum, doux
        margarine => Matière grasse tartinable à teneur en MG > 62%, doux, standard
        saindoux => Saindoux
        huile +olive => Huile d'olive vierge extra
        huile +tournesol => Huile de tournesol
        huile +colza => Huile de colza
        huile +arachide => Huile d'arachide
        huile +sesame => Huile de sésame
        huile +pepin => Huile de pépins de raisin
        huile +coco => Huile ou graisse de coco, sans précision
        huile +palme => Huile de palme, raffinée
        huile -truffe -piment => Huile végétale (aliment moyen)
        creme +double => Crème d'Isigny, >= 35% MG
        creme +fouettee => Crème 30% MG, semi-épaisse, UHT
        creme +chantilly => Crème chantilly, sous pression, UHT
        creme +legere => Crème 12 à 25% MG, légère, épaisse, rayon frais
        creme +liquide => Crème 30% MG, fluide, UHT
        creme +fleurette => Crème 30% MG, fluide, UHT
        creme -glacee -anglaise -cassis -menthe -coco -marron -patissiere -tartre -caramel -pruneaux -cacao -banane -whisky -champignon -celeri -poulet -tomate -asperge -mai => Crème 30% MG, épaisse, rayon frais
        lait +coco => Lait de coco
        lait +concentre +sucre => Lait concentré sucré, entier
        lait +concentre => Lait concentré sans sucres ajoutés, entier
        lait +evapore => Lait concentré sans sucres ajoutés, entier
        lait +amande => Boisson à l'amande, préemballée (aliment moyen)
        lait +entier => Lait entier (aliment moyen)
        lait +ribot => Yaourt ou lait fermenté, nature
        lait +babeurre => Yaourt ou lait fermenté, nature
        lait -soja -avoine -riz -poule -chevre -brebis -poudre -tigre -caille => Lait demi-écrémé (aliment moyen)
        babeurre => Yaourt ou lait fermenté, nature
        yaourt +grec => Yaourt à la grecque nature, au lait de brebis
        yaourt -soja => Yaourt ou lait fermenté, nature
        yogourt => Yaourt ou lait fermenté, nature
        oeuf +jaune => Oeuf, jaune (jaune d'oeuf), cru
        oeuf +blanc => Oeuf, blanc (blanc d'oeuf), cru
        oeuf +dur => Oeuf dur
        oeuf -caille -cane -poisson -saumon => Oeuf cru
        jaune +oeuf => Oeuf, jaune (jaune d'oeuf), cru
        blanc +oeuf => Oeuf, blanc (blanc d'oeuf), cru
        oignon +rouge => Oignon rouge, cru
        oignon +nouveau => Oignon nouveau ou oignon frais ou cébette, sauté/poêlé sans matière grasse
        oignon +vert => Oignon nouveau ou oignon frais ou cébette, sauté/poêlé sans matière grasse
        oignon +sec => Oignon, séché
        oignon +poudre => Oignon, séché
        oignon => Oignon, cru
        ail +poudre => Ail séché, poudre
        ail -ours => Ail, cru
        gousse +ail => Ail, cru
        dent +ail => Ail, cru
        tete +ail => Ail, cru
        gousse +vanille => Vanille, extrait aqueux
        jus +citron +vert => Jus de citron vert, pur jus
        jus +lime => Jus de citron vert, pur jus
        jus +citron => Jus de citron, pur jus
        jus +orange => Jus d'orange, pur jus
        vin +blanc => Vin blanc sec
        vin +rouge => Vin rouge
        chocolat +lait => Chocolat au lait, tablette
        chocolat +blanc => Chocolat au lait, tablette
        chocolat -chaud -poudre => Chocolat noir 50 % de cacao environ, tablette
        cacao => Cacao, sans sucres ajoutés, poudre soluble
        pate +feuilletee => Pâte feuilletée, pur beurre, préemballée, crue
        pate +brisee => Pâte brisée, pur beurre, préemballée, crue
        pate +sablee => Pâte sablée, préemballée, crue
        pate +pizza => Pâte à pizza fine, préemballée, crue
        pate +amande => Pâte d'amande, préemballée
        pate +sechee => Pâtes sèches, standard, crues
        pate +alimentaire => Pâtes sèches, standard, crues
        spaghetti => Pâtes sèches, standard, crues
        tagliatelle => Pâtes sèches, aux oeufs, crues
        macaroni => Pâtes sèches, standard, crues
        penne => Pâtes sèches, standard, crues
        linguine => Pâtes sèches, standard, crues
        fusilli => Pâtes sèches, standard, crues
        lasagne => Pâtes sèches, aux oeufs, crues
        riz +cuit => Riz blanc, cuit, sans sel ajouté
        riz +complet => Riz complet, cru
        riz -farine -lait -vinaigre -nouille -vermicelle -galette -papier -feuille -vin -souffle => Riz blanc, cru
        viande +hachee => Boeuf, steak haché 15% MG cru
        boeuf +hache => Boeuf, steak haché 15% MG cru
        hachis => Boeuf, steak haché 15% MG cru
        tomate +concentre => Tomate, concentré, appertisé
        tomate +pelee => Tomate, pelée, appertisée, au jus, non égouttée
        tomate +conserve => Tomate, pelée, appertisée, au jus, non égouttée
        tomate +boite => Tomate, pelée, appertisée, au jus, non égouttée
        tomate +coulis => Tomate, coulis, appertisé (purée de tomates mi-réduite à 11%)
        tomate +cerise => Tomate cerise, crue
        tomate -verte -sechee -seche => Tomate ronde, crue
        concentre +tomate => Tomate, concentré, appertisé
        puree +tomate => Tomate, purée, appertisée
        coulis +tomate => Tomate, coulis, appertisé (purée de tomates mi-réduite à 11%)
        sauce +tomate => Tomate, coulis, appertisé (purée de tomates mi-réduite à 11%)
        sauce +soja => Sauce soja, préemballée
        parmesan => Parmesan
        mozzarella => Mozzarella au lait de vache
        gruyere => Gruyère, sans précision (origine France ou Suisse)
        emmental => Emmental ou emmenthal, râpé
        cheddar => Cheddar
        feta => Feta, au lait de brebis 70% minimum et lait de chèvre 30% maximum
        mascarpone => Mascarpone
        fromage +blanc => Fromage blanc, nature, 2-3% MG
        fromage +mozzarella => Mozzarella au lait de vache
        fromage +parmesan => Parmesan
        fromage +provolone => Provolone
        provolone => Provolone
        fromage +cheddar => Cheddar
        fromage +feta => Feta, au lait de brebis 70% minimum et lait de chèvre 30% maximum
        fromage +rape => Emmental ou emmenthal, râpé
        fromage -tete -chevre -brebis -frais -cottage -creme => Fromage (aliment moyen)
        poulet +blanc => Poulet, filet sans peau cru
        poulet +filet => Poulet, filet sans peau cru
        poulet +escalope => Poulet, filet sans peau cru
        poulet +poitrine => Poulet, filet sans peau cru
        poulet +cuisse => Poulet, cuisse, viande et peau crue
        poulet +pilon => Poulet, cuisse, viande et peau crue
        poulet -bouillon -fond -foie -curry -basquaise -tajine => Poulet, viande et peau crues
        blanc +poulet => Poulet, filet sans peau cru
        filet +poulet => Poulet, filet sans peau cru
        cuisse +poulet => Poulet, cuisse, viande et peau crue
        pilon +poulet => Poulet, cuisse, viande et peau crue
        lard -gras => Lardon nature, cru
        lardon => Lardon nature, cru
        jambon +cru => Jambon cru
        jambon -cru => Jambon cuit, choix
        vinaigre +balsamique => Vinaigre balsamique
        vinaigre +vin +rouge => Vinaigre de vin rouge
        vinaigre => Vinaigre
        moutarde => Moutarde
        maizena => Amidon de maïs ou fécule de maïs
        fecule +mai => Amidon de maïs ou fécule de maïs
        amidon +mai => Amidon de maïs ou fécule de maïs
        amande +poudre => Amande, émondée, sans sel ajouté
        poudre +amande => Amande, émondée, sans sel ajouté
        amande => Amande, émondée, sans sel ajouté
        noisette => Noisette, sans sel ajouté
        noix -coco -muscade -cajou -pecan -macadamia -bresil -saint => Noix, cerneau, séchée
        pignon => Pignon de pin
        raisin +sec => Raisin sec
        sesame => Sésame, graine
        graine +sesame => Sésame, graine
        bouillon +cube => Bouillon de légumes, déshydraté
        bouillon +volaille => Bouillon de volaille, déshydraté reconstitué
        bouillon +poulet => Bouillon de volaille, déshydraté reconstitué
        bouillon +boeuf => Bouillon de boeuf, déshydraté reconstitué
        bouillon => Bouillon de légumes, déshydraté reconstitué
        cube +bouillon => Bouillon de légumes, déshydraté
        fond +veau => Bouillon de boeuf, déshydraté reconstitué
        persil => Persil, frais
        coriandre +graine => Coriandre, graine
        coriandre +moulue => Coriandre, graine
        coriandre => Coriandre, fraiche
        basilic => Basilic, frais
        cumin => Cumin, graine
        cannelle => Cannelle, poudre
        paprika => Paprika, poudre
        curcuma => Curcuma, poudre
        gingembre +poudre => Gingembre, poudre
        gingembre +moulu => Gingembre, poudre
        gingembre => Gingembre, racine fraîche
        thym +seche => Thym, séché
        thym => Thym, frais
        romarin +seche => Romarin, séché
        romarin => Romarin, frais
        origan => Origan, séché
        menthe -creme -liqueur => Menthe, fraîche
        muscade => Noix de muscade
        noix +muscade => Noix de muscade
        laurier => Laurier, feuille
        feuille +laurier => Laurier, feuille
        clou +girofle => Clou de girofle
        girofle => Clou de girofle
        piment +cayenne => Poivre de Cayenne ou piment de Cayenne, poudre
        cayenne => Poivre de Cayenne ou piment de Cayenne, poudre
        vanille => Vanille, extrait aqueux
        extrait +vanille => Vanille, extrait aqueux
        semoule => Semoule de blé dur, crue
        chapelure => Chapelure
        pomme +terre => Pomme de terre, sans peau, crue
        patate -douce => Pomme de terre, sans peau, crue
        pomme -terre -cannelle => Pomme, chair et peau, crue
        banane -plantain => Banane, chair sans peau, crue
        fraise => Fraise, crue
        olive +noire => Olive noire (aliment moyen)
        olive +verte => Olive verte, en saumure, égouttée
        olive => Olive (aliment moyen)
        ketchup => Ketchup, préemballé
        mayonnaise => Mayonnaise (70% MG min.), préemballée
        rhum => Rhum
        biere => Bière "coeur de marché" (4-5° alcool)
    """.trimIndent()

    private val rules: List<Rule> = SOURCE.lines().filter { it.isNotBlank() }.map { l ->
        val (left, name) = l.split("=>").map { it.trim() }
        val parts = left.split(' ').filter { it.isNotBlank() }
        Rule(parts[0], parts.drop(1).filter { it.startsWith("+") }.map { it.drop(1) }, parts.drop(1).filter { it.startsWith("-") }.map { it.drop(1) }, name)
    }

    /** Noms Ciqual cités par la table (vérifiés par les tests). */
    val names: Set<String> get() = rules.map { it.name }.toSet()

    private val CONTAINERS = setOf("morceau", "morceaux", "tranche", "tranches", "boite", "boites", "sachet", "sachets", "pot", "pots", "brique", "briques", "paquet", "paquets", "rondelle", "rondelles", "des", "cube", "cubes", "lamelle", "lamelles")

    private fun has(q: List<String>, w: String) = q.any { Ciqual.wordMatches(it, w) }

    /** Le nom Ciqual de l'ingrédient aux mots [q] (de [Text.ingredientWords]), ou null s'il n'est pas dans la table. */
    fun find(q: List<String>): String? {
        if (q.isEmpty()) return null
        // « morceaux de poulet », « tranches de jambon » : le contenant ne dit pas l'aliment
        if (q.size > 1 && q[0] in CONTAINERS) return find(q.drop(1))
        return rules.firstOrNull { r -> q[0] == r.head && r.need.all { has(q, it) } && r.not.none { has(q, it) } }?.name
    }
}
