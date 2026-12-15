"""Assemble le nouveau recipes.dat : texte retraduit depuis Wikibooks (parsed.json + translated.json),
le reste (id, catégories, image, temps…) gardé ; recettes non retraduites gardées telles quelles."""
import json, re, gzip, sys, unicodedata
S = '/Users/gls/Downloads/APPS/Nutrifood-recettes/work/'
old = json.load(open(S + 'recipes.json'))
parsed = json.load(open(S + 'nf/parsed.json'))
tr = json.load(open(S + 'nf/translated.json'))
import os
llm = {}
for f in ('nf/llm.json', 'nf/llm_fix.json', 'nf/llm_imper.json'):
    if os.path.exists(S + f): llm.update(json.load(open(S + f)))
def junk(s): return bool(re.search(r'Datos de receta|Rezept|Dati ricetta|\n\s*\w+\s*=', s))

def norm(s):
    s = unicodedata.normalize('NFD', s.lower().replace('œ', 'oe').replace('’', "'"))
    return re.sub(r'[^a-z0-9]+', ' ', ''.join(c for c in s if unicodedata.category(c) != 'Mn')).strip()

vocab = sorted({k for r in old for i in r.get('i', []) for k in (i.get('k') or [])}, key=len, reverse=True)
vocab_n = [(k, ' ' + norm(k) + ' ') for k in vocab if norm(k)]

VOW = 'aeiouyhâàéèêëîïôöûüœAEIOUYHÉÈÊÎÔ'
# Erreurs connues du traducteur dans les recettes
GLOSSARY = [(r"piments? (de l'|d')arbre", lambda m: m.group(0).split(' ')[0] + ' chile de árbol'), (r"\b[Mm]iel de pain\b", "mie de pain"), (r"\bdents? d'ail\b", "gousses d'ail"), (r"\b[Bb]ouilloire\b", "ébullition"),
            (r"\bpain rasé\b", "pain rassis"), (r"\bfromage rasé\b", "fromage râpé"), (r"\b(vos |les |des )?dents d'ail\b", lambda m: (m.group(1) or '') + "gousses d'ail"),
            (r"\bdent d'ail\b", "gousse d'ail"), (r"\bd'une marbre\b", "d'une bille"), (r"\bune marbre de\b", "une bille de"), (r"\bgâteau au marbre\b", "gâteau marbré"),
            (r"\bmotif de marbre\b", "motif marbré"), (r"\bsoit maquillée\b", "soit préparée"), (r"\bl'œuf blanc\b", "le blanc d'œuf"), (r"\b[Œœ]uf blanc\b", "blanc d'œuf"),
            (r"\bœufs blancs\b", "blancs d'œufs"), (r"\bbonbons? de gomme à mastic\b", "guimauve"), (r"\bgomme à mastic\b", "guimauve"),
            (r"\b[Mm]iettes de pain sec\b", "chapelure"), (r"\bPousses de pain sec\b", "Chapelure"), (r"\btête de gousses d'ail\b", "tête d'ail"),
            (r"\b[Ff]arine de pain\b", "chapelure"), (r"\b[Cc]roûtons de pain\b", "chapelure"), (r"\bmiettes de pain\b", "chapelure"),
            (r"\b[Cc]allosités\b", "tripes"), (r"\bmains de porc\b", "pieds de porc"), (r"\bunités? (?:de |d')?", ""), (r"\bCebollas?\b", "oignon"),
            (r"\b[Pp]apas\b", "pommes de terre"), (r"\bManí\b", "cacahuètes"), (r"\bChoclo\b", "maïs"), (r"\bCuy\b", "cochon d'Inde"), (r"\bcuy\b", "cochon d'Inde"),
            (r"\bJitomates?\b", "tomate"), (r"\bAj[ií]\b", "piment"), (r"\bCiantro\b", "coriandre"), (r"\bCuscous\b", "semoule de couscous"), (r"\bdégénéré\b", "égrené")]

