#!/usr/bin/env python3
"""Put real dates on the site: sitemap <lastmod> and article publish dates.

    python3 website/stamp_dates.py

1. Markdown-rendered posts (content/articles/<slug>.md -> public/blog/<slug>.html)
   get datePublished / dateModified in their Article JSON-LD and
   article:published_time / article:modified_time meta tags. Published is the
   frontmatter `date:` if there is one, else the day the markdown was first
   committed; modified is the day the markdown last changed.
2. sitemap-articles.xml gets each post's modified date as <lastmod>.
3. sitemap-core.xml gets, for each page, the date of the last commit that
   changed its content. Commits that only moved shared chrome (the version
   badge and footer, softwareVersion, the analytics snippet, cache-busting
   ?v= params) don't count, so a site-wide version bump doesn't re-date every
   page.
4. sitemap.xml (the index) gets the newest <lastmod> of each child it changed.

Dates come from git, so run it from a checkout with history and commit the
result. Re-running it changes nothing unless content changed.
"""
import json
import pathlib
import re
import subprocess

WEBSITE = pathlib.Path(__file__).resolve().parent
REPO = WEBSITE.parent
PUBLIC = WEBSITE / "public"
ARTICLES = WEBSITE / "content" / "articles"
SITE = "https://getdailyvox.com"

# Chrome, not content. Lines matching LINE are dropped whole (the analytics
# snippet); SUBSTR matches are blanked inside a line (version markers).
LINE = re.compile(r"gtag\(|googletagmanager|dataLayer|store_click")
SUBSTR = [re.compile(p) for p in (
    r"iOS [\d.]+ &middot; Android [\d.]+",
    r'"softwareVersion":\s*"[\d.]+"',
    r"\?v=\d+",
    r"Latest: v[\d.]+ on iPhone &middot; v[\d.]+ on Android",
)]


def git(*args: str) -> str:
    return subprocess.run(["git", *args], cwd=REPO, capture_output=True, text=True, check=True).stdout


def first_commit_day(path: pathlib.Path) -> str | None:
    out = git("log", "--follow", "--diff-filter=A", "--format=%ad", "--date=short", "--", str(path)).split()
    return out[-1] if out else None


def last_commit_day(path: pathlib.Path) -> str | None:
    out = git("log", "-1", "--format=%ad", "--date=short", "--", str(path)).split()
    return out[0] if out else None


def last_content_day(path: pathlib.Path) -> str | None:
    """Date of the newest commit whose change to `path` is more than chrome."""
    rel = str(path.relative_to(REPO))
    for line in git("log", "--format=%H %ad", "--date=short", "--", rel).splitlines():
        sha, day = line.split()
        after = _strip(git("show", f"{sha}:{rel}"))
        try:
            before = _strip(git("show", f"{sha}^:{rel}"))
        except subprocess.CalledProcessError:
            return day  # the commit that added the file
        if before != after:
            return day
    return None


def _strip(s: str) -> str:
    out = []
    for line in s.splitlines():
        if LINE.search(line):
            continue
        for p in SUBSTR:
            line = p.sub("", line)
        out.append(line)
    return "\n".join(out)


def frontmatter_date(md: str) -> str | None:
    m = re.match(r"^---\s*\n(.*?)\n---", md, re.S)
    d = m and re.search(r'^date:\s*"?(\d{4}-\d{2}-\d{2})', m.group(1), re.M)
    return d.group(1) if d else None


def stamp_article(slug: str, published: str, modified: str) -> bool:
    page = PUBLIC / "blog" / f"{slug}.html"
    if not page.exists():
        return False
    s = page.read_text(encoding="utf-8")
    t = s

    def ld(m):
        raw = m.group(2)
        try:
            data = json.loads(raw)
        except ValueError:
            return m.group(0)
        if not isinstance(data, dict) or data.get("@type") not in ("Article", "BlogPosting"):
            return m.group(0)
        if data.get("datePublished") == published and data.get("dateModified") == modified:
            return m.group(0)
        data["datePublished"] = published
        data["dateModified"] = modified
        return m.group(1) + json.dumps(data, ensure_ascii=False) + m.group(3)

    t = re.sub(r'(<script type="application/ld\+json">)(.*?)(</script>)', ld, t, flags=re.S)
    for prop, day in (("article:modified_time", modified), ("article:published_time", published)):
        tag = f'<meta property="{prop}" content="{day}">'
        if re.search(rf'<meta property="{prop}" content="[^"]*">', t):
            t = re.sub(rf'<meta property="{prop}" content="[^"]*">', tag, t)
        else:
            t = t.replace('<meta property="og:type" content="article">',
                          '<meta property="og:type" content="article">' + tag, 1)
    if t != s:
        page.write_text(t, encoding="utf-8")
        return True
    return False


def set_lastmods(sitemap: pathlib.Path, days: dict[str, str]) -> bool:
    s = sitemap.read_text(encoding="utf-8")

    def url(m):
        block = m.group(0)
        loc = re.search(r"<loc>([^<]+)</loc>", block).group(1)
        day = days.get(loc)
        if not day:
            return block
        if "<lastmod>" in block:
            return re.sub(r"<lastmod>[^<]*</lastmod>", f"<lastmod>{day}</lastmod>", block)
        return block.replace("</loc>", f"</loc><lastmod>{day}</lastmod>", 1)

    t = re.sub(r"<url>.*?</url>", url, s, flags=re.S)
    if t != s:
        sitemap.write_text(t, encoding="utf-8")
        return True
    return False


def page_for(loc: str) -> pathlib.Path | None:
    path = loc[len(SITE):].strip("/")
    for cand in (PUBLIC / f"{path}.html", PUBLIC / path / "index.html", PUBLIC / "index.html" if not path else None):
        if cand and cand.exists():
            return cand
    return None


def main() -> None:
    changed_maps = {}

    # 1-2: markdown-rendered articles
    art_days = {}
    stamped = 0
    for md in sorted(ARTICLES.glob("*.md")):
        slug = md.stem
        text = md.read_text(encoding="utf-8")
        published = frontmatter_date(text) or first_commit_day(md)
        modified = max(filter(None, [published, last_commit_day(md)]))
        if not published:
            continue
        stamped += stamp_article(slug, published, modified)
        art_days[f"{SITE}/blog/{slug}"] = modified
    sm = PUBLIC / "sitemap-articles.xml"
    if set_lastmods(sm, art_days):
        changed_maps["sitemap-articles.xml"] = max(art_days.values())

    # 3: core pages
    core = PUBLIC / "sitemap-core.xml"
    core_days = {}
    for loc in re.findall(r"<loc>([^<]+)</loc>", core.read_text(encoding="utf-8")):
        page = page_for(loc)
        day = page and last_content_day(page)
        if day:
            core_days[loc] = day
    if set_lastmods(core, core_days):
        changed_maps["sitemap-core.xml"] = max(core_days.values())

    # 4: the index
    if changed_maps:
        idx = PUBLIC / "sitemap.xml"
        s = idx.read_text(encoding="utf-8")
        for name, day in changed_maps.items():
            s = re.sub(rf"(<loc>{re.escape(SITE)}/{re.escape(name)}</loc>)(?:<lastmod>[^<]*</lastmod>)?",
                       rf"\g<1><lastmod>{day}</lastmod>", s)
        idx.write_text(s, encoding="utf-8")
    print(f"stamped {stamped} article pages; sitemaps changed: {', '.join(changed_maps) or 'none'}")


if __name__ == "__main__":
    main()
