#!/usr/bin/env python3
"""Google Play phone frames (1080x1920) and feature graphic (1024x500),
Grille, day and night (brand chosen 2026-12-11).

    python3 crops.py                 # cut the callouts from captures/
    python3 build.py OUTDIR          # write HTML + render PNGs with Chrome

Rules this set keeps (see GRILLE.md):
  - Real screens only (captures/, from the 1.5 Grille build on the emulator).
    Callouts are crops of those same captures, enlarged. The one drawn element
    is the open-day notification in frame 6, which uses the app's own strings
    (capsule_notification_title / capsule_notification_text) and the date of
    the capsule card in the same capture.
  - Night and day alternate, 1 night ... 8 day. One grille line runs across
    all eight frames at the same height, so the strip reads as one panorama.
  - Gold only for sealed / chosen / recording. No gradients, shadows or glows.
  - Claims: time capsule is hidden, not encrypted; nothing here mentions
    iCloud; no ratings, counts, reviews or press.
"""
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
W, H = 1080, 1920
# In the repo the fonts are the app's own bundled files and the icon is the
# store icon; in a scratch copy they sit beside this file.
_APP_FONTS = os.path.normpath(os.path.join(HERE, "..", "..", "..", "app", "src", "main", "res", "font"))
FONT_DIR = _APP_FONTS if os.path.isdir(_APP_FONTS) else os.path.join(HERE, "fonts")
_STORE_ICON = os.path.normpath(os.path.join(HERE, "..", "..", "assets", "icon-512.png"))
ICON = _STORE_ICON if os.path.isfile(_STORE_ICON) else os.path.join(HERE, "icon-512.png")

NIGHT = dict(bg="#0A0E17", raise_="#131A28", sunk="#192132", tx="#ECEFF5", tx2="#AEB6C6",
             tx3="#8A93A6", line="#252E42", slot="#ECEFF5", slotoff="#2A3449",
             bezel="#2A3449", goldtx="#E2AE45")
DAY = dict(bg="#FFFFFF", raise_="#FFFFFF", sunk="#F1F3F6", tx="#0A0E17", tx2="#3F4756",
           tx3="#5E6676", line="#D8DDE5", slot="#0A0E17", slotoff="#D8DDE5",
           bezel="#0A0E17", goldtx="#8C6411")
GOLD = "#E2AE45"

# Every frame: mode, headline (HTML, <br> where the line breaks), subline,
# the capture, and an optional callout (crop name, top y, side margin).
FRAMES = [
    dict(slug="01_time-capsule", mode=NIGHT, hero=True,
         head='Speak tonight.<br><span class="g">Hear it next year.</span>',
         sub="Seal an entry until a date you pick. Until then it stays hidden in your journal.",
         shot="dark-04-journal-sealed", callout=("sealed", 1556)),
    dict(slug="02_42-seconds", mode=DAY,
         head="42 seconds.<br>One diary entry.",
         sub="Tap, talk, stop. Your phone writes it down and files it in your journal.",
         shot="dark-02-recording", callout=("entry", 1640)),
    dict(slug="03_private", mode=NIGHT,
         head="No account.<br>No server.",
         sub="Your voice is transcribed on this phone. It works in airplane mode.",
         shot="dark-01-today", callout=("recbar", 1772)),
    dict(slug="04_ask-your-twin", mode=DAY,
         head="Ask your Twin<br>about you.",
         sub="It answers only from your own entries, on this phone.",
         shot="light-08-ask", callout=("answer", 1010)),
    dict(slug="05_your-year", mode=NIGHT,
         head="Your year,<br>day by day.",
         sub="Each day takes the mood you chose. Days you skipped stay blank.",
         shot="dark-11-your-year", callout=("year", 1624)),
    dict(slug="06_open-day", mode=DAY,
         head="It comes back<br>on the day.",
         sub="The sealed entry returns to Today, with a notification if you allow one.",
         shot="light-05-capsule-today", notif=True),
    dict(slug="07_privacy-check", mode=NIGHT,
         head="Check it<br>yourself.",
         sub="Privacy check reads the app's permissions live. There is no internet permission.",
         shot="dark-12-privacy-check", callout=("nonet", 1560)),
    dict(slug="08_free", mode=DAY,
         head="Free. No ads.<br>No subscription.",
         sub="No account to make. In English, Deutsch, Español, Français, Italiano and Português.",
         shot="dark-10-twin"),
]

# The continuous grille line: 4+2 units, the comp's proportions x4.
SLOT_W, SLOT_H, GAP, GROUP_GAP = 40, 16, 16, 40
STRIP_Y = 96


