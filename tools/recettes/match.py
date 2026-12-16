"""Associe à chaque recette sans photo les plats Wikidata dont le nom français apparaît dans son titre.
Sortie : matches.json {id: [{"file", "label", "qid", "exact"}…]} (3 au plus, du plus précis au plus vague)."""
import gzip, json, os, re, unicodedata
DAT = os.path.expanduser('~/Downloads/APPS/Nutrifood/app/src/main/assets/recipes.dat')
GENERIC = set('''aliment nourriture plat plats repas cuisine mets dessert entree boisson viande poisson legume legumes fruit fruits
sauce soupe salade gateau pain biscuit tarte creme gelee confiture eau the cafe vin biere lait sucre sel huile beurre fromage
oeuf oeufs farine riz pates boulette ragout potage veloute puree gratin roti grillade friture omelette crepe beignet beignets
cocktail jus sirop liqueur alcool epice herbe condiment garniture farce marinade accompagnement amuse-bouche hors-d'oeuvre
agneau boeuf porc veau poulet canard dinde lapin mouton jambon lard saucisse poivron tomate pomme poire banane orange citron
oignon ail carotte chou haricot lentille pois courgette aubergine champignon epinard salade fraise framboise cerise abricot peche
chocolat vanille caramel miel noix noisette amande rouleau glace frite escalope madere porto'''.split())
def norm(s):
    s = unicodedata.normalize('NFD', s.lower().replace('œ', 'oe').replace('æ', 'ae').replace('’', "'"))
    s = ''.join(c for c in s if unicodedata.category(c) != 'Mn')
    s = re.sub(r"\(.*?\)", ' ', s)
    return ' '.join(re.sub(r's\b', '', w) if len(w) > 3 else w for w in re.findall(r"[a-z0-9'-]+", s))
dishes = json.load(open('dishes.json'))
index = {}
for qid, img, frs, ens, dish in dishes:
    if not dish: continue
    if re.search(r'\.(svg|gif|tiff?|pdf|djvu)$', img, re.I): continue
    for l in frs:
        n = norm(l)
        if len(n) >= 4: index.setdefault(n, []).append((qid, img, l))
recipes = [r for r in json.load(gzip.open(DAT)) if not r.get('img')]
out, exact, partial = {}, 0, 0
for r in recipes:
    names = [r['t']] + ([r['at']] if r.get('at') else [])
    found = []
    for name in names:
        t = re.sub(r' (i|ii|iii|iv|v|[0-9])$', '', norm(name))
        if t in index:
            found += [dict(file=i, label=l, qid=q, exact=True) for q, i, l in index[t]]
        words = t.split()
        for a in range(len(words)):
            for b in range(len(words), a, -1):
                sub = ' '.join(words[a:b])
                if sub == t or sub not in index: continue
                if b - a == 1 and (sub in GENERIC or len(sub) < 5): continue
                if a != 0: continue   # le plat doit être le début du nom (« Pancakes aux myrtilles » → pancake)
                found += [dict(file=i, label=l, qid=q, exact=False, n=b - a, ln=len(sub)) for q, i, l in index[sub]]
    seen, best = set(), []
    for f in sorted(found, key=lambda f: (not f['exact'], -f.get('n', 99), -f.get('ln', 99))):
        if f['file'] in seen: continue
        seen.add(f['file']); best.append({k: f[k] for k in ('file', 'label', 'qid', 'exact')})
    if best:
        out[r['id']] = best[:3]; exact += best[0]['exact']; partial += not best[0]['exact']
json.dump(out, open('matches.json', 'w'), ensure_ascii=False, indent=0)
print(f'{len(recipes)} sans photo → {len(out)} avec candidat ({exact} nom exact, {partial} nom partiel)')
