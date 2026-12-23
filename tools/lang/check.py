#!/usr/bin/env python3
"""Checks the two languages of the app (long-run 7B), runs in CI:

* every text of the source that looks German has its English in en.json (or is listed under "same" there: words that stay)
* the values {0} … and formats (%d, %.1f) are the same in both, and so are spaces at the start and end
* the words of data/SavedWords.kt are the ones of en.json

check.py            lists what is missing
check.py --unused   also lists entries no source file uses any more
"""
import json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import kt

SRC = os.path.join(HERE, "..", "..", "app", "src", "main", "java")
#: these hold both languages themselves
OWN = {"Tr.kt", "SavedWords.kt", "Plural.kt", "EnglishWords.kt", "Cities.kt", "ImageLabels.kt", "MlLabels.kt", "IcsZones.kt", "Messages.kt"}
WORD = re.compile(r"[A-Za-zÄÖÜäöüß]{3,}")


def main():
    w = json.load(open(os.path.join(HERE, "en.json"), encoding="utf-8"))
    bad = []
    known = [w["all"]] + list(w["files"].values())
    german = {x.lower() for d in known for k in d for x in WORD.findall(k)}
    english = {x.lower() for d in known for e in d.values() for x in WORD.findall(e)}
    only = german - english
    same = set(w.get("same", []))
    used = set()
    for d, _, files in os.walk(SRC):
        for f in sorted(files):
            if not f.endswith(".kt"): continue
            t = open(os.path.join(d, f), encoding="utf-8").read()
            own, keep = w["files"].get(f, {}), set(w["keep"].get(f, []))
            for l in kt.scan(t)[0]:
                k = kt.key(l)
                used.add(k)
                if f in OWN or k in own or k in keep or k in w["all"] or k in same: continue
                x = re.sub(r"\{\d+\}", " ", k)
                # patterns, ids, file types and addresses
                if re.search(r"\\[bsdp]|\(\?|[a-z]+[A-Z_][a-z]*|://|[a-z]\.[a-z]|</|[=;/]\w", x) and not re.search(r"[a-zäöüß]{3,} [a-zäöüß]{3,}", x): continue
                if re.search(r"[äöüßÄÖÜ„]", x) or any(m.lower() in only for m in WORD.findall(x)):
                    line = t.count("\n", 0, l.start) + 1
                    bad.append(f"{f}:{line}: no English for {json.dumps(k, ensure_ascii=False)[:160]}")
    fmt = lambda s: sorted(a or b for a, b in re.findall(r"(\{\d+\})|%(?:\d\$)?([-,0-9.]*[dfs])", s))
    for d in known:
        for k, e in d.items():
            if fmt(k) != fmt(e): bad.append(f"en.json: values differ: {k!r} / {e!r}"[:200])
    s = open(os.path.join(SRC, "com", "multiapp", "data", "SavedWords.kt"), encoding="utf-8").read()
    for de, en in re.findall(r'"([^"]+)" to "([^"]+)"', s):
        if w["all"].get(de) != en: bad.append(f"SavedWords.kt: {de} is {w['all'].get(de)!r} in en.json, not {en!r}")
    if "--unused" in sys.argv:
        for k in w["all"]:
            if k not in used: print("unused:", k[:100])
    for b in bad: print(b)
    print(f"{len(w['all'])} texts, {len(bad)} problems")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
