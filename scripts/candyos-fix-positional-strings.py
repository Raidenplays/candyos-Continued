#!/usr/bin/env python3
"""aapt2 rejects strings with 2+ non-positional format args (old aapt allowed them).
Number them in order (%s %d -> %1$s %2$d) in every <string>/<item> under the given res dirs."""
import re, sys, glob
SPEC = re.compile(r'%(?!%)(?!\d+\$)([-#+ 0,(]*\d*(?:\.\d+)?)([sdfxXoceEgGaAbBhHt])')
ELEM = re.compile(r'(<(string|item)\b[^>]*>)(.*?)(</\2>)', re.S)
changed = 0
for root in sys.argv[1:]:
    for f in glob.glob(root + '/**/values*/*.xml', recursive=True):
        s = open(f, encoding='utf-8').read()
        def fix(m):
            head, body = m.group(1), m.group(3)
            if 'formatted="false"' in head:
                return m.group(0)
            clean = body.replace('%%', '')
            if len(SPEC.findall(clean)) < 2 or re.search(r'%\d+\$', clean):
                return m.group(0)
            n = [0]
            def num(mm):
                n[0] += 1
                return '%%%d$%s%s' % (n[0], mm.group(1), mm.group(2))
            parts = body.split('%%')
            parts = [SPEC.sub(num, p) for p in parts]
            return head + '%%'.join(parts) + m.group(4)
        o = ELEM.sub(fix, s)
        if o != s:
            open(f, 'w', encoding='utf-8').write(o)
            changed += 1
print('files changed:', changed)
