# Mots que le traducteur rend mal : on reformule la source puis on retraduit ces segments
import json,re,sys
SUBS={'es':[(r'\b([Uu]n|[Dd]os|[Tt]res|[Cc]uatro|\d+)\s+ajos?\b',r'\1 dientes de ajo'),(r'\bajos\b','dientes de ajo'),(r'\b[Uu]n ajo\b','un diente de ajo'),
            (r'(^|[\s(,*])Sal\b(?! de )',r'\1sal fina'),(r'\bPan rallado\b','pan rallado'),(r'\bpan rallado\b','migas de pan seco')],
      'it':[(r'\b[Pp]angrattato\b','pane grattugiato'),(r'(^|[\s(,*])[Ss]ale(?=\s*(?:$|[.,;]|q\.?b|quanto|fino|grosso|due|un|e |q))',r'\1sale da cucina'),(r'\b[Pp]epe\b(?! nero)','pepe nero')],
      'de':[(r'\b(Paniermehl|Semmelbrösel[n]?)\b','Brotkrumen')]}
def fix(l,t):
    for a,b in SUBS.get(l,[]): t=re.sub(a,b,t)
    return t
if __name__=='__main__':
    seg=json.load(open('segments.json'))
    out=[{'k':s['k'],'l':s['l'],'t':fix(s['l'],s['t'])} for s in seg if fix(s['l'],s['t'])!=s['t']]
    json.dump(out,open('refix.json','w'),ensure_ascii=False); print(len(out)); print([ (o['k'][:50],o['t'][:60]) for o in out[:6]])
