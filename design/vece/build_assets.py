#!/usr/bin/env python3
"""Izgled „Veče": iOS imageseti, Android vektori i ikona aplikacije iz jednog izvora.

    python3 design/vece/build_assets.py            # ikonice + vektori + SVG ikone aplikacije
PNG ikone aplikacije se iz `design/vece/appicon-*.svg` rasterizuju Chrome-om (vidi README.md).
"""
import json, os, re, xml.etree.ElementTree as ET
from icons import ICONS
from knight import HEAD, MANE, EYE, NOSE, B1, B2
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
IOS = f'{ROOT}/Chessko/Assets.xcassets'; AND = f'{ROOT}/ChesskoAndroid/app/src/main/res/drawable'
FOOT = 'M20 118 C20 110 25 108 30 108 H77 C82 108 87 110 87 118 Z'
KS, KX, KY = .186, 1.5, .7   # skakac 100x120 u mrezi 24

def prims(body):
    """(pathData, puno?) za svaki element."""
    n = lambda v: f'{float(v):g}'
    for e in ET.fromstring(f'<g>{body}</g>'):
        a = e.attrib; full = a.get('class') == 'f'
        if e.tag == 'path': d = a['d']
        elif e.tag == 'circle':
            x, y, r = (float(a[k]) for k in ('cx', 'cy', 'r'))
            d = f'M{n(x-r)} {n(y)}A{n(r)} {n(r)} 0 1 0 {n(x+r)} {n(y)}A{n(r)} {n(r)} 0 1 0 {n(x-r)} {n(y)}Z'
        else:
            x, y, w, h, r = (float(a[k]) for k in ('x', 'y', 'width', 'height', 'rx'))
            c = lambda px, py: f'A{n(r)} {n(r)} 0 0 1 {n(px)} {n(py)}'
            d = f'M{n(x+r)} {n(y)}H{n(x+w-r)}{c(x+w,y+r)}V{n(y+h-r)}{c(x+w-r,y+h)}H{n(x+r)}{c(x,y+h-r)}V{n(y+r)}{c(x+r,y)}Z'
        yield d, full

def imageset(name, svg):
    p = f'{IOS}/ui.{name}.imageset'; os.makedirs(p, exist_ok=True)
    open(f'{p}/{name}.svg', 'w').write(svg)
    json.dump({'images': [{'filename': f'{name}.svg', 'idiom': 'universal'}], 'info': {'author': 'xcode', 'version': 1},
               'properties': {'preserves-vector-representation': True, 'template-rendering-intent': 'template'}},
              open(f'{p}/Contents.json', 'w'), indent=2)

def vector(name, inner, vw=24, vh=24, w=24, h=24):
    open(f'{AND}/{name}.xml', 'w').write(
        f'<?xml version="1.0" encoding="utf-8"?>\n<!-- Generisano: design/vece/build_assets.py -->\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:width="{w}dp" android:height="{h}dp"\n    android:viewportWidth="{vw}" android:viewportHeight="{vh}">\n{inner}</vector>\n')

def apath(d, fill=None, stroke=None, sw=0):
    s = f'    <path android:pathData="{d}"'
    s += f' android:fillColor="{fill or "#00000000"}"'
    if stroke: s += f' android:strokeColor="{stroke}" android:strokeWidth="{sw}" android:strokeLineCap="round" android:strokeLineJoin="round"'
    return s + '/>\n'
K = '#FF000000'

def svg(inner): return f'<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="#000" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">{inner}</svg>\n'

