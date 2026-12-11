#!/usr/bin/env python3
"""Grille App Store set, pass 3. One template, rendered per frame with headless Chrome.

Captures: ../ios-raw2 (en-GB formats, 12-hour clock, status bar 9:41, dark screens in dark mode).
Story (iPhone): 1 capsule hero, 2 42 seconds -> entry, 3 on this iPhone, 4 Twin quotes you,
5 your year, 6 the morning it opens, 7 type it, 8 free / no ads / six languages (type-led).
"""
import os, subprocess, sys, html
from PIL import Image

S = '/private/tmp/claude-501/-Users-karthikeyanng-CascadeProjects-voicetotext/bbeffa53-c5f5-40a6-bb38-bd7325733fce/scratchpad/store'
RAW = S + '/ios-raw2/'
TPL = S + '/ios-tpl2/'
CROPS = TPL + 'crops/'
OUT = S + '/ios-final3/'
FONTS = '/Users/karthikeyanng/CascadeProjects/voicetotext-ios116/ios/solyn/Fonts/'
ICON = '/Users/karthikeyanng/CascadeProjects/voicetotext-ios116/ios/solyn/Assets.xcassets/AppIcon.appiconset/icon-ios-1024x1024.png'
CHROME = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'

TOK = {
    'day': dict(bg='#FFFFFF', raise_='#FFFFFF', sunk='#F1F3F6', tx='#0A0E17', tx2='#3F4756', tx3='#5E6676',
                line='#D8DDE5', slot='#0A0E17', slotoff='#D8DDE5', frame='#0A0E17', ring='#0A0E17',
                gold='#E2AE45', goldtx='#8C6411'),
    'night': dict(bg='#0A0E17', raise_='#131A28', sunk='#192132', tx='#ECEFF5', tx2='#AEB6C6', tx3='#8A93A6',
                  line='#252E42', slot='#ECEFF5', slotoff='#2A3449', frame='#000000', ring='#2A3449',
                  gold='#E2AE45', goldtx='#E2AE45'),
}

CROP_BOXES = {
    'sealcard': ('iphone69-01-journal-sealed-dark.png', (112, 556, 1208, 830)),
    'entry': ('iphone69-00-today-light.png', (44, 362, 1278, 796)),
    'privrow': ('iphone69-03-privacy-check-dark.png', (62, 926, 1258, 1190)),
    'askquote': ('iphone69-04-ask-cited-light.png', (180, 712, 1090, 958)),
    'legend': ('iphone69-05-your-year-dark.png', (30, 1972, 1290, 2118)),
    'typed': ('iphone69-07-typing-dark.png', (44, 482, 1280, 772)),
    'ipadseal': ('ipad13-01-journal-sealed-dark.png', (76, 306, 1994, 452)),
    'ipadentry': ('ipad13-00-today-light.png', (358, 178, 1704, 470)),
    'ipadsheet': ('ipad13-04-seal-sheet-light.png', (478, 990, 1582, 1690)),
    'ipadlegend': ('ipad13-05-your-year-dark.png', (470, 1895, 1600, 2010)),
}


def make_crops():
    os.makedirs(CROPS, exist_ok=True)
    for k, (f, box) in CROP_BOXES.items():
        Image.open(RAW + f).convert('RGB').crop(box).save(CROPS + k + '.png')


# ---------- the grille row ----------
OFFS = [0, 14, 28, 42, 62, 76]   # one 4+2 row, in units of slot_w/10; period 90 units


def pano_phase(width, n, slot_w):
    """Phase (px) so that a slot straddles every frame boundary between frames 0..n-1."""
    u = slot_w / 10.0
    period = 90 * u
    best, best_score = 0, -1
    for ph in range(int(period)):
        score = 1e9
        for b in range(1, n):
            x = (b * width - ph) % period
            # distance of the boundary from the nearest slot edge, if it is inside a slot
            inside = [min(x - o * u, o * u + slot_w - x) for o in OFFS if o * u <= x <= o * u + slot_w]
            score = min(score, max(inside) if inside else -1)
        if score > best_score:
            best, best_score = ph, score
    return best


