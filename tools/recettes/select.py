"""Choisit pour chaque recette la première photo candidate qui montre bien un plat (étiquettes Vision de macOS).
Sortie : selected.json {id: {"file", "label", "score", "why"}} et review.html (planche de contrôle)."""
import gzip, html, json, os
DAT = os.path.expanduser('~/Downloads/APPS/Nutrifood/app/src/main/assets/recipes.dat')
R = {r['id']: r for r in json.load(gzip.open(DAT))}
L = json.load(open('labels.json')); M = json.load(open('matches.json'))
BAD = {'people', 'adult', 'animal', 'mammal', 'bird', 'pig', 'insect', 'arthropods', 'ant', 'raven', 'ungulates', 'document', 'printed_page',
       'handwriting', 'book', 'sign', 'illustrations', 'art', 'painting', 'statue', 'chalkboard', 'map', 'clothing', 'jeans', 'consumer_electronics',
       'conveyance', 'wheel', 'tire', 'coin', 'money', 'sport', 'ball', 'sports_equipment', 'jellyfish', 'underwater', 'celestial_body', 'moon'}
def verdict(f):
    lab = {l: float(c) for l, c in L.get(f, [])}
    bad = max((c for l, c in lab.items() if l in BAD), default=0)
    if bad >= 0.3: return 0, 'non : ' + ', '.join(l for l, c in lab.items() if l in BAD and c >= 0.3)
    food = max(lab.get('food', 0), lab.get('drink', 0) * 0.9)
    plate = max(lab.get('plate', 0), lab.get('bowl', 0))
    if food >= 0.3: return food, 'plat'
    if plate >= 0.85 and lab.get('food', 0) > 0.05: return 0.3, 'assiette'
    return 0, 'pas de nourriture reconnue'
import re, sys
sys.path.insert(0, '.'); from match import norm
STOPW = set('a au aux de des du d l la le les en et a la sans avec pour sur facon maison'.split())
def ing_words(r):
    out = set()
    for l in r.get('i', []):
        if isinstance(l, dict) and 'x' in l: out |= set(norm(l['x']).split())
    return out
QUAL = set("""facile facil rapide maison simple simples classique classiques basique basiques base leger legere legers legeres light traditionnel
traditionnelle traditionnels traditionnelles variante express ancienne grand mere authentique original originale ii iii iv vrai vraie veritable
petit petite petits petites grand grande mini maison familial familiale fait faite""".split())
REGION = re.compile(r'(aise|ais|oise|ois|ienne|ien|ane|an|enne|ene|ole|ol|ique|que)s?$')
def variant_ok(rid, c):
    # Correspondance partielle acceptée seulement si les mots en plus du nom du plat sont de simples qualificatifs
    if c['exact']: return True
    lab = set(norm(c['label']).split())
    extra = [w for w in norm(R[rid]['t']).split() if w not in lab and w not in STOPW]
    return all(w in QUAL or (len(w) > 4 and REGION.search(w) and w not in ing_words(R[rid])) for w in extra)
BLOCK = set(json.load(open('block.json'))) if os.path.exists('block.json') else set()
sel, rej = {}, {}
for rid, cands in M.items():
    for k, c in enumerate(cands):
        f = f'{rid}-{k}.jpg'
        if f not in L: continue
        s, why = verdict(f)
        if s > 0 and not variant_ok(rid, c): s, why = 0, 'variante : ingrédient différent'
        if f in BLOCK: s, why = 0, 'refusée à la relecture'
        if s > 0: sel[rid] = dict(file=c['file'], label=c['label'], exact=c['exact'], score=round(s, 2), why=why, thumb=f); break
        rej.setdefault(rid, []).append((f, why))
json.dump(sel, open('selected.json', 'w'), ensure_ascii=False, indent=0)
print(f'{len(M)} recettes avec candidats ; {len(sel)} photos retenues ; {len(M) - len(sel)} sans photo convenable')
def card(rid, f, sub, ok=True):
    return (f'<figure class="{"ok" if ok else "no"}"><img src="thumbs/{f}" loading="lazy"><figcaption><b>{html.escape(R[rid]["t"])}</b>'
            f'<br><small>{f} · {html.escape(sub)}</small></figcaption></figure>')
out = ['<!doctype html><meta charset="utf-8"><title>Photos proposées</title><style>body{font:14px system-ui;margin:16px;background:#111;color:#eee}'
       'div{display:grid;grid-template-columns:repeat(auto-fill,minmax(180px,1fr));gap:12px}figure{margin:0;background:#222;border-radius:10px;overflow:hidden}'
       'figure.no{opacity:.6;outline:2px solid #a33}img{width:100%;aspect-ratio:4/3;object-fit:cover;display:block}figcaption{padding:6px 8px}</style>',
       f'<h2>Retenues ({len(sel)})</h2><div>']
out += [card(rid, s['thumb'], f"{s['label']} · {s['why']} {s['score']}") for rid, s in sel.items()]
out += [f'</div><h2>Écartées ({sum(len(v) for v in rej.values())})</h2><div>']
out += [card(rid, f, why, False) for rid, v in rej.items() for f, why in v]
out += ['</div>']
open('review.html', 'w').write('\n'.join(out))
