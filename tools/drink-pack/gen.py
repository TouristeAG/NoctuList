"""Drink icon pack generator: original SVG drawings, 120x120 viewBox, base line y=110."""
import math

LIQ = {
    'blonde':   ['#C77A08', '#F2B32A', '#E9A21A', '#B86E06'],
    'blanche':  ['#CFA548', '#F7E39A', '#EFD27E', '#C49A3E'],
    'ipa':      ['#A9520A', '#E8922E', '#D9791C', '#9A4A08'],
    'brune':    ['#1C0B04', '#4A2612', '#371A0B', '#160803'],
    'picon':    ['#8A3009', '#D86A22', '#C4561A', '#7A2907'],
    'cidre':    ['#B88F1E', '#F5DC6C', '#E8C94B', '#A9821A'],
    'rouge':    ['#3E0512', '#9A1A38', '#7A1129', '#33040F'],
    'blanc':    ['#BFAE5C', '#F6EDB8', '#EADC92', '#B5A452'],
    'rose':     ['#C85A6B', '#FBB6C0', '#EE95A2', '#BC5062'],
    'bulles':   ['#C9B467', '#F8EFC0', '#EDDF98', '#BFA95A'],
    'pastis':   ['#B89A2E', '#F0DC84', '#E3CB62', '#AC8E28'],
    'absinthe': ['#3F7A22', '#A6DA62', '#86C04A', '#367020'],
    'aperol':   ['#B53608', '#FF8A3D', '#F2661E', '#A83007'],
    'tonic':    ['#5E98A4', '#C6E9EC', '#9DD2D8', '#578E9A'],
    'energy':   ['#B8900F', '#F2DA66', '#E6C844', '#A9830C'],
    'cola':     ['#200A04', '#5A2412', '#3E180A', '#1A0803'],
    'orange':   ['#D2650A', '#FFBE4D', '#FFA62B', '#C55C08'],
    'eau':      ['#8FC2DE', '#E6F5FC', '#CBE8F6', '#86B8D4'],
    'grenadine':['#9C0F24', '#F25A6E', '#D62840', '#8C0C1F'],
    'menthe':   ['#16824A', '#6EE09F', '#38B86E', '#127540'],
    'mate':     ['#9A6A0E', '#E2B24A', '#CF962A', '#8C600C'],
    'the':      ['#7A3E0E', '#D08A3A', '#B4662A', '#6E370C'],
    'cafe':     ['#1E0E06', '#5C341C', '#432412', '#180B04'],
    'choco':    ['#3A1A0C', '#8A5230', '#6C3C20', '#32160A'],
    'whisky':   ['#8C4A0E', '#E39B42', '#CC7F2A', '#7E420C'],
    'clair':    ['#B9C6CF', '#F4F8FA', '#E3EBF0', '#AFBCC6'],
    'tropical': ['#E0461A', '#FFC23D', '#FF8E2B', '#D23E16'],
    'mule':     ['#BFD3A0', '#F1F8E4', '#E0EDC8', '#B3C892'],
}
FOAM = {'blonde': '#FFF4DC', 'blanche': '#FFFBEF', 'ipa': '#FFF0D2', 'brune': '#E9D3B0',
        'picon': '#FFE7CF', 'cidre': '#FFF8E0', 'cola': '#C9A58E', 'choco': '#F3E3D3'}

class Icon:
    def __init__(self, key):
        self.k = key; self.defs = []; self.body = []; self.n = 0
    def uid(self, s):
        self.n += 1; return f"{self.k}-{s}{self.n}"
    def grad(self, stops, vertical=False):
        gid = self.uid('g')
        xy = 'x1="0" x2="0" y1="0" y2="1"' if vertical else 'x1="0" x2="1" y1="0" y2="0"'
        st = ''.join(f'<stop offset="{i/(len(stops)-1):.2f}" stop-color="{c}"/>' for i, c in enumerate(stops))
        self.defs.append(f'<linearGradient id="{gid}" {xy}>{st}</linearGradient>')
        return f'url(#{gid})'
    def clip(self, d):
        cid = self.uid('c')
        self.defs.append(f'<clipPath id="{cid}"><path d="{d}"/></clipPath>')
        return f'url(#{cid})'
    def add(self, s): self.body.append(s)
    def svg(self):
        return f'<svg viewBox="0 0 120 120" class="ic"><defs>{"".join(self.defs)}</defs>{"".join(self.body)}</svg>'

def shadow(ic, cx, w):
    ic.add(f'<ellipse cx="{cx}" cy="111" rx="{w/2+4:.1f}" ry="3.2" class="sh"/>')

def wave(x0, x1, y, amp=4, n=4, up=True):
    """Bumpy foam top from x0 to x1 at y."""
    pts = []; step = (x1 - x0) / n
    for i in range(n):
        a = x0 + i * step; b = a + step
        pts.append(f'Q{(a+b)/2:.1f},{y - (amp if up else -amp) * (1.4 if i % 2 else 1):.1f} {b:.1f},{y:.1f}')
    return f'M{x0:.1f},{y:.1f} ' + ' '.join(pts)

def bubbles(ic, cx, top, bottom, w, color='#FFFFFF', count=6, op=0.7, seed=1):
    for i in range(count):
        t = ((i * 37 + seed * 13) % 100) / 100
        u = ((i * 61 + seed * 29) % 100) / 100
        x = cx - w / 2 + 4 + u * (w - 8); y = top + 4 + t * (bottom - top - 8)
        ic.add(f'<circle cx="{x:.1f}" cy="{y:.1f}" r="{0.8 + (i % 3) * 0.45:.1f}" fill="{color}" opacity="{op}"/>')

def ice(ic, cx, top, w, n=3, clip=None):
    g = f' clip-path="{clip}"' if clip else ''
    for i in range(n):
        x = cx - w / 2 + 3 + i * (w - 6) / n + (i % 2) * 2; y = top + 2 + (i % 2) * 7
        s = min(13, (w - 6) / n + 1)
        ic.add(f'<g{g}><rect x="{x:.1f}" y="{y:.1f}" width="{s:.1f}" height="{s:.1f}" rx="2.5" transform="rotate({(-8 + i * 9)} {x + s/2:.1f} {y + s/2:.1f})" fill="#FFFFFF" opacity="0.38" stroke="#FFFFFF" stroke-opacity="0.7" stroke-width="0.8"/></g>')

