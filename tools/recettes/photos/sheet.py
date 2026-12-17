"""Planche de contrôle : sheet.py sortie.jpg filtre n graine"""
import json,sys,hashlib,random
from PIL import Image,ImageDraw,ImageFont
C=json.load(open('choix.json')); import gzip
R={r['id']:r for r in json.load(gzip.open('recettes-base.json.gz'))}
flt=eval('lambda i,c:'+sys.argv[2]); I=[i for i,c in C.items() if flt(i,c)]; n=int(sys.argv[3]); print(len(I))
if sys.argv[4]=='tri': I=sorted(I,key=lambda i:C[i]['vis'])[int(sys.argv[5]):][:n]
elif sys.argv[4]=='liste': I=I[int(sys.argv[5]):][:n]
else: random.seed(int(sys.argv[4])); I=random.sample(I,min(n,len(I)))
F=ImageFont.truetype('/System/Library/Fonts/Helvetica.ttc',13); col=10; W=190; H=175
S=Image.new('RGB',(W*col,H*((len(I)+col-1)//col)),'white'); D=ImageDraw.Draw(S)
for a,i in enumerate(I):
    x,y=a%col*W,a//col*H; c=C[i]
    im=Image.open('t/'+hashlib.md5(c['f'].encode()).hexdigest()+'.jpg').convert('RGB'); r=max((W-6)/im.width,118/im.height); im=im.resize((int(im.width*r)+1,int(im.height*r)+1)); im=im.crop(((im.width-W+6)//2,(im.height-118)//2,(im.width+W-6)//2,(im.height+118)//2)); S.paste(im,(x,y))
    t=R[i]; D.text((x+2,y+120),(t.get('at') or t['t'])[:29],fill='black',font=F); D.text((x+2,y+135),t['t'][:29],fill='#555',font=F); D.text((x+2,y+150),f"{a} {'~' if c['sim'] else '='}{c['src'][0]} {c['vis']:.3f}",fill='#a00' if c['sim'] else '#080',font=F)
S.save(sys.argv[1],quality=85); json.dump(I,open('planche.json','w'))
