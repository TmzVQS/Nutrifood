import re, json, html

ING = {'en': r'ingredients?', 'es': r'ingredientes?', 'de': r'zutaten', 'it': r'ingredienti'}
STEP = {'en': r'procedure|preparation|method|directions?|instructions?|steps?|cooking|assembly|make|making',
        'es': r'procedimiento|preparaci[oó]n|elaboraci[oó]n|modo de preparaci[oó]n|instrucciones|pasos',
        'de': r'zubereitung|anleitung|herstellung|vorbereitung',
        'it': r'preparazione|procedimento|esecuzione|realizzazione'}
TIP = {'en': r'notes?|tips?|variations?|notes, tips,? and variations', 'es': r'variantes?|consejos?|notas?|trucos?',
       'de': r'tipps?|varianten?|hinweise?|anmerkungen?', 'it': r'varianti?|consigli|note|suggerimenti'}
SERV = {'en': r'servings?|serves|yield', 'es': r'comensales|raciones|porciones', 'de': r'portionen', 'it': r'porzioni|persone|dosi'}

FRAC = {'½': .5, '¼': .25, '¾': .75, '⅓': 1/3, '⅔': 2/3, '⅛': .125, '⅜': .375, '⅝': .625, '⅞': .875, '⅕': .2}

def num(s):
    s = s.strip().replace(',', '.')
    m = re.fullmatch(r'(\d+)?\s*([½¼¾⅓⅔⅛⅜⅝⅞⅕])', s)
    if m: return (float(m.group(1)) if m.group(1) else 0) + FRAC[m.group(2)]
    m = re.fullmatch(r'(\d+)\s+(\d+)/(\d+)', s)
    if m: return int(m.group(1)) + int(m.group(2)) / int(m.group(3))
    m = re.fullmatch(r'(\d+)/(\d+)', s)
    if m: return int(m.group(1)) / int(m.group(2))
    try: return float(s)
    except: return None

def fmt(v):
    if v >= 100: v = round(v / 5) * 5
    elif v >= 10: v = round(v)
    else: v = round(v * 4) / 4 if v < 3 else round(v * 2) / 2
    s = ('%g' % v)
    return s

NUM = r'(?:\d+\s+\d+/\d+|\d+/\d+|\d*[½¼¾⅓⅔⅛⅜⅝⅞⅕]|\d+(?:[.,]\d+)?)'

def strip_wiki(t):
    t = re.sub(r'<!--.*?-->', '', t, flags=re.S)
    t = re.sub(r'<ref[^>/]*/>', '', t)
    t = re.sub(r'<ref[^>]*>.*?</ref>', '', t, flags=re.S)
    # Températures et conversions courantes en modèles
    t = re.sub(r'\{\{\s*(?:convert|cvt)\s*\|\s*([\d.,]+)\s*\|\s*([^|}]+)[^}]*\}\}', r'\1 \2', t, flags=re.I)
    # Modèles qui entourent un mot (« {{ing|sal}} », « {{w|Paella}} », « {{nowrap|1 kg}} ») : on garde le mot
    t = re.sub(r'\{\{\s*(?:ing|ingrediente|w|wp|nowrap|nobr|lang|l|lien|link|zutat|ingrediente)\s*\|(?:[a-z]{2}\|)?([^{}|]*)(?:\|[^{}]*)?\}\}', r'\1', t, flags=re.I)
    t = re.sub(r'\{\{\s*frac\s*\|\s*(\d+)\s*\|\s*(\d+)\s*\|\s*(\d+)\s*\}\}', r'\1 \2/\3', t, flags=re.I)
    t = re.sub(r'\{\{\s*frac\s*\|\s*(\d+)\s*\|\s*(\d+)\s*\}\}', r'\1/\2', t, flags=re.I)
    for _ in range(3): t = re.sub(r'\{\{[^{}]*\}\}', '', t)
    t = re.sub(r'\[\[(?:File|Image|Datei|Bild|Archivo|Imagen|Immagine|Categor[yíi]a?|Kategorie)[^\]]*(?:\[\[[^\]]*\]\][^\]]*)*\]\]', '', t, flags=re.I)
    t = re.sub(r'\[\[[^\]|]*\|([^\]]*)\]\]', r'\1', t)
    t = re.sub(r'\[\[(?:[^\]:]*:)?([^\]]*)\]\]', r'\1', t)
    t = re.sub(r'\[https?://\S+\s+([^\]]*)\]', r'\1', t)
    t = re.sub(r'\[https?://[^\]]*\]', '', t)
    t = re.sub(r"'{2,}", '', t)
    t = re.sub(r'<br\s*/?>', ' ', t, flags=re.I)
    t = re.sub(r'<[^>]+>', '', t)
    t = html.unescape(t).replace('\xa0', ' ')
    t = t.replace('}}', '').replace('{{', '').replace(']]', '').replace('[[', '')
    t = re.sub(r'\s*==+[^=]*==+\s*.*$', '', t) if re.match(r'^==', t) is None else ''
    t = t.replace('|', ' ')
    return re.sub(r'[ \t]+', ' ', t).strip()

