"""Télécharge une fois la liste des plats et aliments de Wikidata qui ont une photo (P18), avec leurs noms français.
Sortie : dishes.json [[qid, image, [noms fr…], [noms en…]], …]"""
import json, urllib.parse, urllib.request
UA = {'User-Agent': 'NutrifoodRecipeImages/1.0 (https://github.com/TmzVQS/Nutrifood)', 'Accept': 'application/sparql-results+json'}
ROOTS = ['Q746549', 'Q182940', 'Q13360264', 'Q41415', 'Q178359', 'Q7802', 'Q1778821', 'Q40050', 'Q2920963', 'Q8195619', 'Q3314483', 'Q11004', 'Q506']
DISH_ROOTS = {'Q746549', 'Q182940', 'Q13360264', 'Q41415', 'Q178359', 'Q7802', 'Q40050'}
def q(root, path):
    return f'''SELECT ?item ?img (GROUP_CONCAT(DISTINCT ?fr; separator="|") AS ?frs) (SAMPLE(?en0) AS ?ens) WHERE {{
  ?item {path} wd:{root} . ?item wdt:P18 ?img .
  {{ ?item rdfs:label ?fr FILTER(lang(?fr) = "fr") }} UNION {{ ?item skos:altLabel ?fr FILTER(lang(?fr) = "fr") }}
  OPTIONAL {{ ?item rdfs:label ?en0 FILTER(lang(?en0) = "en") }}
}} GROUP BY ?item ?img'''
import time
def run(q):
    u = 'https://query.wikidata.org/sparql?' + urllib.parse.urlencode({'query': q})
    with urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=300) as r: return json.load(r)
out, seen = [], {}
rows = []
for root in ROOTS:
    for path in ('wdt:P279+', 'wdt:P31/wdt:P279*'):
        try: rows += [dict(b, dish=root in DISH_ROOTS) for b in run(q(root, path))['results']['bindings']]; print(root, path, len(rows), flush=True)
        except Exception as e: print(root, path, 'échec', e, flush=True)
        time.sleep(2)
for b in rows:
    qid = b['item']['value'].rsplit('/', 1)[1]
    img = urllib.parse.unquote(b['img']['value'].rsplit('/', 1)[1]).replace(' ', '_')
    if qid in seen:
        if b['dish']: out[seen[qid]][4] = True
        continue
    seen[qid] = len(out)
    out.append([qid, img, b['frs']['value'].split('|'), b.get('ens', {}).get('value', '').split('|'), b['dish']])
json.dump(out, open('dishes.json', 'w'), ensure_ascii=False)
print(len(out), 'plats/aliments avec photo')
