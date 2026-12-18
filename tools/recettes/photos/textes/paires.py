# Règles « mot de l'original → mauvais mot français → bon mot ». Appliquées seulement quand l'original contient le mot
# et que le bon mot manque dans la traduction : un vrai persil reste du persil.
import re
# langue | original | sauf si l'original contient | mauvais français | bon (singulier|pluriel) | genre (m>f, f>m)
T = r'''
en;halibut;salmon;saumon|(?:collet de )?maquereau|halibut;flétan;
en;bread flour;crumb;chapelure blanc(?:he)?;farine blanche à pain;
en;bread flour|bread\) flour;crumb;chapelure;farine à pain;
en;bread ?crumbs;;mijotes(?: de pain)?(?: sec)?|fine breadcrumbs|breadcrumbs(?: de pain blanc)?;chapelure;
en;allspice;nutmeg;(?:poudre de |grains? de |baies? de |graines? de )?(?:noix de )?muscade;piment de la Jamaïque|grains de piment de la Jamaïque;
en;allspice;clove;(?:clous? de )?girofle;piment de la Jamaïque|grains de piment de la Jamaïque;
en;allspice;juniper;(?:poudre de )?baies de genièvre;piment de la Jamaïque|grains de piment de la Jamaïque;
en;allspice;anise;badiane;piment de la Jamaïque|grains de piment de la Jamaïque;
en;allspice;;poudre d'allspice|allspice|grains? de paradis|baies de poivre entier|rains de baies de poivre entier|baies de poivre|baies de pimprenelle|graines d'arabinettes|baies de piment|piment tout entier|mélange d'épices;piment de la Jamaïque|grains de piment de la Jamaïque;
en;tarragon;parsley;persil(?: plat)?;estragon;
en;tarragon;thyme;thym;estragon;
en;tarragon;;dragon(?: tarif|ne)?|sarriette|tarragon;estragon;
en;dill(?! pickle);parsley;persil(?: plat)?;aneth;
en;dill(?! pickle);fennel;(?:graines de )?fenouil;graines d'aneth;
en;dill(?! pickle);sage;feuilles? de sauge;aneth;
en;dill(?! pickle);;feuilles? de dill|dill[e]?|cerfeuil;aneth;
en;cilantro|coriander;parsley;persil(?: plat)?;coriandre;
en;chives;parsley;persil;ciboulette;
en;chives;onion;oignons? (?:nouveau|de printemps)x?|oignons de printemps;ciboulette;
en;parsley;cilantro|coriander;coriandre;persil;f>m
en;parsley;chive|onion;ciboulette;persil;f>m
en;oregano;sage;sauge;origan;
en;minced celery|celery;garlic;ail;céleri;
en;celery leaves;parsley;persil;feuilles de céleri;
en;crayfish|crawfish;shrimp|prawn;(?:chair de crabe|crevettes? décortiquées|crevettes? d'eau douce|poudre de crevettes?|craie de crevette|crevettes?|crayfish|craiefish)(?: séchées?)?;écrevisses séchées;
en;turkey;chicken;poulet;dinde;m>f
en;turkey;;ground turkey;dinde hachée;
en;turkey;;turkey;dinde;m>f
en;duck;;pintade;canard;f>m
en;quail;;cane|canard;caille;
en;mutton;lamb;agneau;mouton;
en;lamb;mutton;mouton;agneau;
en;veal;beef|lamb;bœuf|boeuf|agneau;veau;
en;(?:ground|minced) beef;pork|lamb|meat|substitute|veg|equivalent;viande hachée;bœuf haché;f>m
en;smoked pork;;viande fumée;porc fumé;
en;lard;bacon;lard;saindoux;
en;sweet potato;;pommes? de terre douces?|potiron|petit panais|panais;patate douce|patates douces;
en;(?:^|\W)yams?\W;cassava|sweet potato;manioc|cassave|yam;igname;
en;cocoyam;cassava;manioc;taro;
en;spinach;kale|chard;spinelle|spinacle|spinach|feuilles de séné|jeunes feuilles de blettes;épinards;
en;kale;spinach;épinards;chou kale;
en;chard;spinach;épinards(?: \(chard\))?;blettes;
en;collard;mustard;feuilles de (?:moutarde|blettes?|navet);feuilles de chou cavalier;
en;mustard greens;;épinards à moustaches;feuilles de moutarde;
en;black.eyed (?:peas|beans);black beans;(?:fèves|haricots|pois) noirs?|fèves noires|haricots de cavallée|fèves de couce|pois secs|haricots secs noirs;haricots à œil noir;f>m
en;black.eyed (?:peas|beans);;haricots secs;haricots à œil noir;
en;lima beans;navy|white|kidney|broad;fèves(?: de Lima)?;haricots de Lima;f>m
en;black beans;kidney|red beans|pinto;haricots rouges;haricots noirs;
en;black beans;;fèves noires;haricots noirs;f>m
en;soy ?beans;;fèves de soja;graines de soja;
es;soja;;fèves de soja;graines de soja;
en;(?<!broad )(?<!fava )(?<!horse )beans;broad|fava|coffee|cocoa|horse|tic beans|soy;fèves;haricots;f>m
en;split peas;;fèves(?: sèches)?;pois cassés;f>m
en;chickpeas|garbanzo;;fèves séchées|chickpeas|fèves;pois chiches;f>m
en;green peas;;fèves vertes;petits pois;
en;water chestnuts?;;marrons? (?:de pécan|d'Inde)|champignons? (?:de Paris|shiitaké)|noix de cajou|lanières de calebasse|eau chestnuts?|chestnuts? d'eau;châtaigne d'eau|châtaignes d'eau;m>f
en;locust beans?;;(?:graines? de (?:cacahuète|caroube|caïmitier|carouges|gousses)|gousses de cacahuète|fermented locust beans)s?;graines de néré;
en;cucumber;squash|zucchini;courge|cucurbitacée;concombre;f>m
en;eggplant;squash|zucchini;courgettes?|courges|poivron d'eggplant|eggplant;aubergine|aubergines;
en;parsnip;beet|turnip;betteraves?|navets?;panais;
en;radish;;radicelles;radis;
en;(?:green|spring) onions?|scallions?;chive;ciboulettes?(?: verte)?;oignons verts;f>m
en;(?:green|spring) onions?|scallions?;shallot;échalotes?(?: vertes)?;oignons verts;f>m
en;spring onions;leek;jeunes poireaux;oignons verts;
en;shallots?;onion;oignons? nouveaux?|shallots?;échalote|échalotes;
en;garlic salt;;sel de girofle;sel d'ail;
en;green garlic;ginger;gingembre vert;ail nouveau;
en;banana ketchup;;sauce au fruit de la passion;ketchup de banane;
en;plum tomato;dried;tomates? (?:séchées?|cerises?|de type (?:cerise|hâtive)|de Cornouailles);tomate olivette|tomates olivettes;
en;peach;pear;poires?;pêche|pêches;
en;peach;pineapple;ananas;pêches;
en;apricot;date;dattes;abricots;f>m
en;raspberr;strawberr|blackberr;fraises|frais des bois|mûres;framboises;
en;orange extract;;citron;orange;
en;oyster sauce;;sauce aux palourdes;sauce d'huître;
en;oyster mushroom;;champignons de Paris;pleurotes;
en;clam;mussel;moules;palourdes;
en;hake;cod;morue;merlu;f>m
en;haddock;cod;morues?;haddock;f>m
en;haddock;hake;merlu;haddock;
en;red snapper|snapper;;daurade|snapper rouge|snapper;vivaneau;
en;swordfish;tuna;thon;espadon;
en;herring;eel;anguille;hareng;f>m
en;catfish;cod;morues?;poisson-chat|poissons-chats;f>m
en;tuna in olive oil;;thon au naturel;thon à l'huile d'olive;
en;bell peppers?;chil|hot|jalap;piments?;poivron|poivrons;
en;(?:^|\W)mace\W;;moucheture|musk|(?:noix de )?muscade|mace;macis;
en;rhubarb;rosemary;romarin;rhubarbe;
en;arugula;;argousier;roquette;
en;capers;;capucines|capeurs;câpres;
en;cream of chicken;mushroom;soupe aux champignons;velouté de poulet;
en;cream of mushroom;chicken;soupe aux poulets;velouté de champignons;
en;horseradish;;racine d'horse.?radish|horse.?radish|radis;raifort;
en;strip steaks?;;rôti de flanchet;faux-filet;
en;flank steak;;steak de flanchet;bavette;
en;baking powder;soda;bicarbonate de soude;levure chimique;
en;yeast;soda;bicarbonate de soude;levure;
en;barley;rye;seigle|barley;orge;
en;(?:^|\W)oats;barley;orge;flocons d'avoine;
en;buckwheat;oat;flocons d'avoine;sarrasin;
en;whole.?wheat flour;oat;farine de flocons d'avoine;farine de blé complète;
en;wheat bran;oat;flocons d'avoine naturels|flocons d'avoine|son d'avoine;son de blé;
en;spelt flour;;blé ancien;épeautre;
en;peanut butter;;pâte à tartiner aux arachides;beurre de cacahuète;
en;(?<!pea)nuts? oil|peanuts?;almond|cashew|hazelnut;noix de cajou|amandes|noisettes;cacahuètes;
en;peanut oil;;huile de peanut;huile de cacahuète;
en;groundnut;;noix de terre;cacahuètes;
en;hazelnuts;cashew|pecan|walnut|almond;noix de cajou|noix;noisettes;
en;almonds;pecan|walnut;noix de pécan;amandes;
en;pecans;walnut|hazelnut;noix(?! de)|noisettes;noix de pécan;
en;pecans;;pecans;noix de pécan;
en;buttermilk;;buttermilk(?: fermenté)?|yaourt battu;babeurre;
en;cream cheese;;fromage blanc|crème fraîche|cream cheese;fromage frais à tartiner;
en;sour cream;;fromage blanc;crème aigre;
en;sesame;;;;
en;brie;;;;
en;beer|stout;;porter à l'oatmeal;bière stout à l'avoine;
en;african pear;;pêches africaines;safous (prunes africaines);
en;liver;;rouges;foie;
en;prickly pears?;;fruits de barri;figues de Barbarie;
en;marjoram;;marjoram;marjolaine;
en;gizzard;giblet;abats;gésiers;
en;mung beans;;(?<!pois )(?<!haricots )mungo;haricots mungo;
en;pearl barley;;;;
en;amchoor;;piment sec;poudre de mangue séchée;
en;cardamom;;;;
en;golden syrup;maple;sirop d'érable(?: doré)?;sirop de sucre (golden syrup);
en;vital wheat gluten|gluten flour;;;;
es;almejas;;coquilles saint-jacques|ormeaux;palourdes;
es;alcaparras;;anchois|capezzoli|alcaparras;câpres;
es;guisantes|arvejas;;fèves|haricots verts;petits pois;f>m
es;garbanzos;;fèves(?: déjà cuites)?|haricots(?: secs)?;pois chiches;f>m
es;alubias|frijoles|judías;habas;fèves|frijoles;haricots;f>m
es;(?:^|\W)habas;;haricots;fèves;m>f
es;cabrito;;agneau de lait|agneau;chevreau;
es;(?:^|\W)apio;perejil;persil|api|asperge;céleri;
es;chorizos?;;saucisses?;chorizo|chorizos;f>m
es;acelgas;;épinards|feuilles d'oseille|oseille;blettes;m>f
es;maní|cacahuetes;;amandes;cacahuètes;
es;avellanas;;amandes;noisettes;
es;piñones;nuez|nueces;noix;pignons;
es;atún;;anchois;thon;
es;(?:^|\W)pulpo;;poulet;poulpe;
es;espárragos;;fonds d'artichauts;asperges;
es;helado de piña;;à la noix de coco;à l'ananas;
es;piña;;pineapple|pine|noix de coco;ananas;
es;ciruelas pasas;;cerises dénoyautées;pruneaux;
es;tomates? (?:de )?(?:pera|ciruela);;tomates (?:cerises?|séchées|de type cerise);tomates olivettes;
es;harina de pan;;chapelure;farine à pain;
es;(?:^|\W)peras de;;pêches;poires;
es;manteca de cerdo;;graisse de porc|manteca de (?:porc|cerdo);saindoux;
es;pimientos?;guindilla|seco|picante|choricero|ñora;piments?(?: chiles)?;poivron|poivrons;
es;pimientos?;;pimentón choricero;piment choricero séché;
es;cilantro;;ciboulette;coriandre;
es;caldo;agua;eau;bouillon;
es;azafrán;;d'afran;de safran;
es;harina de ma[ií]z|maíz;;maçon;maïs;
es;cebada;;épeautre;orge;
es;pasas;;passe-pierre;raisins secs;
es;morcillas?;;saucisses de sang|saucisses? de porc|saucisses de morcilla|morcilles?;boudin noir;
es;cebolla;;cebolleta|cebolla;oignon;
es;orégano|oregano;;orégano?|orégan;origan;
es;comino;;comique|comino;cumin;
it;fagioli(?!ni);fave;fèves|fagioles;haricots;f>m
it;fagiolini;;fèves;haricots verts;
it;ceci;;pois|fèves;pois chiches;
it;acciughe;;morue;anchois;
it;anatra;;anatra;canard;
it;maiale;;agneau;porc;
it;vitello;manzo|bovin|vitellon|bue;bœuf|boeuf;veau;
it;tacchino;;poulet(?: fermier)?;dinde;
it;mandorle;nocciole;noisettes|mandorles;amandes;
it;cozze;;coques|calamar;moules;
it;pomodor[oi] pelat;;pomme pelée;tomate pelée;
it;pomodori;patate;pommes de terre;tomates;
it;arancia;;citron;orange;
it;porro;;oignon nouveau|fettes d'oignon nouveau;poireau;
it;dragoncello;;cerfeuil;estragon;
it;scalogno;;émincé d'oignon nouveau|oignon nouveau|scalogne;échalote;
it;capperi;;capperi|capres|capeurs;câpres;
it;(?:^|\W)peperoni;;piments?;poivrons;
it;olio di semi di arachidi;;tournesol;arachide;
it;aceto;;acide (?:acétique|vinaigré)|acide(?: de vin)?;vinaigre;
it;strutto;;graisse de porc|strutto|lstrutto|beurre;saindoux;
it;bicarbonato;;levure;bicarbonate;
it;maggiorana;;menthe poivrée;marjolaine;
it;burro;;margarine|mantequilla;beurre;
it;cipoll;;onion|cebolleta;oignon;
it;peperone crusco;;poivre concassé;piment doux séché;
it;cumino;;cumarin;cumin;
it;senape;;sénap;moutarde;
it;grano saraceno;;sarrazin;sarrasin;
de;Kochbirnen|Birnen;Lauch|Porree;poireaux|cerises;poires;
de;Nelken;Muskat|Zimt|Oregano;noix de muscade|cannelle|origan;clous de girofle;
de;Mandeln;;mandales|noix;amandes;
de;Bohnen;;fèves;haricots;f>m
de;Erbsen;Bohnen;fèves;petits pois;f>m
de;Puten\w*;;poulet;dinde;
de;Lachs;;morue;saumon;
de;Sojaschnetzel|Soja-Schnitzel;;blanc de poulet|poulet|tranches de tofu;protéines de soja en morceaux;
de;Estragon;Petersilie;persil;estragon;
de;Dill;Petersilie;persil;aneth;
de;Dill;;dill;aneth;
de;Schnittlauch;Petersilie;persil;ciboulette;
de;Schnittlauch;Zwiebel;oignons? verts?;ciboulette;
de;Himbeeren;Erdbeeren;fraises;framboises;
de;Blumenkohl;;brocoli;chou-fleur;
de;Haselnüsse;;noix de pécan|poudre d'amandes grillées;noisettes;
de;Kreuzkümmel;Koriander;coriandre;cumin;
de;Koriander;Kreuzkümmel;cumin;coriandre;
de;Kalb;Rind;bœuf|boeuf;veau;
de;Lamm;;veau;agneau;
de;Senf;;séné;moutarde;
de;Ingwer;;d'ingrédient en conserve;de gingembre mariné;
de;Lauch;Zwiebel;oignon;poireau;
de;[Ee]ssig;itronensäure;acide;vinaigre;
de;Weißweinessig;;bon vin blanc;bon vinaigre de vin blanc;
de;Chilischote;;poivron frais;piment frais;
de;Puderzucker;;puderzucker|poudre de cacao;sucre glace;
de;Muskat;Kürbis;muskat;noix de muscade;
de;Semmelbrösel;;mouillette;chapelure;
de;Spargel;;spargel;asperge|asperges;
de;Kapern;;capeurs;câpres;
de;Radieschen;;radicelles;radis;
de;Majoran;;majorane;marjolaine;
de;Oregano;;oregano|orégano?|orégan;origan;
de;Knoblauch;;knoblauch;ail;
de;Dinkel;;dinkel|blé Dinkel|blé dur|farine de céréales;épeautre;
de;Schinkenspeck;;jambon(?: cru)?;lard fumé;
de;Preiselbeeren;;cassis|canneberges;airelles;
de;Brühe;;bouillie;bouillon;
de;saure Sahne|Saure Sahne|Schmand;;fromage blanc|schmand;crème aigre;
de;Zwiebel;Schalotte;échalote;oignon;
de;Zucchini;;zucchinis?;courgette|courgettes;
'''
R = []
for l in T.strip().split('\n'):
    lang, src, sauf, bad, good, g = l.split(';')
    if not bad: continue
    s, _, p = good.partition('|')
    cs = 0 if lang == 'de' else re.I
    R.append((lang, re.compile((r'\b' if src[0].isalpha() else '') + '(?:' + src + ')', cs), re.compile(sauf, cs) if sauf else None,
              re.compile(r"(?<![a-zà-ÿœ'’-])((?:[dl]['’])?)(" + bad + r')(?![a-zà-ÿœ-])', re.I), s, p or s, g))