def grille_row(frame_idx, width, y, slot_w, slot_h, color, phase):
    u = slot_w / 10.0
    period = 90 * u
    gx0 = frame_idx * width
    rects = []
    k = int((gx0 - phase) // period) - 1
    while True:
        base = phase + k * period
        if base - gx0 > width:
            break
        for o in OFFS:
            x = base + o * u - gx0
            if x + slot_w < 0 or x > width:
                continue
            rects.append(f'<rect x="{x:.1f}" y="0" width="{slot_w}" height="{slot_h}" rx="{slot_h/2}"/>')
        k += 1
    return (f'<svg class="row" width="{width}" height="{slot_h}" viewBox="0 0 {width} {slot_h}" '
            f'style="top:{y}px" fill="{color}">{"".join(rects)}</svg>')


def page(f, W, H, idx, L, phase):
    t = TOK[f['mode']]
    head = f['head']
    pano = idx < 3
    row = grille_row(idx, W, L['row_top'] - (L['pano_h'] - L['rule_h']) / 2 if pano else L['row_top'],
                     L['pano_w'] if pano else L['rule_w'], L['pano_h'] if pano else L['rule_h'],
                     t['slot'] if pano else t['slotoff'], phase if pano else 0)
    phone = L['phone']
    pw, pt, pb, pr = phone['w'], phone['top'], phone['border'], phone['radius']
    left = (W - pw) / 2
    callouts = ''.join(c(t, L) for c in f.get('callouts', []))
    device = (f'<div class="phone" style="left:{left}px;top:{pt}px;width:{pw}px"><img src="file://{RAW}{f["screen"]}"></div>'
              if f.get('screen') else '')
    extra = f['extra'](t, L, W) if f.get('extra') else ''
    css = f"""
@font-face{{font-family:'Funnel Display';src:url('file://{FONTS}FunnelDisplay-Variable.ttf') format('truetype');font-weight:300 800}}
@font-face{{font-family:'Funnel Sans';src:url('file://{FONTS}FunnelSans-Variable.ttf') format('truetype');font-weight:300 800}}
@font-face{{font-family:'Reddit Mono';src:url('file://{FONTS}RedditMono-Variable.ttf') format('truetype');font-weight:200 900}}
*{{margin:0;padding:0;box-sizing:border-box}}
html,body{{width:{W}px;height:{H}px;overflow:hidden;background:{t['bg']};color:{t['tx']};-webkit-font-smoothing:antialiased}}
.stage{{position:relative;width:{W}px;height:{H}px;overflow:hidden;background:{t['bg']}}}
.row{{position:absolute;left:0;display:block}}
.copy{{position:absolute;left:{L['margin']}px;top:{L['copy_top']}px;width:{W-2*L['margin']}px}}
h1{{font-family:'Funnel Display';font-weight:650;font-size:{L['h1']}px;line-height:1.0;letter-spacing:-0.03em;color:{t['tx']}}}
h1 .g{{color:{t['goldtx']}}}
p.sub{{font-family:'Funnel Sans';font-weight:400;font-size:{L['sub']}px;line-height:1.3;color:{t['tx2']};margin-top:{L['sub_gap']}px;max-width:{L['sub_w']}px}}
.phone{{position:absolute;border:{pb}px solid {t['frame']};border-radius:{pr}px;overflow:hidden;background:{t['frame']};box-shadow:0 0 0 {3 if f['mode']=='night' else 0}px {t['ring']}}}
.phone img{{display:block;width:100%;border-radius:{pr-pb}px}}
.co{{position:absolute;display:block}}
.co img{{display:block;width:100%}}
.mono{{font-family:'Reddit Mono';font-variant-numeric:tabular-nums}}
"""
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>{css}</style></head><body><div class="stage">
{row}
<div class="copy"><h1>{head}</h1><p class="sub">{html.escape(f['sub'])}</p></div>
{device}{extra}{callouts}
</div></body></html>"""


# ---------- callouts (real UI pixels, enlarged) ----------
def co_img(name, left, top, width, radius, ring=12, line=True, pad=0, card=None):
    """A crop lifted out of the screen: a ring of the ground colour cuts it away from the device,
    a 3px line draws its edge. `card` puts the crop on a surface with padding (for bare text crops)."""
    def build(t, L):
        edge = f'border:3px solid {t["line"]};' if line else ''
        inner = (f'<div style="background:{card};{edge}border-radius:{radius}px;padding:{pad}px;overflow:hidden">'
                 f'<img src="file://{CROPS}{name}.png" style="border-radius:{max(radius-pad,0)}px"></div>') if card else \
                (f'<div style="{edge}border-radius:{radius}px;overflow:hidden"><img src="file://{CROPS}{name}.png"></div>')
        return (f'<div class="co" style="left:{left}px;top:{top}px;width:{width}px;padding:{ring}px;'
                f'border-radius:{radius+ring}px;background:{t["bg"]}">{inner}</div>')
    return build


def co_notif(left, top, width, k=1.0):
    """The open-day notification, set in the app's own strings (TimeCapsule.swift: fires 9:00 on the
    opening day; title 'A message from you, recorded <date>', body 'It opens today. Tap to read it.').
    Date written the way the en-GB captures write it."""
    def build(t, L):
        return f"""<div class="co" style="left:{left}px;top:{top}px;width:{width}px;padding:{12*k}px;border-radius:{62*k}px;background:{t['bg']}">
