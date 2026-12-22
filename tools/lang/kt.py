"""Finds the texts in Kotlin source: a small lexer that knows comments, characters, "…" with ${…} inside, and raw strings."""
from collections import namedtuple

#: a text: place in the file, its parts (str = words, tuple = (from, to) of the code of a value), True for raw strings
Lit = namedtuple("Lit", "start end parts raw")


def scan(t, i=0, end=None, nested=False):
    """All texts from i on (inner ones of ${…} come as own entries); returns (list, place where it stopped)."""
    out, n, depth = [], len(t) if end is None else end, 0
    while i < n:
        c = t[i]
        if c == "/" and t.startswith("//", i):
            j = t.find("\n", i)
            i = n if j < 0 else j
        elif c == "/" and t.startswith("/*", i):
            d, i = 1, i + 2
            while i < n and d:
                if t.startswith("/*", i): d += 1; i += 2
                elif t.startswith("*/", i): d -= 1; i += 2
                else: i += 1
        elif c == "'":
            i += 1
            while t[i] != "'": i += 2 if t[i] == "\\" else 1
            i += 1
        elif c == "`":
            i = t.index("`", i + 1) + 1
        elif c == '"':
            raw = t.startswith('"""', i)
            start = i
            i += 3 if raw else 1
            parts, a = [], i
            while True:
                if raw and t.startswith('"""', i):
                    # up to two more quotes belong to the text
                    while t.startswith('"""', i + 1): i += 1
                    if i > a: parts.append(t[a:i])
                    i += 3
                    break
                if not raw and t[i] == '"':
                    if i > a: parts.append(t[a:i])
                    i += 1
                    break
                if not raw and t[i] == "\\":
                    i += 2
                elif t.startswith("${", i):
                    if i > a: parts.append(t[a:i])
                    inner, j = scan(t, i + 2, n, True)
                    out += inner
                    parts.append((i + 2, j))
                    i = a = j + 1
                elif t[i] == "$" and (t[i + 1].isalpha() or t[i + 1] == "_"):
                    if i > a: parts.append(t[a:i])
                    j = i + 1
                    while t[j].isalnum() or t[j] == "_": j += 1
                    parts.append((i + 1, j))
                    i = a = j
                else:
                    i += 1
            out.append(Lit(start, i, parts, raw))
        else:
            if nested:
                if c == "{": depth += 1
                elif c == "}":
                    if depth == 0: return out, i
                    depth -= 1
            i += 1
    return out, i


ESC = {"n": "\n", "t": "\t", "\"": "\"", "\\": "\\", "$": "$", "'": "'", "r": "\r", "b": "\b"}


def unescape(s):
    out, i = [], 0
    while i < len(s):
        if s[i] == "\\":
            if s[i + 1] == "u":
                out.append(chr(int(s[i + 2:i + 6], 16))); i += 6
            else:
                out.append(ESC[s[i + 1]]); i += 2
        else:
            out.append(s[i]); i += 1
    return "".join(out)


def escape(s):
    return s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$").replace("\n", "\\n").replace("\t", "\\t").replace("\r", "\\r").replace("\b", "\\b")


def key(lit):
    """The text as the translation table names it: values are {0}, {1} …"""
    out, k = [], 0
    for p in lit.parts:
        if isinstance(p, str): out.append(p if lit.raw else unescape(p))
        else: out.append("{%d}" % k); k += 1
    return "".join(out)
