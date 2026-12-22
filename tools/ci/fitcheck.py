#!/usr/bin/env python3
"""Do all rows of buttons, tabs and choices keep to one line with whole words? (visual check 6A)

fitcheck.py            checks app/src/main/java, fails when a row doesn't fit
Every build runs it for a phone 360 dp wide, with normal and with very large text (1.5 ×), in every language of the app.

- Rows made with ui/FitRows.kt (ButtonRow, SymbolRow, DialogButtons, WrapRow, FitTabs, FitSegments, ScrollTabs) and ChoiceRow adapt by
  themselves; the check makes sure the words don't get tiny in them (normal text only: large text may shrink back).
- A plain Row with two or more text buttons must fit as it is, or be a WrapRow.
- TabRow and SegmentedButton have wide space inside and are only used by ui/FitRows.kt.
"""
import glob, json, os, re, sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main")
#: letter widths of the app's button font (Roboto Medium) in 1/100 of the text size
WIDTHS = {c: w for w, cs in {17: "'", 22: ',', 24: ';', 25: ' ijl|', 26: '!:', 27: '[]', 28: '.I·', 30: '›', 31: '‹', 32: '"`', 33: 't{}', 34: '-', 35: '()fr', 38: '„“”°', 39: '/', 42: '\\', 43: '^', 44: '*🔊', 45: '_', 49: '?y', 50: 'vxz', 51: '<s', 52: '>ck', 53: '×', 54: 'Laeäéèà', 55: 'F', 56: '+=EJbdhnpuü−', 57: '$0123456789goqö÷€', 60: '#Z', 61: 'STYß', 63: 'BKRX', 64: '&P–', 65: 'CDUVÜ', 66: 'A~Ä', 68: 'G', 69: 'OQÖ', 71: 'HN…', 72: '¼', 74: '%w', 77: '½', 79: '¾', 87: 'Mm', 88: 'W', 90: '@'}.items() for c in cs}
WIDTH = 360 - 2 * 16
BIG = 1.5
SMALLEST = {"ChoiceRow": .72, "FitTabs": .8, "FitSegments": .8}
BUTTONS = r"\b(?:Button|OutlinedButton|FilledTonalButton|TextButton)\("


def width(text, size=14):
    return sum(WIDTHS.get(c, 60) for c in text) * size / 100


def end(t, i):
    """Index of the bracket that closes the one at i, strings skipped."""
    depth, quoted = 0, False
    while i < len(t):
        c = t[i]
        if quoted:
            if c == "\\":
                i += 1
            elif c == '"':
                quoted = False
        elif c == '"':
            quoted = True
        elif c in "({[":
            depth += 1
        elif c in ")}]":
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return len(t)


def call(t, i):
    """A call with its brackets and the block behind it; i = place of the opening bracket."""
    e = end(t, i)
    m = re.match(r"\s*\{", t[e + 1:])
    return t[i:end(t, e + m.end()) + 1] if m else t[i:e + 1]


def literals(s):
    """Texts without values inside; „Datei“ and the like, no keys."""
    return [x for x in re.findall(r'"((?:[^"\\$])*)"', s) if x.strip()]


def languages():
    """German as written in the code, and every translation (tools/lang/<code>.json: German text -> text)."""
    r = {"de": lambda name: {}}
    for p in sorted(glob.glob(f"{ROOT}/../../../tools/lang/*.json")):
        w = json.load(open(p, encoding="utf-8"))
        r[os.path.basename(p)[:-5]] = lambda name, w=w: {**w["all"], **w["files"].get(os.path.basename(name), {}), **{k: k for k in w["keep"].get(os.path.basename(name), [])}}
    return r


def main():
    bad, rows = [], 0
    langs = languages()
    for p in sorted(glob.glob(f"{ROOT}/java/**/*.kt", recursive=True)):
        t = re.sub(r"//[^\n\"]*$", lambda m: " " * len(m.group(0)), open(p, encoding="utf-8").read(), flags=re.M)
        name = os.path.relpath(p, ROOT)
        line = lambda i: t.count("\n", 0, i) + 1
        if not p.endswith("ui/FitRows.kt"):
            for m in re.finditer(r"\b(?:Primary|Secondary|Scrollable)?TabRow\(|\bSegmentedButton\(", t):
                bad.append(f"{name}:{line(m.start())}: use FitTabs, FitSegments or ScrollTabs (ui/FitRows.kt)")
        for lang, of in langs.items():
            words = of(name)
            tr = lambda s: words.get(s, s)
            for m in re.finditer(r"\b(ChoiceRow|FitTabs|FitSegments)\(", t):
                lm = re.match(r"[^\n]{0,60}?listOf\(([^()]*(?:\([^()]*\)[^()]*)*)\)", t[m.end():])
                names = [tr(x) for x in literals(lm.group(1))] if lm else []
                if len(names) < 2 or t[:m.start()].endswith("fun ") or " to " in lm.group(1):
                    continue
                rows += 1
                n, kind = len(names), m.group(1)
                cell = (WIDTH - 32 - 6 * (n - 1)) / n - 8 if kind == "ChoiceRow" else (WIDTH - (40 if kind == "FitSegments" else -32)) / n - 2
                size = 13 if kind == "FitSegments" else 12.5 if "icons" in t[m.start():m.start() + 200] else 14
                fit = min(1, cell / max(width(x, size) for x in names))
                if fit < SMALLEST[kind]:
                    bad.append(f"{name}:{line(m.start())} [{lang}]: {' | '.join(names)} shrink to {fit:.0%}")
            for m in re.finditer(r"(?<!\w)Row\(", t):
                if t[:m.start()].endswith("fun "):
                    continue
                s = call(t, m.end() - 1)
                if "horizontalScroll" in s[:200]:
                    continue
                # buttons of a Column inside are below each other
                s = re.sub(r"\bColumn\b(?=[ ({])", lambda c: "\0", s)
                while "\0" in s:
                    k = s.index("\0")
                    s = s[:k] + s[k + 1 + len(call(s[k + 1:].lstrip(), 0)):]
                found, at = [], 0
                while True:
                    b = re.compile(BUTTONS).search(s, at)
                    if not b:
                        break
                    one = call(s, b.end() - 1)
                    texts = [tr(x) for x in sum((literals(call(one, x.end() - 1)) for x in re.finditer(r"\bText\(", one)), [])]
                    found.append((max(texts, key=width) if texts else "", "Icon(" in one, "TextButton" in b.group(0), "weight(1f" in one, 24 if "contentPadding" in one else 0))
                    at = b.start() + 10 + len(one)
                if len(found) < 2:
                    continue
                rows += 1
                for scale in (1, BIG):
                    need = [width(x, 14 * scale) + (24 if ic else 0) + (24 if tb else 48) - less for x, ic, tb, _, less in found]
                    room = WIDTH - 8 * (len(found) - 1)
                    over = max(need) * len(need) > room if all(f[3] for f in found) else sum(need) > room
                    if over:
                        bad.append(f"{name}:{line(m.start())} [{lang}{', very large text' if scale > 1 else ''}]: {' | '.join(f[0] for f in found)}")
                        break
    for b in bad:
        print(f"::error::{b}")
    print(f"{rows} rows checked in {len(langs)} language(s), {len(bad)} don't fit")
    sys.exit(1 if bad else 0)


main()
