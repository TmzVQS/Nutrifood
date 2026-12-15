"""Retraduit en français les étapes restées en partie en anglais. Écrit dans nf/llm_imper.json (corrections finales)."""
import json, os, re, urllib.request
P = json.load(open('nf/parsed.json'))
L = json.load(open('nf/llm.json'))
for f in ('nf/llm_fix.json', 'nf/llm_imper.json'):
    if os.path.exists(f): L.update(json.load(open(f)))
OUT = 'nf/llm_imper.json'
done = json.load(open(OUT)) if os.path.exists(OUT) else {}
ENG = re.compile(r"\b(the|and|with|until|into|cup|tablespoon|stir|then|them|both|over|each|about)\b")
SYS = ("Tu corriges des étapes de recette mal traduites, où il reste de l'anglais. Réécris chaque phrase entièrement en français naturel, à l'impératif vouvoyé "
       "(« Coupez », « Faites cuire »), en gardant exactement le sens, les quantités et les durées. Réponds en JSON : {\"fr\": [phrases, même ordre, même nombre]}.")
keys = [k for p in P.values() for k in p['steps'] + p['tips'] if isinstance(k, str) and k in L and ENG.search(L[k])]
print(len(keys), 'étapes', flush=True)
for i in range(0, len(keys), 6):
    chunk = keys[i:i + 6]; lines = [k.split('\t', 1)[1] + '\n(traduction actuelle : ' + L[k] + ')' for k in chunk]
    for t in (0.2, 0.5):
        body = {'model': 'mistral-nemo', 'stream': False, 'format': 'json', 'options': {'temperature': t, 'num_ctx': 8192},
                'messages': [{'role': 'system', 'content': SYS}, {'role': 'user', 'content': json.dumps(lines, ensure_ascii=False)}]}
        try:
            r = urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:11434/api/chat', json.dumps(body).encode(), {'Content-Type': 'application/json'}), timeout=600)
            fr = json.loads(json.loads(r.read())['message']['content'])['fr']
        except Exception as e: print('erreur', e, flush=True); continue
        if len(fr) == len(lines) and all(isinstance(x, str) and x.strip() for x in fr):
            ok = [(k, x) for k, x in zip(chunk, fr) if not ENG.search(x) and 'traduction actuelle' not in x]
            done.update(ok)
            if len(ok) == len(chunk): break
    json.dump(done, open(OUT, 'w'), ensure_ascii=False)
print('total corrections', len(done), flush=True)
