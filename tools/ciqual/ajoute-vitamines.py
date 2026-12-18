# Ajoute les vitamines et minéraux (Ciqual, API publique de ciqual.anses.fr) à ciqual.dat, sans toucher aux autres colonnes.
import json,gzip,re,unicodedata,sys
S=sys.argv[1]; ORIG=sys.argv[2]; OUT=sys.argv[3]
hits=json.load(open(S))['hits']['hits']
COLS=[('fer','Fer (mg/100 g)'),('ca','Calcium (mg/100 g)'),('mg','Magnésium (mg/100 g)'),('zn','Zinc (mg/100 g)'),('k','Potassium (mg/100 g)'),
('iode','Iode (µg/100 g)'),('vd','Vitamine D (µg/100 g)'),('b12','Vitamine B12 (µg/100 g)'),('b9','Vitamine B9 ou Folates totaux (µg/100 g)'),
('vc','Vitamine C (mg/100 g)'),('va','Activité vitaminique A, équivalents rétinol (µg/100 g)')]
MAN={'Tomate, crue':'Tomate ronde, crue',"Flocon d'avoine":"Flocons d'avoine",'Crevette rose, crue':'Crevette, crue','Maïs entier, cru':'Maïs doux, surgelé, cru',
'Semoule de blé dur, cuite, non salée':'Semoule ou graine de couscous, cuite, sans sel ajouté','Muesli floconneux ou de type traditionnel':'Muesli non enrichi en vitamines et minéraux (aliment moyen)',
'Pain courant, 400g ou boule':'Pain blanc (par ex. : baguette, boule…)',"Pain, baguette ou boule, bio (à la farine T55 jusqu'à T110)":'Pain blanc (par ex. : baguette, boule…)',
'Farine de soja':'Farine de soja complète','Oeuf, au plat, frit, salé':'Oeuf dur','Salami porc et boeuf':'Salami','Tomme ou tome de montagne ou de Savoie':'Tomme ou tome de Savoie',
'Cantal, Salers ou Laguiole':'Cantal','Son (aliment moyen)':'Son de blé','Gnocchi, cuit (aliment moyen)':'Gnocchi à la pomme de terre, cuit',
'Haricot de Lima, cru':'Haricot de Lima ou pois savon ou pois du Cap ou pois souche, cru','Thé oolong, infusé, non sucré':'Thé infusé, sans sucres ajoutés',
'Fromage blanc nature, gourmand, 8% MG environ':'Fromage blanc, nature, 7-8% MG','Compote, tout type de fruits':'Compote, tout type de fruits autres que pomme seule, allégée en sucres, préemballée, rayon ambiant'}
SPREAD='Matière grasse tartinable, sans précision sur la teneur en matière grasse, doux, standard (aliment moyen)'
def val(t):
    t=(t or '').strip().replace(',','.')
    if t in('','-'): return None
    if t.lower()=='traces': return 0.0
    if t.startswith('<'):
        try: return round(float(t[1:].strip())/2,4)
        except: return None
    try: return float(t)
    except: return None
def words(s):
    s=unicodedata.normalize('NFD',s.lower()); s=''.join(c for c in s if unicodedata.category(c)!='Mn')
    return set(w for w in re.findall(r'[a-z]+',s) if len(w)>2 and w not in('aliment','moyen','sans','precision','avec','pour','type'))
foods=[];m={}
for h in hits:
    s=h['_source']; d={c['constNomFr']:c['compoTeneur'] for c in s['compos']}
    m[s['code']]=[val(d.get(n)) for _,n in COLS]; foods.append((s['code'],s['nomFr'],words(s['nomFr']),s['nomFr'].split(',')[0].lower()))
byname={n:c for c,n,_,_ in foods}
def fuzzy(name):
    w=words(name); head=name.split(',')[0].lower(); best=None
    for code,n,fw,fh in foods:
        if fh!=head: continue
        j=len(w&fw)/max(1,len(w|fw)); sc=(j,'aliment moyen' in n,-len(n))
        if j>=0.5 and (best is None or sc>best[0]): best=(sc,code)
    return best[1] if best else None
src=gzip.open(ORIG,'rt').read().split('\n')
out=[src[0].split('\t')[:12]]
out=['\t'.join(out[0])+'\t'+'\t'.join(k for k,_ in COLS)]
miss=0
for l in src[1:]:
    if not l.strip(): continue
    c=l.split('\t')
    if len(c)<12: out.append(l); continue   # ligne abîmée de la table d'origine : laissée telle quelle (ignorée par l'appli)
    v=m.get(c[0])
    if v is None:
        name=c[1]
        code=byname.get(MAN.get(name,'')) or byname.get(name+' (aliment moyen)') or byname.get(name) or \
            (byname.get(SPREAD) if name.startswith('Matière grasse végétale') or name.startswith('Matière grasse mélangée') or name.startswith('Matière grasse laitière') else None) or fuzzy(name)
        v=m.get(code) if code else None
    if v is None: miss+=1; v=[None]*len(COLS)
    out.append('\t'.join(c[:12])+'\t'+'\t'.join('' if x is None else '%g'%x for x in v))
with gzip.open(OUT,'wt',compresslevel=9) as f: f.write('\n'.join(out)+'\n')
print('aliments',len(out)-1,'sans vitamines',miss)
