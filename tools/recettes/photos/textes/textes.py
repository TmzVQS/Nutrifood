"""Corrige les textes des recettes : appelé à la fin de apply.py, avant d'écrire recipes.dat.
Ordre : quantités recalculées, mots mal traduits (en comparant avec l'original), lignes écrites à la main, règles générales, titres, portions."""
import json, re, os, collections, unicodedata
from paires import paires, elide
ICI = os.path.dirname(os.path.abspath(__file__)) + '/'
def lire(n): return [l.rstrip('\n') for l in open(ICI + n, encoding='utf-8') if l.strip()] if os.path.exists(ICI + n) else []
P = json.load(open(ICI + '../../nf/parsed.json'))
REGLES = [(re.compile(a), b) for a, b in (l.split('=>', 1) for l in lire('regles.txt'))]
QUANT = collections.defaultdict(dict)
for i, n, old, new in json.load(open(ICI + 'quantites.json')): QUANT[i][n] = (old, new)
MAIN = collections.defaultdict(list)
for f in ('lignes-autres.txt', 'lignes-main.txt', 'lignes-main2.txt', 'lignes-mesures.txt', 'lignes-main3.txt', 'lignes-main4.txt', 'lignes-main5.txt'):
    for l in lire(f):
        a = l.split('|', 2); MAIN[a[0]].append((a[1], a[2], f))
TITRES = {}
for lg in ('en', 'es', 'it', 'de'):
    for l in lire(f'titres-{lg}.txt'):
        a, b = l.split('|', 1); TITRES[a if a.startswith(lg + '-') and lg != 'en' else f'{lg}-{a}'] = b
for l in lire('titres-fr.txt'): a, b = l.split('|', 1); TITRES[a] = b
DIVERS = json.load(open(ICI + 'divers.json'))   # portions, types, recettes retirées
SRC = {}
def src(i):
    p = P.get(i)
    if not p: return None
    g = lambda x: ((x.get('h') or x.get('x') or '') if isinstance(x, dict) else x or '').split('\t', 1)[-1]
    return p['lang'], [g(x) for x in p['ings']], [g(x) for x in p['steps']]

VERBE = re.compile(r"^(?:(?:Faites|Faire) (?:prendre|fondre|chauffer|dissoudre|cuire|griller|préparer|écraser|râper|émincer finement|hacher finement)|Faites|Préparez|Prenez|Prélevez|Récupérez|Utilisez|Ajoutez|Séparez) (?=\d|[½¼¾⅓⅔⅛]|un |une |du |de la |de l'|des |le |la |l'|les |deux |trois |quatre |cinq |cinquante )", re.I)
def deverbe(t, s):
    m = VERBE.match(t)
    if not m: return t
    v = m.group(0).strip().lower(); r = t[m.end():].strip()
    part = re.match(r"(?:du |de la |de l'|des |le |la |l'|les )", r)
    if part: r = r[part.end():]
    r = re.sub(r'^(?:une|un) ', '1 ', r)
    r = re.sub(r'[;.]$', '', r).strip()
    if 'fondre' in v and not re.search('fécule|levure|coco', r): r += ', fondu'
    if 'émincer' in v or 'hacher' in v: r += ', hachés fin'
    if 'râper' in v: r += ', râpée'
    if 'séparez' in v and re.search('separ|getrennt', s): r += ', séparés'
    return r[0].upper() + r[1:]

def once(m):
    v = {'½': .5, '1,5': 1.5, '1 ½': 1.5}.get(m.group(1)) or float(m.group(1).replace(',', '.')); return f"{round(v * 30)} ml {m.group(2)}"