def wheel(ic, x, y, r, peel, flesh, seg='#FFFFFF'):
    ic.add(f'<circle cx="{x}" cy="{y}" r="{r}" fill="{peel}"/><circle cx="{x}" cy="{y}" r="{r-1.6:.1f}" fill="{flesh}"/>')
    for i in range(6):
        a = i * math.pi / 3
        ic.add(f'<line x1="{x}" y1="{y}" x2="{x + (r-2) * math.cos(a):.1f}" y2="{y + (r-2) * math.sin(a):.1f}" stroke="{seg}" stroke-opacity="0.7" stroke-width="0.8"/>')

def mint(ic, x, y, s=1.0):
    for dx, rot in ((-3, -30), (3, 25), (0, -5)):
        ic.add(f'<ellipse cx="{x + dx*s:.1f}" cy="{y - 2*s:.1f}" rx="{3.2*s:.1f}" ry="{6*s:.1f}" transform="rotate({rot} {x + dx*s:.1f} {y:.1f})" fill="#3E9E3A"/>')
    ic.add(f'<line x1="{x}" y1="{y}" x2="{x}" y2="{y-7*s:.1f}" stroke="#2C7A2A" stroke-width="0.8"/>')

def straw(ic, x1, y1, x2, y2, color='#E8E8EE', stripe='#D63B4A'):
    ic.add(f'<line x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}" stroke="{color}" stroke-width="3.2" stroke-linecap="round"/>')
    ic.add(f'<line x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}" stroke="{stripe}" stroke-width="3.2" stroke-dasharray="3 3" stroke-linecap="butt" opacity="0.9"/>')

def tapered_path(cx, top, base, tw, bw, belly=0):
    l0, r0 = cx - tw / 2, cx + tw / 2; l1, r1 = cx - bw / 2, cx + bw / 2
    if belly:
        return (f'M{l0:.1f},{top} C{l0 - belly:.1f},{top + (base-top)*0.45:.1f} {l1:.1f},{top + (base-top)*0.7:.1f} {l1:.1f},{base} '
                f'L{r1:.1f},{base} C{r1:.1f},{top + (base-top)*0.7:.1f} {r0 + belly:.1f},{top + (base-top)*0.45:.1f} {r0:.1f},{top} Z')
    return f'M{l0:.1f},{top} L{r0:.1f},{top} L{r1:.1f},{base} L{l1:.1f},{base} Z'

def vessel(ic, d, liquid, level_y, base_y, cx, w, foam=None, foam_h=0, cloudy=False, bub=True,
           ice_n=0, thick_base=3, rim_y=None):
    """Glass with liquid clipped to its inner shape."""
    c = ic.clip(d)
    L = LIQ[liquid]
    ic.add(f'<rect x="{cx - w}" y="{level_y}" width="{2*w}" height="{base_y - level_y}" fill="{ic.grad(L)}" clip-path="{c}"/>')
    if cloudy:
        ic.add(f'<rect x="{cx - w}" y="{level_y}" width="{2*w}" height="{base_y - level_y}" fill="#FFFFFF" opacity="0.16" clip-path="{c}"/>')
    if bub:
        bubbles(ic, cx, level_y + foam_h, base_y - thick_base, w * 0.8, '#FFF3C4' if liquid not in ('rouge', 'cola', 'brune', 'cafe') else '#FFFFFF', 6, 0.55)
    if ice_n:
        ice(ic, cx, level_y - 3, w * 0.85, ice_n, c)
    if foam:
        fy = level_y + foam_h
        ic.add(f'<path d="{wave(cx - w, cx + w, level_y + 1, 3.5, 5)} L{cx + w},{fy} L{cx - w},{fy} Z" fill="{foam}" clip-path="{c}"/>')
    # thick glass base
    ic.add(f'<rect x="{cx - w}" y="{base_y - thick_base}" width="{2*w}" height="{thick_base}" fill="#FFFFFF" opacity="0.18" clip-path="{c}"/>')
    # glass tint + highlights
    ic.add(f'<path d="{d}" class="glassfill"/>')
    ic.add(f'<path d="{d}" fill="none" class="glass"/>')
    return c

def highlight(ic, x, top, h, w=3.2):
    ic.add(f'<rect x="{x:.1f}" y="{top:.1f}" width="{w}" height="{h:.1f}" rx="{w/2}" fill="#FFFFFF" opacity="0.32"/>')

def foam_cap(ic, cx, y, w, color, amp=5):
    """Foam rising above the rim."""
    l, r = cx - w / 2 - 1, cx + w / 2 + 1
    ic.add(f'<path d="{wave(l, r, y, amp, 5)} L{r - 1},{y + 7} L{l + 1},{y + 7} Z" fill="{color}"/>')

# ---------------- glass families ----------------

def tumbler(key, liquid, h, tw, bw, foam=True, level=0.12, ice_n=0, garnish=None, strawp=False, cloudy=False, belly=0, bub=True, extra=None):
    ic = Icon(key); cx = 60; base = 108; top = base - h
    shadow(ic, cx, bw)
    d = tapered_path(cx, top, base, tw, bw, belly)
    ly = top + 2 if foam else top + h * level
    fh = max(9, h * 0.15) if foam else 0
    vessel(ic, d, liquid, ly, base, cx, tw / 2 + 4, FOAM.get(liquid, '#FFF4DC') if foam else None, fh, cloudy, bub, ice_n)
    if foam:
        foam_cap(ic, cx, top + 1, tw, FOAM.get(liquid, '#FFF4DC'))
    highlight(ic, cx - tw / 2 + 5, top + h * 0.25, h * 0.6)
    if strawp:
        straw(ic, cx + tw * 0.15, base - 10, cx + tw * 0.45, top - 14)
    if garnish == 'lemon': wheel(ic, cx + tw / 2 - 2, top + 3, 8, '#E8C21A', '#FFF09A')
    if garnish == 'lime': wheel(ic, cx + tw / 2 - 2, top + 3, 8, '#4E9A1E', '#B8E66A')
    if garnish == 'orange': wheel(ic, cx + tw / 2 - 2, top + 3, 9, '#E8740E', '#FFB547')
    if garnish == 'mint': mint(ic, cx - 4, top + 2, 1.0)
    if extra: extra(ic, cx, top, base, tw)
    return ic

