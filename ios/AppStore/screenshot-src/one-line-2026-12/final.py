"""Direction A, final: one gold line across the set. App Store iPhone 6.9" (1320x2868) x10, iPad 13" (2064x2752) x4.
Copy lives in COPY so a locale is one dict."""
import os, json, math, sys
S = os.path.dirname(os.path.abspath(__file__))
LOC = sys.argv[1] if len(sys.argv) > 1 else 'en'
CAP = 'file://' + S + ('/cap/' if LOC == 'en' else f'/cap-{LOC}/')
PORTRAIT = open(S + '/night-portrait.svg').read().replace('class="portrait night" id="pNight"', 'class="portrait"')
FONTS = '<link href="https://fonts.googleapis.com/css2?family=Funnel+Display:wght@600;700;800&family=Funnel+Sans:wght@400;500&family=Reddit+Mono:wght@500&family=Instrument+Serif:ital@0;1&display=swap" rel="stylesheet">'
INK, GOLD, DEEP, PAPER = '#0A0E17', '#E2AE45', '#8C6411', '#FFFFFF'
COPY = json.load(open(S + f'/copy/{LOC}.json'))

def css(W, H, k):
    return f'''*{{box-sizing:border-box;margin:0}}html,body{{width:{W}px;height:{H}px;overflow:hidden}}body{{position:relative;font-family:"Funnel Sans",sans-serif}}
.k{{font:500 {34*k:.0f}px/1 "Reddit Mono",monospace;letter-spacing:.16em;text-transform:uppercase}}
.h{{font:700 {150*k:.0f}px/.92 "Funnel Display",sans-serif;letter-spacing:-.045em;text-wrap:balance}}
.h em{{font:italic 400 1.07em/.88 "Instrument Serif",serif;letter-spacing:-.01em}}
.s{{font:400 {50*k:.0f}px/1.3 "Funnel Sans",sans-serif;letter-spacing:-.01em}}
.ph{{position:absolute;border-radius:{132*k:.0f}px;background:#05070C;padding:{22*k:.0f}px}}
.ph img{{display:block;width:100%;height:100%;border-radius:{110*k:.0f}px;object-fit:cover}}
.pad{{position:absolute;border-radius:{70*k:.0f}px;background:#05070C;padding:{26*k:.0f}px}}
.pad img{{display:block;width:100%;height:100%;border-radius:{46*k:.0f}px;object-fit:cover}}
.portrait{{fill:none;stroke:{GOLD};stroke-linecap:round;stroke-linejoin:round}}'''

def page(W, H, k, bg, body):
    return f'<!doctype html><html><head><meta charset="utf-8">{FONTS}<style>{css(W,H,k)}body{{background:{bg}}}</style></head><body>{body}</body></html>'

def wave(x0, x1, y, amp, n=260, ph=0, calm=False):
    d = []
    for i in range(n):
        u = i / (n - 1); x = x0 + u * (x1 - x0)
        if calm: v = amp * (math.sin(u * 9 + ph) * .6 + math.sin(u * 23 + ph * 1.3) * .4)
        else: v = amp * math.sin(math.pi * u) ** 1.1 * (.35 + .65 * abs(math.sin(u * 7 + ph))) * math.sin(u * 150 + ph)
        d.append(f'{"L" if i else "M"}{x:.1f} {y+v:.1f}')
    return ''.join(d)

def star4(cx, cy, r, col):
    q = r * .16
    return f'<path d="M{cx} {cy-r}Q{cx+q} {cy-q} {cx+r} {cy}Q{cx+q} {cy+q} {cx} {cy+r}Q{cx-q} {cy+q} {cx-r} {cy}Q{cx-q} {cy-q} {cx} {cy-r}Z" fill="{col}"/>'

def sky(seed, n, x0, y0, w, h, k):
    s = seed; o = []
    def r():
        nonlocal s; s = (s * 1664525 + 1013904223) & 0xFFFFFFFF; return s / 4294967296
    for i in range(n):
        x, y, b = x0 + r() * w, y0 + r() * h, r() ** 4
        o.append(star4(round(x), round(y), round((6 + b * 22) * k), '#ECEFF5') if b > .1 else f'<circle cx="{x:.0f}" cy="{y:.0f}" r="{(1.2+b*4)*k:.1f}" fill="#ECEFF5" opacity="{.35+b*.6:.2f}"/>')
    return ''.join(o)

def HEAD(k, kick, h, sub, dark, x=96, y=190, w=None):
    fg, acc, sc = ('#ECEFF5', GOLD, '#AEB6C6') if dark else (INK, DEEP, '#3F4756')
    h = h.replace('<em>', f'<em style="color:{acc}">')
    return (f'<div style="position:absolute;left:{x*k:.0f}px;top:{y*k:.0f}px;{f"max-width:{w}px" if w else ""}"><p class="k" style="color:{acc}">{kick}</p>'
            f'<h1 class="h" style="color:{fg};margin-top:{44*k:.0f}px">{h}</h1>'
            + (f'<p class="s" style="color:{sc};margin-top:{34*k:.0f}px;max-width:20ch">{sub}</p>' if sub else '') + '</div>')

def phone(k, x, y, w, img, light=False):
    h = (w - 44 * k) * 2868 / 1320 + 44 * k
    ring = '#D8DDE5' if light else '#2A3346'
    return f'<div class="ph" style="left:{x:.0f}px;top:{y:.0f}px;width:{w:.0f}px;height:{h:.0f}px;box-shadow:0 0 0 {3*k:.0f}px {ring}"><img src="{CAP}{img}"></div>'

def line_svg(W, H, path, w=5):
    return f'<svg style="position:absolute;inset:0" width="{W}" height="{H}"><path d="{path}" fill="none" stroke="{GOLD}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/></svg>'

