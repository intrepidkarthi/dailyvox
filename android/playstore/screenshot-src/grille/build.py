#!/usr/bin/env python3
"""Google Play phone frames (1080x1920) and feature graphic (1024x500),
Grille, day and night (brand chosen 2026-12-11). Third pass.

    python3 build.py OUTDIR

What this pass keeps to (GRILLE.md, store REFERENCE.md):
  - Real screens only. captures/ come from the 1.5 debug build on the Pixel 9
    Pro emulator (-PseedDemo, app locale en-GB, 12-hour clock, SystemUI demo
    mode at 9:41). Every callout is cut from those same pixels and enlarged;
    nothing in a callout is redrawn. The notification in frame 6 is the real
    capsule notification, posted by the app at 9:00 on 11 Dec 2027 with the
    clock moved forward (`adb shell cmd alarm set-time`).
  - One layout: headline and subline at the same place and size on every
    frame; the device large and bleeding off the bottom; one enlarged callout
    aligned to the 48px margins, never over the type.
  - Frames 1-3 share one grille row that crosses their edges (a panorama in
    the store strip); from frame 3 on it settles into a quiet hairline rule.
  - Night and day alternate. Gold only where something is sealed, chosen or
    recording (the capsule frames 1 and 6 and the app's own pixels).
  - Claims: hidden, not encrypted; no iCloud; no ratings, counts or press.
"""
import os
import subprocess
import sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
CAP = os.path.join(HERE, "captures")
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
W, H = 1080, 1920
_APP_FONTS = os.path.normpath(os.path.join(HERE, "..", "..", "..", "app", "src", "main", "res", "font"))
FONT_DIR = _APP_FONTS if os.path.isdir(_APP_FONTS) else os.path.join(HERE, "fonts")
_STORE_ICON = os.path.normpath(os.path.join(HERE, "..", "..", "assets", "icon-512.png"))
ICON = _STORE_ICON if os.path.isfile(_STORE_ICON) else os.path.join(HERE, "icon-512.png")

NIGHT = dict(name="night", bg="#0A0E17", tx="#ECEFF5", tx2="#AEB6C6", tx3="#8A93A6",
             line="#252E42", slot="#ECEFF5", slotoff="#2A3449", bezel="#2A3449",
             edge="#5A6478", goldtx="#E2AE45")
DAY = dict(name="day", bg="#FFFFFF", tx="#0A0E17", tx2="#3F4756", tx3="#5E6676",
           line="#D8DDE5", slot="#0A0E17", slotoff="#D8DDE5", bezel="#0A0E17",
           edge="#0A0E17", goldtx="#8C6411")
GOLD = "#E2AE45"

# Callouts, cut from the captures (capture pixels, 1280x2856).
CROPS = {
    "seal":   ("dark-seal-sheet", (24, 2206, 1256, 2744)),   # 1 year, Pick a date, Seal until 11 Dec 2027
    "entry":  ("light-journal", (58, 1550, 1222, 1956)),     # the written entry: 0:52, 36 words
    "nonet":  ("dark-privacy", (44, 1676, 1236, 2143)),      # Network: No internet permission
    "cited":  ("light-ask", (92, 1095, 1040, 1262)),         # the receipts: the entries the answer used
    "months": ("dark-year", (30, 1905, 1250, 2262)),         # Oct, Nov, Dec
    "notif":  ("shade", (48, 660, 1232, 1013)),              # the real open-day notification
    "typed":  ("dark-type-nocursor", (56, 940, 1224, 1372)), # the typed entry, "typed, not recorded"
}

# Device geometry: big, bleeding off the bottom.
DEV_TOP, DEV_W, BEZEL = 476, 880, 12
DEV_LEFT = (W - DEV_W) // 2
SCREEN_W = DEV_W - 2 * BEZEL
SCALE = SCREEN_W / 1280.0
MARGIN = 48
CALLOUT_W = W - 2 * MARGIN

