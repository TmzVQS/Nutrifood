"""Deuxième relecture : corrige choix.json et corrections.json sans refaire tout le choix"""
import json,numpy as np,embed,hashlib,os
X={600:{43:'stuffed mushrooms baked',108:'stuffed mushrooms baked',78:'grilled fruit dessert',53:'roast leg of lamb'},
796:{39:'roast pork slices with gravy',71:'poached salmon fillet on a plate',0:'pasta with tomato sauce and basil',73:'tiramisu dessert',174:'refreshing drink in a glass with ice',72:'salmon fillet cooked on a plate',10:'chocolate indian sweets'},
992:{130:'a heap of ground spices mix',118:'baked spaghetti casserole',195:'salmon fillet cooked on a plate'},
1188:{70:'roast chicken pieces with sesame seeds',139:'olive oil in a small bowl',154:'mustard in a bowl'}}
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
