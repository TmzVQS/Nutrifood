"""Cherche sur Wikimedia Commons des photos pour chaque recette sans image (nom d'origine, puis nom français). Reprise possible.
Sortie : cands.jsonl {id, q, files:[{f,w,h,t(url vignette),lic}]}"""
import gzip,json,re,time,urllib.request,urllib.parse,os,sys,threading
from concurrent.futures import ThreadPoolExecutor
UA={'User-Agent':'NutrifoodRecipeImages/1.0 (https://github.com/TmzVQS/Nutrifood)'}
L=json.load(gzip.open('/Users/gls/Downloads/APPS/Nutrifood/web/data/recipes.json.gz'))
BADF={'Real_lo_mein.jpg'}
EX=json.load(open('existing.json')); BADF|={k[5:].replace(' ','_') for k,v in EX.items() if v['mime'] not in('image/jpeg','image/png','image/webp')}
def clean(s):
    s=re.sub(r'\(([^)]*)\)',' ',s); s=re.sub(r'\b(I|II|III|IV|V|VI|[0-9]+)$','',s.strip())
    return re.sub(r'[\s"«»:/]+',' ',s).strip()
def names(r):
    out=[]; src=urllib.parse.unquote(r.get('src','')); last=src.rsplit('/',1)[-1].replace('_',' ').strip()
    last=re.sub(r'^Cookbook:','',last)
    if last:
        out.append(clean(last)); out+= [clean(x) for x in re.findall(r'\(([^)]{4,})\)',last) if not re.search(r'vegan|microw|horno|thermomix|easy|quick',x,re.I)]
    out.append(clean(r['t'])); 
    if r.get('at') : out.append(clean(r['at']))
    seen=[];[seen.append(x) for x in out if len(x)>2 and x.lower() not in [y.lower() for y in seen]]
    return seen[:3]
lock=threading.Lock(); gate=[0.0]
def api(q,exact):
    s=('"%s"'%q if exact else q)+' filetype:bitmap'
    p=dict(action='query',format='json',formatversion=2,generator='search',gsrnamespace=6,gsrlimit=8,gsrsearch=s,prop='imageinfo',iiprop='url|size|mime|extmetadata',iiurlwidth=330,iiextmetadatafilter='LicenseShortName|Artist')
    for t in range(6):
        with lock:
            d=gate[0]-time.time(); gate[0]=max(gate[0],time.time())+0.6
        if d>0: time.sleep(d)
        try:
            r=json.load(urllib.request.urlopen(urllib.request.Request('https://commons.wikimedia.org/w/api.php?'+urllib.parse.urlencode(p),headers=UA),timeout=40))
            pg=sorted(r.get('query',{}).get('pages',[]),key=lambda x:x.get('index',99))
            return [dict(f=x['title'][5:].replace(' ','_'),w=x['imageinfo'][0]['width'],h=x['imageinfo'][0]['height'],t=x['imageinfo'][0].get('thumburl'),m=x['imageinfo'][0]['mime'],lic=x['imageinfo'][0].get('extmetadata',{}).get('LicenseShortName',{}).get('value')) for x in pg if x.get('imageinfo')]
        except Exception as e:
            print(repr(e)[:90], getattr(e,"headers",None) and e.headers.get("retry-after"), q, flush=True)
            ra=int((getattr(e,"headers",None) or {}).get("retry-after") or 5)
            with lock: gate[0]=max(gate[0],time.time()+ra+1)
    return None
done=set()
if os.path.exists('cands.jsonl'): done={json.loads(l)['id'] for l in open('cands.jsonl')}
todo=[r for r in L if (not r.get('img') or r['img'].replace(' ','_') in BADF) and r['id'] not in done]
print(len(todo),'à chercher',flush=True); out=open('cands.jsonl','a'); n=[0]
def one(r):
    got={}; ns=names(r); fail=False
    for exact in(False,):
        for q in ns:
            if len(got)>=8: break
            a=api(q,exact)
            if a is None: fail=True; continue
            for x in a:
                if x['m'] in('image/jpeg','image/png','image/webp') and min(x['w'],x['h'])>=300: got.setdefault(x['f'],dict(x,q=q,exact=exact))
    if fail: return
    with lock:
        out.write(json.dumps(dict(id=r['id'],names=ns,files=list(got.values())[:14]),ensure_ascii=False)+'\n'); out.flush(); n[0]+=1
        if n[0]%200==0: print(n[0],time.strftime('%H:%M'),flush=True)
with ThreadPoolExecutor(2) as ex: list(ex.map(one,todo))
print('fini',n[0])