def weizen(key, liquid, h, garnish=True):
    ic = Icon(key); cx = 60; base = 108; top = base - h
    shadow(ic, cx, 18)
    tw, mid, bw = 30, 20, 18
    d = (f'M{cx - tw/2},{top} C{cx - tw/2 - 2},{top + h*0.3:.1f} {cx - mid/2},{top + h*0.45:.1f} {cx - mid/2},{top + h*0.6:.1f} '
         f'C{cx - mid/2},{top + h*0.8:.1f} {cx - bw/2},{base - 6} {cx - bw/2},{base} L{cx + bw/2},{base} '
         f'C{cx + bw/2},{base - 6} {cx + mid/2},{top + h*0.8:.1f} {cx + mid/2},{top + h*0.6:.1f} '
         f'C{cx + mid/2},{top + h*0.45:.1f} {cx + tw/2 + 2},{top + h*0.3:.1f} {cx + tw/2},{top} Z')
    vessel(ic, d, liquid, top + h * 0.1, base, cx, 20, FOAM[liquid], 10, cloudy=True)
    foam_cap(ic, cx, top + 1, tw, FOAM[liquid])
    highlight(ic, cx - 10, top + h * 0.2, h * 0.3)
    highlight(ic, cx - 7, top + h * 0.62, h * 0.25, 2.6)
    if garnish: wheel(ic, cx + tw / 2, top + 4, 8.5, '#E8740E', '#FFB547')
    return ic

def stemmed(key, liquid, kind, level=0.45, garnish=None, ice_n=0, strawp=False, size=1.0):
    ic = Icon(key); cx = 60; base = 108
    if kind == 'wine':
        top, bowl_b, w = 30, 72, 34
        d = f'M{cx - w/2 + 3},{top} C{cx - w/2 - 3},{top + 18} {cx - w/2},{bowl_b - 4} {cx},{bowl_b} C{cx + w/2},{bowl_b - 4} {cx + w/2 + 3},{top + 18} {cx + w/2 - 3},{top} Z'
    elif kind == 'big':  # spritz balloon
        top, bowl_b, w = 26, 74, 44
        d = f'M{cx - w/2 + 5},{top} C{cx - w/2 - 4},{top + 22} {cx - w/2},{bowl_b - 4} {cx},{bowl_b} C{cx + w/2},{bowl_b - 4} {cx + w/2 + 4},{top + 22} {cx + w/2 - 5},{top} Z'
    elif kind == 'flute':
        top, bowl_b, w = 18, 74, 20
        d = f'M{cx - w/2},{top} C{cx - w/2 - 1},{top + 30} {cx - w/2 + 2},{bowl_b - 6} {cx},{bowl_b} C{cx + w/2 - 2},{bowl_b - 6} {cx + w/2 + 1},{top + 30} {cx + w/2},{top} Z'
    elif kind == 'martini':
        top, bowl_b, w = 34, 66, 56
        d = f'M{cx - w/2},{top} L{cx + w/2},{top} L{cx + 1.5},{bowl_b} L{cx - 1.5},{bowl_b} Z'
    elif kind == 'absinthe':
        top, bowl_b, w = 40, 78, 30
        d = f'M{cx - w/2},{top} L{cx + w/2},{top} C{cx + w/2 - 1},{bowl_b - 14} {cx + 8},{bowl_b} {cx},{bowl_b} C{cx - 8},{bowl_b} {cx - w/2 + 1},{bowl_b - 14} {cx - w/2},{top} Z'
    elif kind == 'hurricane':
        top, bowl_b, w = 20, 86, 34
        d = (f'M{cx - w/2},{top} C{cx - w/2 + 6},{top + 24} {cx - 9},{top + 30} {cx - 10},{top + 42} '
             f'C{cx - 14},{bowl_b - 14} {cx - 12},{bowl_b} {cx},{bowl_b} C{cx + 12},{bowl_b} {cx + 14},{bowl_b - 14} {cx + 10},{top + 42} '
             f'C{cx + 9},{top + 30} {cx + w/2 - 6},{top + 24} {cx + w/2},{top} Z')
    shadow(ic, cx, 24)
    # stem and foot
    ic.add(f'<path d="M{cx - 1.6},{bowl_b} L{cx - 1.6},{base - 3} L{cx + 1.6},{base - 3} L{cx + 1.6},{bowl_b} Z" class="glassfill"/>')
    ic.add(f'<line x1="{cx}" y1="{bowl_b}" x2="{cx}" y2="{base - 3}" class="glass"/>')
    ic.add(f'<ellipse cx="{cx}" cy="{base - 2}" rx="13" ry="2.6" class="glassfill"/><ellipse cx="{cx}" cy="{base - 2}" rx="13" ry="2.6" fill="none" class="glass"/>')
    ly = top + (bowl_b - top) * level
    c = vessel(ic, d, liquid, ly, bowl_b, cx, w / 2 + 6, None, 0, cloudy=liquid in ('pastis', 'absinthe'),
               bub=liquid in ('bulles', 'aperol', 'tropical'), ice_n=ice_n, thick_base=0)
    ic.add(f'<ellipse cx="{cx}" cy="{ly}" rx="{w/2 - 2}" ry="1.6" fill="#FFFFFF" opacity="0.28" clip-path="{c}"/>')
    highlight(ic, cx - w / 2 + 5 if kind != 'martini' else cx - 12, top + 6, (bowl_b - top) * (0.45 if kind != 'martini' else 0.3), 3)
    if garnish == 'orange': wheel(ic, cx + w / 2 - 3, top + 2, 9, '#E8740E', '#FFB547')
    if garnish == 'olive':
        ic.add(f'<line x1="{cx - 14}" y1="{top - 8}" x2="{cx + 6}" y2="{ly + 10}" stroke="#C8A06A" stroke-width="1.4"/>')
        ic.add(f'<ellipse cx="{cx - 1}" cy="{ly + 6}" rx="4.4" ry="3.6" fill="#6E8B2A"/><circle cx="{cx}" cy="{ly + 6}" r="1.4" fill="#C2402A"/>')
    if garnish == 'umbrella':
        ic.add(f'<line x1="{cx + 6}" y1="{top + 14}" x2="{cx + 20}" y2="{top - 10}" stroke="#8A5A2A" stroke-width="1.2"/>')
        ic.add(f'<path d="M{cx + 8},{top - 6} Q{cx + 20},{top - 22} {cx + 33},{top - 9} Z" fill="#E8476A"/><path d="M{cx + 14},{top - 9} Q{cx + 20},{top - 19} {cx + 26},{top - 9} Z" fill="#FFD23D"/>')
        wheel(ic, cx - w / 2 + 2, top + 2, 8, '#E8C21A', '#FFE27A')
    if garnish == 'spoon':
        ic.add(f'<rect x="{cx - 24}" y="{top - 3}" width="48" height="3" rx="1" fill="#C9CCD6"/>')
        ic.add(f'<rect x="{cx - 5}" y="{top - 10}" width="10" height="7" rx="1" fill="#FFFFFF"/>')
    if strawp: straw(ic, cx + 4, ly + 12, cx + 18, top - 14)
    return ic