def strip_svg(frame_index, mode):
    xs = []
    unit = []
    x = 0
    for i in range(4):
        unit.append(x); x += SLOT_W + GAP
    x += GROUP_GAP - GAP
    for i in range(2):
        unit.append(x); x += SLOT_W + GAP
    period = x - GAP + GROUP_GAP * 2
    start = 72  # the line starts at frame 1's margin and never ends
    off = frame_index * W
    rects = []
    k = 0
    while True:
        base = start + k * period - off
        if base > W:
            break
        for ux in unit:
            gx = base + ux
            if gx + SLOT_W < 0 or gx > W:
                continue
            if frame_index == 0 and base + ux < start:
                continue
            rects.append(f'<rect x="{gx}" y="0" width="{SLOT_W}" height="{SLOT_H}" rx="{SLOT_H//2}"/>')
        k += 1
    return (f'<svg class="strip" width="{W}" height="{SLOT_H}" viewBox="0 0 {W} {SLOT_H}">'
            f'<g fill="{mode["slot"]}">{"".join(rects)}</g></svg>')


FONTS = f"""
@font-face{{font-family:"Funnel Display";src:url("file://{FONT_DIR}/funnel_display_variable.ttf");font-weight:300 800}}
@font-face{{font-family:"Funnel Sans";src:url("file://{FONT_DIR}/funnel_sans_variable.ttf");font-weight:300 800}}
@font-face{{font-family:"Reddit Mono";src:url("file://{FONT_DIR}/reddit_mono_variable.ttf");font-weight:200 900}}
"""


