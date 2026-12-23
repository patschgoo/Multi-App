#!/usr/bin/env python3
"""Puts the English texts into the code before compiling (long-run 7B); the German source stays as it is.

weave.py <source folder> <en.json> <target folder>
"Speichern" becomes tr("Speichern", "Save"), "noch ${n} Tage" becomes trf("noch {0} Tage", "{0} days left", n). Lines stay lines.

en.json: {"all": {German: English}, "files": {"X.kt": {German: English}}  (another word in that file),
          "keep": {"X.kt": [German]}  (stays German there, e.g. a saved word)}
"""
import json, os, re, shutil, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kt

PK = "com.multiapp.data."
#: files that hold both languages themselves, or numbers that are read back
OWN = {"Tr.kt", "SavedWords.kt", "Plural.kt", "EnglishWords.kt", "MlLabels.kt"}
OWN_LOCALE = OWN | {"Calc.kt", "Money.kt"}


def weave(name, t, words):
    own = words["files"].get(name, {})
    keep = set(words["keep"].get(name, []))
    lits = sorted(kt.scan(t)[0])
    if name in OWN:
        lits = []
    out, consts = [], []

    def find(lit):
        k = kt.key(lit)
        if k in keep: return None
        e = own.get(k, words["all"].get(k))
        return (k, e) if e is not None and e != k else None

    def code(a, b, i):
        """t[a:b] with its texts woven; i = first text at or after a. Returns (code, next i)."""
        r, at = [], a
        while i < len(lits) and lits[i].start < b:
            l = lits[i]; i += 1
            r.append(t[at:l.start])
            args, inner = [], []
            for p in l.parts:
                if isinstance(p, str):
                    inner.append(p)
                else:
                    s, i = code(p[0], p[1], i)
                    args.append(s)
                    simple = t[p[0] - 1] == "$"
                    inner.append("$" + s if simple else "${" + s + "}")
            f = find(l)
            if f is None:
                q = '"""' if l.raw else '"'
                r.append(q + "".join(inner) + q)
            else:
                de, en = kt.escape(f[0]), kt.escape(f[1])
                if args:
                    r.append(f'{PK}trf("{de}", "{en}", ' + ", ".join("(" + a_ + ")" for a_ in args))
                else:
                    r.append(f'{PK}tr("{de}", "{en}"')
                # raw texts over several lines keep the line numbers
                r.append("\n" * (sum(p.count("\n") for p in l.parts if isinstance(p, str)) if l.raw else 0) + ")")
                line = t.rfind("\n", 0, l.start) + 1
                consts.append(line)
            at = l.end
        r.append(t[at:b])
        return "".join(r), i

    s = code(0, len(t), 0)[0]
    # a const can't hold a text that depends on the language
    s = re.sub(r"\bconst (val \w+(?:: String)? =[^\n;]*?\b" + re.escape(PK) + r"trf?\()", r"\1", s)
    if name not in OWN_LOCALE:
        s = re.sub(r"\b(?:java\.util\.)?Locale\.GERMAN(?:Y)?\b", PK + "Tr.locale", s)
    return s


def main():
    src, table, dst = sys.argv[1:4]
    words = json.load(open(table, encoding="utf-8"))
    keep = set()
    for d, _, files in os.walk(src):
        for f in files:
            a = os.path.join(d, f)
            b = os.path.join(dst, os.path.relpath(a, src))
            keep.add(os.path.normpath(b))
            os.makedirs(os.path.dirname(b), exist_ok=True)
            data = open(a, "rb").read()
            if f.endswith(".kt"):
                data = weave(f, data.decode("utf-8"), words).encode("utf-8")
            # unchanged files keep their date, so only changed ones compile again
            if not os.path.exists(b) or open(b, "rb").read() != data:
                open(b, "wb").write(data)
    for d, _, files in os.walk(dst):
        for f in files:
            if os.path.normpath(os.path.join(d, f)) not in keep:
                os.remove(os.path.join(d, f))


if __name__ == "__main__":
    main()