JPG = re.compile(r"(?:(?:Fichier|File|Image|Datei|Archivo|Imagen)\s*:\s*)?[^|\n.]{0,80}\.(?:jpe?g|png|gif|svg)\s*(?:\|[^|\n]*)*$", re.I)
def propre(t):
    t = t.replace("\u202f", " ").replace("\xa0", " ")
    t = re.sub(r"\{\\[^}]*\}|\{\{[^}]*\}\}|__[A-Z]+__", ' ', t)
    t = re.sub(r"\{\|[^\n]*", ' ', t)
    t = re.sub(r"<[^<>]{1,80}>|\[?https?://\S+\]?", ' ', t)
    t = re.sub(r"(?:%[0-9A-F]{2}){2,}\S*", ' ', t)
    t = re.sub(r"'{2,}", '', t)
    for a, b in REGLES: t = a.sub(b, t)
    t = re.sub(r"(?<![\d,.])0 (?=\w)", lambda m: m.group(0), t)
    t = re.sub(r"\s+([,.)])", r"\1", t); t = re.sub(r"\(\s+", '(', t); t = re.sub(r"\(\s*\)", '', t); t = re.sub(r"[ \t]{2,}", ' ', t)
    return t.strip()

def norm(t): return ''.join(c for c in unicodedata.normalize('NFD', t.lower().replace('œ', 'oe')) if not unicodedata.combining(c))
VOC = None
def cles(t, voc):
    """Mots-clés d'une ligne d'ingrédient : les plus longs noms connus présents dans la ligne."""
    # « cuillère à café » et « tasse à café » mesurent, ce n'est pas du café
    u = re.sub(r'\b(cuil\w*|c\.?|cc?|tasses?)( rases?| bombees?| bien pleines?)? ?a ?\.?(cafe|the)\b', ' ', norm(t))
    u = ' ' + re.sub(r'[^a-z0-9]+', ' ', u) + ' '; out = []
    for k, n, x in voc:
        m = x.search(u)
        if m: out.append((m.start(), k)); u = u[:m.start()] + ' ' + '#' * (m.end() - m.start() - 1) + u[m.end():]
    return [k for _, k in sorted(out)]

JOURNAL = []
def blocs(n):
    # « @id », puis une ligne par ingrédient ou par étape ; « ## » = sous-titre
    r = {}; cur = None
    for l in lire(n):
        if l.startswith('@'): cur = r.setdefault(l[1:].strip(), [])
        else: cur.append({'h': l[3:].strip()} if l.startswith('## ') else l.strip())
    return r
ETAPES = blocs('etapes.txt'); INGR = blocs('ingredients.txt')
# Parties de l'original perdues à l'import : fin de la recette (cuisson, montage, sauce) et ingrédients oubliés
SUITE = blocs('suites.txt'); AJOUT = blocs('ajouts.txt')

# Liens vers les autres langues, signatures des contributeurs, légendes de photos collées au texte
PIED = re.compile(r"\s*(?:(?:Recette de )?(?:Livre de (?:cuisine|recettes)|Kochbuch|Cookbook|Libro di cucina|Kookboek|Artes culinarias|Arts culinaires|Resep|Книга|Кухня|Куисиска|Książka kucharska|Recette de cuisine) ?[/:]|料理本/|ספר|کتاب|Блины$).*$", re.S)
SIGNE = re.compile(r"\s*(?:-{2,}\s*)?(?:[A-ZÀ-Ý][\w.]*(?: [A-ZÀ-Ý][\w.]*){0,2},? )?(?:le )?(?:\d\d?:\d\d, )(?:le )?\d\d?(?:\.|er)? [\wéû]+\.? \d{4} \((?:UTC|CES?T)\)[\s-]*$|\s*(?:[A-ZÀ-Ý]\w+,? )(?:le )\d\d?[,/]\d\d?[,/]\d{4}\s*$")
NUMERO = re.compile(r"^(?:\d*\.?(?:jpe?g|png))?\s*(?:Étape|Etape) ?\d+(?: ?[.):–-]+ ?| OPTIONNELLE ?)", re.I)
def pied(t):
    t = re.sub(r'(?:Fichier|Dossier|Datei) ?:[^.|]{0,60}?\.(?:jpe?g|png|ogg)\s*\d*\.?\s*', '', t)
    t = re.sub(r"^Fichier ?:Bibliothèque publique de l'UQAM\.\s*", '', t)
    return SIGNE.sub('', PIED.sub('', t)).strip()

