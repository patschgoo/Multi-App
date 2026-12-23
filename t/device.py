#!/usr/bin/env python3
"""Runs on the emulator: every variant works through the same pictures; then the untouched app is opened and used."""
import subprocess, time, sys, os, re, json, pathlib
P = 'io.github.patschgoo.docsplus'
out = pathlib.Path('results'); out.mkdir(exist_ok=True)
def sh(*a, t=120, ok=True):
    r = subprocess.run(['adb', *a], capture_output=True, text=True, errors='replace', timeout=t)
    if r.returncode and not ok: print('!', a, r.stdout[-300:], r.stderr[-300:], flush=True)
    return r.stdout
sh('root'); time.sleep(4); sh('wait-for-device'); sh('shell', 'setenforce', '0')
print('abis', sh('shell', 'getprop', 'ro.product.cpu.abilist'), 'android', sh('shell', 'getprop', 'ro.build.version.release'), flush=True)
part = sys.argv[3]
if part != 'x':
    for i, f in enumerate(sorted(pathlib.Path('in').iterdir())):
        if i % 2 != int(part): f.unlink()
sh('push', 'in', '/data/local/tmp/', t=300); sh('shell', 'chmod', '-R', '777', '/data/local/tmp/in')
def install(apk):
    sh('uninstall', P)
    r = subprocess.run(['adb', 'install', '--abi', 'arm64-v8a', '-r', apk], capture_output=True, text=True, timeout=300)
    print('install', apk, (r.stdout + r.stderr).strip()[-300:], flush=True)
    return 'Success' in r.stdout
def crash(name):
    log = sh('logcat', '-d', '-v', 'brief'); (out/f'{name}.log').write_text('\n'.join(log.splitlines()[-3000:]))
    bad = [l[:200] for l in sh('logcat', '-d', '-b', 'crash').splitlines() if P in l or 'opencv' in l] + [l[:200] for l in log.splitlines() if re.search(r'UnsatisfiedLinkError|No implementation found', l)]
    print(name, 'crash lines:', bad[:8] or 'none', flush=True); return bad
mode = sys.argv[1]
if len(sys.argv) > 4:
    sh('shell', 'cmd', 'connectivity', 'airplane-mode', 'enable'); sh('shell', 'svc', 'wifi', 'disable'); sh('shell', 'svc', 'data', 'disable'); time.sleep(5)
    print('0- flight mode', sh('shell', 'settings', 'get', 'global', 'airplane_mode_on').strip(), 'ping', sh('shell', 'ping -c 1 -W 3 8.8.8.8 2>&1 | tail -2').strip(), flush=True)
for spec in sys.argv[2:3]:
    name, apk = spec.split('='); apk = f'apks/{apk}.apk'
    if not install(apk): continue
    sh('logcat', '-c')
    if mode == 'measure':
        d = f'/data/data/{P}/files'
        sh('shell', 'am', 'start', '-n', f'{P}/.SelfTest', '--es', 'raw', 'auto,bw'); t0 = time.time()
        while time.time() - t0 < 2400:
            time.sleep(10)
            if 'done' in sh('shell', 'ls', d): break
            if not sh('shell', 'pidof', P).strip(): print('process died'); break
        print(name, 'took', round(time.time() - t0), 's', sh('shell', 'cat', d + '/error.txt 2>/dev/null')[:1500], flush=True)
        (out/name).mkdir(exist_ok=True); sh('pull', d + '/result.json', str(out/name/f'result{part}.json'), ok=False)
        if name in ('base', 'final'): sh('pull', d + '/raw', str(out/name/'raw'), t=600, ok=False)
        crash(name)
    else:
        print(name, 'size on phone', sh('shell', 'du -s -k $(dirname $(pm path ' + P + ' | head -1 | cut -d: -f2)); find $(dirname $(pm path ' + P + ' | head -1 | cut -d: -f2)) -type f | xargs ls -l').strip(), flush=True)
        sh('shell', 'pm', 'grant', P, 'android.permission.CAMERA'); sh('shell', 'pm', 'grant', P, 'android.permission.POST_NOTIFICATIONS')
        def shot(k): (out/f'{name}-{k}.png').write_bytes(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout)
        def dump():
            sh('shell', 'uiautomator', 'dump', '/sdcard/u.xml', t=60); return sh('shell', 'cat', '/sdcard/u.xml')
        def tap(words, wait=4):
            x = dump()
            for w in words:
                m = re.search(r'(?:text|content-desc)="' + w + r'"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
                if m:
                    a = list(map(int, m.groups())); sh('shell', 'input', 'tap', str((a[0]+a[2])//2), str((a[1]+a[3])//2)); time.sleep(wait); print('tapped', w, flush=True); return True
            print('not found', words, re.findall(r'(?:text|content-desc)="([^"]+)"', x)[:40], flush=True); return False
        go = lambda act, w: (sh('shell', 'am', 'start', '-n', f'{P}/.MainActivity', '-a', act), time.sleep(w))
        go('android.intent.action.MAIN', 8); shot('1-start')
        go(P + '.SCAN', 10); shot('2-camera')
        w, h = map(int, re.search(r'(\d+)x(\d+)', sh('shell', 'wm', 'size')).groups())
        for up in (0.90, 0.88, 0.92, 0.86):
            sh('shell', 'input', 'tap', str(w//2), str(int(h*up))); time.sleep(10)
            if '"Done"' in dump(): break
        shot('3-shot'); tap(['Done'], 8)
        tap(['Enhance'], 5); tap(['Color boost'], 6); tap(['Fix'], 3); shot('4-edit')
        tap(['Save'], 6); go(P + '.LAST', 6); tap(['Text'], 12); shot('5-text')
        go(P + '.LAST', 5); tap(['Export'], 5); shot('6-export')
        print(name, 'alive', bool(sh('shell', 'pidof', P).strip()), flush=True); crash(name + '-use')