def bottle(key, kind, glass, label=None, cap='#C9A227', liquid=None, text=None, h=None):
    ic = Icon(key); cx = 60; base = 108
    if kind == 'longneck':  # 33cl beer
        H = h or 92; top = base - H; bw = 30; nw = 11
        d = (f'M{cx - nw/2},{top + 6} L{cx - nw/2},{top + 28} Q{cx - nw/2},{top + 38} {cx - bw/2},{top + 50} '
             f'L{cx - bw/2},{base - 4} Q{cx - bw/2},{base} {cx - bw/2 + 4},{base} L{cx + bw/2 - 4},{base} Q{cx + bw/2},{base} {cx + bw/2},{base - 4} '
             f'L{cx + bw/2},{top + 50} Q{cx + nw/2},{top + 38} {cx + nw/2},{top + 28} L{cx + nw/2},{top + 6} Z')
        lab = (top + 58, 26)
    elif kind == 'wine':
        H = 100; top = base - H; bw = 30; nw = 10
        d = (f'M{cx - nw/2},{top + 4} L{cx - nw/2},{top + 30} C{cx - nw/2},{top + 42} {cx - bw/2},{top + 44} {cx - bw/2},{top + 54} '
             f'L{cx - bw/2},{base - 3} Q{cx - bw/2},{base} {cx - bw/2 + 3},{base} L{cx + bw/2 - 3},{base} Q{cx + bw/2},{base} {cx + bw/2},{base - 3} '
             f'L{cx + bw/2},{top + 54} C{cx + bw/2},{top + 44} {cx + nw/2},{top + 42} {cx + nw/2},{top + 30} L{cx + nw/2},{top + 4} Z')
        lab = (top + 64, 26)
    elif kind == 'champagne':
        H = 102; top = base - H; bw = 32; nw = 12
        d = (f'M{cx - nw/2},{top + 4} L{cx - nw/2},{top + 24} C{cx - nw/2 - 2},{top + 40} {cx - bw/2},{top + 42} {cx - bw/2},{top + 56} '
             f'L{cx - bw/2},{base - 3} Q{cx - bw/2},{base} {cx - bw/2 + 3},{base} L{cx + bw/2 - 3},{base} Q{cx + bw/2},{base} {cx + bw/2},{base - 3} '
             f'L{cx + bw/2},{top + 56} C{cx + bw/2},{top + 42} {cx + nw/2 + 2},{top + 40} {cx + nw/2},{top + 24} L{cx + nw/2},{top + 4} Z')
        lab = (top + 66, 24)
    elif kind == 'water':  # 50cl glass water
        H = h or 90; top = base - H; bw = 30; nw = 12
        d = (f'M{cx - nw/2},{top + 6} L{cx - nw/2},{top + 16} C{cx - nw/2},{top + 30} {cx - bw/2},{top + 34} {cx - bw/2},{top + 46} '
             f'L{cx - bw/2},{base - 4} Q{cx - bw/2},{base} {cx - bw/2 + 4},{base} L{cx + bw/2 - 4},{base} Q{cx + bw/2},{base} {cx + bw/2},{base - 4} '
             f'L{cx + bw/2},{top + 46} C{cx + bw/2},{top + 34} {cx + nw/2},{top + 30} {cx + nw/2},{top + 16} L{cx + nw/2},{top + 6} Z')
        lab = (top + 58, 22)
    elif kind == 'mate':  # 50cl stubby-necked
        H = 96; top = base - H; bw = 30; nw = 12
        d = (f'M{cx - nw/2},{top + 6} L{cx - nw/2},{top + 22} Q{cx - nw/2},{top + 34} {cx - bw/2},{top + 44} '
             f'L{cx - bw/2},{base - 4} Q{cx - bw/2},{base} {cx - bw/2 + 4},{base} L{cx + bw/2 - 4},{base} Q{cx + bw/2},{base} {cx + bw/2},{base - 4} '
             f'L{cx + bw/2},{top + 44} Q{cx + nw/2},{top + 34} {cx + nw/2},{top + 22} L{cx + nw/2},{top + 6} Z')
        lab = (top + 52, 30)
    elif kind == 'pet':
        H = 98; top = base - H; bw = 30; nw = 13
        d = (f'M{cx - nw/2},{top + 8} L{cx - nw/2},{top + 14} C{cx - bw/2},{top + 24} {cx - bw/2},{top + 28} {cx - bw/2},{top + 36} '
             f'L{cx - bw/2 + 2},{top + 50} L{cx - bw/2},{top + 60} L{cx - bw/2},{base - 4} Q{cx - bw/2},{base} {cx - bw/2 + 4},{base} '
             f'L{cx + bw/2 - 4},{base} Q{cx + bw/2},{base} {cx + bw/2},{base - 4} L{cx + bw/2},{top + 60} L{cx + bw/2 - 2},{top + 50} '
             f'L{cx + bw/2},{top + 36} C{cx + bw/2},{top + 28} {cx + bw/2},{top + 24} {cx + nw/2},{top + 14} L{cx + nw/2},{top + 8} Z')
        lab = (top + 62, 20)
    shadow(ic, cx, bw)
    c = ic.clip(d)
    if liquid:  # see-through bottle
        ic.add(f'<path d="{d}" fill="{glass}" opacity="0.25"/>')
        ly = top + H * 0.22
        ic.add(f'<rect x="{cx - 20}" y="{ly}" width="40" height="{base - ly}" fill="{ic.grad(LIQ[liquid])}" opacity="0.9" clip-path="{c}"/>')
        bubbles(ic, cx, ly + 4, base - 4, bw * 0.8, '#FFFFFF', 7, 0.8, 3)
    else:
        ic.add(f'<path d="{d}" fill="{ic.grad(glass)}"/>')
    # side shading + highlights
    ic.add(f'<rect x="{cx + bw/2 - 7}" y="{top}" width="8" height="{H}" fill="#000000" opacity="0.18" clip-path="{c}"/>')
    ic.add(f'<rect x="{cx - bw/2 + 3}" y="{top + H*0.5:.1f}" width="3.5" height="{H*0.42:.1f}" rx="1.7" fill="#FFFFFF" opacity="0.32"/>')
    ic.add(f'<rect x="{cx - 4}" y="{top + 10}" width="2.2" height="16" rx="1.1" fill="#FFFFFF" opacity="0.3"/>')
    if kind == 'pet':
        for yy in (top + 50, top + 62):
            ic.add(f'<line x1="{cx - bw/2}" y1="{yy}" x2="{cx + bw/2}" y2="{yy}" stroke="#FFFFFF" stroke-opacity="0.45" stroke-width="1"/>')
    if label:
        ly, lh = lab
        ic.add(f'<rect x="{cx - bw/2}" y="{ly}" width="{bw}" height="{lh}" fill="{label[0]}" clip-path="{c}"/>')
        if len(label) > 1:
            ic.add(f'<rect x="{cx - bw/2}" y="{ly}" width="{bw}" height="4" fill="{label[1]}" clip-path="{c}"/>')
            ic.add(f'<rect x="{cx - bw/2}" y="{ly + lh - 3}" width="{bw}" height="3" fill="{label[1]}" clip-path="{c}"/>')
        if text:
            ic.add(f'<text x="{cx}" y="{ly + lh/2 + 4}" text-anchor="middle" font-size="9" font-weight="700" fill="{label[2] if len(label) > 2 else "#3A2A10"}" font-family="Inter, sans-serif">{text}</text>')
        else:
            ic.add(f'<rect x="{cx - 8}" y="{ly + lh/2 - 3}" width="16" height="2.6" rx="1.3" fill="{label[2] if len(label) > 2 else "#6B4A1E"}"/>')
            ic.add(f'<rect x="{cx - 5}" y="{ly + lh/2 + 2}" width="10" height="2" rx="1" fill="{label[2] if len(label) > 2 else "#9C7A45"}" opacity="0.7"/>')
        ic.add(f'<rect x="{cx + bw/2 - 7}" y="{ly}" width="8" height="{lh}" fill="#000000" opacity="0.16" clip-path="{c}"/>')
    # cap / foil
    if kind == 'champagne':
        ic.add(f'<path d="M{cx - 7.5},{top - 2} L{cx + 7.5},{top - 2} L{cx + 8},{top + 26} L{cx - 8},{top + 26} Z" fill="{cap}"/>')
        ic.add(f'<rect x="{cx - 8}" y="{top + 22}" width="16" height="3" fill="#000000" opacity="0.2"/>')
    elif kind == 'wine':
        ic.add(f'<rect x="{cx - 6}" y="{top}" width="12" height="20" rx="1.5" fill="{cap}"/>')
        ic.add(f'<rect x="{cx - 6}" y="{top + 16}" width="12" height="2" fill="#000000" opacity="0.2"/>')
    elif kind == 'pet':
        ic.add(f'<rect x="{cx - 8}" y="{top}" width="16" height="9" rx="2" fill="{cap}"/>')
        ic.add(f'<rect x="{cx - 9}" y="{top + 9}" width="18" height="2" rx="1" fill="{cap}"/>')
    else:
        ic.add(f'<rect x="{cx - 7}" y="{top}" width="14" height="8" rx="2" fill="{cap}"/>')
        ic.add(f'<rect x="{cx - 7}" y="{top + 3}" width="14" height="1.4" fill="#000000" opacity="0.25"/>')
    return ic