# Aliments mal traduits propres à une recette : « id;mauvais;bon|bons », partout dans la recette, avec l'accord
import paires as paires_mod
from paires import TAB, traits, accord, SING
def lit_aliments():
    out = []
    for l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'aliments-main.txt'), encoding='utf-8'):
        l = l.strip()
        if not l or l.startswith('#'): continue
        i, bad, good = l.split(';', 2); a, _, b = good.partition('|')
        out.append((i, re.compile(r"(?<![a-zà-ÿœ'’-])((?:[dl]['’])?)(" + bad + r')(?![a-zà-ÿœ-])', re.I), a, b or a, l))
    return out
ALIMENTS = lit_aliments(); ALIM_VU = set()
def aliments(i, t):
    for q, rx, a, b, l in ALIMENTS:
        if not (i == q or q.endswith('*') and i.startswith(q[:-1])): continue
        pos = 0
        for _ in range(12):
            m = rx.search(t, pos)
            if not m: break
            ALIM_VU.add(l); w = m.group(2); w1 = w.lower().split(' ')[0]
            plur = w1.endswith(('s', 'x')) and w1 not in SING or bool(re.search(r'(?:^|\s)(?:[2-9]|\d\d+|les|des|deux|trois|quelques) $', t[:m.start()]))
            good = b if plur else a
            if w[0].isupper() and not m.group(1) and (m.start() == 0 or t[:m.start()].rstrip()[-1:] in '.!?:;'): good = good[0].upper() + good[1:]
            art = m.group(1)
            if plur and art: art = {'l': 'les ', 'd': 'de '}[art[0].lower()]
            x = m.start() + len(art); t = t[:m.start()] + art + good + t[m.end():]
            paires_mod.FORCE_P = True
            t, pos = accord(t, x, x + len(good), good); paires_mod.FORCE_P = False
            t = elide(re.sub(r"\b([Ll])(?:e|a) (?=[aeiouéèêîôœ](?!uf|nz)|huî|huil)", lambda m: m.group(1) + "'", t))
            pos = max(0, pos - 2)
            t = re.sub(r"\bde le (?=[a-zà-ÿ])", 'du ', re.sub(r"\bde les (?=[a-zà-ÿ])", 'des ', t)) if art else t
    return t

# Une description coupée au milieu d'une phrase (image ou lien perdu à l'import) : on s'arrête à la phrase d'avant
COUPE = re.compile(r"(?:^|(?<=[.!?»)])\s)[^.!?]*(?<![\w'’-])(?:à|de|du|des|les|le|la|dans|avec|par|sur|et|ou|au|aux|en|pour|comme|que|qui|un|une)\s*\.?\s*$")
def entiere(d): return COUPE.sub('', d).strip()

# « oignon nouveau » inventé par la traduction quand l'original dit simplement « oignon »
NOUV = re.compile(r'scallion|spring|green onion|welsh|bunching|shallot|salad onion|young|cebollet|tiern|verdeo|cambray|cebollí?i?n|cebollita|china|larga|junca|cipollott|novell|fresc|Frühling|Lauch|Schalott|junge|grüne Zw|[Ss]prout|negi|jeune|nouveau', re.I)
def nouveau(src, t):
    if not t or NOUV.search(src or ''): return t
    return re.sub(r"\b(oignons?)(?: de printemps| nouveaux?)\b", r"\1", t, flags=re.I)