FRAMES = [
    dict(slug="01", mode=NIGHT, shot="dark-journal",
         head='Say it tonight.<br><span class="g">Open it next year.</span>',
         sub="Seal an entry until a day you pick.",
         callout=("seal", 1392)),
    dict(slug="02", mode=DAY, shot="dark-dial", cut=(250, 640),
         head="Talk 42 seconds.<br>Get a diary entry.",
         sub="Tap, talk, stop. It is written down for you.",
         callout=("entry", 1548)),
    dict(slug="03", mode=NIGHT, shot="dark-privacy",
         head="Transcribed<br>on this phone.",
         sub="No account. No internet permission at all.",
         callout=("nonet", 1503)),
    dict(slug="04", mode=DAY, shot="light-ask",
         head="Ask your diary<br>about you.",
         sub="Answers quote the entries they came from.",
         callout=("cited", 1640)),
    dict(slug="05", mode=NIGHT, shot="dark-year",
         head="Your year<br>in moods.",
         sub="Each day keeps the mood you chose.",
         callout=("months", 940)),
    dict(slug="06", mode=DAY, shot="light-today-2027-scrolled",
         head='One morning,<br><span class="g">it opens.</span>',
         sub="On the day you picked, it comes back.",
         callout=("notif", 444)),
    dict(slug="07", mode=NIGHT, shot="dark-type",
         head="Can’t talk?<br>Type it.",
         sub="Write tonight’s entry. It stays on this phone.",
         callout=("typed", 1042)),
    dict(slug="08", mode=DAY, shot="light-journal",
         head="Free. No ads.<br>No subscription.",
         sub="No account to make. Nothing to unlock.",
         langs=True),
]

# The grille row: one 4+2 unit is 4 slots, a wider gap, 2 slots (the icon's 42).
SLOT_W, SLOT_H, GAP, GROUP_GAP, UNIT_GAP = 36, 14, 14, 36, 50
RULE_Y = 72
PANORAMA = 3          # frames 1..3 carry the row; it ends inside frame 3
ROW_END_X = 2 * W + 560


def unit_xs():
    xs, x = [], 0
    for _ in range(4):
        xs.append(x); x += SLOT_W + GAP
    x += GROUP_GAP - GAP
    for _ in range(2):
        xs.append(x); x += SLOT_W + GAP
    return xs, x - GAP  # slot lefts, unit width


def grille_svg(i, m):
    """Frames 1-3: a run of 4+2 units at one height across the strip, ending in
    frame 3 where a hairline takes over. Frames 4-8: hairline + one unit."""
    xs, uw = unit_xs()
    period = uw + UNIT_GAP
    parts = []
    off = i * W
    if i < PANORAMA:
        k = 0
        while True:
            base = MARGIN + k * period
            if base + uw > ROW_END_X:
                break
            for j, ux in enumerate(xs):
                gx = base + ux - off
                if -SLOT_W < gx < W:
                    parts.append(f'<rect x="{gx}" y="0" width="{SLOT_W}" height="{SLOT_H}" rx="{SLOT_H // 2}" fill="{m["slot"]}"/>')
            # Frame 1 only: the first unit is sealed, one gold bolt down its gap.
            if k == 0 and i == 0:
                bx = base + xs[3] + SLOT_W + (GROUP_GAP - 8) // 2
                parts.append(f'<rect x="{bx}" y="-10" width="8" height="{SLOT_H + 20}" rx="2" fill="{GOLD}"/>')
            k += 1
        last_end = MARGIN + (k - 1) * period + uw
        if i == PANORAMA - 1:
            lx = last_end - off + UNIT_GAP
            parts.append(f'<rect x="{lx}" y="{SLOT_H // 2}" width="{W - lx}" height="1" fill="{m["line"]}"/>')
    else:
        for ux in xs:
            parts.append(f'<rect x="{MARGIN + ux}" y="0" width="{SLOT_W}" height="{SLOT_H}" rx="{SLOT_H // 2}" fill="{m["slot"]}"/>')
        if FRAMES[i]["slug"] == "06":  # the capsule frame keeps its bolt
            bx = MARGIN + xs[3] + SLOT_W + (GROUP_GAP - 8) // 2
            parts.append(f'<rect x="{bx}" y="-10" width="8" height="{SLOT_H + 20}" rx="2" fill="{GOLD}"/>')
        lx = MARGIN + uw + UNIT_GAP
        parts.append(f'<rect x="{lx}" y="{SLOT_H // 2}" width="{W - lx}" height="1" fill="{m["line"]}"/>')
    return (f'<svg class="grille" width="{W}" height="{SLOT_H + 20}" viewBox="0 -10 {W} {SLOT_H + 20}">'
            + "".join(parts) + "</svg>")


FONTS = f"""
@font-face{{font-family:"Funnel Display";src:url("file://{FONT_DIR}/funnel_display_variable.ttf");font-weight:300 800}}
@font-face{{font-family:"Funnel Sans";src:url("file://{FONT_DIR}/funnel_sans_variable.ttf");font-weight:300 800}}
@font-face{{font-family:"Reddit Mono";src:url("file://{FONT_DIR}/reddit_mono_variable.ttf");font-weight:200 900}}
"""