TAB = [('é','és','ée','ées'),('cuit','cuits','cuite','cuites'),('frais','frais','fraîche','fraîches'),('sec','secs','sèche','sèches'),('entier','entiers','entière','entières'),('blanc','blancs','blanche','blanches'),('vert','verts','verte','vertes'),('noir','noirs','noire','noires'),('moulu','moulus','moulue','moulues'),('cru','crus','crue','crues'),('gros','gros','grosse','grosses'),('grand','grands','grande','grandes'),('petit','petits','petite','petites'),('moyen','moyens','moyenne','moyennes'),('coupé','coupés','coupée','coupées'),('anglais','anglais','anglaise','anglaises'),('beau','beaux','belle','belles'),('confit','confits','confite','confites'),('réduit','réduits','réduite','réduites'),('surgelé','surgelés','surgelée','surgelées'),('naturel','naturels','naturelle','naturelles'),('prêt','prêts','prête','prêtes'),('un',None,'une',None),('le','les','la','les'),('du','des','de la','des'),('au','aux','à la','aux')]
FEM = 'châtaigne aubergine patate coriandre échalote farine chapelure marjolaine roquette ciboulette dinde moutarde crème levure bavette poire tomate pêche courgette rhubarbe orge igname lotte moule caille squille langouste morille courge présure margose roquette livèche scarole myrtille nèfle chicorée christophine soupe sauce figue menthe'.split()
FEMP = 'betteraves caissettes cailles lottes squilles langoustes morilles courges margoses myrtilles écrevisses christophines queues tranches boulettes entrecôtes côtes galettes couennes trompettes langoustines saucisses scaroles nèfles oies châtaignes aubergines patates écrevisses échalotes câpres cacahuètes noisettes amandes framboises pêches tomates huîtres palourdes moules poires blettes fèves graines feuilles asperges figues protéines airelles courgettes noix'.split()
MASP = 'grains haricots oignons petits pois poivrons pignons pruneaux raisins flocons épinards gésiers radis chorizos clous pleurotes piments safous abricots'.split()
FORCE_P = False
SING = ('ananas', 'panais', 'radis', 'noix', 'anchois', 'maïs', 'frais', 'anis', 'ails', 'pois', 'cassis', 'ris')
def traits(good):
    w = re.split(r"[ ,(]", re.sub(r"^(?:[dl]['’]|de |à l')", '', good.lower()))[0]
    if w in FEM: return 1, 0
    if w in FEMP: return 1, 1
    if FORCE_P and w.endswith(('s', 'x')) and w not in SING: return 0, 1
    if w in MASP and not good.lower().startswith('petits pois') or good.lower().startswith('petits pois'): return 0, 1
    return 0, 0
