"""Choisit une photo pour chaque recette sans image : compare le nom du plat aux photos candidates (SigLIP2).
Sortie : choix.json {id:{f,score,sim,src}} ; sim = plat semblable (et non ce plat précis)."""
import json,gzip,hashlib,re,unicodedata,urllib.parse,numpy as np,collections,sys,os
import embed
from search_names import names
L=json.load(gzip.open('recettes-base.json.gz')); R={r['id']:r for r in L}
BADF=set(json.load(open('mauvais.json')))
key=lambda f:hashlib.md5(f.encode()).hexdigest()
z=np.load('img.npz'); K={k:i for i,k in enumerate(z['k'])}; V=z['v'].astype('float32')
def norm(s):
    s=unicodedata.normalize('NFD',s.lower().replace('œ','oe').replace('ß','ss')); s=''.join(c for c in s if unicodedata.category(c)!='Mn')
    return [re.sub(r'(es|s|n|e)$','',w) if len(w)>4 else w for w in re.findall(r'[a-z0-9]+',s)]
STOP=set(norm('a au aux de des du d la le les l en et sans avec pour sur facon with and of the in mit und von con y e al alla de el los las del di style easy simple recipe homemade i ii iii'))
sig=lambda s:{w for w in norm(s) if w not in STOP and len(w)>1}
# réserve : photos des recettes illustrées et plats de Wikidata
pool={}
for r in L:
    if r.get('img') and r['img'].replace(' ','_') not in BADF: pool.setdefault(r['img'].replace(' ','_'),set()).update(names(r))
for q,img,fr,en,d in json.load(open('../img/dishes.json')):
    if d: pool.setdefault(img.replace(' ','_'),set()).update(x for x in fr+en if x)
cands={}
for l in open('cands.jsonl'):
    o=json.loads(l); cands[o['id']]=[x for x in o['files']]
todo=[r for r in L if not r.get('img') or r['img'].replace(' ','_') in BADF]
# filtre : la photo montre un plat prêt, pas une personne, un emballage, un texte…
C=['a photo of a cooked dish served on a plate','a photo of food ready to eat','a close-up photo of food','a drink in a glass','a photo of bread or cake','a bowl of sauce or soup',
 'a photo of a person','a group of people','a market stall or shop','packaged product with a brand label','a restaurant building or street','a page of text, menu or document','a drawing or illustration','a live animal','a plant growing in a garden or field','raw ingredients before cooking','a kitchen tool or machine','a landscape','a factory or industrial scene','a raw piece of meat','dirty dishes or an empty plate','a bottle of alcohol or soda with a label','a beverage can','a jar of product on a shop shelf','a drinking straw','a poster or sculpture','grocery ingredients on a kitchen counter']
NB=6
TC=embed.txt(C).astype('float32'); S=V@TC.T
okfood=S[:,:NB].max(1)-S[:,NB:].max(1)
D1=embed.txt(['a drink in a glass','a cup of coffee or tea','a cocktail','a glass of wine or beer','a bottle of liquor']).astype('float32'); D2=embed.txt(['a plate of food','a cake or dessert','a bowl of soup','a loaf of bread','a bowl of sauce','meat with vegetables']).astype('float32')
drink=(V@D1.T).max(1)-(V@D2.T).max(1)
PAYS=sig('perou peru hartshorne vegan vegetalien vegetarien sans viande senegal nigeria nigerian mexique rwanda microondes chine inde espagne')
tx=[];own=[]
KIND={'Dessert':'dessert','Soupe':'soup','Sauce':'sauce','Boisson':'drink','Pain':'bread','Entrée':'starter','Accompagnement':'side dish','Plat':'dish'}
for i,r in enumerate(todo):
    for n in names(r): tx.append(n); own.append(i)
T=embed.txt(tx).astype('float32'); own=np.array(own)
def desc(r):
    ks=[]
    for l in r['i']:
        for k in l.get('k') or []:
            if k not in ks and k not in('sel','poivre','eau','huile',"huile d'olive",'farine','sucre'): ks.append(k)
    n=re.sub(r'\(.*?\)','',r.get('at') or r['t']); k=(r['k'] or ['plat'])[0].lower()
    return f"{k} : {n}, avec "+', '.join(ks[:5]) if ks else f'{k} : {n}'
TD=embed.txt([desc(r) for r in todo]).astype('float32'); print(desc(todo[5]))
np.savez('txt.npz',T=T,own=own)
pk=[f for f in pool if key(f) in K and okfood[K[key(f)]]>0.0]; PI=np.array([K[key(f)] for f in pk]); PV=V[PI]
print(len(pool),'photos en réserve,',len(pk),'utilisables')
def pen(r,ix):
    d=drink[ix]
    if not r['k']: return 0*d
    if 'Boisson' in r['k']: return np.clip(-d+.01,0,.04)
    return np.clip(d+.005,0,.04)
out={}; used=collections.Counter()
psig=[[sig(n) for n in pool[f]] for f in pk]
order=[]
COR=json.load(open('corrections.json')); CT=dict(zip(COR,embed.txt(list(COR.values())).astype('float32')))
JAMAIS=re.compile(r'marmara|kichererbsen|salers',re.I)
pk2=[j for j,f in enumerate(pk) if JAMAIS.search(f)]
for i,r in enumerate(todo):
    if r['id'] in CT:
        sc=PV@CT[r['id']]; sc[pk2]=-1
        order.append((9,r['id'],[(float(sc[j]),pk[j],True,'corrige',float(sc[j])) for j in np.argsort(-sc)[:12]])); continue
    t=T[own==i]; opts=[]
    ns=[x for x in (sig(n) for n in names(r)) if x-PAYS]
    sp=(PV@t.T).mean(1)*.35+(PV@t.T).max(1)*.3+(PV@TD[i])*.35-pen(r,PI)
    lex=np.array([max((len(a&b)/max(len(a|b),1) for a in ns for b in p),default=0) for p in psig])
    sc=sp+0.06*lex; sc[pk2]=-1
    for j in np.argsort(-sc)[:12]:
        exact=any(a and a==b for a in ns for b in psig[j])
        opts.append((float(sc[j]),pk[j],not exact,'reserve',float(sp[j])))
    for c in cands.get(r['id'],[]):
        k=key(c['f'])
        if k not in K or c['f'] in BADF or okfood[K[k]]<=0.0: continue
        v=V[K[k]]@t.T; s=float(v.mean()*.35+v.max()*.3+(V[K[k]]@TD[i])*.35-pen(r,K[k])); fs=sig(re.sub(r'\.\w+$','',c['f']).replace('_',' '))
        cov=max((len(a&fs)/len(a) for a in ns if a),default=0)
        opts.append((s+0.06*cov,c['f'],cov<1,'commons',s))
    opts.sort(key=lambda o:-o[0]); order.append((opts[0][0] if opts else 0,r['id'],opts))
for s,i,opts in sorted(order,key=lambda o:-o[0]):
    for o in opts:
        if used[o[1]]<(3 if o[2] else 6): break
    else: o=opts[0] if opts else None
    if o: used[o[1]]+=1; out[i]=dict(f=o[1],score=round(o[0],4),vis=round(o[4],4),sim=o[2] or o[4]<.125,src=o[3])
json.dump(out,open('choix.json','w'),ensure_ascii=False,indent=0)
v=np.array([o['vis'] for o in out.values()]); print(len(todo),len(out),'exact',sum(not o['sim'] for o in out.values()),'commons',sum(o['src']=='commons' for o in out.values()),'quantiles vis',np.quantile(v,[.02,.05,.1,.25,.5,.75]).round(3))