# Recettes sans type : d'après le titre, pour ne pas proposer une pâte brisée ou un mélange d'épices comme repas
TYPES_TITRE = [(k, re.compile(x, re.I)) for k, x in [
    ('Sauce', r"^(mélange (d'épices|sucré d'épices|pour fruits|au sucre roux)|épices |assaisonnement|herbes de|fines herbes|garam|baharat|poudre (de piment|à cinq)|sel |poivre |chutney|moutarde|mayonnaise|aïoli|béchamel|tzat?d?ziki|tzatzíki|pesto|zhoug|chimichurri|ghee|beurre manié|beurre baratté|huile |vinaigre |fond de|duxelles|mirepoix|fécule délayée|colorant|sofrito|pipián|bagna cauda|sauce|salsa|condiment|confit d'oignon|citrons? (confit|marinés)|bouillon d|farine (épicée|auto)|caramel liquide|tapenade|eshabwe|aavakaaya|corom chatni|sofrito|pâte de haricots rouges|guacamole|umeboshi|roux$|comment paner|tahini|tartinade d'aub|chou confit)"),
    ('Boisson', r"^(lait |jus |vin |tchaï|chai$|eau-de-vie|cocktail (au rhum|de fruits)|punch|kéfir|maté|guarapita|horchata|fernet|boisson|chapman|kunun|lait$|gato rojo|ibiwungu|bière|milk-shake|smoothie|tsampa|crème budwig$|resolí)"),
    ('Pain', r"^(pâte (brisée|feuilletée|sablée|sucrée|à frire|à choux|wonton|à raviole|filo|à pâté|pour chaussons|à pizza)|levain|bretzel|damper|feuilles à wontons|pâte levée|tortillas de blé|crumpets|galettes croustillantes au sésame|galette de pain d'ombrie|pain|petits pains|msemmen|hallah|chola|gurasa|canjéro|lángos|pufftaloons|hosties|dabo|coca briochée|dabo kolo|gimblette|ploye|tourteline|touffaye)"),
    ('Dessert', r"chocolat|gâteau|biscuit|cookie|fudge|glaçage|nappage|crumble|dessert|flan|confiture|confiserie|mousse (onctueuse)|crème (d'amande|de coco|fouettée|au caramel|au beurre|bavaroise|mousseline|nigériane)|^crème budwig|bircher|muesli|granola|porridge|flocons d'avoine$|dulce|dorayaki|dame blanche|makroud|natillas|neules|pâte de (fruits|coings|noix)|poires? (au|de)|pêches? au|pouding|pudding de pain|quinoa au lait|riz au lait|sucre|galette (facile des|de lisieux)|gaufre|charoset|carrés|tire de|tortas sev|tocinillo|xuixo|leche frita|huevos|œufs royaux|pastel de|ensaimada|beignets? (de banane|ronds|nigér|d'afrique|\(buñuelos|de maría|de potiron|de patate|hausa|libér|sud-afr|de manioc rw)|mandazi|puff puff|vetkoek|sablés|madeleine|magdalena|oreillettes|coings|melon au|pommes au four|brioche|modak|soji|turon|muffin|gelée|bonbon|gullisuwa|fruits? (nig|glac)|bâtonnets glacés|brochette de fruits|abricots confits|pão-de|quesada|gató|coca (fabiola|de llanda)|congretes|amandes grillées au sucre|sevillana|cornet|bolinhos de mandioca com|rioute|chè$|champorado|coco pops|monkey butter|marmelade|flocons de noix|kala |cacahuètes et|pain de figues|mangue séchée|leicaj|akamu|bouillie d'avoine|céréales|mató|boules de lait|amlou|bimuelos|sweet|pastilla sucr|samsa|strufuggiu|tozzetti|far breton|cupcake|kaiserschm|poffertjes|forêt-noire|meringue|île d'ananas|bonshommes|sabayon|sopaipillas au sirop|^anneaux|croquants aux|raisins à l'eau|berlingozzo|crème à la vanille|mille-feuille|beignets de frise|compote|khao niao|po'e|crème de tofu|crème de pêche|struwen|crêpes aux pommes|pommes fondantes|ruifard|tarte (capuchina|aux corn)|galette du pauvre|miettes de pain au lait"),
    ('Soupe', r"^(soupe|velouté|potage|bouillon|gaspacho|gazpacho|tourain|tom ka|caldo verde|zviti|changua|kaq ik|locro|mmong)"),
    ('Accompagnement', r"^(frites|pommes de terre (frites|rôties|sautées|entières)|purée|chips|croûtons|quartiers|rondelles|fufu|èbà|amala|akpu|posho|ugali|nsima|nshima|tuwo|touwon|sadza|funje|lafun|polenta|quinoa cuit|orge|riz (rouge|parfumé|grillé)|choucroute|igname|taro|banane plantain bouillie|pois chiches cuits|haricots verts|olives|carottes|confit|poivrons grillés|conserves|tofu$|tempeh|seitan fait|nattō|hominy|semoule|pupuru|pâte de|nni ede|pommes frites|poireaux au four|colcannon|irio|mushy|rösti|tostones|gonja|aubergines marinées|courgette au|patate douce au|épinards|farce|chair à saucisse|tuiles au fromage|tvorog|wara|fromage|ogorki|krummelpap|mudde|génfo|grits|xarém|asida|egb|ikòk|ji mmanu|ogolale|poundo|frijoles ref|couscous$)"),
]]
# Les ustensiles n'ont rien à faire parmi les ingrédients : ils partaient dans la liste de courses
USTENSILES = re.compile(r"^((un|une|des|\d+) )?(papier (sulfurisé|cuisson)|planche( en bois massif|$)|tamis$|mixeur$|saladier( \"rond\"|$)|spatule$|bol$|râpe$|rouleau à pâtisserie|passoires?\b|sac à poche|film alimentaire|cure-dents$|four$|casserole$|plat à gratin$|marmite norv|thermomètre alim|plaque de cuisson|récipients? (en cristal|\d|adapté)|bouteille (en cristal|à large)|bocaux (en verre|de 800)|bocal en verre|moules? (à muffins|à pain|\d+x|pour gâteau)|batteur$|cuillère en bois$)", re.I)
def sans_ustensiles(ls):
    out, outils = [], False
    for l in ls:
        if 'h' in l: outils = bool(re.match(r"(ustensiles|matériel|nécessaire$|équipement)", l['h'], re.I))
        if not outils and not ('x' in l and USTENSILES.search(l['x'])): out.append(l)
    return out

