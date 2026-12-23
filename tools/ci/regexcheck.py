#!/usr/bin/env python3
"""Compiles every Regex("…") in the Kotlin code with ICU, the regex engine Android uses.

Java's engine, which runs the unit tests, accepts patterns that ICU refuses (a bare "}", or "[:" with a later ":]"),
so such a pattern passes every test and crashes on the phone. Text put in with $name or a non-literal part counts as "x";
those patterns only fail on errors that this stand-in cannot cause.
"""
import ctypes
import ctypes.util
import glob
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main")
RULE_SYNTAX, PROPERTY_SYNTAX = 66305, 66308
LIT = re.compile(r'"""(?:.*?)"""(?!")|"(?:[^"\\\n]|\\.)*"', re.S)
START = re.compile(r'(?:\bRegex|Pattern\.compile)\(\s*')
OTHER = re.compile(r'[^,+()]*(\([^()]*(\([^()]*\))?[^()]*\))*[^,+()]*')
PLUS = re.compile(r'\s*\+\s*')
TEMPLATE = re.compile(r'\$\{[^}]*\}|\$[A-Za-z_]\w*')


def icu():
    name = ctypes.util.find_library("icui18n")
    if not name:
        found = sorted(glob.glob("/usr/lib/*/libicui18n.so.*"))
        name = found[0] if found else None
    if not name:
        sys.exit("::error::ICU (libicui18n) not found, can't check the patterns")
    lib = ctypes.CDLL(name)
    ver = re.search(r"\.so\.(\d+)", name).group(1)
    fn = getattr(lib, "uregex_open_" + ver)
    fn.restype = ctypes.c_void_p
    return fn


OPEN = icu()


def error(p):
    b = p.encode("utf-16-le")
    status = ctypes.c_int(0)
    OPEN(ctypes.create_string_buffer(b + b"\0\0"), len(b) // 2, 0, None, ctypes.byref(status))
    return status.value if status.value > 0 else 0


def text(lit):
    """The pattern a Kotlin string literal stands for, and whether something was put in for a template."""
    if lit.startswith('"""'):
        s = lit[3:-3]
    else:
        s = re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), lit[1:-1]).replace("\\$", "\ue000")
        s = re.sub(r"\\(.)", lambda m: {"n": "\n", "t": "\t", "r": "\r", "b": "\b"}.get(m.group(1), m.group(1)), s)
    t = TEMPLATE.sub("x", s)
    return t.replace("\ue000", "$"), t != s


def main():
    assert error(r"\{(\w+)}") and not error(r"\{(\w+)\}"), "ICU does not answer as expected"
    count, bad = 0, 0
    for path in sorted(glob.glob(ROOT + "/**/*.kt", recursive=True)):
        src = open(path, encoding="utf-8").read()
        for m in START.finditer(src):
            at, pattern, guessed = m.end(), "", False
            while True:
                lit = LIT.match(src, at)
                if lit:
                    s, g = text(lit.group(0))
                    pattern += s
                    guessed |= g
                    at = lit.end()
                else:
                    at = OTHER.match(src, at).end()
                    pattern += "x"
                    guessed = True
                plus = PLUS.match(src, at)
                if not plus:
                    break
                at = plus.end()
            count += 1
            e = error(pattern)
            if e and (not guessed or e in (RULE_SYNTAX, PROPERTY_SYNTAX)):
                bad += 1
                line = src.count("\n", 0, m.start()) + 1
                rel = os.path.relpath(path, os.path.join(ROOT, "..", "..", ".."))
                print(f"::error file={rel},line={line}::Android can't compile this pattern (ICU {e}): {pattern[:200]!r}")
    print(f"{count} patterns checked, {bad} refused by Android's engine")
    sys.exit(1 if bad else 0)


main()