def mot(w, f, p, det=False):
    lw = w.lower()
    if lw in ('thé', 'blé', 'purée', 'fumées', 'santé', 'quantité', 'variété', 'qualité', 'marinée') and lw != 'marinée': return w
    for row in TAB:
        if row[0] in ('un', 'le', 'du', 'au') and not det: continue
        forms = [x for x in row if x]
        if row[0] == 'é':
            m = re.fullmatch(r'(.+?)(ées|ée|és|é)', lw)
            if m and len(m.group(1)) > 2: return w[:len(m.group(1))] + (row[2 * f + p] or '')
        elif lw in forms:
            x = row[2 * f + p]
            return (x[0].upper() + x[1:] if w[0].isupper() else x) if x else w
    return w
def accord(t, a, b, good):
    """Accorde les adjectifs autour du mot remplacé t[a:b] avec le nouveau mot."""
    f, p = traits(good)
    m = re.search(r"\b(?:de|du|des|à|avec|ou|dans|pour|sans|en|par|le|la|les|un|une|sur|jusqu|selon|pendant)\b|\bd['’]|[;.:()]", t[b:])
    end = b + m.start() if m else len(t)
    seg = re.sub(r'[A-Za-zà-ÿœ]+', lambda x: mot(x.group(0), f, p), t[b:end])
    pre = t[:a]
    m = re.search(r"((?:\b(?:une?|la|le|les|du|des|au|aux|petite?s?|grande?s?|grosse?s?|belles?|beaux?|bon|bonne) )+)$", pre, re.I)
    if m: pre = pre[:m.start()] + re.sub(r'[A-Za-zà-ÿœ]+', lambda x: mot(x.group(0), f, p, True), m.group(1))
    return pre + t[a:b] + seg + t[end:], len(pre) + b - a

