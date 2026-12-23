#!/usr/bin/env python3
"""natives.py <apk> <out version script>: which OpenCV functions are still called after R8 -> list for the linker."""
import sys, pathlib, subprocess, glob, os, re, tempfile, zipfile
tool = sorted(glob.glob(os.environ['ANDROID_HOME'] + '/build-tools/*/dexdump'))[-1]
used = set()
with tempfile.TemporaryDirectory() as d:
    z = zipfile.ZipFile(sys.argv[1])
    for n in z.namelist():
        if n.endswith('.dex'):
            z.extract(n, d); cls = name = None
            for l in subprocess.run([tool, os.path.join(d, n)], capture_output=True, text=True, errors='replace').stdout.splitlines():
                if m := re.search(r"Class descriptor\s*: 'L([^;]+);'", l): cls = m[1]
                elif m := re.search(r"^\s+name\s*: '([^']+)'", l): name = m[1]
                elif 'access' in l and 'NATIVE' in l and cls.startswith('org/opencv/'): used.add((cls, name))
esc = lambda x: x.replace('_', '_1').replace('/', '_')
syms = sorted({'Java_' + esc(c) + '_' + esc(n) for c, n in used})
pathlib.Path(sys.argv[2]).parent.mkdir(exist_ok=True); open(sys.argv[2], 'w').write('{\nglobal:\n  JNI_OnLoad; JNI_OnUnload;\n' + ''.join(f'  {s}; {s}__*;\n' for s in syms) + 'local:\n  *;\n};\n')
print(len(syms), 'functions'); print('\n'.join(syms))