def fr(s):
    s = s.strip()
    # « 240 ml (240 ml / 225 g) » : le poids
    s = re.sub(r'(\d[\d.,/½¼¾⅓⅔]*\s*(?:ml|l|cl|tasses?)\s*)\(\s*[\d.,½¼¾]+\s*(?:ml|g)?\s*/\s*([\d.,]+)\s*g\s*\)', r'\2 g', s)
    s = re.sub(r'(\d[\d.,/½¼¾⅓⅔]*\s*(?:ml|l|cl|tasses?)\s*)\(\s*([\d.,]+)\s*g\s*\)', r'\2 g', s)
    s = re.sub(r'\(\s*\)', '', s)
    s = re.sub(r'\s+([),.;:])', lambda m: m.group(1) if m.group(1) in '),.' else ' ' + m.group(1), s)
    s = re.sub(r'\(\s+', '(', s)
    s = re.sub(r'\b([Dd])e ([' + VOW + '])', r"\1'\2", s)
    s = re.sub(r"\b([Ll])e ([aeiouéèêh])", r"l'\2", s) if False else s
    s = re.sub(r'(\d)\.(\d)', r'\1,\2', s)
    s = re.sub(r'\b0,5\b', '½', s); s = re.sub(r'\b0,25\b', '¼', s); s = re.sub(r'\b0,75\b', '¾', s)
    s = re.sub(r'\s{2,}', ' ', s)
    for a, b in GLOSSARY: s = re.sub(a, b, s)
    return s[:1].upper() + s[1:] if s else s

UNITS = re.compile(r"\b(cuill[eè]res?|c\.)\s*(à|a)\s*(café|soupe|thé|dessert)\b|\bau goût\b", re.I)
def keys(line):
    n = ' ' + norm(UNITS.sub(' ', line)) + ' '
    for k, kn in vocab_n:
        if kn in n: return [k]
    return []

def T(seg):
    return llm.get(seg) or tr.get(seg)

def build(o, p):
    title = T(p['title'])
    if not title: return None
    ings, steps = [], []
    for x in p['ings']:
        t = T(x['h'] if isinstance(x, dict) else x)
        if t is None: return None
        ings.append({'h': fr(t)} if isinstance(x, dict) else {'x': fr(t), 'k': keys(t)})
    for x in p['steps']:
        t = T(x['h'] if isinstance(x, dict) else x)
        if t is None: return None
        steps.append({'h': fr(t)} if isinstance(x, dict) else fr(t))
    tips = [T(x) for x in p['tips']]
    if any(t is None for t in tips): return None
    d = T(p['d']) if p.get('d') and not junk(p['d']) else None
    if not [i for i in ings if 'x' in i] or not [s for s in steps if isinstance(s, str)]: return None
    r = dict(o)
    # Titres anglais retraduits ; les autres gardés : les noms de plats (« Ají de gallina ») se traduisent mal
    if p['lang'] == 'en': r['t'] = fr(title)
    elif p['title'] in llm:
        # Nom d'origine gardé comme titre (noms de plats), traduction du nom en dessous et cherchable
        at = fr(title)
        if norm(at) != norm(r['t']): r['at'] = at
        else: r.pop('at', None)
    if 'd' in r and not d and p.get('d') and junk(p['d']): r.pop('d')
    r['i'] = ings; r['s'] = steps
    if d: r['d'] = fr(d)
    if tips: r['tip'] = ' '.join(fr(t) for t in tips)
    if p.get('n'): r['n'] = p['n']
    return r

# Erreurs de quantité dans les recettes françaises (déjà fausses sur Wikibooks)
FIX = {('damper', "125 cl de lait"): "125 ml de lait", ('damper', "320 cl d'eau"): "320 ml d'eau",
       ('kugel', "500 cl de crème fraîche"): "500 g de crème fraîche",
       ('poulet-thai', "800 cl de lait de coco (soit deux boîtes)"): "80 cl de lait de coco (soit deux boîtes)",
       ('risotto-au-potimarron', "350 kg de riz rond"): "350 g de riz rond"}

SWEET = re.compile(r"sucre|miel|chocolat|confiture|sirop|vanille|caramel|cacao|crème glacée|fruits? confits|nutella|meringue|chantilly", re.I)
SALTY = re.compile(r"oignon|\bail\b|poulet|bœuf|boeuf|porc|viande|jambon|lardon|poisson|thon|saumon|crevette|bouillon|échalote|anchois|saucisse", re.I)

