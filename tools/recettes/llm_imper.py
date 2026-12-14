"""Réécrit à l'impératif les étapes françaises qui contiennent encore « nous » (après llm_tr/llm_fix). Sortie : nf/llm_imper.json {clé: étape corrigée}."""
import json, os, re, sys, urllib.request
P = json.load(open('nf/parsed.json'))
L = json.load(open('nf/llm.json'))
if os.path.exists('nf/llm_fix.json'): L.update(json.load(open('nf/llm_fix.json')))
OUT = 'nf/llm_imper.json'
done = json.load(open(OUT)) if os.path.exists(OUT) else {}
langs = sys.argv[1:] or ['es', 'it', 'de', 'en']
SYS = ("Tu corriges des étapes de recette en français. Réécris chaque phrase à l'impératif vouvoyé (« Lavez », « Faites cuire », « Laissez reposer »), "
       "sans « nous » ni « on », en gardant exactement le même sens, les quantités et les durées. Réponds en JSON : {\"fr\": [phrases corrigées, même ordre, même nombre]}.")
keys = [k for rid, p in P.items() if p['lang'] in langs for k in p['steps'] if isinstance(k, str) and k in L and re.search(r'\bnous\b', L[k]) and k not in done]
print(len(keys), 'étapes', flush=True)
for i in range(0, len(keys), 8):
    chunk = keys[i:i + 8]; lines = [L[k] for k in chunk]
    for t in (0.2, 0.5):
        body = {'model': 'mistral-nemo', 'stream': False, 'format': 'json', 'options': {'temperature': t, 'num_ctx': 8192},
                'messages': [{'role': 'system', 'content': SYS}, {'role': 'user', 'content': json.dumps(lines, ensure_ascii=False)}]}
        try:
            r = urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:11434/api/chat', json.dumps(body).encode(), {'Content-Type': 'application/json'}), timeout=600)
            fr = json.loads(json.loads(r.read())['message']['content'])['fr']
        except Exception as e: print('erreur', e, flush=True); continue
        if len(fr) == len(lines) and all(isinstance(x, str) and x.strip() for x in fr):
            for k, x in zip(chunk, fr):
                if not re.search(r'\bnous\b', x): done[k] = x
            break
    json.dump(done, open(OUT, 'w'), ensure_ascii=False)
print('corrigées', len(done), flush=True)