def can(key, colors, h=78, w=34, art=None, text=None, tcolor='#FFFFFF'):
    ic = Icon(key); cx = 60; base = 108; top = base - h
    shadow(ic, cx, w)
    d = (f'M{cx - w/2 + 3},{top} L{cx + w/2 - 3},{top} L{cx + w/2},{top + 6} L{cx + w/2},{base - 5} '
         f'L{cx + w/2 - 3},{base} L{cx - w/2 + 3},{base} L{cx - w/2},{base - 5} L{cx - w/2},{top + 6} Z')
    c = ic.clip(d)
    ic.add(f'<path d="{d}" fill="{ic.grad(colors)}"/>')
    if art == 'wave':
        ic.add(f'<path d="M{cx - w/2},{top + h*0.62:.1f} Q{cx - 6},{top + h*0.45:.1f} {cx + 4},{top + h*0.58:.1f} T{cx + w/2},{top + h*0.5:.1f} L{cx + w/2},{base} L{cx - w/2},{base} Z" fill="#FFFFFF" opacity="0.85" clip-path="{c}"/>')
    elif art == 'diag':
        ic.add(f'<path d="M{cx - w/2},{top + h*0.7:.1f} L{cx + w/2},{top + h*0.35:.1f} L{cx + w/2},{top + h*0.55:.1f} L{cx - w/2},{top + h*0.9:.1f} Z" fill="#E8333A" clip-path="{c}"/>')
        ic.add(f'<path d="M{cx - w/2},{top + h*0.55:.1f} L{cx + w/2},{top + h*0.2:.1f} L{cx + w/2},{top + h*0.3:.1f} L{cx - w/2},{top + h*0.65:.1f} Z" fill="#F2C230" clip-path="{c}"/>')
    elif art == 'bolt':
        ic.add(f'<path d="M{cx + 3},{top + h*0.22:.1f} L{cx - 8},{top + h*0.55:.1f} L{cx - 1},{top + h*0.55:.1f} L{cx - 4},{top + h*0.8:.1f} L{cx + 8},{top + h*0.44:.1f} L{cx + 1},{top + h*0.44:.1f} Z" fill="#B6F23A" stroke="#1A1A1A" stroke-width="0.8"/>')
    elif art == 'band':
        ic.add(f'<rect x="{cx - w/2}" y="{top + h*0.32:.1f}" width="{w}" height="{h*0.34:.1f}" fill="#FFFFFF" opacity="0.9" clip-path="{c}"/>')
        ic.add(f'<circle cx="{cx}" cy="{top + h*0.49:.1f}" r="{h*0.11:.1f}" fill="{colors[1]}"/>')
    elif art == 'hops':
        for i, (dx, dy) in enumerate(((-6, 0), (5, -4), (2, 8))):
            ic.add(f'<ellipse cx="{cx + dx}" cy="{top + h*0.5 + dy:.1f}" rx="5" ry="7" fill="#7DBA3A" opacity="0.95"/>')
            ic.add(f'<path d="M{cx + dx - 3},{top + h*0.5 + dy - 2:.1f} Q{cx + dx},{top + h*0.5 + dy + 1:.1f} {cx + dx + 3},{top + h*0.5 + dy - 2:.1f}" stroke="#4E8A1E" stroke-width="0.9" fill="none"/>')
    if text:
        ic.add(f'<text x="{cx}" y="{top + h*0.55:.1f}" text-anchor="middle" font-size="10" font-weight="800" fill="{tcolor}" font-family="Inter, sans-serif">{text}</text>')
    # metal rims + shading
    ic.add(f'<rect x="{cx - w/2}" y="{top}" width="{w}" height="6" fill="{ic.grad(["#8E929C", "#E9ECF2", "#C9CDD6", "#7E828C"])}" clip-path="{c}"/>')
    ic.add(f'<rect x="{cx - w/2}" y="{base - 5}" width="{w}" height="5" fill="{ic.grad(["#8E929C", "#E9ECF2", "#C9CDD6", "#7E828C"])}" clip-path="{c}"/>')
    ic.add(f'<rect x="{cx - w/2 + 4}" y="{top + 8}" width="3.5" height="{h - 16}" rx="1.7" fill="#FFFFFF" opacity="0.35"/>')
    ic.add(f'<rect x="{cx + w/2 - 7}" y="{top}" width="7" height="{h}" fill="#000000" opacity="0.18" clip-path="{c}"/>')
    ic.add(f'<ellipse cx="{cx}" cy="{top + 0.5}" rx="{w/2 - 3}" ry="1.6" fill="#F4F6FA"/>')
    ic.add(f'<rect x="{cx - 4}" y="{top - 1.5}" width="8" height="3" rx="1.5" fill="#A9ADB8"/>')
    return ic

