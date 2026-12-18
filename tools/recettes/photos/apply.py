"""Écrit les photos choisies dans app/src/main/assets/recipes.dat, et répare les textes aux accents abîmés."""
import gzip,json,html,re,os
A='/Users/gls/Downloads/APPS/Nutrifood/app/src/main/assets/recipes.dat'
base=json.load(gzip.open('recettes-base.json.gz')); C=json.load(open('choix.json')); COR=json.load(open('corrections.json')); BAD=json.load(open('mauvais.json'))
EP=['Mixed_spices_01_Pengo.jpg','Sfouf.jpg','BolivianChilePowder2.JPG',"Du'ah_(dukkah)_-_Egyptian_spice_mix.JPG",'Pinolillo.jpg','Coffee_halibut_spice_rub.jpg']
D={'stuffed mushrooms baked':'Stuffed_Mushrooms.jpg','red chili powder':'Red_Chili_Powder_(Lall_Mirch)_(49695826571).jpg','ground black pepper':'Ground_black_pepper.jpg','dried mango slices':'Mangues_sechees.jpg','crab cakes on a plate':'Crab_cakes_(4817381966).jpg','glass of apple aperitif':'Apéritif_Pommeau_08.JPG'}
k=0
for i,d in COR.items():
    if d in D: C[i]['f']=D[d]
    elif d=='a heap of ground spices mix': C[i]['f']=EP[k%len(EP)]; k+=1
def moj(s,enc):
    # répare morceau par morceau : seuls les groupes de caractères qui forment un vrai octet UTF-8 mal lu
    def rep(m):
        t=m.group(0)
        for n in range(len(t),1,-1):
            for e in enc:
                try:
                    b=bytes(ord(c) if e=='cp1252' and ord(c)<256 else c.encode(e)[0] for c in t[:n]); return b.decode('utf-8')+t[n:]
                except (UnicodeError,ValueError): pass
        return t
    if 'cp1252' in enc: s=re.sub(r'Ã(?=[ ’\'])(?! )','à',s); s=re.sub(r'Ã (?=\S)','à ',s); s=re.sub(r'(?:Ã|Â|Å|â)[^\sa-zA-Z0-9](?:[^\sa-zA-Z0-9])?|Ã\xa0',rep,s)
    else: s=re.sub(r'(?:√|¬|≈|‚Ä)[^\sa-z0-9]',rep,s)
    return s
def fix(s):
    for _ in range(2): s=html.unescape(s)
    if re.search('Ã|Â°|Å\x93',s): s=moj(s,['cp1252'])
    if '√' in s or '≈ì' in s: s=moj(s,['mac_roman'])
    for a,b in {'√Ę':'â','√Ľ':'û','√Č':'É','√ī':'ô','√ģ':'î','√Ä':'À'}.items(): s=s.replace(a,b)
    return s.replace('\xa0',' ') if s!=s else s
def walk(o):
    if isinstance(o,str): return fix(o)
    if isinstance(o,list): return [walk(x) for x in o]
    if isinstance(o,dict): return {k:(v if k in('id','src','img') else walk(v)) for k,v in o.items()}
    return o
out=[];n=0;ch=[]
for r in base:
    q=walk(r)
    if q!=r: ch.append((r,q))
    if (q.get('d') or '').startswith('< <'): q.pop('d')
    if r['id'] in C:
        c=C[r['id']]; q['img']=c['f']; n+=1
        if c['sim']: q['ill']=1
        else: q.pop('ill',None)
    out.append(q)
import sys; sys.path.insert(0,'textes')
import textes; avant=out; out=textes.corrige(out)
if __name__=='__main__':
    for x in textes.JOURNAL: print('LIGNE NON TROUVÉE',x)
    for r,q in []: print(r['id'],'|',' / '.join(b for a,b in zip(re.split(r'(?<=")',json.dumps(r,ensure_ascii=False)),re.split(r'(?<=")',json.dumps(q,ensure_ascii=False))) if a!=b)[:170])
    b=json.dumps(out,ensure_ascii=False,separators=(',',':')).encode()
    s=b.decode(); print('restes',re.findall(r'.{0,20}(?:&#?\w+;|√|Ã|Â|â€|�).{0,15}',s)[:20])
    print(len(out),'recettes',sum(1 for r in out if r.get('img')),'avec photo',sum(1 for r in out if r.get('ill')),'plat semblable')
    open(A,'wb').write(gzip.compress(b,9,mtime=0)); print(os.path.getsize(A))