C = COPY['frames']

head = HEAD

def iphone():
    W, H, k = 1320, 2868, 1.0
    Y = 1612; out = []
    # 1 the drawn face speaks; the voice leaves the phone and crosses into frame 2
    out.append(page(W, H, k, INK, head(k, *C[0], True) +
        f'<div style="position:absolute;left:-180px;top:1280px;width:1500px">{PORTRAIT.replace("<svg ","<svg style=\"width:100%;height:auto\" ")}</div>' +
        line_svg(W, H, wave(806, W, Y, 90, 240))))
    # 2 recording: the voice arrives from frame 1 and runs on behind the phone into frame 3
    out.append(page(W, H, k, INK, line_svg(W, H, wave(-514, W, Y, 90, 420, 0).replace('M', 'M', 1)) + head(k, *C[1], True) + phone(k, 300, 1000, 900, 'p-recording.png')))
    # 3 the seal sheet: the line arrives and ends at the letter on screen
    ph = phone(k, 300, 1000, 900, 'p-seal.png')
    lx = 300 + 22 + (900 - 44) * .5; ly = 1000 + 22 + (900 - 44) * 2868 / 1320 * .118
    out.append(page(W, H, k, INK, line_svg(W, H, f'M0 {Y} C 180 {Y} 200 {ly+60} 300 {ly+20}') + head(k, *C[2], True) + ph))
    # 4 the sky; the sealed letter waits in the Journal
    out.append(page(W, H, k, INK, f'<svg style="position:absolute;inset:0" width="{W}" height="{H}">{sky(7, 240, 0, 820, W, 2000, k)}{star4(1080, 920, 64, GOLD)}</svg>' + head(k, *C[3], True) + phone(k, 210, 1240, 900, 'p-journal.png')))
    # 5 morning: it opens
    out.append(page(W, H, k, PAPER, head(k, *C[4], False) + phone(k, 210, 1000, 900, 'p-capsule.png', light=True)))
    # 6-10 the features; a calm gold line runs along the foot of every frame, continuous across them
    feats = [(5, 'p-ask.png', PAPER, False), (6, 'p-year.png', INK, True), (7, 'p-privacy.png', INK, True), (8, 'p-typing.png', INK, True)]
    for j, (ci, img, bg, dark) in enumerate(feats):
        foot = line_svg(W, H, wave(0, W, 2790, 16, 160, j * 9.0, calm=True), 4)
        out.append(page(W, H, k, bg, foot + head(k, *C[ci], dark) + phone(k, 210, 1040, 900, img, light=not dark)))
    langs = ''.join(f'<p style="font:600 96px/1 \'Funnel Display\',sans-serif;letter-spacing:-.03em;color:#ECEFF5;display:flex;gap:40px;align-items:center;padding:34px 0;border-top:2px solid #252E42"><span style="font:500 30px/1 \'Reddit Mono\',monospace;color:{GOLD};letter-spacing:.1em;width:90px">{c}</span>{n}</p>' for c, n in COPY['languages'])
    out.append(page(W, H, k, INK, line_svg(W, H, wave(0, W, 2790, 16, 160, 4 * 9.0, calm=True), 4) + head(k, *C[9], True) + f'<div style="position:absolute;left:96px;right:96px;top:1180px">{langs}</div>'))
    return out

def ipad():
    W, H = 2064, 2752; k = 1.25; out = []
    import re
    def ip(i):
        kick, h, sub = C[i]
        kick = re.sub(r'^\d+ · ', '', kick)
        h = h.replace('<br><em>', ' <em>').replace('<br>', ' ')
        return kick, h, sub
    def head(k, kick, h, sub, dark, x=96, y=190, w=1700):
        return HEAD(k, kick, h, sub, dark, x, y, w)
    def pad(img, x, y, w, light=False):
        h = (w - 52) * 2752 / 2064 + 52
        return f'<div class="pad" style="left:{x}px;top:{y}px;width:{w}px;height:{h:.0f}px;box-shadow:0 0 0 4px {"#D8DDE5" if light else "#2A3346"}"><img src="{CAP}{img}"></div>'
    out.append(page(W, H, k, INK, line_svg(W, H, wave(0, W, 1190, 90, 320), 6) + head(k, *ip(0), True) + pad('i-recording.png', 232, 1330, 1600)))
    out.append(page(W, H, k, INK, head(k, *ip(2), True) + pad('i-seal.png', 232, 1120, 1600)))
    out.append(page(W, H, k, INK, f'<svg style="position:absolute;inset:0" width="{W}" height="{H}">{sky(9, 260, 0, 760, W, 1900, k)}{star4(1700, 880, 80, GOLD)}</svg>' + head(k, *ip(3), True) + pad('i-journal.png', 232, 1160, 1600)))
    out.append(page(W, H, k, PAPER, head(k, *ip(4), False) + pad('i-capsule.png', 232, 1120, 1600, light=True)))
    return out

jobs = []
for name, frames, (W, H) in [('iPhone_6.9_1320x2868', iphone(), (1320, 2868)), ('iPad_13_2064x2752', ipad(), (2064, 2752))]:
    d = f'{S}/final/{LOC}/{name}'; os.makedirs(d, exist_ok=True); os.makedirs(f'{S}/final/html', exist_ok=True)
    for i, h in enumerate(frames):
        hp = f'{S}/final/html/{LOC}-{name}-{i+1:02d}.html'; open(hp, 'w').write(h)
        jobs.append([hp, f'{d}/{i+1:02d}_{COPY["slugs"][i if name.startswith("iPhone") else [0,2,3,4][i]]}.png', W, H])
json.dump(jobs, open(S + '/final-jobs.json', 'w')); print(len(jobs), 'frames')
