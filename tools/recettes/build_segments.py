import json,sys,re; sys.path.insert(0,'.')
from parse import *
s=json.load(open('src.json'))
PREFIX=r'^(?:Cookbook:|Artes culinarias/Recetas/|Kochbuch/\s*|Libro di cucina/Ricette/)'
parsed={}; seg={}
def add(lang,t):
    t=t.strip()
    if not t: return None
    key=lang+'\t'+t
    seg[key]={'k':key,'l':lang,'t':t}
    return key
for k,v in s.items():
    r=parse(v)
    if not r: continue
    lang=v['lang']
    title=re.sub(PREFIX,'',v['title']).split('/')[-1].strip()
    rec={'lang':lang,'title':add(lang,title),'n':r['n'],
         'ings':[{'h':add(lang,x['h'])} if isinstance(x,dict) else add(lang,fix_numbers(x,lang)) for x in r['ings']],
         'steps':[{'h':add(lang,x['h'])} if isinstance(x,dict) else add(lang,fix_numbers(x,lang)) for x in r['steps']],
         'tips':[add(lang,fix_numbers(x,lang)) for x in r['tips']][:6],
         'd':add(lang,r['d']) if r['d'] else None}
    parsed[k]=rec
json.dump(parsed,open('parsed.json','w'),ensure_ascii=False)
json.dump(list(seg.values()),open('segments.json','w'),ensure_ascii=False)
print(len(parsed),len(seg),sum(len(x['t']) for x in seg.values()))