<div style="display:flex;gap:{30*k}px;align-items:flex-start;background:{t['sunk']};border:{3*k}px solid {t['line']};border-radius:{50*k}px;padding:{34*k}px {38*k}px {36*k}px {34*k}px">
<img src="file://{ICON}" style="width:{104*k}px;height:{104*k}px;border-radius:{24*k}px;flex:none">
<div style="flex:1;min-width:0">
<div style="display:flex;justify-content:space-between;align-items:baseline;font-family:'Funnel Sans';font-weight:600;font-size:{40*k}px;color:{t['tx']}">DailyVox<span class="mono" style="font-weight:400;font-size:{32*k}px;color:{t['tx3']}">9:00 am</span></div>
<div style="font-family:'Funnel Sans';font-weight:600;font-size:{42*k}px;line-height:1.25;color:{t['tx']};margin-top:{6*k}px">A message from you, recorded 11 December 2026</div>
<div style="font-family:'Funnel Sans';font-weight:400;font-size:{42*k}px;line-height:1.25;color:{t['tx2']};margin-top:{4*k}px">It opens today. Tap to read it.</div>
</div></div></div>"""
    return build


def langs_block(top):
    """Frame 8: the six languages the app ships in, set as type. Each row starts with a 4+2 grille mark."""
    names = ['English', 'Deutsch', 'Español', 'Français', 'Italiano', 'Português']

    def build(t, L, W):
        m = L['margin']
        rows = []
        for i, n in enumerate(names):
            mark = ''.join(f'<rect x="{x}" y="0" width="22" height="12" rx="6"/>' for x in (0, 28, 56, 84, 126, 154))
            rows.append(
                f'<div style="display:flex;align-items:center;gap:44px;height:256px;border-top:3px solid {t["line"]}">'
                f'<svg width="176" height="12" viewBox="0 0 176 12" fill="{t["slot"]}" style="flex:none">{mark}</svg>'
                f'<span style="font-family:\'Funnel Display\';font-weight:600;font-size:128px;letter-spacing:-0.03em;color:{t["tx"]}">{n}</span></div>')
        rows.append(f'<div style="border-top:3px solid {t["line"]}"></div>')
        icon = (f'<div style="position:absolute;left:{m}px;right:{m}px;bottom:150px;display:flex;align-items:center;gap:40px">'
                f'<img src="file://{ICON}" style="width:176px;height:176px;border-radius:40px">'
                f'<div><div style="font-family:\'Funnel Display\';font-weight:650;font-size:72px;letter-spacing:-0.02em;color:{t["tx"]}">DailyVox</div>'
                f'<div style="font-family:\'Funnel Sans\';font-size:44px;color:{t["tx2"]};margin-top:4px">Private voice journal</div></div></div>')
        return f'<div style="position:absolute;left:{m}px;right:{m}px;top:{top}px">{"".join(rows)}</div>{icon}'
    return build


# ---------- iPhone 6.9" native 1320 x 2868 (laid out at 1290 wide, zoomed 1320/1290) ----------
PW, PH = 1290, 2803
PZ = 1320 / 1290
P_L = dict(margin=96, row_top=150, copy_top=236, h1=136, sub=46, sub_gap=34, sub_w=1080,
           pano_w=80, pano_h=30, rule_w=56, rule_h=20,
           phone=dict(w=1040, top=790, border=14, radius=156))
# screen scale (1040-28)/1320 = 0.7667; screen top 804; screen left 139

IPHONE = [
    dict(slug='01_say_it_tonight', mode='night', screen='iphone69-01-journal-sealed-dark.png',
         head='Say it tonight.<br>Hear it <span class="g">next year.</span>',
         sub='Seal an entry. It stays hidden until it opens.',
         callouts=[co_img('sealcard', 40, 1112, 1210, 46)]),
    dict(slug='02_talk_for_42_seconds', mode='day', screen='iphone69-02-recording-dark.png',
         head='42 seconds.<br>Diary done.',
         sub='Tap, talk, stop. It is written down for you.',
         callouts=[co_img('entry', 40, 2060, 1210, 46, line=False)]),
    dict(slug='03_transcribed_on_this_iphone', mode='night', screen='iphone69-03-privacy-check-dark.png',
         head='Transcribed on<br>this iPhone.',
         sub='No account. See where every entry lives.',
         callouts=[co_img('privrow', 40, 1436, 1210, 46)]),
    dict(slug='04_answers_from_your_entries', mode='day', screen='iphone69-04-ask-cited-light.png',
         head='Answers from<br>your own entries.',
         sub='Ask your Twin. It answers with what you said.',
         callouts=[co_img('askquote', 40, 1590, 1210, 46, card='#F1F3F6', pad=40, line=True)]),
    dict(slug='05_your_year', mode='night', screen='iphone69-05-your-year-dark.png',
         head='Your year,<br>one mood a day.',
         sub='Each day takes the colour of the mood you chose.',
         callouts=[co_img('legend', 40, 2250, 1210, 40)]),
    dict(slug='06_one_morning_it_opens', mode='day', screen='iphone69-06-capsule-open-day-light.png',
         head='One morning,<br><span class="g">it opens.</span>',
         sub='A year on, the sealed entry comes back to you.',
         callouts=[co_notif(40, 900, 1210)]),
    dict(slug='07_cant_talk_type_it', mode='night', screen='iphone69-07-typing-dark.png',
         head='Can’t talk?<br>Type it.',
         sub='Typed, not recorded. It counts the same.',
         callouts=[co_img('typed', 40, 1150, 1210, 46, line=False)]),
    dict(slug='08_free_no_ads', mode='day', screen=None,
         head='Free. No ads.<br>No subscription.',
         sub='No account to make. In six languages.',
         extra=langs_block(800)),
]

# ---------- iPad 13" 2064 x 2752 ----------
DW, DH = 2064, 2752
D_L = dict(margin=150, row_top=170, copy_top=262, h1=176, sub=58, sub_gap=40, sub_w=1700,
           pano_w=110, pano_h=40, rule_w=76, rule_h=26,
           phone=dict(w=1600, top=900, border=20, radius=80))
# screen scale (1600-40)/2064 = 0.7558; screen top 920; screen left 252

IPAD = [
    dict(slug='01_say_it_tonight', mode='night', screen='ipad13-01-journal-sealed-dark.png',
         head='Say it tonight.<br>Hear it <span class="g">next year.</span>',
         sub='Seal an entry for a month, six months or a year.',
         callouts=[co_img('ipadseal', 96, 1080, 1872, 40, ring=14)]),
    dict(slug='02_talk_for_42_seconds', mode='day', screen='ipad13-02-recording-dark.png',
         head='42 seconds.<br>Diary done.',
         sub='Tap, talk, stop. Transcribed on this iPad.',
         callouts=[co_img('ipadentry', 96, 2080, 1872, 40, ring=14, line=False)]),
    dict(slug='03_your_year', mode='night', screen='ipad13-05-your-year-dark.png',
         head='Your year,<br>one mood a day.',
         sub='Each day takes the colour of the mood you chose.',
         callouts=[co_img('ipadlegend', 96, 2330, 1872, 36, ring=14)]),
    dict(slug='04_pick_the_day_it_opens', mode='day', screen='ipad13-04-seal-sheet-light.png',
         head='Pick the day<br>it <span class="g">opens.</span>',
         sub='Hidden, not encrypted. You can open it early.',
         callouts=[co_img('ipadsheet', 332, 1560, 1400, 44, ring=14)]),
]


def render(frames, W, H, L, prefix, zoom=1.0):
    os.makedirs(OUT + prefix, exist_ok=True)
    phase = pano_phase(W, 3, L['pano_w'])
    outs = []
    for i, f in enumerate(frames):
        hp = f'{TPL}{prefix}_{f["slug"]}.html'
        open(hp, 'w').write(page(f, W, H, i, L, phase))
        png = f'{OUT}{prefix}/{f["slug"]}.png'
        subprocess.run([CHROME, '--headless=new', '--disable-gpu', f'--screenshot={png}', f'--window-size={W},{H}',
                        '--hide-scrollbars', f'--force-device-scale-factor={zoom}', '--allow-file-access-from-files',
                        '--virtual-time-budget=4000', 'file://' + hp], check=True,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        im = Image.open(png)
        want = (round(W * zoom), round(H * zoom))
        if im.size != want:
            im = im.convert('RGB').crop((0, 0) + want) if im.width >= want[0] and im.height >= want[1] else im.resize(want, Image.LANCZOS)
        im.convert('RGB').save(png)   # App Store rejects alpha
        outs.append(png)
    return outs


def sheet(paths, out, h=900, gap=24, bg=(120, 126, 138), seam=False):
    ims = [Image.open(p).convert('RGB') for p in paths]
    ims = [im.resize((round(im.width * h / im.height), h), Image.LANCZOS) for im in ims]
    g = 0 if seam else gap
    w = sum(i.width for i in ims) + g * (len(ims) - 1) + 2 * gap
    s = Image.new('RGB', (w, h + 2 * gap), bg)
    x = gap
    for im in ims:
        s.paste(im, (x, gap)); x += im.width + g
    s.save(out)


if __name__ == '__main__':
    make_crops()
    ph = render(IPHONE, PW, PH, P_L, 'iphone69', PZ)
    pa = render(IPAD, DW, DH, D_L, 'ipad13')
    sheet(ph, OUT + 'contact_iphone.png')
    sheet(ph, OUT + 'strip_iphone_seamless.png', h=700, seam=True)
    sheet(ph, OUT + 'thumb_iphone_120.png', h=261, gap=12)   # ~120 px wide per frame, as in search results
    sheet(pa, OUT + 'contact_ipad.png', h=900)
    a, b = Image.open(OUT + 'contact_iphone.png'), Image.open(OUT + 'contact_ipad.png')
    c = Image.new('RGB', (max(a.width, b.width), a.height + b.height), (120, 126, 138))
    c.paste(a, (0, 0)); c.paste(b, (0, a.height)); c.save(OUT + 'contact_sheet.png')
    print('\n'.join(ph + pa))