def mug_beer(key, liquid):
    ic = Icon(key); cx = 56; base = 108; top = 22; w = 44
    shadow(ic, cx + 4, w)
    d = f'M{cx - w/2},{top} L{cx + w/2},{top} L{cx + w/2},{base} L{cx - w/2},{base} Z'
    ic.add(f'<path d="M{cx + w/2},{top + 16} Q{cx + w/2 + 18},{top + 16} {cx + w/2 + 18},{top + 40} Q{cx + w/2 + 18},{top + 64} {cx + w/2},{top + 64}" fill="none" stroke-width="7" class="glassstroke"/>')
    vessel(ic, d, liquid, top + 8, base, cx, w / 2 + 2, FOAM[liquid], 9, thick_base=6)
    foam_cap(ic, cx, top + 1, w, FOAM[liquid], 6)
    for i in range(3):
        for j in range(4):
            ic.add(f'<ellipse cx="{cx - 14 + i*14}" cy="{top + 24 + j*18}" rx="4.5" ry="6" fill="#FFFFFF" opacity="0.13"/>')
    highlight(ic, cx - w / 2 + 3, top + 14, 70, 3)
    return ic

def copper_mug(key):
    ic = Icon(key); cx = 56; base = 108; top = 40; w = 50
    shadow(ic, cx + 4, w)
    ic.add(f'<path d="M{cx + w/2 - 2},{top + 14} Q{cx + w/2 + 16},{top + 14} {cx + w/2 + 16},{top + 32} Q{cx + w/2 + 16},{top + 50} {cx + w/2 - 4},{top + 50}" fill="none" stroke="#B86B3A" stroke-width="6"/>')
    d = f'M{cx - w/2},{top} L{cx + w/2},{top} L{cx + w/2 - 4},{base} L{cx - w/2 + 4},{base} Z'
    c = ic.clip(d)
    ic.add(f'<path d="{d}" fill="{ic.grad(["#8A3F18", "#F2A06A", "#D47A44", "#7A3512"])}"/>')
    for yy in (top + 6, base - 8):
        ic.add(f'<rect x="{cx - w/2}" y="{yy}" width="{w}" height="3" fill="#6E2E10" opacity="0.35" clip-path="{c}"/>')
    ic.add(f'<rect x="{cx - w/2 + 6}" y="{top + 10}" width="4" height="{base - top - 20}" rx="2" fill="#FFFFFF" opacity="0.35"/>')
    ice(ic, cx, top - 9, w * 0.7, 3)
    mint(ic, cx - 6, top - 3, 1.3)
    wheel(ic, cx + w / 2 - 6, top - 2, 9, '#4E9A1E', '#B8E66A')
    ic.add(f'<ellipse cx="{cx}" cy="{top}" rx="{w/2}" ry="2.4" fill="#6E2E10" opacity="0.5"/>')
    return ic

def hot_cup(key, liquid, kind='cup'):
    ic = Icon(key); cx = 56; base = 104
    if kind == 'espresso':
        top, w, bw = 66, 34, 24
    elif kind == 'cup':
        top, w, bw = 50, 50, 36
    else:  # glass mug (vin chaud / thé)
        top, w, bw = 36, 44, 40
    shadow(ic, cx + 2, w + 14)
    ic.add(f'<ellipse cx="{cx + 2}" cy="{base + 3}" rx="{w/2 + 12}" ry="4.5" fill="#F2F0F7" stroke="#C9C6D2" stroke-width="1"/>' if kind != 'glass' else '')
    if kind == 'glass':
        ic.add(f'<path d="M{cx + w/2},{top + 14} Q{cx + w/2 + 15},{top + 14} {cx + w/2 + 15},{top + 32} Q{cx + w/2 + 15},{top + 50} {cx + w/2 - 1},{top + 50}" fill="none" stroke-width="6" class="glassstroke"/>')
        d = f'M{cx - w/2},{top} L{cx + w/2},{top} L{cx + bw/2},{base} L{cx - bw/2},{base} Z'
        vessel(ic, d, liquid, top + 8, base, cx, w / 2 + 2, None, 0, bub=False, thick_base=5)
        wheel(ic, cx + w / 2 - 4, top + 2, 8.5, '#E8740E', '#FFB547')
        ic.add(f'<rect x="{cx - 12}" y="{top - 14}" width="5" height="30" rx="2" transform="rotate(-14 {cx - 10} {top})" fill="#8A4A22"/>')
        highlight(ic, cx - w / 2 + 5, top + 12, 40)
        steam(ic, cx, top - 6)
        return ic
    d = f'M{cx - w/2},{top} L{cx + w/2},{top} C{cx + w/2},{base - 10} {cx + bw/2},{base} {cx},{base} C{cx - bw/2},{base} {cx - w/2},{base - 10} {cx - w/2},{top} Z'
    ic.add(f'<path d="M{cx + w/2 - 3},{top + 8} Q{cx + w/2 + 13},{top + 8} {cx + w/2 + 11},{top + 20} Q{cx + w/2 + 9},{top + 30} {cx + w/2 - 7},{top + 30}" fill="none" stroke="#E6E3EC" stroke-width="5"/>')
    ic.add(f'<path d="{d}" fill="{ic.grad(["#C9C6D2", "#FFFFFF", "#F2F0F7", "#BDB9C8"])}"/>')
    ic.add(f'<ellipse cx="{cx}" cy="{top}" rx="{w/2}" ry="4" fill="#D6D3DE"/>')
    ic.add(f'<ellipse cx="{cx}" cy="{top + 0.8}" rx="{w/2 - 2.5}" ry="3" fill="{LIQ[liquid][1]}"/>')
    if liquid in ('cafe', 'choco'):
        ic.add(f'<ellipse cx="{cx}" cy="{top + 0.8}" rx="{w/2 - 5}" ry="2.2" fill="{"#C48A52" if liquid == "cafe" else "#F3E3D3"}" opacity="0.85"/>')
    if liquid == 'the':
        ic.add(f'<line x1="{cx + 6}" y1="{top}" x2="{cx + 16}" y2="{top + 16}" stroke="#E6E3EC" stroke-width="0.8"/><rect x="{cx + 12}" y="{top + 16}" width="9" height="11" rx="1" fill="#E8C21A"/>')
    ic.add(f'<rect x="{cx - w/2 + 5}" y="{top + 6}" width="3.5" height="{(base - top) * 0.45:.1f}" rx="1.7" fill="#FFFFFF" opacity="0.8"/>')
    steam(ic, cx, top - 6)
    return ic

