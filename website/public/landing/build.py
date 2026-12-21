#!/usr/bin/env python3
"""Assemble landing variants: src/<name>.html -> <name>.html.
Markers:
  <!--#footer-->          the current site footer, verbatim from index.html (_footer.html)
  <!--#include NAME-->    partials/NAME.html (sections, the sticker footer, ...)
Includes are expanded once, not recursively."""
import pathlib, re, sys
here = pathlib.Path(__file__).parent
names = sys.argv[1:] or [p.stem for p in (here / 'src').glob('*.html')]
for n in names:
    src = (here / 'src' / f'{n}.html').read_text()
    if '<!--#footer-->' not in src and '<!--#include footer' not in src:
        sys.exit(f'{n}: no footer marker')
    src = src.replace('<!--#footer-->', (here / '_footer.html').read_text())
    src = re.sub(r'<!--#include ([\w-]+)-->',
                 lambda m: (here / 'partials' / f'{m.group(1)}.html').read_text(), src)
    (here / f'{n}.html').write_text(src)
    print('built', n)