out, redone = [], 0
for o in old:
    p = parsed.get(o['id'])
    r = build(o, p) if p else None
    if r: redone += 1
    r = r or o
    # Plats salés rangés en dessert (tartes aux légumes, pâtés…)
    if 'Dessert' in r.get('k', []):
        t = ' '.join(i.get('x', '') for i in r['i'])
        if not SWEET.search(t) and SALTY.search(t):
            r['k'] = [('Soupe' if re.search(r'soupe|potage|velouté', r['t'], re.I) else 'Plat') if k == 'Dessert' else k for k in r['k']]
    for i in r['i']:
        if 'x' in i and (r['id'], i['x']) in FIX: i['x'] = FIX[(r['id'], i['x'])]
    out.append(r)
print('recettes', len(out), 'retraduites', redone, file=sys.stderr)
# Glossaire aussi sur les recettes traduites qui n'ont pas pu être reconstruites
def gl(t):
    for a_, b_ in GLOSSARY: t = re.sub(a_, b_, t)
    return t
for r in out:
    if not re.match(r'^(en|es|de|it)-', r['id']): continue
    for i in r['i']:
        for f in ('x', 'h'):
            if f in i: i[f] = gl(i[f])
    r['s'] = [gl(x) if isinstance(x, str) else {**x, 'h': gl(x['h'])} if 'h' in x else x for x in r['s']]
    for f in ('d', 'tip'):
        if isinstance(r.get(f), str): r[f] = gl(r[f])
json.dump(out, open(S + 'nf2/recipes.new.json', 'w'), ensure_ascii=False)

# Doublons : même plat (titre identique, éventuellement suffixé « 2 », « 3 ») ou mêmes ingrédients.
# On garde l'original français s'il existe, sinon la recette la plus complète.
def tkey(r): return re.sub(r'(\s+\d+)+$', '', norm(r['t']))
def ikey(r):
    k = tuple(sorted(norm(i['x']) for i in r['i'] if 'x' in i))
    return k if len(k) >= 3 else None
def score(r):
    return (0 if re.match(r'^(en|es|de|it)-', r['id']) else 1, bool(r.get('img')), len(r['i']) + sum(len(s) for s in r['s'] if isinstance(s, str)) / 200)
TEMPLATE = re.compile(r'vorlage|plantilla|template|modello|^kuchen$|^rezept', re.I)
def placeholder(r):
    xs = [i['x'].strip() for i in r['i'] if 'x' in i]
    return not xs or sum(bool(re.match(r'^(ingr[ée]dient\s*\d*|zutat\s*\d*|ingrediente\s*\d*|:|\.+|-+)$', x, re.I)) for x in xs) * 2 >= len(xs)
out = [r for r in out if not placeholder(r)]
out = [r for r in out if not TEMPLATE.search(r['t']) and not TEMPLATE.search(r['id'].split('-', 1)[-1])]
# En trois tours (même titre, puis même nom traduit, puis mêmes ingrédients), sans enchaîner les rapprochements
def tr_name(r):
    n = r.get('at') or (r['t'] if r['id'].startswith('en-') else None)
    return re.sub(r'(\s+\d+)+$', '', norm(n)) if n else None
alias = {}
for keyf in (tkey, tr_name, ikey):
    win, nxt = {}, []
    for r in out:
        k = keyf(r)
        if k is None: nxt.append(r); continue
        if k not in win: win[k] = r; nxt.append(r)
        elif score(r) > score(win[k]):
            alias[win[k]['id']] = r['id']; nxt[nxt.index(win[k])] = r; win[k] = r
        else: alias[r['id']] = win[k]['id']
    out = nxt
def final(i):
    while i in alias: i = alias[i]
    return i
alias = {k: final(k) for k in alias}
json.dump(alias, open(S + 'nf2/recipes-alias.json', 'w'), ensure_ascii=False, sort_keys=True)
print('doublons retirés', len(alias), 'reste', len(out), file=sys.stderr)
for r in out:
    if re.search(r'\d$', r['id']): r['t'] = re.sub(r'(?<=[^\d\s])\s*\d+$', '', r['t'])
    r['t'] = re.sub(r'\s*\(\d+\)$', '', r['t'])
# Corrections faites à la main (étapes mal traduites que l'IA n'a pas pu reprendre)
SF = json.load(open(S + 'nf2/step_fix.json'))
for r in out:
    for n, x in enumerate(r['s']):
        if isinstance(x, str) and f"{r['id']}\t{n}" in SF: r['s'][n] = SF[f"{r['id']}\t{n}"]
json.dump(out, open(S + 'nf2/recipes.new.json', 'w'), ensure_ascii=False)
