#!/usr/bin/env python3
"""Grille App Store set: one parametrised template, rendered per frame with headless Chrome."""
import os, subprocess, sys, html
from PIL import Image

S = '/private/tmp/claude-501/-Users-karthikeyanng-CascadeProjects-voicetotext/bbeffa53-c5f5-40a6-bb38-bd7325733fce/scratchpad/store'
RAW = S + '/ios-raw/'
TPL = S + '/ios-tpl/'
CROPS = TPL + 'crops/'
OUT = S + '/ios-final/'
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

# callout crops (source boxes in the raw 1320x2868 / 2064x2752 captures)
CROP_BOXES = {
    'sealcard': ('iphone69-03-journal-sealed-dark.png', (117, 1647, 1203, 1849)),
    'askchips': ('iphone69-06-ask-cited-light.png', (150, 1155, 990, 1290)),
    'privrow': ('iphone69-08-privacy-check-dark.png', (62, 925, 1258, 1190)),
    'entryhead': ('iphone69-01-today-light.png', (84, 420, 560, 480)),
    'entrytext': ('iphone69-01-today-light.png', (84, 488, 1240, 694)),
    'ipadseal': ('ipad13-03-journal-sealed-dark.png', (70, 1030, 1995, 1180)),
    'ipadentry': ('ipad13-01-today-light.png', (355, 185, 1710, 480)),
}


def make_crops():
    for k, (f, box) in CROP_BOXES.items():
        Image.open(RAW + f).convert('RGB').crop(box).save(CROPS + k + '.png')


