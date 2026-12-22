#!/usr/bin/env python3
"""Texts that Android itself shows (widget layouts, labels of the manifest) in both languages (long-run 7B).

German texts written straight into res/layout*/*.xml or AndroidManifest.xml become @string/t_… and go to
res/values/texts.xml (English, for every other language of the phone) and res/values-de/texts.xml (German).
These follow the language of the phone; everything the app draws itself follows its own language setting.

Run it after gen_widget_variants.py / gen_widget_previews.py or after adding a label. English comes from en.json ("res", else "all").
res.py            rewrites the files
res.py --check    only says what is missing (CI)
"""
import glob, json, os, re, sys, unicodedata
from xml.sax.saxutils import unescape

HERE = os.path.dirname(os.path.abspath(__file__))
MAIN = os.path.join(HERE, "..", "..", "app", "src", "main")
ATTR = re.compile(r'(android:(?:text|contentDescription|label)=)"([^"@?][^"]*)"')
SKIP = {"Multi-App"}


def name(de):
    s = de.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss").replace("Ä", "Ae").replace("Ö", "Oe").replace("Ü", "Ue")
    s = unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode().lower()
    return "t_" + re.sub(r"[^a-z0-9]+", "_", s).strip("_")[:50]


def esc(s):
    s = s.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"').replace("&", "&amp;").replace("<", "&lt;").replace("\n", "\\n")
    # Android drops spaces at the edges and doubled ones otherwise
    return '"' + s + '"' if s != s.strip() or "  " in s else s


def read(p):
    if not os.path.exists(p): return {}
    return dict(re.findall(r'<string name="([^"]+)">(.*?)</string>', open(p, encoding="utf-8").read()))


def main():
    check = "--check" in sys.argv
    w = json.load(open(os.path.join(HERE, "en.json"), encoding="utf-8"))
    en = {**w["all"], **w.get("res", {})}
    fde, fen = (os.path.join(MAIN, "res", v, "texts.xml") for v in ("values-de", "values"))
    de_, en_ = read(fde), read(fen)
    bad, found = [], 0
    for p in sorted(glob.glob(os.path.join(MAIN, "res", "layout*", "*.xml"))) + [os.path.join(MAIN, "AndroidManifest.xml")]:
        t = open(p, encoding="utf-8").read()

        def one(m):
            nonlocal found
            de = unescape(m[2], {"&quot;": '"', "&apos;": "'", "&#10;": "\n"})
            if not re.search(r"[A-Za-zäöüÄÖÜ]{2}", de) or de in SKIP: return m[0]
            found += 1
            if de not in en: bad.append(f"{os.path.basename(p)}: no English for {de!r}"); return m[0]
            if en[de] == de: return m[0]
            n = name(de)
            while n in de_ and de_[n] != esc(de): n += "_"
            de_[n], en_[n] = esc(de), esc(en[de])
            if check: bad.append(f"{os.path.basename(p)}: {de!r} is not a string resource, run tools/lang/res.py")
            return f'{m[1]}"@string/{n}"'

        s = ATTR.sub(one, t)
        if s != t and not check: open(p, "w", encoding="utf-8").write(s)
    # the same names in both languages, also in the files written by hand
    for f in ("texts.xml", "strings.xml"):
        a, b = (set(read(os.path.join(MAIN, "res", v, f))) for v in ("values-de", "values")) if check else (set(), set())
        for n in sorted((a ^ b) - {"app_name"}): bad.append(f"{f}: {n} is only in one language")
    if not check:
        for p, d in ((fde, de_), (fen, en_)):
            os.makedirs(os.path.dirname(p), exist_ok=True)
            open(p, "w", encoding="utf-8").write("<!-- written by tools/lang/res.py -->\n<resources>\n" +
                "".join(f'    <string name="{n}">{d[n]}</string>\n' for n in sorted(d)) + "</resources>\n")
    for b in dict.fromkeys(bad): print(b)
    print(f"{len(de_)} texts, {len(set(bad))} problems")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