def steam(ic, cx, y):
    for dx in (-8, 0, 8):
        ic.add(f'<path d="M{cx + dx},{y} C{cx + dx - 5},{y - 6} {cx + dx + 5},{y - 10} {cx + dx},{y - 18}" fill="none" class="steam" stroke-width="2" stroke-linecap="round"/>')

def reusable_cup(key, color='#7C5CFF'):
    ic = Icon(key); cx = 60; base = 108; top = 34; tw, bw = 46, 34
    shadow(ic, cx, bw)
    d = tapered_path(cx, top, base, tw, bw)
    c = ic.clip(d)
    ic.add(f'<path d="{d}" fill="{ic.grad(["#C9CCD6", "#F7F8FB", "#E9EBF1", "#B9BCC8"])}" opacity="0.95"/>')
    ic.add(f'<rect x="{cx - 30}" y="{top + 18}" width="60" height="34" fill="{color}" opacity="0.9" clip-path="{c}"/>')
    ic.add(f'<path d="M{cx - 7},{top + 30} a8,8 0 1,1 4,9" fill="none" stroke="#FFFFFF" stroke-width="2.4" stroke-linecap="round"/><path d="M{cx - 9},{top + 27} l2,4 l4,-1.5" fill="none" stroke="#FFFFFF" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/>')
    for yy in (top + 4, base - 6):
        ic.add(f'<rect x="{cx - 30}" y="{yy}" width="60" height="1.6" fill="#9A9DAA" opacity="0.5" clip-path="{c}"/>')
    ic.add(f'<rect x="{cx - tw/2 + 5}" y="{top + 6}" width="3.5" height="56" rx="1.7" fill="#FFFFFF" opacity="0.7" transform="rotate(-4 {cx} {top})"/>')
    ic.add(f'<rect x="{cx + bw/2 - 4}" y="{top}" width="9" height="{base - top}" fill="#000000" opacity="0.1" clip-path="{c}"/>')
    ic.add(f'<ellipse cx="{cx}" cy="{top}" rx="{tw/2}" ry="2.4" fill="#DADCE3" stroke="#A9ACB8" stroke-width="0.8"/>')
    return ic

def shot(key, liquid, h=34, extra=None):
    ic = Icon(key); cx = 60; base = 108; top = base - h; tw, bw = 26, 20
    shadow(ic, cx, bw)
    d = tapered_path(cx, top, base, tw, bw)
    vessel(ic, d, liquid, top + 5, base, cx, tw / 2 + 3, None, 0, bub=False, thick_base=8)
    highlight(ic, cx - tw / 2 + 4, top + 5, h * 0.6, 2.6)
    if extra == 'lemon': wheel(ic, cx + 12, top - 1, 7, '#4E9A1E', '#B8E66A')
    return ic

# ---------------- the pack ----------------
SECTIONS = []
def section(title, items): SECTIONS.append((title, items))

def pastis_extra(ic, cx, top, base, tw):
    pass

