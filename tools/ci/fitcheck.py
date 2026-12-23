#!/usr/bin/env python3
"""Do all rows of buttons, tabs and choices keep to one line with whole words? (visual check 6A)

fitcheck.py            checks app/src/main/java, fails when a row doesn't fit
Every build runs it for a phone 360 dp wide, with normal and with very large text (1.5 ×), in every language of the app.

- Rows made with ui/FitRows.kt (ButtonRow, SymbolRow, DialogButtons, WrapRow, FitTabs, FitSegments, ScrollTabs) and ChoiceRow adapt by
  themselves; the check makes sure the words don't get tiny in them (normal text only: large text may shrink back).
- A plain Row with two or more text buttons must fit as it is, or be a WrapRow.
- The room is the real one: a phone's width less the page's edges, less the card on settings pages, or the inside of a window.
- A button that stands alone must fit on one line, chips side by side must fit (else FitSegments, WrapRow or a sliding row).
- A small part of our own (fun X(label: String)) that keeps its label to one line uses FitText: Text would cut the end off silently.
  A line that can't get too long says so with „// fits: why“.
- TabRow and SegmentedButton have wide space inside and are only used by ui/FitRows.kt.
"""
import glob, json, os, re, sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../app/src/main")
#: letter widths of the app's button font (Roboto Medium) in 1/100 of the text size
WIDTHS = {c: w for w, cs in {17: "'", 22: ',', 24: ';', 25: ' ijl|', 26: '!:', 27: '[]', 28: '.I·', 30: '›', 31: '‹', 32: '"`', 33: 't{}', 34: '-', 35: '()fr', 38: '„“”°', 39: '/', 42: '\\', 43: '^', 44: '*🔊', 45: '_', 49: '?y', 50: 'vxz', 51: '<s', 52: '>ck', 53: '×', 54: 'Laeäéèà', 55: 'F', 56: '+=EJbdhnpuü−', 57: '$0123456789goqö÷€', 60: '#Z', 61: 'STYß', 63: 'BKRX', 64: '&P–', 65: 'CDUVÜ', 66: 'A~Ä', 68: 'G', 69: 'OQÖ', 71: 'HN…', 72: '¼', 74: '%w', 77: '½', 79: '¾', 87: 'Mm', 88: 'W', 90: '@'}.items() for c in cs}
WIDTH = 360 - 2 * 16
#: inside a card of a settings page, and inside a window (320 dp wide on this phone, 24 dp edge)
CARD, WINDOW = 360 - 2 * 12 - 2 * 16, 320 - 2 * 24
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


def own_buttons():
    """Parts of our own that are a button with their label on it: name -> label it has when none is given."""
    r = {}
    for p in glob.glob(f"{ROOT}/java/**/*.kt", recursive=True):
        t = open(p, encoding="utf-8").read()
        for f in re.finditer(r'\bfun (\w+Button)\(label: String(?: = "([^"]*)")?', t):
            b = t[end(t, t.index("(", f.start())):]
            if re.search(r"\bText\(label\)", b[:b.find("\n}\n")]):
                r[f.group(1)] = f.group(2) or ""
    return r


def rooms(t):
    """place in the file -> room there"""
    windows = [(m.start(), end(t, m.end() - 1)) for m in re.finditer(r"\bAlertDialog\(", t)]
    page = CARD if re.search(r"\b(?:PrefSwitch|Section)\(", t) else WIDTH
    return lambda i: WINDOW if any(a < i < b for a, b in windows) else page


def own_labels(raw, t):
    """Lines where a part of our own keeps its label to one line with a plain Text."""
    for f in re.finditer(r"\bfun (?:[\w.]+\.)?\w+\(", t):
        e = end(t, f.end() - 1)
        names = re.findall(r"\b(\w+): String\b", t[f.end():e])
        o = re.match(r"\s*\{", t[e + 1:])
        if not names or not o:
            continue
        stop = end(t, e + o.end())
        for m in re.finditer(r"(?<![\w.])Text\((?:%s)," % "|".join(names), t[e:stop]):
            c = t[e + m.start():end(t, e + m.start() + 4) + 1]
            line = raw.count("\n", 0, e + m.start())
            if "maxLines = 1" in c and "overflow" not in c and "// fits:" not in raw.split("\n")[line]:
                yield line + 1, c


