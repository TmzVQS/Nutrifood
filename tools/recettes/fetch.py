import json,urllib.request,urllib.parse,time,sys,os
d=json.load(open('../recipes.json'))
out=json.load(open('src.json')) if os.path.exists('src.json') else {}
by={}
for r in d:
    s=r.get('src','')
    if 'wikibooks.org/wiki/' in s and r['id'] not in out:
        lang=s.split('//')[1].split('.')[0]
        by.setdefault(lang,[]).append((r['id'],urllib.parse.unquote(s.split('/wiki/')[1]).replace('_',' ')))
for lang,items in by.items():
    for i in range(0,len(items),50):
        chunk=items[i:i+50]
        titles='|'.join(t for _,t in chunk)
        u=f"https://{lang}.wikibooks.org/w/api.php"
        data=urllib.parse.urlencode({'action':'query','prop':'revisions','rvprop':'content','rvslots':'main','format':'json','formatversion':2,'redirects':1,'titles':titles}).encode()
        for attempt in range(4):
            try:
                j=json.load(urllib.request.urlopen(urllib.request.Request(u,data=data,headers={'User-Agent':'RecipeChecker/1.0 (personal, non-commercial)'}),timeout=60)); break
            except Exception as e: print('retry',e,file=sys.stderr); time.sleep(5)
        q=j['query']
        norm={n['from']:n['to'] for n in q.get('normalized',[])}
        red={n['from']:n['to'] for n in q.get('redirects',[])}
        pages={p['title']:p for p in q['pages']}
        for rid,t in chunk:
            tt=norm.get(t,t); tt=red.get(tt,tt)
            p=pages.get(tt)
            if p and 'revisions' in p: out[rid]={'lang':lang,'title':t,'text':p['revisions'][0]['slots']['main']['content']}
        json.dump(out,open('src.json','w'),ensure_ascii=False)
        print(lang,i+len(chunk),'/',len(items),len(out),flush=True)
        time.sleep(1)
