"""Relecture complète : corrige choix.json et corrections.json sans refaire tout le choix"""
import json,numpy as np,embed,hashlib,os
X={1384:{18:'rice with grilled meat skewers',68:'cold melon soup in a bowl'},
1580:{64:'salmon fillet cooked on a plate',149:'small cheese tartlets',79:'spaghetti with tomato sauce',65:'tomato soup with melted cheese',131:'hot dog with sausage in a bun'},
1776:{101:'ice cream dessert'},992:{11:'colorful ice cream scoops'},
1972:{114:'salmon lasagna'},2168:{177:'a bowl of soup with dumplings'}}
Z=np.load('img.npz',allow_pickle=True); print(Z.files)
K=[k for k in Z.files]; names=next(Z[k] for k in K if Z[k].ndim==1); V=next(Z[k] for k in K if Z[k].ndim==2).astype('float32')
C=json.load(open('choix.json')); COR=json.load(open('corrections.json')); seen=set()
names=[str(n) for n in names]; pool={c['f'] for c in C.values()}
H={hashlib.md5(f.encode()).hexdigest():f for f in pool}; names=[H.get(n,n) for n in names]
ok=np.array([n in pool for n in names]); print(ok.sum())
for s,d in X.items():
    ids=json.load(open(f'd{s}.json'))
    for n,q in d.items():
        i=ids[n]; sc=V@embed.txt([q]).astype('float32')[0]; sc[~ok]=-1
        j=next(j for j in np.argsort(-sc) if names[j] not in seen); seen.add(names[j])
        COR[i]=q; C[i]=dict(f=names[j],score=float(sc[j]),vis=float(sc[j]),sim=True,src='corrige2'); print(i,q,names[j],round(float(sc[j]),3))
json.dump(C,open('choix.json','w'),ensure_ascii=False); json.dump(COR,open('corrections.json','w'),ensure_ascii=False,indent=0)
