#!/usr/bin/env python3
"""Drapeaux des cuisines du monde → app/src/main/assets/drapeaux.txt (un pays par ligne : code, puis « couleur tracé »…).
Dessins : Twemoji (CC BY 4.0), paquet npm @twemoji/svg décompressé. Le site en tire web/icons/drapeaux.svg (web/tools/build-data.mjs).
Usage : python3 tools/drapeaux/convertir.py <dossier des svg>   (un tracé « evenodd » a un * devant sa couleur)"""
import re, sys
import xml.etree.ElementTree as ET
from pathlib import Path

root = Path(__file__).resolve().parents[2]
src = re.search(r'const val SOURCE = """(.*?)"""', (root / 'app/src/main/java/app/nutrifood/data/Cuisines.kt').read_text(), re.S).group(1)
codes = sorted({l.split('|')[1] for l in src.strip().splitlines()} - {''})
num = lambda v: f'{v:.3f}'.rstrip('0').rstrip('.')

def shapes(e, fill, rule):
    fill, rule = {'navy': '#000080', 'green': '#008000', 'red': '#FF0000', 'white': '#FFFFFF', 'black': '#000000', 'blue': '#0000FF', 'yellow': '#FFFF00', 'gold': '#FFD700'}.get(e.get('fill'), e.get('fill', fill)), e.get('fill-rule', rule)
    tag = e.tag.split('}')[-1]
    if tag in ('svg', 'g'):
        for c in e: yield from shapes(c, fill, rule)
        return
    if tag == 'path': d = e.get('d')
    elif tag in ('circle', 'ellipse'):
        x, y = float(e.get('cx')), float(e.get('cy')); rx = float(e.get('r') or e.get('rx')); ry = float(e.get('r') or e.get('ry'))
        t = e.get('transform')  # un cercle tourné sur lui-même ne change pas
        assert not t or (tag == 'circle' and [round(float(v), 1) for v in re.findall(r'[-\d.]+', t)[1:]] == [round(x, 1), round(y, 1)]), t
        d = f'M{num(x - rx)} {num(y)}a{num(rx)} {num(ry)} 0 1 0 {num(2 * rx)} 0a{num(rx)} {num(ry)} 0 1 0 {num(-2 * rx)} 0z'
    else: raise SystemExit(f'forme inconnue : {tag}')
    assert re.fullmatch(r'#[0-9A-Fa-f]{3,6}', fill), fill
    c = fill[1:]; c = ''.join(x * 2 for x in c) if len(c) == 3 else c
    yield ('*' if rule == 'evenodd' else '') + c.upper() + ' ' + re.sub(r'\s+', ' ', d.strip())

# Dessins d'origine plus étroits que le cadre (drapeaux presque carrés) : étirés à la largeur des autres
WIDE = {
    'BE': ['141414 M4 5a4 4 0 0 0-4 4v18a4 4 0 0 0 4 4h8V5H4z', 'FDDA24 M12 5h12v26H12z', 'EF3340 M32 5h-8v26h8a4 4 0 0 0 4-4V9a4 4 0 0 0-4-4z'],
    'CH': ['D32D27 M36 27a4 4 0 0 1-4 4H4a4 4 0 0 1-4-4V9a4 4 0 0 1 4-4h28a4 4 0 0 1 4 4v18z', 'FFFFFF M25 15.5h-4.5V11h-5v4.5H11v5h4.5V25h5v-4.5H25z'],
}
out = []
for iso in codes:
    f = Path(sys.argv[1]) / ('-'.join('%x' % (0x1f1e6 + ord(c) - 65) for c in iso) + '.svg')
    out.append('\t'.join([iso, *(WIDE.get(iso) or shapes(ET.parse(f).getroot(), '#000000', None))]))
(root / 'app/src/main/assets/drapeaux.txt').write_text('\n'.join(out) + '\n')
print(len(out), 'drapeaux')
