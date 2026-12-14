"""Traduction des recettes par une IA locale (Ollama, Mistral Nemo), recette par recette pour garder le contexte.
Sortie : nf/llm.json {clé de segment: français}, reprise possible. Usage : python3 llm_tr.py [langues…]"""
import json, os, re, sys, time, urllib.request
P = json.load(open('nf/parsed.json'))
OUT = 'nf/llm.json'
done = json.load(open(OUT)) if os.path.exists(OUT) else {}
LANG = {'es': 'espagnol', 'it': 'italien', 'de': 'allemand', 'en': 'anglais'}
SYS = ("Tu es un rédacteur culinaire français. Tu réécris des recettes étrangères en français naturel, comme dans un bon livre de cuisine français : "
       "on doit comprendre le sens, pas lire un mot-à-mot. "
       "Règles : 1) étapes TOUJOURS à l'impératif vouvoyé (« Faites dessaler », « Coupez »), jamais « nous » ni « on » ; "
       "2) reformule les tournures idiomatiques (« a la segunda agua se escurre » = « changez l'eau une fois puis égouttez », « sacar las espinas » = « retirez les arêtes ») ; "
       "3) vocabulaire exact : bacalao = morue, habas = fèves, cebolleta = oignon nouveau, cebollino = ciboulette, ajo = ail, sal = sel, lomo de bacalao = dos de morue, "
       "pimentón = paprika, guindilla = piment, nata = crème, harina = farine, Quark = fromage blanc, Sahne = crème, pangrattato = chapelure, grease = graissez, chicken breast = blanc de poulet ; "
       "4) garde nombres, quantités et unités ; n'ajoute ni ne retire aucune information ; "
       "5) titre : nom de plat français naturel ; les noms de plats traditionnels sans équivalent (paella, gazpacho, risotto, Spätzle…) restent tels quels. "
       "Réponds uniquement en JSON : {\"fr\": [traductions, dans le même ordre et en même nombre que les lignes reçues]}.")
def junk(s): return bool(re.search(r'Datos de receta|Rezept|Dati ricetta|\n\s*\w+\s*=', s))
def segs(p):
    out = [p['title']] + [x['h'] if isinstance(x, dict) else x for x in p['ings']] + [x['h'] if isinstance(x, dict) else x for x in p['steps']] + list(p['tips'])
    if p.get('d') and not junk(p['d']): out.append(p['d'])
    return out
def ask(lines, lang):
    body = {'model': 'mistral-nemo', 'stream': False, 'format': 'json', 'options': {'temperature': 0.2, 'num_ctx': 8192},
            'messages': [{'role': 'system', 'content': SYS},
                         {'role': 'user', 'content': f"Recette en {LANG[lang]}, {len(lines)} lignes à traduire :\n" + json.dumps(lines, ensure_ascii=False)}]}
    r = urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:11434/api/chat', json.dumps(body).encode(), {'Content-Type': 'application/json'}), timeout=600)
    return json.loads(json.loads(r.read())['message']['content'])['fr']
langs = sys.argv[1:] or ['es', 'it', 'de', 'en']
todo = [(rid, p) for l in langs for rid, p in P.items() if p['lang'] == l and not all(s in done for s in segs(p))]
print(len(todo), 'recettes à traduire', flush=True); t0 = time.time()
for n, (rid, p) in enumerate(todo, 1):
    keys = segs(p); lines = [k.split('\t', 1)[1] for k in keys]
    for attempt in range(3):
        try:
            fr = ask(lines, p['lang'])
            if len(fr) == len(lines) and all(isinstance(x, str) and x.strip() for x in fr): break
        except Exception as e: fr = None; print('erreur', rid, e, flush=True)
    else:
        print('échec', rid, flush=True); continue
    done.update(zip(keys, fr))
    if n % 10 == 0 or n == len(todo):
        json.dump(done, open(OUT + '.tmp', 'w'), ensure_ascii=False); os.replace(OUT + '.tmp', OUT)
        print(f"{n}/{len(todo)} {rid} {(time.time() - t0) / n:.1f} s/recette", flush=True)
json.dump(done, open(OUT + '.tmp', 'w'), ensure_ascii=False); os.replace(OUT + '.tmp', OUT)
