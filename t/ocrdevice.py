#!/usr/bin/env python3
"""Both versions take turns on the same emulator, a fresh start each time."""
import subprocess, time, pathlib, sys
P = 'io.github.patschgoo.docsplus'; D = f'/data/data/{P}/files'; out = pathlib.Path('results'); out.mkdir(exist_ok=True)
def sh(*a, t=300): return subprocess.run(['adb', *a], capture_output=True, text=True, errors='replace', timeout=t).stdout
sh('root'); time.sleep(4); sh('wait-for-device'); sh('shell', 'setenforce', '0'); sh('push', 'in', '/data/local/tmp/'); sh('shell', 'chmod', '-R', '777', '/data/local/tmp/in')
order = ['base', 'final'] if int(sys.argv[1]) % 2 else ['final', 'base']
for r in range(3):
    for v in order:
        sh('uninstall', P); sh('install', '--abi', 'arm64-v8a', f'apks/t-{v}.apk'); sh('shell', 'am', 'start', '-n', f'{P}/.SelfTest', '--es', 'ocr', '8'); t = time.time()
        while time.time() - t < 400 and 'done' not in sh('shell', 'ls', D): time.sleep(3)
        sh('pull', D + '/result.json', str(out/f'{v}-{r}.json')); print(v, r, round(time.time() - t), 's', sh('shell', 'cat', D + '/error.txt 2>/dev/null')[:500], flush=True)