def sections(text):
    """[(titre, niveau, contenu)] ; le contenu avant le premier titre a le titre ''."""
    text = re.sub(r'<ref[^>/]*/>', '', text)
    text = re.sub(r'<ref[^>]*>.*?</ref>', '', text, flags=re.S)
    parts = re.split(r'^(={2,6})\s*(.*?)\s*\1\s*$', text, flags=re.M)
    raw = [('', 0, parts[0], '')]
    for i in range(1, len(parts), 3): raw.append((strip_wiki(parts[i + 1]).lower(), len(parts[i]), parts[i + 2], strip_wiki(parts[i + 1])))
    # Chaque section reprend ses sous-sections (« === Sauce === ») comme sous-titres
    out = []
    for j, (t, lvl, body, orig) in enumerate(raw):
        full = body
        for t2, l2, b2, o2 in raw[j + 1:]:
            if lvl == 0 or l2 <= lvl: break
            full += '\n=== ' + o2 + ' ===\n' + b2
        out.append((t, lvl, full))
    return out

def template_params(text):
    """Paramètres « |nom = valeur » des modèles de recette (es : ingredientes, procedimiento…)."""
    p = {}
    for m in re.finditer(r'^\|\s*([^=\n|]+?)\s*=(.*?)(?=^\||^\}\}|\Z)', text, flags=re.M | re.S):
        p[m.group(1).strip().lower()] = re.split(r'^\s*==[^=]', m.group(2), flags=re.M)[0]
    return p

def preclean(b):
    """Avant le découpage en lignes : galeries, tableaux, modèles sur plusieurs lignes, images, commentaires."""
    b = re.sub(r'<!--.*?-->', '', b, flags=re.S)
    b = re.sub(r'<gallery.*?</gallery>', '', b, flags=re.S | re.I)
    b = re.sub(r'\{\|.*?\|\}', '', b, flags=re.S)
    b = re.sub(r'<ref[^>/]*/>', '', b); b = re.sub(r'<ref[^>]*>.*?</ref>', '', b, flags=re.S)
    b = re.sub(r'\{\{\s*(?:ing|ingrediente|w|wp|nowrap|nobr|lang|l|lien|link|zutat)\s*\|(?:[a-z]{2}\|)?([^{}|]*)(?:\|[^{}]*)?\}\}', r'\1', b, flags=re.I)
    b = re.sub(r'\{\{\s*frac\s*\|\s*(\d+)\s*\|\s*(\d+)\s*\|\s*(\d+)\s*\}\}', r'\1 \2/\3', b, flags=re.I)
    b = re.sub(r'\{\{\s*frac\s*\|\s*(\d+)\s*\|\s*(\d+)\s*\}\}', r'\1/\2', b, flags=re.I)
    for _ in range(4): b = re.sub(r'\{\{[^{}]*\}\}', '', b, flags=re.S)
    b = re.sub(r'\[\[(?:File|Image|Datei|Bild|Archivo|Imagen|Immagine)\s*:[^\[\]]*(?:\[\[[^\]]*\]\][^\[\]]*)*\]\]', '', b, flags=re.I)
    b = re.sub(r'^\s*(?:File|Image|Datei|Archivo|Immagine):.*$', '', b, flags=re.M | re.I)
    b = re.sub(r'^\|\s*[^=\n]+=.*$', '', b, flags=re.M)
    return b