def type_du_titre(t):
    return next(([k] for k, x in TYPES_TITRE if x.search(t)), [])

SOUS_TITRES = {a: {int(x) for x in b.split(',')} for a, b in (l.split('|') for l in lire('titres-etapes.txt') if not l.startswith('#'))}
# Lignes qui ne sont pas des étapes : liens vers d'autres recettes, signatures, formules, restes de mise en page
RIEN = re.compile(r"""(?:Recette recueillie par .*|Recueilli par|.{0,25}\bSmacznego.*|!*\s*Bon appétit\b.{0,20}|Tama'a maitai.*|.{0,3}Étape \d+|\(?(?:(?:Temps (?:de |d'|estimé|total)|Préparation ?:|Cuisson ?:|environ).{0,25})?\d+ ?(?:min|minutes|h|heures?)(?: \d+| de préparation| environ)*\)?|Étapes ?:|.*=.*\|)[ .!:]*""", re.I)
LIENS = re.compile(r'(?:Tiramisù (?:classique|vegan|au yaourt|à la (?:Nuccio|ricotta))|Risotto (?:à la milanaise|au potimarron|au poulet|de saumon|au noir)|Kochhaus|Martin|Kokboken/.*|Livret de cuisine/.*|Recette:.*|Sinigang na Baboy|Tangsuyuk|Recettes de pain au yaourt|Thon grillé à la méditerranéenne|Ad lib .*|Un|Un batteur \(de préférence.*|Vin rosé de Provence|Fonds de tarte)')
NOTES = {a: {int(x) for x in b.split(',')} for a, b in (l.split('|') for l in lire('notes.txt') if not l.startswith('#'))}
mis_ = lambda v, t: t if isinstance(v, str) else {**v, 'h': t}
txt_ = lambda v: v if isinstance(v, str) else (v.get('h') or v.get('x') or '')
def finition(r):
    '''Sous-titres numérotés comme des étapes, « étapes » qui n'en sont pas, titres sans rien derrière.'''
    out = []
    for n, v in enumerate(r['s']):
        t = txt_(v).strip()
        if t[:1] == ':': t = t.lstrip(': '); v = mis_(v, t[:1].upper() + t[1:])
        if RIEN.fullmatch(t) or LIENS.fullmatch(t): continue
        if isinstance(v, str) and (n in SOUS_TITRES.get(r['id'], ()) or (t.endswith(':') and len(t) <= 45 and len(t.split()) <= 5)):
            v = {'h': t.lstrip('- ').rstrip(' :')}
        out.append(v)
    if r['id'] in NOTES:
        dep = [l['x'].rstrip(' .') + '.' for n, l in enumerate(r['i']) if n in NOTES[r['id']] and 'x' in l]
        r['i'] = [l for n, l in enumerate(r['i']) if n not in NOTES[r['id']]]
        tip = r.get('tip') or ''
        r['tip'] = tip + dep if isinstance(tip, list) else ' '.join([tip] * bool(tip) + dep)
    ing = []
    for l in r['i']:
        t = (l.get('x') or '').strip()
        if t.endswith(':') and 'bouillon' not in t: l = {'h': t.rstrip(' :')}
        ing.append(l)
    for L in (out, ing):
        while L and isinstance(L[-1], dict) and 'h' in L[-1]: L.pop()
        k = 0
        while k + 1 < len(L):   # deux titres de suite : « Pour 4 personnes » puis « Pâte »
            a, b = L[k], L[k + 1]
            if isinstance(a, dict) and isinstance(b, dict) and 'h' in a and 'h' in b and a['h'] == b['h']: L.pop(k)
            else: k += 1
    r['s'], r['i'] = out, ing
    return r