VOY = "aeiouyàâäéèêëîïôöùûüœæAEIOUÉÈÊÀÂÎÔŒ"
def elide(t):
    t = re.sub(r"\b([dD])['’](?=[bcçdfgjklmnpqrstvwxzBCDFGJKLMNPQRSTVWXZ])", lambda m: m.group(1) + 'e ', t)
    t = re.sub(r"\b([lL])['’](?=[bcçdfgjklmnpqrstvwxz])", lambda m: m.group(1) + 'e ', t)
    t = re.sub(r"\b([dD])['’](?=(?:yaourt|yogourt|haricot|houmous|yam|hareng|homard|halloumi|yuca|yuzu|ours[ -]))", lambda m: m.group(1) + ('’' if m.group(0)[1] == '’' else "'") if t[m.end():m.end()+4] == 'ours' else m.group(1) + 'e ', t)
    t = re.sub(r"\b([dD])e (?=[aeiouàâéèêîôûœAEIOÉÈÊÎÔŒ])(?!onz|un\b(?=-)|ouist|oui)", lambda m: m.group(1) + "'", t)
    t = re.sub(r"\b([lL])['’](?=(?:hareng|haricot|haddock|homard))", r"\1e ", t)
    t = re.sub(r"\b([dD])e (?=huile|huître|herbe|hibiscus|hydromel)", lambda m: m.group(1) + "'", t)
    return t

