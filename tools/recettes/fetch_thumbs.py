"""Télécharge une vignette (400 px) de chaque photo candidate, pour la vérification. Reprise possible."""
import hashlib, json, os, time, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor
UA = {'User-Agent': 'NutrifoodRecipeImages/1.0 (https://github.com/TmzVQS/Nutrifood)'}
m = json.load(open('matches.json'))
jobs = [(rid, k, c['file']) for rid, cs in m.items() for k, c in enumerate(cs)]
def one(j):
    rid, k, f = j
    out = f'thumbs/{rid}-{k}.jpg'
    if os.path.exists(out): return 0
    h = hashlib.md5(f.encode()).hexdigest(); q = urllib.parse.quote(f)
    u = f'https://upload.wikimedia.org/wikipedia/commons/thumb/{h[0]}/{h[:2]}/{q}/330px-{q}'
    for t in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=40) as r: data = r.read()
            open(out, 'wb').write(data); time.sleep(0.1); return 1
        except Exception as e:
            time.sleep(3 * 2 ** t)
    return -1
with ThreadPoolExecutor(3) as ex:
    res = list(ex.map(one, jobs))
print(len(jobs), 'vignettes ;', res.count(1), 'téléchargées ;', res.count(-1), 'échecs')