def lines_of(block, kind):
    block = preclean(block)
    """Éléments d'une liste (« * » ou « # »), sous-titres en gras, ou paragraphes (étapes sans liste)."""
    out = []
    has_list = re.search(r'^\s*[*#]', block, flags=re.M) is not None
    para = []
    def flush():
        if para:
            s = strip_wiki(' '.join(para))
            if s: out.append(s)
            para.clear()
    for raw in block.split('\n'):
        l = raw.rstrip()
        if not l.strip(): flush(); continue
        hm = re.fullmatch(r"\s*(?:'''|;)\s*(.+?)\s*(?:''')?\s*:?\s*", l)
        if hm and not re.match(r'\s*[*#]', l) and len(strip_wiki(hm.group(1))) < 60 and l.strip().startswith(("'''", ';')):
            flush(); h = strip_wiki(hm.group(1)).rstrip(':').strip()
            if h: out.append({'h': h})
            continue
        sub = re.match(r'^(={3,6})\s*(.*?)\s*\1\s*$', l)
        if sub: flush(); h = strip_wiki(sub.group(2)); out.append({'h': h}) if h else None; continue
        m = re.match(r'^\s*([*#:]+)\s*(.*)$', l)
        if m:
            flush(); s = strip_wiki(m.group(2))
            if s: out.append(s)
        elif has_list and kind == 'ing':
            continue
        else:
            para.append(l.strip())
    flush()
    return out

def find(secs, rx):
    for title, lvl, body in secs:
        if title and re.fullmatch(r'(?:' + rx + r')(?:\s*[:(].*)?', title): return body
    for title, lvl, body in secs:
        if title and re.search(r'\b(?:' + rx + r')\b', title): return body
    return None

def servings(text, lang):
    m = re.search(r'\|\s*(?:' + SERV[lang] + r')\s*=\s*([^\n|]*)', text, flags=re.I)
    s = strip_wiki(m.group(1)) if m else ''
    if not s:
        m = re.search(r'(?:' + SERV[lang] + r')\s*:?\s*(' + NUM + r'(?:\s*[–-]\s*\d+)?)', strip_wiki(text), flags=re.I)
        s = m.group(1) if m else ''
    m = re.search(r'(\d+)(?:\s*[–-]\s*(\d+))?', s)
    if not m: return None
    a = int(m.group(1)); b = int(m.group(2)) if m.group(2) else a
    v = round((a + b) / 2)
    return v if 1 <= v <= 60 else None

def lead(text):
    secs = sections(text)
    body = secs[0][2]
    paras = [strip_wiki(p) for p in re.split(r'\n\s*\n', body)]
    paras = [p for p in paras if len(p) > 60 and not p.startswith(('|', '{', '*', '#'))]
    return paras[0][:500] if paras else None

def parse(src):
    lang, text = src['lang'], src['text']
    secs = sections(text)
    p = template_params(text)
    ing = find(secs, ING[lang]); st = find(secs, STEP[lang]); tip = find(secs, TIP[lang])
    if ing is None: ing = next((v for k, v in p.items() if re.fullmatch(ING[lang], k)), None)
    if st is None: st = next((v for k, v in p.items() if re.fullmatch(STEP[lang], k)), None)
    if ing is None or st is None: return None
    ings = lines_of(ing, 'ing'); steps = lines_of(st, 'step')
    tips = lines_of(tip, 'step') if tip else []
    ings = [x for x in ings if isinstance(x, dict) or len(x) < 300]
    if not [x for x in ings if isinstance(x, str)] or not [x for x in steps if isinstance(x, str)]: return None
    return {'ings': ings, 'steps': steps, 'tips': [t for t in tips if isinstance(t, str)], 'n': servings(text, lang), 'd': lead(text)}

# ---------- Quantités (avant traduction, dans la langue d'origine) ----------

IMP = [  # (motif, unité métrique, facteur)
    (r'fluid ounces?|fl\.?\s*oz\.?', 'ml', 30), (r'cups?|c\.', 'ml', 240), (r'pounds?|lbs?\.?|#', 'g', 454), (r'ounces?|oz\.?', 'g', 28),
    (r'quarts?|qts?\.?', 'ml', 950), (r'pints?|pts?\.?', 'ml', 475), (r'gallons?', 'l', 3.8), (r'sticks? of butter|sticks?', 'g', 113),
]

def metric(v, unit):
    if unit == 'ml' and v >= 1000: return fmt(v / 1000) + ' l'
    if unit == 'g' and v >= 1000: return fmt(v / 1000) + ' kg'
    return fmt(v) + ' ' + unit

ABBR = {
    'es': [(r'\bcdas?\.?(?=\s|$)', 'cucharadas'), (r'\b(?:cdtas?|cditas?)\.?(?=\s|$)', 'cucharaditas'), (r'\bc/s\b', 'cucharadas'), (r'\bc/c\b', 'cucharaditas'), (r'\btz\.?(?=\s)', 'tazas')],
    'de': [(r'\bEL\b', 'Esslöffel'), (r'\bTL\b', 'Teelöffel'), (r'\bMsp\.?(?=\s|$)', 'Messerspitze'), (r'\bPck\.?(?=\s|$)', 'Päckchen'), (r'\bBd\.?(?=\s|$)', 'Bund')],
    'it': [(r'\bq\.\s?b\.?(?=\s|$|,)', 'quanto basta'), (r'\bqb\b', 'quanto basta')],
}

