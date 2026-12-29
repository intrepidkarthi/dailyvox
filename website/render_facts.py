#!/usr/bin/env python3
"""Render the shared product facts from website/public/facts.json into the site.

    python3 website/render_facts.py

facts.json is the one place the shared facts live: platforms, versions, price,
privacy, category, first release date, store URLs. This writes them into:

  - every SoftwareApplication JSON-LD node on the key pages (one identical
    node, @id https://getdailyvox.com/#app)
  - a standalone Organization node (@id https://getdailyvox.com/#organization)
    on the home page and /technology
  - the "Current facts" block in llms.txt and on /facts, between
    <!-- facts:begin --> and <!-- facts:end -->

Re-running it is safe: generated blocks are found by their markers and
replaced. Edit facts.json, run this, commit both. set_version.py updates the
versions in facts.json and calls this.
"""
import html
import json
import pathlib
import re

PUBLIC = pathlib.Path(__file__).resolve().parent / "public"
SITE = "https://getdailyvox.com"
APP_ID = f"{SITE}/#app"
ORG_ID = f"{SITE}/#organization"

# Pages whose SoftwareApplication node is replaced by the shared one.
APP_PAGES = ["index.html", "about.html", "technology.html", "ai-journaling-app.html",
             "personal-digital-twin.html", "demo.html", "for-students.html"]
ORG_PAGES = ["index.html", "technology.html"]

LD = re.compile(r'<script type="application/ld\+json"( data-facts="(?:app|organization)")?>(.*?)</script>', re.S)


def load() -> dict:
    return json.loads((PUBLIC / "facts.json").read_text())


def org_ref(f: dict) -> dict:
    return {"@type": "Organization", "@id": ORG_ID, "name": f["organization"]["name"], "url": f["organization"]["url"]}


def organization(f: dict) -> dict:
    o = f["organization"]
    return {
        "@context": "https://schema.org",
        "@type": "Organization",
        "@id": ORG_ID,
        "name": o["name"],
        "url": o["url"],
        "logo": o["logo"],
        "email": o["email"],
        "foundingDate": o["founding_date"],
        "founder": {"@type": "Person", "name": o["founder"], "url": o["founder_url"]},
        "location": o["location"],
        "sameAs": o["same_as"],
    }


def app(f: dict, context: bool = True) -> dict:
    ios, android = f["platforms"]["ios"], f["platforms"]["android"]
    node = {
        "@context": "https://schema.org",
        "@type": "SoftwareApplication",
        "@id": APP_ID,
        "name": f["name"],
        "alternateName": f["store_name"],
        "description": f["description"],
        "url": f["url"],
        "applicationCategory": f["category"]["schema"],
        "applicationSubCategory": f["category"]["sub"],
        "operatingSystem": f"{ios['min_os']} (iPhone and iPad), {android['min_os']}",
        "softwareVersion": ios["version"],
        "releaseNotes": f"{SITE}/changelog",
        "datePublished": f["first_release"],
        "dateModified": f["checked"],
        "downloadUrl": [ios["store_url"], android["store_url"]],
        "image": f"{SITE}/app-icon.png",
        "screenshot": f"{SITE}/og-image.png?v=1211",
        "isAccessibleForFree": True,
        "offers": {"@type": "Offer", "price": f["price"]["amount"], "priceCurrency": f["price"]["currency"],
                   "availability": "https://schema.org/InStock"},
        "author": org_ref(f),
        "publisher": org_ref(f),
        "featureList": f["features"],
    }
    if not context:
        del node["@context"]
    return node


def dump(node: dict) -> str:
    body = json.dumps(node, indent=2, ensure_ascii=False)
    return "\n" + "\n".join("  " + line for line in body.splitlines()) + "\n  "


def top_type(text: str):
    try:
        d = json.loads(text)
    except ValueError:
        return None
    return d.get("@type") if isinstance(d, dict) else None


def set_app(page: str, f: dict) -> None:
    p = PUBLIC / page
    s = p.read_text()
    done = False

    def repl(m):
        nonlocal done
        attr, text = m.group(1) or "", m.group(2)
        t = top_type(text)
        if attr == ' data-facts="app"' or t == "SoftwareApplication":
            done = True
            return f'<script type="application/ld+json" data-facts="app">{dump(app(f))}</script>'
        if t and '"mainEntity"' in text and '"SoftwareApplication"' in text:
            d = json.loads(text)
            if isinstance(d.get("mainEntity"), dict) and d["mainEntity"].get("@type") == "SoftwareApplication":
                d["mainEntity"] = app(f, context=False)
                done = True
                return f'<script type="application/ld+json">{dump(d)}</script>'
        return m.group(0)

    s = LD.sub(repl, s)
    if not done:
        raise SystemExit(f"{page}: no SoftwareApplication node found")
    p.write_text(s)