def prepare(work):
    """Screens for the device (with a tightened dial) and the callout crops."""
    os.makedirs(work, exist_ok=True)
    for f in FRAMES:
        src = Image.open(os.path.join(CAP, f["shot"] + ".png")).convert("RGB")
        if "cut" in f:
            # The recording dial leaves an empty band between the status row
            # and the timer; only that empty band is taken out.
            a, b = f["cut"]
            top, rest = src.crop((0, 0, 1280, a)), src.crop((0, b, 1280, src.height))
            out = Image.new("RGB", (1280, top.height + rest.height))
            out.paste(top, (0, 0)); out.paste(rest, (0, top.height))
            src = out
        src.save(os.path.join(work, f"screen-{f['slug']}.png"))
    for name, (shot, box) in CROPS.items():
        Image.open(os.path.join(CAP, shot + ".png")).convert("RGB").crop(box).save(
            os.path.join(work, f"crop-{name}.png"))


def frame_html(i, f, work):
    m = f["mode"]
    callout = ""
    if f.get("callout"):
        name, top = f["callout"]
        callout = (f'<div class="callout" style="top:{top}px">'
                   f'<img src="file://{work}/crop-{name}.png"></div>')
    langs = ""
    if f.get("langs"):
        names = ["English", "Deutsch", "Español", "Français", "Italiano", "Português"]
        langs = ('<div class="langs"><div class="lh">The app speaks six languages</div><div class="lr">'
                 + "".join(f"<span>{n}</span>" for n in names) + "</div></div>")
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>
{FONTS}
*{{margin:0;padding:0;box-sizing:border-box}}
html,body{{width:{W}px;height:{H}px;overflow:hidden;background:{m['bg']}}}
body{{position:relative;color:{m['tx']};font-family:"Funnel Sans",sans-serif;-webkit-font-smoothing:antialiased}}
.grille{{position:absolute;left:0;top:{RULE_Y - 10}px;display:block}}
.copy{{position:absolute;left:{MARGIN + 16}px;right:{MARGIN}px;top:138px}}
h1{{font-family:"Funnel Display",sans-serif;font-weight:650;font-size:104px;line-height:0.98;letter-spacing:-0.035em;white-space:nowrap}}
h1 .g{{color:{m['goldtx']}}}
p{{margin-top:26px;font-size:37px;line-height:1.2;color:{m['tx2']};white-space:nowrap;letter-spacing:-0.005em}}
.dev{{position:absolute;left:{DEV_LEFT}px;top:{DEV_TOP}px;width:{DEV_W}px;height:{H}px;border:{BEZEL}px solid {m['bezel']};border-bottom:0;border-radius:84px 84px 0 0;overflow:hidden;background:{m['bg']}}}
.dev img{{display:block;width:100%}}
.callout{{position:absolute;left:{MARGIN - 12}px;width:{CALLOUT_W + 24}px;padding:12px;background:{m['bg']};border-radius:40px}}
.callout img{{display:block;width:100%;border:3px solid {m['edge']};border-radius:28px}}
.langs{{position:absolute;left:{MARGIN - 12}px;right:{MARGIN - 12}px;top:1470px;padding:12px;background:{m['bg']};border-radius:40px}}
.langs .lh{{font-family:"Reddit Mono",monospace;font-size:26px;color:{m['tx3']};padding:30px 34px 0}}
.langs .lr{{display:flex;flex-wrap:wrap;gap:14px;padding:22px 34px 34px}}
.langs .lr span{{font-family:"Funnel Display";font-weight:600;font-size:40px;letter-spacing:-0.02em;padding:14px 22px;border:2px solid {m['line']};border-radius:12px;background:{('#F1F3F6' if m is DAY else '#131A28')}}}
.langs{{border:3px solid {m['edge']};outline:12px solid {m['bg']};background:{m['bg']};padding:0}}
</style></head><body>
{grille_svg(i, m)}
<div class="copy"><h1>{f['head']}</h1><p>{f['sub']}</p></div>
<div class="dev"><img src="file://{work}/screen-{f['slug']}.png"></div>
{callout}{langs}
</body></html>"""


def feature_mark(sw=34, sh=15, g=12, gg=34, rg=19):
    xs = [0, sw + g, 2 * (sw + g), 3 * (sw + g)]
    x2 = 3 * (sw + g) + sw + gg
    xs += [x2, x2 + sw + g]
    rows = []
    for r in range(7):
        y = r * (sh + rg)
        for x in xs:
            rows.append(f'<rect x="{x}" y="{y}" width="{sw}" height="{sh}" rx="{sh / 2}"/>')
    wbox, hbox = xs[-1] + sw, 6 * (sh + rg) + sh
    bx = 3 * (sw + g) + sw + (gg - 12) / 2
    return (f'<svg class="mark" width="{wbox}" height="{hbox + 36}" viewBox="0 -18 {wbox} {hbox + 36}">'
            f'<g fill="{NIGHT["slotoff"]}">{"".join(rows)}</g>'
            f'<rect x="{bx}" y="-18" width="12" height="{hbox + 36}" rx="3" fill="{GOLD}"/></svg>')


def feature_html(work):
    n = NIGHT
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>
{FONTS}
*{{margin:0;padding:0;box-sizing:border-box}}
html,body{{width:1024px;height:500px;overflow:hidden;background:{n['bg']}}}
body{{position:relative;color:{n['tx']};font-family:"Funnel Sans",sans-serif;-webkit-font-smoothing:antialiased}}
.brand{{position:absolute;left:64px;top:60px;display:flex;align-items:center;gap:16px;font-family:"Funnel Display";font-weight:600;font-size:32px;letter-spacing:-0.02em}}
.brand img{{width:60px;height:60px;border-radius:14px}}
h1{{position:absolute;left:64px;top:170px;font-family:"Funnel Display";font-weight:650;font-size:60px;line-height:1.0;letter-spacing:-0.035em;white-space:nowrap}}
h1 .g{{color:{GOLD}}}
p{{position:absolute;left:64px;top:318px;font-size:24px;line-height:1.35;color:{n['tx2']};white-space:nowrap}}
.mark{{position:absolute;left:650px;top:62px}}
.card{{position:absolute;left:604px;top:316px;width:372px;padding:8px;background:{n['bg']};border-radius:22px}}
.card img{{display:block;width:100%;border:2px solid {n['edge']};border-radius:16px}}
</style></head><body>
<div class="brand"><img src="file://{ICON}">DailyVox</div>
<h1>Say it tonight.<br><span class="g">Open it next year.</span></h1>
<p>A free, private voice diary. No account. No ads.</p>
{feature_mark()}
<div class="card"><img src="file://{work}/crop-sealedcard.png"></div>
</body></html>"""