def main():
    bad, rows = [], 0
    langs = languages()
    own = own_buttons()
    any_button = re.compile("|".join([BUTTONS, *(rf"\b{x}\(" for x in own)]))
    for p in sorted(glob.glob(f"{ROOT}/java/**/*.kt", recursive=True)):
        raw = open(p, encoding="utf-8").read()
        t = re.sub(r"//[^\n\"]*$", lambda m: " " * len(m.group(0)), raw, flags=re.M)
        room_at = rooms(t)
        name = os.path.relpath(p, ROOT)
        line = lambda i: t.count("\n", 0, i) + 1
        if not p.endswith("ui/FitRows.kt"):
            for m in re.finditer(r"\b(?:Primary|Secondary|Scrollable)?TabRow\(|\bSegmentedButton\(", t):
                bad.append(f"{name}:{line(m.start())}: use FitTabs, FitSegments or ScrollTabs (ui/FitRows.kt)")
            for n, c in own_labels(raw, t):
                bad.append(f"{name}:{n}: use FitText for a label of one line (ui/Common.kt): {c[:60]}")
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
                space = min(WIDTH, room_at(m.start()) + (0 if room_at(m.start()) == WINDOW else 32))
                cell = (space - 32 - 6 * (n - 1)) / n - 8 if kind == "ChoiceRow" else (min(WIDTH, room_at(m.start())) if kind == "FitSegments" else WIDTH + 32) / n - 2
                size = 13 if kind == "FitSegments" else 12.5 if "icons" in t[m.start():m.start() + 200] else 14
                fit = min(1, cell / max(width(x, size) for x in names))
                if fit < SMALLEST[kind]:
                    bad.append(f"{name}:{line(m.start())} [{lang}]: {' | '.join(names)} shrink to {fit:.0%}")
            for b in re.finditer(BUTTONS, t):
                one = call(t, b.end() - 1)
                texts = [tr(x) for x in sum((literals(call(one, x.end() - 1)) for x in re.finditer(r"\bText\(", one)), [])]
                if not texts:
                    continue
                rows += 1
                text = max(texts, key=width)
                need = width(text) + (26 if "Icon(" in one else 0) + (24 if "TextButton" in b.group(0) else 48) - (24 if "contentPadding" in one else 0)
                if need > room_at(b.start()):
                    bad.append(f"{name}:{line(b.start())} [{lang}]: „{text}“ needs {need:.0f} of {room_at(b.start())} dp, two lines: a shorter name")
            for m in re.finditer(r"(?<!\w)Row\(", t):
                if t[:m.start()].endswith("fun "):
                    continue
                s = call(t, m.end() - 1)
                if "horizontalScroll" in s[:200]:
                    continue
                chips = list(re.finditer(r"\b(?:Filter|Assist|Suggestion|Input)Chip\(", s))
                if chips and "FitText" not in s and "Column" not in s and ".width(" not in s:
                    names, wide = [], []
                    for c in chips:
                        one = call(s, c.end() - 1)
                        names += [tr(x) for x in sum((literals(call(one, x.end() - 1)) for x in re.finditer(r"\bText\(", one)), [])]
                        wide.append("weight(1f" in one)
                    loop = re.search(r"listOf\(([^\n]*)\)\.forEach", s)
                    if loop:
                        names = [tr(x) for x in literals(loop.group(1))]
                    if len(names) > 1:
                        rows += 1
                        room = room_at(m.start()) - 8 * (len(names) - 1)
                        need = [width(x) + 32 for x in names]
                        if max(need) * len(need) > room if all(wide) else sum(need) > room:
                            bad.append(f"{name}:{line(m.start())} [{lang}]: chips {' | '.join(names)}: use FitSegments, WrapRow or let the row slide")
                # buttons of a Column inside are below each other
                s = re.sub(r"\bColumn\b(?=[ ({])", lambda c: "\0", s)
                while "\0" in s:
                    k = s.index("\0")
                    s = s[:k] + s[k + 1 + len(call(s[k + 1:].lstrip(), 0)):]
                found, at = [], 0
                while True:
                    b = any_button.search(s, at)
                    if not b:
                        break
                    one = call(s, b.end() - 1)
                    texts = [tr(x) for x in sum((literals(call(one, x.end() - 1)) for x in re.finditer(r"\bText\(", one)), [])]
                    part = b.group(0)[:-1]
                    if part in own:
                        # the label comes first or is the usual one
                        given = re.match(r'\(\s*(?:label = )?"([^"$]*)"', one)
                        texts = [tr(given.group(1) if given else own[part])]
                    found.append((max(texts, key=width) if texts else "", "Icon(" in one, "TextButton" in b.group(0), "weight(1f" in one, 24 if "contentPadding" in one else 0))
                    at = b.start() + 10 + len(one)
                if len(found) < 2:
                    continue
                rows += 1
                for scale in (1, BIG):
                    need = [width(x, 14 * scale) + (24 if ic else 0) + (24 if tb else 48) - less for x, ic, tb, _, less in found]
                    room = room_at(m.start()) - 8 * (len(found) - 1)
                    over = max(need) * len(need) > room if all(f[3] for f in found) or s.count("weight(1f") >= len(found) else sum(need) > room
                    if over:
                        bad.append(f"{name}:{line(m.start())} [{lang}{', very large text' if scale > 1 else ''}]: {' | '.join(f[0] for f in found)}")
                        break
    for b in bad:
        print(f"::error::{b}")
    print(f"{rows} rows checked in {len(langs)} language(s), {len(bad)} don't fit")
    sys.exit(1 if bad else 0)


main()