section('Bières', [
    (tumbler('blonde25', 'blonde', 62, 42, 32), 'Blonde', '25 cl'),
    (tumbler('blonde50', 'blonde', 92, 56, 42), 'Blonde', '50 cl'),
    (mug_beer('chope50', 'blonde'), 'Chope', '50 cl'),
    (bottle('blondeb', 'longneck', ['#3A1A06', '#7A3E12', '#5A2E0C', '#2E1404'], ['#F1E3C2', '#B3261E']), 'Blonde', '33 cl'),
    (can('blondecan33', ['#9A7A12', '#F2D25A', '#D9B437', '#8A6C0E'], 74, 32, 'wave'), 'Canette', '33 cl'),
    (can('blondecan50', ['#1F3A8A', '#5B86F0', '#3B64D0', '#1A307A'], 92, 34, 'band'), 'Canette', '50 cl'),
    (weizen('blanche25', 'blanche', 64), 'Blanche', '25 cl'),
    (weizen('blanche50', 'blanche', 92), 'Blanche', '50 cl'),
    (tumbler('ipa25', 'ipa', 62, 42, 32, cloudy=True), 'IPA', '25 cl'),
    (tumbler('ipa50', 'ipa', 92, 56, 42, cloudy=True), 'IPA', '50 cl'),
    (can('ipacan', ['#1E5A3A', '#57C08A', '#33A06A', '#174C30'], 92, 34, 'hops'), 'IPA canette', '50 cl'),
    (tumbler('brune50', 'brune', 92, 56, 42, belly=4), 'Brune', '50 cl'),
    (tumbler('picon25', 'picon', 62, 42, 32), 'Picon bière', '25 cl'),
    (bottle('sansalcool', 'longneck', ['#14401E', '#3E8A4A', '#2A6A36', '#0F3418'], ['#F4F1E6', '#2E7A3A', '#1F5A2A'], text='0.0'), 'Sans alcool', '33 cl'),
    (bottle('cidreb', 'longneck', ['#7A8A2A', '#D9E07A', '#B9C25A', '#6E7C24'], ['#FFF6D6', '#C2402A', '#8A2A1A'], liquid=None), 'Cidre', '33 cl'),
    (stemmed('cidreverre', 'cidre', 'wine', 0.35), 'Cidre', '25 cl'),
])
section('Vins et bulles', [
    (stemmed('rouge', 'rouge', 'wine', 0.5), 'Vin rouge', '1 dl'),
    (stemmed('blanc', 'blanc', 'wine', 0.5), 'Vin blanc', '1 dl'),
    (stemmed('rose', 'rose', 'wine', 0.5), 'Rosé', '1 dl'),
    (bottle('rougeb', 'wine', ['#1E0408', '#5A1222', '#3E0A16', '#160306'], ['#F4ECDC', '#7A1129', '#5A0C1E'], cap='#7A1129'), 'Vin rouge', '75 cl'),
    (bottle('blancb', 'wine', ['#5A6A1A', '#C9D27A', '#A9B455', '#4E5C16'], ['#FBF6E6', '#C9A227', '#8A6C1A'], cap='#C9A227'), 'Vin blanc', '75 cl'),
    (stemmed('flute', 'bulles', 'flute', 0.15), 'Bulles', '1 dl'),
    (bottle('champ', 'champagne', ['#0E2614', '#2E5A34', '#1E4424', '#0A1E10'], ['#F6EED6', '#C9A227', '#8A6C1A'], cap='#D9B437'), 'Bulles', '75 cl'),
    (hot_cup('vinchaud', 'rouge', 'glass'), 'Vin chaud', '2 dl'),
])
section('Apéritifs et alcools', [
    (shot('shot', 'whisky'), 'Shot', '2 cl'),
    (shot('shotclair', 'clair', extra='lemon'), 'Shot', '2 cl'),
    (tumbler('whisky', 'whisky', 46, 50, 46, foam=False, level=0.4, ice_n=2, bub=False), 'Whisky', '4 cl'),
    (tumbler('pastis_p', 'pastis', 60, 30, 26, foam=False, level=0.2, cloudy=True, bub=False), 'Pastis', 'Petit'),
    (tumbler('pastis_g', 'pastis', 84, 36, 30, foam=False, level=0.18, cloudy=True, bub=False, ice_n=2), 'Pastis', 'Grand'),
    (stemmed('absinthe', 'absinthe', 'absinthe', 0.4, 'spoon'), 'Absinthe', '3 cl'),
])
section('Cocktails', [
    (stemmed('spritz', 'aperol', 'big', 0.3, 'orange', ice_n=3, strawp=True), 'Spritz', '2 dl'),
    (tumbler('longdrink', 'tonic', 86, 40, 36, foam=False, level=0.1, ice_n=4, garnish='lemon', strawp=True), 'Long drink', '3 dl'),
    (copper_mug('mule'), 'Mule', '3 dl'),
    (tumbler('energymix', 'energy', 86, 40, 36, foam=False, level=0.1, ice_n=4, strawp=True), 'Vodka énergie', '3 dl'),
    (can('energycan', ['#0E0F12', '#3C4048', '#24272E', '#0A0B0D'], 84, 26, 'bolt'), 'Boisson énergie', '25 cl'),
    (stemmed('martini', 'clair', 'martini', 0.3, 'olive'), 'Martini', '1 dl'),
    (stemmed('tropical', 'tropical', 'hurricane', 0.2, 'umbrella', ice_n=2, strawp=False), 'Cocktail', '3 dl'),
    (tumbler('mojito', 'mule', 84, 42, 36, foam=False, level=0.12, ice_n=4, garnish='lime', strawp=True, extra=lambda ic, cx, top, base, tw: mint(ic, cx - 6, top + 40, 1.1)), 'Mojito', '3 dl'),
])
section('Softs', [
    (bottle('eaugaz', 'water', '#4A8FD0', None, cap='#2F6FB4', liquid='eau'), 'Eau gazeuse', '50 cl'),
    (bottle('eauplate', 'pet', '#8FC2DE', ['#2F7FC9', '#FFFFFF', '#FFFFFF'], cap='#2F7FC9', liquid='eau'), 'Eau plate', '50 cl'),
    (bottle('mate', 'mate', ['#4A2A06', '#A86E1A', '#7E500E', '#3E2204'], ['#F5D23A', '#2A2A2A', '#2A2A2A'], cap='#1E1E1E', text='MATE'), 'Maté', '50 cl'),
    (tumbler('sirop_r', 'grenadine', 70, 46, 38, foam=False, level=0.14, ice_n=3, garnish=None), 'Sirop', '3 dl'),
    (tumbler('sirop_v', 'menthe', 70, 46, 38, foam=False, level=0.14, ice_n=3), 'Sirop menthe', '3 dl'),
    (tumbler('cola', 'cola', 78, 44, 38, foam=False, level=0.12, ice_n=3, garnish='lemon', strawp=True), 'Cola', '3 dl'),
    (can('sodacan', ['#8A0E14', '#F2454C', '#D62A32', '#7A0C12'], 74, 32, 'wave'), 'Soda', '33 cl'),
    (tumbler('jus', 'orange', 70, 44, 38, foam=False, level=0.12, garnish='orange', bub=False), 'Jus d’orange', '2 dl'),
    (tumbler('thefroid', 'the', 78, 44, 38, foam=False, level=0.12, ice_n=3, garnish='lemon'), 'Thé froid', '3 dl'),
    (bottle('limonade', 'water', '#9FD3B0', ['#FFFFFF', '#2E9A5A', '#2E9A5A'], cap='#E8E8EE', liquid='tonic', h=96), 'Limonade', '33 cl'),
])
section('Boissons chaudes', [
    (hot_cup('espresso', 'cafe', 'espresso'), 'Espresso', ''),
    (hot_cup('cafe', 'cafe', 'cup'), 'Café', ''),
    (hot_cup('the', 'the', 'cup'), 'Thé', ''),
    (hot_cup('choco', 'choco', 'cup'), 'Chocolat chaud', ''),
])
section('Consigne', [
    (reusable_cup('gobelet'), 'Gobelet', 'Consigne'),
    (reusable_cup('gobelet2', '#E8476A'), 'Gobelet', 'Consigne'),
])

if __name__ == '__main__':
    import json, sys
    out = []
    for title, items in SECTIONS:
        out.append({'title': title, 'items': [{'svg': ic.svg(), 'name': n, 'size': s, 'key': ic.k} for ic, n, s in items]})
    json.dump(out, open(sys.argv[1], 'w'), ensure_ascii=False)
    print(sum(len(s['items']) for s in out), 'icons')