def corrige(out):
    cc = collections.Counter(k for r in out for l in r['i'] for k in l.get('k') or ())
    voc = [(k, n, re.compile(' ' + ' '.join(re.escape(w) + '[sx]?' for w in n.split()) + '(?= )')) for k, n in sorted(((k, re.sub(r'[^a-z0-9]+', ' ', norm(k)).strip()) for k in cc), key=lambda x: -len(x[1]))]
    res = []
    for r in out:
        i = r['id']
        if i in DIVERS['retirees']: continue
        so = src(i); r = json.loads(json.dumps(r, ensure_ascii=False)); orig = [l.get('x') for l in r['i']]
        # 1. ingrédients : quantités et mots
        for n, l in enumerate(r['i']):
            f = 'h' if 'h' in l else 'x'; t = l[f]
            if so and len(so[1]) == len(r['i']):
                s = so[1][n]
                if n in QUANT[i] and QUANT[i][n][0] == t: t = QUANT[i][n][1]
                t = nouveau(s, paires(so[0], s, t))
                if i != 'en-americanized-eggplant-parmesan': t = deverbe(t, s)
            l[f] = t
        def txt(v): return v if isinstance(v, str) else v.get('h')
        def mis(v, t): return t if isinstance(v, str) else {**v, 'h': t}
        for n, v in enumerate(r['s']):
            if so and len(so[2]) == len(r['s']): r['s'][n] = mis(v, nouveau(so[2][n], paires(so[0], so[2][n], txt(v))))
        # 2. règles générales
        for l in r['i']:
            f = 'h' if 'h' in l else 'x'
            l[f] = re.sub(r'^(1 ½|1,5|½|\d+) onces? (de .*)$', once, propre(l[f]))
        r['s'] = [mis(v, propre(txt(v))) for v in r['s']]
        # 3. lignes écrites à la main (sur le texte d'origine ou déjà corrigé)
        for loc, ch, f in MAIN[i]:
            k, n = loc[0], loc[1:]
            whole = ch.startswith('=') and not ch.startswith('=>')
            old, new = (None, ch[1:]) if whole else ch.split('=>', 1)
            def app(t):
                if whole: return new
                if old in t: return t.replace(old, new)
                o2 = propre(old)
                if o2 and o2 in t: return t.replace(o2, propre(new) if new else '')
                JOURNAL.append((i, loc, old, t[:160])); return t
            if k == 'd': r['d'] = app(r.get('d') or '')
            elif k == 't': r['t'] = app(r['t'])
            elif k == 'i':
                if int(n) >= len(r['i']): r['i'].append({'x': app('')})
                else:
                    l = r['i'][int(n)]; g = 'h' if 'h' in l else 'x'; l[g] = app(l[g])
            elif k == 's' and int(n) >= len(r['s']): JOURNAL.append((i, loc, 'étape absente', len(r['s'])))
            elif k == 's': r['s'][int(n)] = mis(r['s'][int(n)], app(txt(r['s'][int(n)])))
            elif k == 'p':
                tip = r.get('tip') or ''
                j = [tip] if isinstance(tip, str) else tip
                if not any(old in x or propre(old) in x for x in j): JOURNAL.append((i, loc, old, str(j)[:160]))
                j = [x.replace(old, new) if old in x else x.replace(propre(old), new) for x in j]
                r['tip'] = j[0] if isinstance(tip, str) else j
        if i == 'en-americanized-eggplant-parmesan':
            j = [k for k, l in enumerate(r['i']) if (l.get('x') or l.get('h')).startswith('Coupez le dessus')][0]
            r['s'] = [l.get('x') or l.get('h') for l in r['i'][j:]] + r['s']; r['i'] = r['i'][:j]; orig = orig[:j]
        if i in ETAPES: r['s'] = list(ETAPES[i])
        if i in INGR: r['i'] = [x if isinstance(x, dict) else {'x': x} for x in INGR[i]]; orig = []
        if i in SUITE: r['s'] += SUITE[i]
        if i in AJOUT: r['i'] += [x if isinstance(x, dict) else {'x': x} for x in AJOUT[i]]
        def sans(v):
            # « Étape 3 : Faites… » → « Faites… » ; « Étape 1 – Préparation » seul devient un sous-titre
            t0 = pied(txt(v)); t1 = NUMERO.sub('', t0)
            if t1 != t0 and isinstance(v, str) and 0 < len(t1) < 60 and '.' not in t1: return {'h': t1[:1].upper() + t1[1:]}
            return mis(v, t1[:1].upper() + t1[1:])
        r['s'] = [sans(v) for v in r['s']]
        # 4. étapes qui ne sont qu'une photo, une description abîmée
        r['s'] = [v for v in r['s'] if txt(v).strip(' .:|-') and not re.fullmatch(r'(?:Étape|Etape|Step|Schritt|Paso) ?\d*[ .:]*', txt(v))]
        s2 = []
        for v in r['s']:
            t = txt(v)
            if re.search(r'\.(?:jpe?g|png|gif)\b', t, re.I):
                t = re.sub(JPG, '', t).strip(' |')
                if not t: continue
            s2.append(mis(v, t))
        r['s'] = s2
        d = r.get('d')
        if d:
            d = entiere(pied(propre(d)))
            if re.search(r'cellpadding|\\pos|ALIGN=|\{\{|\|\}|valign|bgcolor', d) or len(d) < 12: d = ''
            if d: r['d'] = d
            else: r.pop('d', None)
        elif 'd' in r: r.pop('d')
        if r.get('tip'):
            r['tip'] = pied(propre(r['tip'])) if isinstance(r['tip'], str) else [x for x in (pied(propre(x)) for x in r['tip']) if x]
            if not r['tip']: r.pop('tip')
        if any(i == q or q.endswith('*') and i.startswith(q[:-1]) for q, *_ in ALIMENTS):
            for l in r['i']:
                f = 'h' if 'h' in l else 'x'; l[f] = aliments(i, l[f])
            r['s'] = [mis(v, aliments(i, txt(v))) for v in r['s']]
            if r.get('d'): r['d'] = aliments(i, r['d'])
        r['t'] = TITRES.get(i) or propre(r['t'])
        if i in DIVERS['portions']: r['n'] = DIVERS['portions'][i]
        if i in DIVERS['types']: r['k'] = DIVERS['types'][i]
        elif not r.get('k'): r['k'] = type_du_titre(r['t'])
        for n, l in enumerate(r['i']):
            if 'x' in l:
                l['x'] = l['x'][:1].upper() + l['x'][1:]
                if n >= len(orig) or l['x'] != orig[n] or 'café' in l.get('k', []): l['k'] = cles(l['x'], voc)
        # « Abréviations : G = grammes » en fin de liste
        for q, l in enumerate(r['i']):
            if (l.get('x') or l.get('h') or '').startswith('Abkürz'): r['i'] = r['i'][:q]; break
        r['i'] = sans_ustensiles([l for l in r['i'] if (l.get('x') or l.get('h') or '').strip()])
        res.append(finition(r))
    for q, _, _, _, l in ALIMENTS:
        if l not in ALIM_VU: print('ALIMENT NON TROUVÉ', l)
    return res
