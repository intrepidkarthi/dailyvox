"""Direction A for Google Play: 8 frames at 1242x2208 (9:16), Android captures in a punch-hole device."""
import os, json, sys
from PIL import Image
S = os.path.dirname(os.path.abspath(__file__)); sys.argv = sys.argv[:2]
LOC = sys.argv[1] if len(sys.argv) > 1 else 'en'
import importlib.util
spec = importlib.util.spec_from_file_location('fin', S + '/final.py')
src = open(S + '/final.py').read().split('jobs = []')[0]          # reuse helpers and copy, not the iOS job list
g = {'__file__': S + '/final.py'}; exec(compile(src, 'final.py', 'exec'), g)
C, COPY, wave, line_svg, sky, star4, page, HEAD = g['C'], g['COPY'], g['wave'], g['line_svg'], g['sky'], g['star4'], g['page'], g['HEAD']
INK, GOLD, PAPER, PORTRAIT = g['INK'], g['GOLD'], g['PAPER'], g['PORTRAIT']
CAPDIR = f'{S}/android-cap/{ "en" if LOC=="en" else LOC }/'
W, H, k = 1242, 2208, .82
def droid(img, x, y, w, light=False):
    d0 = CAPDIR if os.path.exists(CAPDIR + img) else f'{S}/android-cap/en/'
    im = Image.open(d0 + img); r = im.size[1] / im.size[0]; pad = 18
    h = (w - 2 * pad) * r + 2 * pad
    ring = '#D8DDE5' if light else '#2A3346'
    return (f'<div style="position:absolute;left:{x}px;top:{y}px;width:{w}px;height:{h:.0f}px;border-radius:{76}px;background:#05070C;padding:{pad}px;box-shadow:0 0 0 3px {ring}">'
            f'<img src="file://{d0}{img}" style="display:block;width:100%;height:100%;border-radius:60px;object-fit:cover"></div>')
def head(i, dark, y=150):
    kick, h, sub = C[i]
    return HEAD(k, kick, h, sub, dark, 80 / k, y / k)
Y = 1330
out = []
out.append(page(W, H, k, INK, head(0, True) + f'<div style="position:absolute;left:-150px;top:1060px;width:1240px">{PORTRAIT.replace("<svg ","<svg style=\"width:100%;height:auto\" ")}</div>' + line_svg(W, H, wave(667, W, Y, 74, 220), 4.5)))
out.append(page(W, H, k, INK, line_svg(W, H, wave(-575, W, Y, 74, 400), 4.5) + head(1, True) + droid('recording.png', 300, 900, 680)))
out.append(page(W, H, k, INK, line_svg(W, H, f'M0 {Y} C 150 {Y} 180 1120 300 1090', 4.5) + head(2, True) + droid('seal.png', 300, 900, 680)))
out.append(page(W, H, k, INK, f'<svg style="position:absolute;inset:0" width="{W}" height="{H}">{sky(7, 200, 0, 640, W, 1600, k)}{star4(1010, 720, 52, GOLD)}</svg>' + head(3, True) + droid('journal.png', 280, 980, 680)))
out.append(page(W, H, k, PAPER, head(4, False) + droid('capsule.png', 280, 860, 680, light=True)))
out.append(page(W, H, k, INK, line_svg(W, H, wave(0, W, 2140, 13, 160, 9.0, calm=True), 3.5) + head(7, True) + droid('permissions.png', 280, 900, 680)))
out.append(page(W, H, k, INK, line_svg(W, H, wave(0, W, 2140, 13, 160, 18.0, calm=True), 3.5) + head(6, True) + droid('year.png', 280, 900, 680)))
langs = ''.join(f'<p style="font:600 76px/1 \'Funnel Display\',sans-serif;letter-spacing:-.03em;color:#ECEFF5;display:flex;gap:32px;align-items:center;padding:26px 0;border-top:2px solid #252E42"><span style="font:500 24px/1 \'Reddit Mono\',monospace;color:{GOLD};letter-spacing:.1em;width:70px">{c}</span>{n}</p>' for c, n in COPY['languages'])
out.append(page(W, H, k, INK, line_svg(W, H, wave(0, W, 2140, 13, 160, 27.0, calm=True), 3.5) + head(9, True) + f'<div style="position:absolute;left:80px;right:80px;top:960px">{langs}</div>'))
slugs = ['say_it_tonight', 'it_writes_itself_down', 'seal_it_for_a_year', 'every_night_a_star', 'it_opens', 'nothing_leaves', 'one_mood_a_day', 'free_no_ads']
d = f'{S}/final/{LOC}/play_1242x2208'; os.makedirs(d, exist_ok=True); jobs = []
for i, h in enumerate(out):
    hp = f'{S}/final/html/play-{LOC}-{i+1:02d}.html'; open(hp, 'w').write(h); jobs.append([hp, f'{d}/{i+1:02d}_{slugs[i]}.png', W, H])
json.dump(jobs, open(S + '/final-jobs.json', 'w')); print(len(jobs), 'play frames')