def paires(lang, src, fr):
    for L, rs, sauf, rb, s, p, g in R:
        if L != lang or not rs.search(src) or (sauf and sauf.search(src)): continue
        if re.search(r'(?<![a-zà-ÿœ])' + re.escape(s.lower()[:5]), fr.lower()) and s.lower() in fr.lower(): continue
        pos = 0
        for _ in range(6):
            m = rb.search(fr, pos)
            if not m or (_ and m.group(2).lower()[:4] != prem): break
            prem = m.group(2).lower()[:4]
            w = m.group(2); w1 = w.lower().split(' ')[0]
            plur = w1.endswith(('s', 'x')) and w1 not in SING or bool(re.search(r'(?:^|\s)(?:[2-9]|\d\d+|les|des|deux|trois|quelques) $', fr[:m.start()]))
            good = p if plur else s
            if w[0].isupper() and not m.group(1) and (m.start() == 0 or fr[:m.start()].rstrip()[-1:] in '.!?:;'): good = good[0].upper() + good[1:]
            art = m.group(1)
            if traits(good)[1] and art: art = {'l': 'les ', 'L': 'Les ', 'd': 'de ', 'D': 'De '}[art[0]]
            a = m.start() + len(art); fr = fr[:m.start()] + art + good + fr[m.end():]
            if re.search(r"(?:viande|gigot|épaule|cuisses?|queue|feuilles?|joues?|langue|filets?|pavés?|graines|farine|morceaux|tranches|boîtes?|branches|tiges?|brins?|poudre) (?:hachée? |moulue )?(?:de |d')$", fr[:a], re.I): pos = a + len(good)
            else: fr, pos = accord(fr, a, a + len(good), good)
        fr = re.sub(r"(?<!-)\b([Ll])(?:e|a) (?=[aeiouéèêîôœAEIOÉÈÊÔŒ](?!uf)|huî|huil)", lambda m: m.group(1) + "'", fr) if pos else fr
        if pos:
            fr = re.sub(r"\bune (cacahuète|châtaigne|aubergine)s\b", r"une \1", fr); pass
        if pos:
            fr = elide(fr); g2 = re.escape(traits and (p if p.split(' ')[0] in fr else s).split(' ')[0])
            fr = re.sub(r"\bde les (?=%s)" % g2, "des ", fr); fr = re.sub(r"\bà les (?=%s)" % g2, "aux ", fr); fr = re.sub(r"\bde le (?=%s)" % g2, "du ", fr); fr = re.sub(r"\bà le (?=%s)" % g2, "au ", fr); fr = re.sub(r"\btout la dinde", "toute la dinde", fr)
    return fr