def render(html_path, png_path, w, h):
    subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--allow-file-access-from-files",
                    "--hide-scrollbars", "--force-device-scale-factor=1",
                    "--virtual-time-budget=4000", f"--window-size={w},{h}",
                    f"--screenshot={png_path}", "file://" + html_path],
                   check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def flatten(p, w, h):
    """Play wants 24-bit PNG, no alpha, at the exact size."""
    im = Image.open(p).convert("RGB")
    assert im.size == (w, h), (p, im.size)
    im.save(p)


def main():
    out = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "out"))
    work = os.path.join(out, "work")
    os.makedirs(os.path.join(out, "html"), exist_ok=True)
    prepare(work)
    Image.open(os.path.join(CAP, "dark-journal.png")).convert("RGB").crop((58, 905, 1222, 1300)).save(
        os.path.join(work, "crop-sealedcard.png"))
    pngs = []
    for i, f in enumerate(FRAMES):
        hp = os.path.join(out, "html", f["slug"] + ".html")
        open(hp, "w").write(frame_html(i, f, work))
        pp = os.path.join(out, f["slug"] + ".png")
        render(hp, pp, W, H)
        flatten(pp, W, H)
        pngs.append(pp)
        print("rendered", pp)
    hp = os.path.join(out, "html", "feature-graphic.html")
    open(hp, "w").write(feature_html(work))
    fp = os.path.join(out, "feature-graphic.png")
    render(hp, fp, 1024, 500)
    flatten(fp, 1024, 500)
    print("rendered", fp)
    # Contact sheet: the strip as the store shows it, plus a thumbnail row
    # at 120px wide to check the headlines still read.
    ims = [Image.open(p) for p in pngs]
    gap = 24
    sheet = Image.new("RGB", (W * 8 + gap * 9, H + 2 * gap + 260 + 500 + gap), (128, 134, 146))
    for k, im in enumerate(ims):
        sheet.paste(im, (gap + k * (W + gap), gap))
    for k, im in enumerate(ims):
        t = im.resize((120, 213), Image.LANCZOS)
        sheet.paste(t, (gap + k * 140, H + 2 * gap))
    sheet.paste(Image.open(fp), (gap + 8 * 140 + gap, H + 2 * gap))
    sheet.save(os.path.join(out, "contact-sheet.png"))
    print("contact sheet", sheet.size)


if __name__ == "__main__":
    main()
