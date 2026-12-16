#!/usr/bin/env python3
"""Intègre pour de bon dans app/src/main/assets/recipes.dat les corrections acceptées par la modération (table base_overrides).
Le site et l'appli les appliquent déjà au démarrage ; les intégrer garde aussi les recettes justes hors connexion et pour
les nouvelles installations. Les corrections restent sur le serveur (les réappliquer ne change rien).
Usage : python3 scripts/supabase/integrer-corrections.py   puis   node web/tools/build-data.mjs"""
import gzip, json, os, re, urllib.request
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
props = open(os.path.join(ROOT, 'gradle.properties'), encoding='utf-8').read()
url = re.search(r'^nutrifoodSupabaseUrl=(.+)$', props, re.M).group(1).strip().rstrip('/')
key = re.search(r'^nutrifoodSupabaseKey=(.+)$', props, re.M).group(1).strip()
req = urllib.request.Request(url + '/rest/v1/base_overrides?select=recipe,data,photo', headers={'apikey': key})
fixes = {o['recipe']: o for o in json.load(urllib.request.urlopen(req, timeout=60))}
dat = os.path.join(ROOT, 'app/src/main/assets/recipes.dat')
recipes = json.load(gzip.open(dat))
n = 0
for r in recipes:
    o = fixes.get(r['id'])
    if not o: continue
    before = json.dumps(r, sort_keys=True, ensure_ascii=False)
    for k, v in (o.get('data') or {}).items():
        if k in ('t', 'd', 'i', 's', 'tip'): r[k] = v
    if o.get('photo'): r['img'] = o['photo'] if o['photo'].startswith('http') else f"{url}/storage/v1/object/public/photos/{o['photo']}"
    n += json.dumps(r, sort_keys=True, ensure_ascii=False) != before
with gzip.open(dat, 'wt', encoding='utf-8', compresslevel=9) as f: json.dump(recipes, f, ensure_ascii=False)
print(f'{len(fixes)} correction(s) sur le serveur, {n} recette(s) modifiée(s) dans recipes.dat')