def frame_html(i, f):
    m = f["mode"]
    dev_top = 640
    dev_w = 800
    dev_left = (W - dev_w) // 2
    callout = ""
    if f.get("callout"):
        name, top = f["callout"]
        callout = (f'<div class="callout" style="top:{top}px">'
                   f'<img src="file://{HERE}/crops/{name}.png"></div>')
    notif = ""
    if f.get("notif"):
        notif = f"""<div class="notif" style="top:748px">
  <img class="ic" src="file://{ICON}">
  <div class="nb"><div class="nh"><span>DailyVox</span><span class="mono">now</span></div>
  <div class="nt">A message from you, recorded Dec 10, 2025</div>
  <div class="nx">It's open in your journal now.</div></div></div>"""
    hs = 124 if f.get("hero") else 112
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>
{FONTS}
*{{margin:0;padding:0;box-sizing:border-box}}
html,body{{width:{W}px;height:{H}px;overflow:hidden;background:{m['bg']}}}
body{{position:relative;color:{m['tx']};font-family:"Funnel Sans",sans-serif;-webkit-font-smoothing:antialiased}}
.strip{{position:absolute;left:0;top:{STRIP_Y}px;display:block}}
.copy{{position:absolute;left:72px;right:72px;top:176px}}
h1{{font-family:"Funnel Display",sans-serif;font-weight:600;font-size:{hs}px;line-height:1.0;letter-spacing:-0.032em}}
h1 .g{{color:{m['goldtx']}}}
p{{margin-top:30px;font-size:38px;line-height:1.32;color:{m['tx2']};max-width:900px}}
.dev{{position:absolute;left:{dev_left}px;top:{dev_top}px;width:{dev_w}px;height:{H}px;border:10px solid {m['bezel']};border-bottom:0;border-radius:74px 74px 0 0;overflow:hidden;background:{m['bg']}}}
.dev img{{display:block;width:100%}}
.callout{{position:absolute;left:62px;right:62px;padding:10px;background:{m['bg']};border-radius:40px}}
.callout img{{display:block;width:100%;border:2px solid {m['tx3'] if m is NIGHT else m['tx']};border-radius:30px}}
.notif{{position:absolute;left:62px;right:62px;background:{m['sunk']};border:2px solid {m['line']};border-radius:36px;padding:30px 34px;display:flex;gap:26px;align-items:flex-start;outline:10px solid {m['bg']}}}
.notif .ic{{width:76px;height:76px;border-radius:20px;flex:none}}
.nb{{flex:1;min-width:0}}
.nh{{display:flex;justify-content:space-between;font-size:28px;color:{m['tx2']};font-weight:500}}
.mono{{font-family:"Reddit Mono",monospace;font-variant-numeric:tabular-nums;font-weight:400}}
.nt{{margin-top:8px;font-size:34px;font-weight:600;line-height:1.25;color:{m['tx']}}}
.nx{{margin-top:4px;font-size:32px;line-height:1.3;color:{m['tx2']}}}
</style></head><body>
{strip_svg(i, m)}
<div class="copy"><h1>{f['head']}</h1><p>{f['sub']}</p></div>
<div class="dev"><img src="file://{HERE}/captures/{f['shot']}.png"></div>
{callout}{notif}
</body></html>"""


FEATURE = f"""<!doctype html><html><head><meta charset="utf-8"><style>
{FONTS}
*{{margin:0;padding:0;box-sizing:border-box}}
html,body{{width:1024px;height:500px;overflow:hidden;background:{NIGHT['bg']}}}
body{{position:relative;color:{NIGHT['tx']};font-family:"Funnel Sans",sans-serif;-webkit-font-smoothing:antialiased}}
.brand{{position:absolute;left:72px;top:78px;display:flex;align-items:center;gap:18px;font-family:"Funnel Display";font-weight:600;font-size:34px;letter-spacing:-0.02em}}
.brand img{{width:64px;height:64px;border-radius:15px}}
h1{{position:absolute;left:72px;top:184px;font-family:"Funnel Display";font-weight:600;font-size:50px;line-height:1.04;letter-spacing:-0.03em;white-space:nowrap}}
p{{position:absolute;left:72px;top:318px;width:470px;font-size:23px;line-height:1.38;color:{NIGHT['tx2']}}}
.mark{{position:absolute;left:640px;top:100px}}
</style></head><body>
<div class="brand"><img src="file://{ICON}">DailyVox</div>
<h1>Talk for 42 seconds.<br>It stays on your phone.</h1>
<p>A free, private voice diary. No account, no ads, no subscription.</p>
{{MARK}}
</body></html>"""


def feature_mark():
    # 7 rows x (4+2) = 42 slots, the gap holding the gold bolt: sealed.
    sw, sh, g, gg = 40, 18, 14, 40
    rows = []
    xs = [0, sw + g, 2 * (sw + g), 3 * (sw + g)]
    x2 = 3 * (sw + g) + sw + gg
    xs += [x2, x2 + sw + g]
    for r in range(7):
        y = r * (sh + 22)
        for x in xs:
            rows.append(f'<rect x="{x}" y="{y}" width="{sw}" height="{sh}" rx="9"/>')
    wbox = xs[-1] + sw
    hbox = 6 * (sh + 22) + sh
    bx = 3 * (sw + g) + sw + (gg - 14) // 2
    return (f'<svg class="mark" width="{wbox}" height="{hbox + 40}" viewBox="0 -20 {wbox} {hbox + 40}">'
            f'<g fill="{NIGHT["slotoff"]}">{"".join(rows)}</g>'
            f'<rect x="{bx}" y="-20" width="14" height="{hbox + 40}" rx="3" fill="{GOLD}"/></svg>')


def render(html_path, png_path, w, h):
    subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--allow-file-access-from-files",
                    "--hide-scrollbars", "--force-device-scale-factor=1",
                    "--virtual-time-budget=3000", f"--window-size={w},{h}",
                    f"--screenshot={png_path}", "file://" + html_path],
                   check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def flatten(p):
    """Play wants 24-bit PNG with no alpha channel."""
    from PIL import Image
    Image.open(p).convert("RGB").save(p)


def main():
    out = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "out"))
    os.makedirs(os.path.join(out, "html"), exist_ok=True)
    pngs = []
    for i, f in enumerate(FRAMES):
        hp = os.path.join(out, "html", f["slug"] + ".html")
        open(hp, "w").write(frame_html(i, f))
        pp = os.path.join(out, f["slug"] + ".png")
        render(hp, pp, W, H)
        flatten(pp)
        pngs.append(pp)
        print("rendered", pp)
    hp = os.path.join(out, "html", "feature-graphic.html")
    open(hp, "w").write(FEATURE.replace("{MARK}", feature_mark()))
    render(hp, os.path.join(out, "feature-graphic.png"), 1024, 500)
    flatten(os.path.join(out, "feature-graphic.png"))
    print("rendered feature-graphic")
    # contact sheet: all eight side by side, as the panorama reads in the store
    from PIL import Image
    ims = [Image.open(p).convert("RGB") for p in pngs]
    gap = 24
    sheet = Image.new("RGB", (W * len(ims) + gap * (len(ims) + 1), H + 2 * gap), (128, 134, 146))
    for k, im in enumerate(ims):
        sheet.paste(im, (gap + k * (W + gap), gap))
    sheet.save(os.path.join(out, "contact-sheet.png"))
    print("contact sheet", sheet.size)


if __name__ == "__main__":
    main()
