"""Vignettes 330 px (t/<md5>.jpg) de toutes les photos candidates. Usage : fetch.py pool|cands. Reprise possible."""
import hashlib,json,os,sys,time,urllib.parse,urllib.request,threading,re
from concurrent.futures import ThreadPoolExecutor
UA={'User-Agent':'NutrifoodRecipeImages/1.0 (https://github.com/TmzVQS/Nutrifood)'}
os.makedirs('t',exist_ok=True); mode=sys.argv[1]
if mode=='pool':
    fs={k[5:].replace(' ','_'):0 for k in json.load(open('existing.json'))}
    for q,img,fr,en,d in json.load(open('../img/dishes.json')): fs.setdefault(img.replace(' ','_'),0)
else:
    # seulement les photos dont le nom contient au moins 60 % des mots du plat (4 par recette au plus)
    from search_names import *
    import unicodedata
    W=lambda s:{w[:5] for w in re.findall(r'[a-z0-9]{3,}',''.join(c for c in unicodedata.normalize('NFD',s.lower()) if unicodedata.category(c)!='Mn')) if w not in('aux','des','les','the','and','con','mit','und','del','los','las','avec','jpg','jpeg','png','dish','food')}
    fs={}
    for l in open('cands.jsonl'):
        o=json.loads(l); N=[W(n) for n in o['names']]; k=0
        for x in o['files']:
            f=W(x['f'].replace('_',' '))
            if any(n and len(n&f)/len(n)>=.6 for n in N) and k<4: fs[x['f']]=0; k+=1
fs=[f for f in fs if re.search(r'\.(jpe?g|png|webp)$',f,re.I)]
key=lambda f:hashlib.md5(f.encode()).hexdigest()
todo=[f for f in fs if not os.path.exists('t/'+key(f)+'.jpg')]
print(len(fs),'fichiers,',len(todo),'à télécharger',flush=True); L=threading.Lock(); st=dict(ok=0,ko=0,slow=0); gate=[0]
def one(f):
    h=key(f); q=urllib.parse.quote(f)
    for t in range(5):
        with L: d=gate[0]-time.time()
        if d>0: time.sleep(d)
        try:
            with urllib.request.urlopen(urllib.request.Request(f'https://thumb.wikimedia.org/wikipedia/commons/thumb/{h[0]}/{h[:2]}/{q}/330px-{q}'+('.jpg' if f.lower().endswith('webp') else ''),headers=UA),timeout=40) as r: b=r.read()
            open('t/'+h+'.jpg','wb').write(b); st['ok']+=1; break
        except urllib.error.HTTPError as e:
            if e.code==429:
                st['slow']+=1
                with L: gate[0]=max(gate[0],time.time()+int(e.headers.get('retry-after') or 5))
            else: st['ko']+=1; print(e.code,f[:80],flush=True); break
        except Exception as e: time.sleep(2**t)
    if st['ok']%1000==0: print(st,time.strftime('%H:%M:%S'),flush=True)
with ThreadPoolExecutor(4) as ex: list(ex.map(one,todo))
print('fini',st)
