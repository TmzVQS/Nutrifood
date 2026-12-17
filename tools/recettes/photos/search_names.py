import re,urllib.parse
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