def grille_row(frame_idx, width, y, slot_w=60, slot_h=24, color='#000'):
    """One continuous 4+2 row across the whole set: global x = frame_idx*width + local x."""
    u = slot_w / 10.0
    period = 90 * u
    offs = [0, 14, 28, 42, 62, 76]
    gx0 = frame_idx * width
    rects = []
    k = int(gx0 // period) - 1
    while True:
        base = k * period
        if base - gx0 > width:
            break
        for o in offs:
            x = base + o * u - gx0
            if x + slot_w < 0 or x > width:
                continue
            rects.append(f'<rect x="{x:.1f}" y="0" width="{slot_w}" height="{slot_h}" rx="{slot_h/2}"/>')
        k += 1
    return (f'<svg class="row" width="{width}" height="{slot_h}" viewBox="0 0 {width} {slot_h}" '
            f'style="top:{y}px" fill="{color}">{"".join(rects)}</svg>')


def page(f, W, H, idx):
    t = TOK[f['mode']]
    L = f['layout']
    head = f['head']
    for word in f.get('gold', []):
        head = head.replace(word, f'<span class="g">{word}</span>')
    phone = L['phone']
    pw, pt, pb, pr = phone['w'], phone['top'], phone['border'], phone['radius']
    left = phone.get('left', (W - pw) / 2)
    callouts = ''.join(c(t, L) for c in f.get('callouts', []))
    css = f"""
@font-face{{font-family:'Funnel Display';src:url('file://{FONTS}FunnelDisplay-Variable.ttf') format('truetype');font-weight:300 800}}
@font-face{{font-family:'Funnel Sans';src:url('file://{FONTS}FunnelSans-Variable.ttf') format('truetype');font-weight:300 800}}
@font-face{{font-family:'Reddit Mono';src:url('file://{FONTS}RedditMono-Variable.ttf') format('truetype');font-weight:200 900}}
*{{margin:0;padding:0;box-sizing:border-box}}
html,body{{width:{W}px;height:{H}px;overflow:hidden;background:{t['bg']};color:{t['tx']};-webkit-font-smoothing:antialiased}}
.row{{position:absolute;left:0;display:block}}
.copy{{position:absolute;left:{L['margin']}px;top:{L['copy_top']}px;width:{W-2*L['margin']}px}}
h1{{font-family:'Funnel Display';font-weight:600;font-size:{L['h1']}px;line-height:1.0;letter-spacing:-0.03em;color:{t['tx']};font-feature-settings:'tnum' 0}}
h1 .g{{color:{t['goldtx']}}}
p.sub{{font-family:'Funnel Sans';font-weight:400;font-size:{L['sub']}px;line-height:1.3;color:{t['tx2']};margin-top:{L['sub_gap']}px;max-width:{L.get('sub_w', W-2*L['margin'])}px}}
.phone{{position:absolute;left:{left}px;top:{pt}px;width:{pw}px;border:{pb}px solid {t['frame']};border-radius:{pr}px;overflow:hidden;background:{t['frame']};outline:{2 if f['mode']=='night' else 0}px solid {t['ring']}}}
.phone img{{display:block;width:100%;border-radius:{pr-pb}px}}
.co{{position:absolute;display:block}}
.co img{{display:block;width:100%}}
.mono{{font-family:'Reddit Mono';font-variant-numeric:tabular-nums}}
"""
    body = f"""<!doctype html><html><head><meta charset="utf-8"><style>{css}</style></head><body>
{grille_row(idx, W, L['row_top'], color=t['slotoff'] if f.get('row_quiet', True) else t['slot'])}
<div class="copy"><h1>{head}</h1><p class="sub">{html.escape(f['sub'])}</p></div>
<div class="phone"><img src="file://{RAW}{f['screen']}"></div>
{callouts}
</body></html>"""
    return body


# ---------- callout builders ----------
def co_img(name, left, top, width, radius, ring=10, ring_color=None, border=None):
    def build(t, L):
        rc = ring_color or t['bg']
        b = f'outline:{border[0]}px solid {t[border[1]]};outline-offset:0;' if border else ''
        return (f'<div class="co" style="left:{left}px;top:{top}px;width:{width}px;border:{ring}px solid {rc};'
                f'border-radius:{radius+ring}px;background:{rc};{b}"><img src="file://{CROPS}{name}.png" '
                f'style="border-radius:{radius}px"></div>')
    return build


def co_entry(left, top, width, pad, radius, ring=10, scale=1.0):
    """Today's entry: the real header row and transcript text, without the duration chip."""
    def build(t, L):
        d = TOK['day']
        return (f'<div class="co" style="left:{left}px;top:{top}px;width:{width}px;border:{ring}px solid {t["bg"]};'
                f'border-radius:{radius+ring}px;background:{t["bg"]}">'
                f'<div style="background:#FFFFFF;border:3px solid {d["line"]};border-radius:{radius}px;padding:{pad}px {pad}px {pad*0.8}px">'
                f'<img src="file://{CROPS}entryhead.png" style="width:{476*scale}px;margin-left:-6px">'
                f'<img src="file://{CROPS}entrytext.png" style="width:{1156*scale}px;margin-top:{10*scale}px;margin-left:-6px"></div></div>')
    return build


def co_notif(left, top, width, k=1.0):
    """iOS-style notification with the app's real time-capsule strings (TimeCapsule.swift)."""
    def build(t, L):
        return f"""<div class="co" style="left:{left}px;top:{top}px;width:{width}px;border:{12*k}px solid {t['bg']};border-radius:{62*k}px;background:{t['bg']}">
<div style="display:flex;gap:{30*k}px;align-items:flex-start;background:{t['sunk']};border:{3*k}px solid {t['line']};border-radius:{50*k}px;padding:{34*k}px {38*k}px {36*k}px {34*k}px">
<img src="file://{ICON}" style="width:{104*k}px;height:{104*k}px;border-radius:{24*k}px;flex:none">
<div style="flex:1;min-width:0">
<div style="display:flex;justify-content:space-between;align-items:baseline;font-family:'Funnel Sans';font-weight:600;font-size:{40*k}px;color:{t['tx']}">DailyVox<span class="mono" style="font-weight:400;font-size:{32*k}px;color:{t['tx3']}">9:00 AM</span></div>
<div style="font-family:'Funnel Sans';font-weight:600;font-size:{42*k}px;line-height:1.25;color:{t['tx']};margin-top:{6*k}px">A message from you, recorded June 9, 2026</div>
<div style="font-family:'Funnel Sans';font-weight:400;font-size:{42*k}px;line-height:1.25;color:{t['tx2']};margin-top:{4*k}px">It opens today. Tap to read it.</div>
</div></div></div>"""
    return build


# ---------- iPhone 6.9" 1290 x 2796 ----------
PW, PH = 1290, 2796
P_LAYOUT = dict(margin=96, row_top=150, copy_top=232, h1=136, sub=46, sub_gap=34, sub_w=1060,
                phone=dict(w=1040, top=850, border=14, radius=156))


def P(**kw):
    L = dict(P_LAYOUT); L['phone'] = dict(P_LAYOUT['phone'])
    L['phone'].update(kw.pop('phone', {}))
    L.update(kw)
    return L

# phone scale for callout alignment: (1040-28)/1320 = 0.7667 ; screen top = 850+14 = 864
IPHONE = [
    dict(slug='01_say_it_tonight', mode='night', screen='iphone69-03-journal-sealed-dark.png',
         head='Say it tonight.<br>Hear it <span class="g">next year.</span>',
         sub='Seal an entry for a month, six months or a year. It stays hidden until the day it opens.',
         layout=P(), callouts=[co_img('sealcard', 46, 2052, 1198, 50, ring=12)]),
    dict(slug='02_talk_for_42_seconds', mode='day', screen='iphone69-02-recording-dark.png',
         head='42 seconds.<br>Diary done.',
         sub='Tap, talk, stop. Your iPhone writes it down as today’s entry.',
         layout=P(phone=dict(w=960, top=850)),
         callouts=[co_entry(40, 2120, 1210, 44, 44, ring=12, scale=0.95)]),
    dict(slug='03_private_by_construction', mode='night', screen='iphone69-01-today-dark.png',
         head='Private by<br>construction.',
         sub='No account. No server. Works in airplane mode.',
         layout=P()),
    dict(slug='04_answers_from_your_entries', mode='day', screen='iphone69-06-ask-cited-light.png',
         head='Answers from<br>your own entries.',
         sub='Ask your Twin anything. Every answer shows the entries it came from.',
         layout=P(), callouts=[co_img('askchips', 120, 1700, 1120, 30, ring=0, border=(3, 'line'))]),
    dict(slug='05_your_year', mode='night', screen='iphone69-07-your-year-dark.png',
         head='Your year,<br>one mood a day.',
         sub='Each day takes the colour of the mood you chose.',
         layout=P()),
    dict(slug='06_one_morning_it_opens', mode='day', screen='iphone69-05-capsule-open-day-light.png',
         head='One morning,<br><span class="g">it opens.</span>',
         sub='On the day, the sealed entry comes back to you.',
         layout=P(), callouts=[co_notif(52, 960, 1186)]),
    dict(slug='07_privacy_you_can_check', mode='night', screen='iphone69-08-privacy-check-dark.png',
         head='Privacy you<br>can check.',
         sub='Privacy check reads this iPhone and says where everything lives.',
         layout=P(), callouts=[co_img('privrow', 46, 1500, 1198, 60, ring=12, border=(3, 'line'))]),
    dict(slug='08_free_no_ads', mode='day', screen='iphone69-09-twin-sky-dark.png',
         head='Free. No ads.<br>No subscription.',
         sub='In English, Deutsch, Español, Français, Italiano and Português.',
         layout=P()),
]

# ---------- iPad 13" 2064 x 2752 ----------
DW, DH = 2064, 2752
D_LAYOUT = dict(margin=150, row_top=170, copy_top=262, h1=176, sub=58, sub_gap=40, sub_w=1600,
                phone=dict(w=1600, top=900, border=20, radius=80))


def D(**kw):
    L = dict(D_LAYOUT); L['phone'] = dict(D_LAYOUT['phone'])
    L['phone'].update(kw.pop('phone', {}))
    L.update(kw)
    return L

# ipad phone scale (1600-40)/2064 = 0.7558; screen top 920
IPAD = [
    dict(slug='01_say_it_tonight', mode='night', screen='ipad13-03-journal-sealed-dark.png',
         head='Say it tonight.<br>Hear it <span class="g">next year.</span>',
         sub='Seal an entry for a month, six months or a year. It stays hidden until the day it opens.',
         layout=D(), callouts=[co_img('ipadseal', 110, 1640, 1844, 40, ring=14)]),
    dict(slug='02_talk_for_42_seconds', mode='day', screen='ipad13-02-recording-dark.png',
         head='42 seconds.<br>Diary done.',
         sub='Tap, talk, stop. Your iPad writes it down as today’s entry.',
         layout=D(phone=dict(w=1460, top=900)), callouts=[]),
    dict(slug='03_private_by_construction', mode='night', screen='ipad13-01-today-light.png',
         head='Private by<br>construction.',
         sub='No account. No server. Works in airplane mode.',
         layout=D()),
    dict(slug='04_pick_the_day_it_opens', mode='day', screen='ipad13-04-seal-sheet-light.png',
         head='Pick the day<br>it opens.',
         sub='Hidden, not encrypted, and yours to open early from the Journal.',
         layout=D()),
]


def render(frames, W, H, prefix):
    os.makedirs(OUT, exist_ok=True)
    outs = []
    for i, f in enumerate(frames):
        hp = f'{TPL}{prefix}_{f["slug"]}.html'
        open(hp, 'w').write(page(f, W, H, i))
        os.makedirs(f'{OUT}{prefix}', exist_ok=True)
        png = f'{OUT}{prefix}/{f["slug"]}.png'
        subprocess.run([CHROME, '--headless=new', '--disable-gpu', f'--screenshot={png}', f'--window-size={W},{H}',
                        '--hide-scrollbars', '--force-device-scale-factor=1', '--allow-file-access-from-files',
                        '--virtual-time-budget=4000', 'file://' + hp], check=True,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        im = Image.open(png)
        if im.mode != 'RGB':  # App Store rejects alpha
            im.convert('RGB').save(png)
        outs.append(png)
    return outs


def sheet(paths, out, h=900, gap=24, bg=(120, 126, 138)):
    ims = [Image.open(p).convert('RGB') for p in paths]
    ims = [im.resize((round(im.width * h / im.height), h), Image.LANCZOS) for im in ims]
    w = sum(i.width for i in ims) + gap * (len(ims) + 1)
    s = Image.new('RGB', (w, h + 2 * gap), bg)
    x = gap
    for im in ims:
        s.paste(im, (x, gap)); x += im.width + gap
    s.save(out)


if __name__ == '__main__':
    make_crops()
    which = sys.argv[1] if len(sys.argv) > 1 else 'all'
    ph = pa = []
    if which in ('all', 'iphone'):
        ph = render(IPHONE, PW, PH, 'iphone69')
    if which in ('all', 'ipad'):
        pa = render(IPAD, DW, DH, 'ipad13')
    if ph:
        sheet(ph, OUT + 'contact_iphone.png')
        sheet(ph, TPL + 'thumb_iphone.png', h=260, gap=10)
    if pa:
        sheet(pa, OUT + 'contact_ipad.png')
    print('\n'.join(ph + pa))