def fix_numbers(s, lang):
    for rx, full in ABBR.get(lang, []):
        s = re.sub(rx, full, s, flags=0 if lang == 'de' else re.I)
    # Fourchettes « 2–3 », « 4 to 6 » : gardées en « 2-3 » (l'appli les comprend et fait la moyenne)
    s = re.sub(r'(' + NUM + r')\s*(?:–|—|-|to|a|à|bis|o)\s*(' + NUM + r')(?=\s)', lambda m: fmt(num(m.group(1)) or 0) + '-' + fmt(num(m.group(2)) or 0) if num(m.group(1)) is not None and num(m.group(2)) is not None else m.group(0), s)
    if lang == 'en':
        # « 1 cup (240 ml) huile » : la mesure métrique entre parenthèses remplace l'impériale
        for rx, u, f in IMP:
            s = re.sub(r'(' + NUM + r'(?:-' + NUM + r')?)\s*(?:' + rx + r')\s*\(\s*(?:about\s*|approx\.?\s*|~\s*)?([\d.,]+(?:\s*[–-]\s*[\d.,]+)?)\s*(ml|mL|g|kg|l|L|cl|dl)\s*\)',
                       lambda m: m.group(2).replace('–', '-') + ' ' + m.group(3).lower(), s)
        for rx, u, f in IMP:
            def conv(m):
                a = m.group(1)
                if '-' in a and not a.startswith('-'):
                    x, y = a.split('-', 1); vx, vy = num(x), num(y)
                    if vx is None or vy is None: return m.group(0)
                    return metric((vx + vy) / 2 * f, u) + ' '
                v = num(a)
                return metric(v * f, u) + ' ' if v is not None else m.group(0)
            s = re.sub(r'(?<![\w.])(' + NUM + r'(?:-' + NUM + r')?)\s*(?:' + rx + r')(?=[\s,.)]|$)\s*', conv, s)
        # Cuillères gardées (« cuillère à café / à soupe » en français), écrites en entier pour la traduction
        s = re.sub(r'(?<![\w.])(' + NUM + r'(?:-' + NUM + r')?)\s*(?:tablespoons?|tbsps?\.?|tbs\.?|Tbsp\.?|T\.)(?=[\s,.)]|$)', lambda m: m.group(1) + ' tablespoon' + ('s' if m.group(1) not in ('1', '0.5', '0.25', '0.75') else ''), s)
        s = re.sub(r'(?<![\w.])(' + NUM + r'(?:-' + NUM + r')?)\s*(?:teaspoons?|tsps?\.?|t\.)(?=[\s,.)]|$)', lambda m: m.group(1) + ' teaspoon' + ('s' if m.group(1) not in ('1', '0.5', '0.25', '0.75') else ''), s)
        s = re.sub(r'(\d+)\s*°\s*F\s*\(\s*(\d+)\s*°\s*C\s*\)', r'\2 °C', s)
        s = re.sub(r'(\d+)\s*°\s*C\s*\(\s*\d+\s*°\s*F\s*\)', r'\1 °C', s)
        s = re.sub(r'(\d+)\s*(?:°\s*F|degrees? F(?:ahrenheit)?)\b', lambda m: str(round((int(m.group(1)) - 32) * 5 / 9 / 5) * 5) + ' °C', s)
        s = re.sub(r'(' + NUM + r')[\s-]*(?:inch(?:es)?|in\.|")(?=[\s,.)]|$)', lambda m: (fmt(num(m.group(1)) * 2.5) + ' cm') if num(m.group(1)) is not None else m.group(0), s)
    # Fractions restantes : « 1½ » → « 1.5 », « 1/2 » → « 0.5 » (sauf dates)
    s = re.sub(r'(?<![\d/])(\d+\s+\d+/\d+|\d*[½¼¾⅓⅔⅛⅜⅝⅞⅕]|\d+/\d+)(?![\d/])', lambda m: fmt(num(m.group(1))) if num(m.group(1)) is not None and num(m.group(1)) < 100 else m.group(0), s)
    return s

def to_fr_numbers(s):
    return re.sub(r'(?<=\d)\.(?=\d)', ',', s)