def main():
    os.makedirs(AND, exist_ok=True)
    for name, body in ICONS.items():
        ps = list(prims(body))
        imageset(name, svg(''.join(f'<path d="{d}"{" fill=\"#000\"" if f else ""}/>' for d, f in ps)))
        vector(f'ic_ui_{name}', ''.join(apath(d, K if f else None, K, 1.5) for d, f in ps))
    sw = round(1.5 / KS, 2); gt = f'translate({KX} {KY}) scale({KS})'
    imageset('igra', svg(f'<g transform="{gt}" stroke-width="{sw}"><path d="{HEAD}"/><path d="{FOOT}"/></g>'))
    imageset('igra_fill', svg(f'<g transform="{gt}" stroke="none" fill="#000"><path d="{HEAD}"/><path d="{B1}"/><path d="{B2}"/></g>'))
    g = lambda s, i, x, y: f'    <group android:scaleX="{s}" android:scaleY="{s}" android:translateX="{x}" android:translateY="{y}">\n{i}    </group>\n'
    vector('ic_ui_igra', g(KS, apath(HEAD, None, K, sw) + apath(FOOT, None, K, sw), KX, KY))
    vector('ic_ui_igra_fill', g(KS, apath(HEAD, K) + apath(B1, K) + apath(B2, K), KX, KY))
    # --- ikona aplikacije (platno 200 / Android 108, siguran krug 66) ---
    def horse(fill, cut): return (f'<path d="{HEAD}" fill="{fill}"/><path d="{MANE}" fill="none" stroke="{cut}" stroke-width="2.6" stroke-linecap="round"/>'
        f'<path d="{EYE}" fill="{cut}"/><path d="{NOSE}" fill="none" stroke="{cut}" stroke-width="1.8" stroke-linecap="round"/><path d="{B1}" fill="{fill}"/><path d="{B2}" fill="{fill}"/>')
    DEF = ('<linearGradient id="f" x1="0" y1="0" x2="1" y2=".35"><stop offset="0" stop-color="{0}"/><stop offset=".55" stop-color="{1}"/><stop offset="1" stop-color="{2}"/></linearGradient>'
           '<linearGradient id="r" x1="0" y1="0" x2="0" y2="1"><stop offset=".83" stop-color="#777"/><stop offset="1" stop-color="#000"/></linearGradient>'
           '<radialGradient id="b" cx=".5" cy=".32" r=".8"><stop offset="0" stop-color="{3}"/><stop offset=".55" stop-color="{4}"/><stop offset="1" stop-color="{5}"/></radialGradient>')
    def app(name, cols, cut, floor):
        open(f'{ROOT}/design/vece/appicon-{name}.svg', 'w').write(
            f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200" width="1024" height="1024"><defs>{DEF.format(*cols)}<mask id="m"><rect width="200" height="200" fill="url(#r)"/></mask></defs>'
            f'<rect width="200" height="200" fill="url(#b)"/><path d="M0 168H200V200H0Z" fill="{floor}" opacity=".55"/>'
            f'<g mask="url(#m)"><g transform="translate(35 321) scale(1.24 -1.24)">{horse("url(#f)", cut)}</g></g><g transform="translate(35 21.5) scale(1.24)">{horse("url(#f)", cut)}</g></svg>')
    app('light', ('#FFFFFF', '#E6EAF3', '#8FA0C6', '#2B4078', '#131B38', '#070A17'), '#131B38', '#070A17')
    app('dark', ('#E6EAF3', '#BFCAE3', '#6F83B4', '#16203F', '#0B1022', '#05070F'), '#0B1022', '#05070F')
    app('tinted', ('#FFFFFF', '#E2E2E2', '#9A9A9A', '#1C1C1C', '#0E0E0E', '#000000'), '#0E0E0E', '#000000')
    s, x, y = .5, 28.8, 22.5   # visina 113 -> 56.5, unutar kruga 66
    grad = ('        <path android:pathData="{d}"><aapt:attr name="android:fillColor"><gradient android:type="linear" android:startX="10" android:startY="0" android:endX="95" android:endY="45">'
            '<item android:offset="0" android:color="#FFFFFFFF"/><item android:offset="0.55" android:color="#FFE6EAF3"/><item android:offset="1" android:color="#FF8FA0C6"/></gradient></aapt:attr></path>\n')
    def an(name, inner):
        vector(name, inner, 108, 108, 108, 108)
        p = f'{AND}/{name}.xml'; t = open(p).read().replace('res/android"\n', 'res/android"\n    xmlns:aapt="http://schemas.android.com/aapt"\n', 1); open(p, 'w').write(t)
    cut = '#FF131B38'
    an('ic_launcher_foreground', g(s, ''.join(grad.replace('{d}', d) for d in (HEAD, B1, B2)) + apath(MANE, None, cut, 2.6) + apath(EYE, cut) + apath(NOSE, None, cut, 1.8), x, y))
    an('ic_launcher_background', '    <path android:pathData="M0 0H108V108H0Z"><aapt:attr name="android:fillColor"><gradient android:type="radial" android:centerX="54" android:centerY="38" android:gradientRadius="82">'
       '<item android:offset="0" android:color="#FF2B4078"/><item android:offset="0.55" android:color="#FF131B38"/><item android:offset="1" android:color="#FF070A17"/></gradient></aapt:attr></path>\n')
    # jednobojna: oko i griva su rupe (evenOdd ne radi preko linija) -> crta se samo silueta i baze
    an('ic_launcher_monochrome', g(s, apath(HEAD, K).replace('/>', ' android:fillType="evenOdd"/>').replace(HEAD, HEAD + ' ' + EYE) + apath(B1, K) + apath(B2, K), x, y))
if __name__ == '__main__': main()