def set_org(page: str, f: dict) -> None:
    p = PUBLIC / page
    s = p.read_text()
    block = f'<script type="application/ld+json" data-facts="organization">{dump(organization(f))}</script>'
    found = False

    def repl(m):
        nonlocal found
        if m.group(1) == ' data-facts="organization"' or top_type(m.group(2)) == "Organization":
            found = True
            return block
        return m.group(0)

    s = LD.sub(repl, s)
    if not found:
        anchor = s.index('<script type="application/ld+json" data-facts="app">')
        s = s[:anchor] + block + "\n  " + s[anchor:]
    p.write_text(s)


def human_date(iso: str) -> str:
    y, m, d = (int(x) for x in iso.split("-"))
    months = ["January", "February", "March", "April", "May", "June", "July", "August",
              "September", "October", "November", "December"]
    return f"{d} {months[m - 1]} {y}"


def short(v: str) -> str:
    return v[:-2] if v.count(".") == 2 and v.endswith(".0") else v


def fact_rows(f: dict) -> list:
    ios, android = f["platforms"]["ios"], f["platforms"]["android"]
    return [
        ("Price", f["price"]["text"]),
        ("Platforms", f"{ios['name']} ({ios['min_os']}); {android['name']} ({android['min_os']})"),
        ("Current versions", f"{short(ios['version'])} on iPhone ({human_date(ios['version_released'])}); "
                             f"{android['version']} on Android ({human_date(android['version_released'])})"),
        ("Account", f["account"]),
        ("Privacy", f"{ios['privacy']}. Android: {android['privacy'][0].lower() + android['privacy'][1:]}."),
        ("Licence", f["license"]),
        ("Category", f["category"]["text"]),
        ("First released", f"{human_date(ios['first_release'])} on the App Store; "
                           f"{human_date(android['first_release'])} on Google Play"),
        ("iPhone only", ", ".join(f["iphone_only"])),
        ("Limits", "; ".join(f["limits"])),
        ("App Store", ios["store_url"]),
        ("Google Play", android["store_url"]),
    ]


def replace_marked(text: str, block: str, insert_after: str, name: str) -> str:
    begin, end = "<!-- facts:begin -->", "<!-- facts:end -->"
    if begin in text:
        a = text.index(begin)
        b = text.index(end) + len(end)
        return text[:a] + block + text[b:]
    if insert_after not in text:
        raise SystemExit(f"{name}: insertion point not found")
    i = text.index(insert_after) + len(insert_after)
    return text[:i] + block + text[i:]


def set_llms(f: dict) -> None:
    p = PUBLIC / "llms.txt"
    lines = [f"- {k}: {v}" for k, v in fact_rows(f)]
    block = ("<!-- facts:begin -->\n## Current Facts\n\n"
             f"Checked {human_date(f['checked'])}. Machine-readable: {SITE}/facts.json\n\n"
             + "\n".join(lines) + "\n<!-- facts:end -->")
    s = p.read_text()
    first_para_end = s.index("\n\n", s.index("\n> ")) + 2
    anchor = s[:first_para_end]
    p.write_text(replace_marked(s, block + "\n\n", anchor, "llms.txt") if "<!-- facts:begin -->" not in s
                 else replace_marked(s, block, anchor, "llms.txt"))


def set_facts_page(f: dict) -> None:
    p = PUBLIC / "facts.html"
    rows = "\n".join(
        f'            <tr><th scope="row">{html.escape(k)}</th><td>'
        + (f'<a href="{html.escape(v)}">{html.escape(v)}</a>' if v.startswith("https://") else html.escape(v))
        + "</td></tr>"
        for k, v in fact_rows(f))
    block = ("<!-- facts:begin -->\n"
             '        <h2>Current facts</h2>\n'
             f'        <p>Checked {human_date(f["checked"])}. The same facts as JSON: <a href="/facts.json">/facts.json</a>.</p>\n'
             '        <table class="facts-table">\n          <tbody>\n'
             f"{rows}\n          </tbody>\n        </table>\n"
             "        <!-- facts:end -->")
    s = p.read_text()
    anchor = "tell us</a> and we will correct it or remove it.</p>\n\n        "
    p.write_text(replace_marked(s, block + "\n\n        " if "<!-- facts:begin -->" not in s else block, anchor, "facts.html"))


def main() -> None:
    f = load()
    for page in APP_PAGES:
        set_app(page, f)
    for page in ORG_PAGES:
        set_org(page, f)
    set_llms(f)
    set_facts_page(f)
    print(f"rendered facts checked {f['checked']} into {len(APP_PAGES)} pages, llms.txt and facts.html")


if __name__ == "__main__":
    main()
