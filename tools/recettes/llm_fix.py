"""Deuxième passe après llm_tr.py : refait les recettes échouées et celles où l'IA a gardé « nous »/« on » au lieu de l'impératif."""
import json, os, re, sys, time
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'llm_tr.py')).read().split('langs = sys.argv')[0]
exec(src)
if os.environ.get('FIX_OUT'):
    OUT = os.environ['FIX_OUT']
    if os.path.exists(OUT): done.update(json.load(open(OUT)))
import urllib.request
STRICT = " IMPORTANT : chaque étape commence par un verbe à l'impératif vouvoyé ; les mots « nous » et « on » sont interdits."
def bad(fr, n_steps_from):
    return any(re.search(r'\bnous\b|(^|[.;:,] )[Oo]n\b', x) for x in fr[n_steps_from:])
langs = sys.argv[1:] or ['es', 'it', 'de', 'en']
todo = []
for rid, p in P.items():
    if p['lang'] not in langs: continue
    keys = segs(p)
    if not all(k in done for k in keys): todo.append((rid, p)); continue
    first = 1 + len(p['ings'])
    if bad([done[k] for k in keys], first): todo.append((rid, p))
print(len(todo), 'recettes à refaire', flush=True)
for n, (rid, p) in enumerate(todo, 1):
    keys = segs(p); lines = [k.split('\t', 1)[1] for k in keys]; first = 1 + len(p['ings'])
    best = None
    for attempt in range(2):
        try:
            body_sys = SYS + STRICT
            r = urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:11434/api/chat', json.dumps({
                'model': 'mistral-nemo', 'stream': False, 'format': 'json', 'options': {'temperature': 0.3 + 0.1 * attempt, 'num_ctx': 8192},
                'messages': [{'role': 'system', 'content': body_sys},
                             {'role': 'user', 'content': f"Recette en {LANG[p['lang']]}, {len(lines)} lignes à traduire :\n" + json.dumps(lines, ensure_ascii=False)}]}).encode(),
                {'Content-Type': 'application/json'}), timeout=600)
            fr = json.loads(json.loads(r.read())['message']['content'])['fr']
            if len(fr) != len(lines) or not all(isinstance(x, str) and x.strip() for x in fr): continue
            best = fr
            if not bad(fr, first): break
        except Exception as e: print('erreur', rid, e, flush=True)
    if best: done.update(zip(keys, best))
    if n % 10 == 0 or n == len(todo):
        json.dump(done, open(OUT + '.tmp', 'w'), ensure_ascii=False); os.replace(OUT + '.tmp', OUT); print(n, '/', len(todo), flush=True)
json.dump(done, open(OUT + '.tmp', 'w'), ensure_ascii=False); os.replace(OUT + '.tmp', OUT)
