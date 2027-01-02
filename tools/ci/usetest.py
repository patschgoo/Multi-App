#!/usr/bin/env python3
"""Uses the app like a person (picked long-run 20A) and compares pictures of every area (20B).

usetest.py NEW.apk OUTDIR [--old OLD.apk] [--ref REFDIR]

1. with OLD.apk: sets the version before up, writes a task and a note, then updates to NEW.apk: both must still be there
2. closes and opens the app: still there
3. backup into Downloads, wipes the app, restores the backup: still there; so is an event of a phone calendar („Handy-Kalender mitsichern“)
4. takes a picture of every area in German; an empty picture fails, a picture that differs a lot from REFDIR is listed (report.html)
5. opens an area in its own window as a widget does: Back leaves, the area switcher returns to it first, Multi-App stays open
6. cuts out a shared photo, makes a sticker and erases something, with the real models
7. the same pictures in English (en-….png): the start page must show English names
8. on a screen as wide as a usual phone (360 dp), in both languages: opens the areas, every settings page and some windows and measures
   each letter of each text there (words/Words.java): a word split over two lines or a cut-off label fails (picked 2026-12-23, 8B)
9. presses every + button, in Multi-App and in the areas' own windows, and looks whether its menu or page shows (picked 2026-12-25, 3A)
10. opens what widgets, reminders and shortcuts open, with the app closed and with it running (picked 2026-12-25, 3B)
11. photos by day, as one flow without headings and by week, with the button at the top and „Ansicht …“ (picked 2026-12-26)
12. fixed costs, a budget, the Papierkorb for expenses, own repeat rules and very large text (picked 2027-01-02)

The emulator speaks English, so steps 1 to 3 run in the language „Wie das Handy“ picks there; the version before may be German only.

Runs on the emulator only (needs `adb root` to read data.json, so the check looks at what was really saved).
"""
import html, json, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "com.multiapp"
AREAS = ["START", "KALENDER", "AUFGABEN", "NOTIZEN", "DATEIEN", "RECHNER", "UHR", "ARCHIVE", "APPS", "WERKZEUGE", "TRESOR",
         "GALERIE", "BIBLIOTHEK", "MUSIK", "EINSTELLUNGEN"]
TASK, NOTE = "Testaufgabe Milch kaufen", "Testnotiz Geheimrezept"
out = sys.argv[2]
os.makedirs(out, exist_ok=True)


def opt(name):
    return sys.argv[sys.argv.index(name) + 1] if name in sys.argv else None


def adb(*a, binary=False, check=False, timeout=120):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=timeout)
    if check and r.returncode:
        raise SystemExit(f"adb {' '.join(a)} failed: {r.stderr.decode(errors='replace')}")
    return r.stdout if binary else r.stdout.decode(errors="replace")


def sh(cmd, **k):
    return adb("shell", cmd, **k)


def fail(text):
    print(f"::error::{text}")
    shot("fehler")
    raw = dump_raw()
    with open(f"{out}/fehler.xml", "w") as f:
        f.write(raw)
    print("Auf dem Bildschirm: " + " | ".join(html.unescape(s) for s in re.findall(r'(?:text|content-desc)="([^"]+)"', raw)[:80]))
    with open("smoke-logcat.txt", "a") as f:
        f.write(adb("logcat", "-d"))
    raise SystemExit(1)


def step(text):
    print(f"[{time.strftime('%H:%M:%S')}] {text}", flush=True)


def shot(name):
    data = adb("exec-out", "screencap", "-p", binary=True)
    with open(f"{out}/{name}.png", "wb") as f:
        f.write(data)


def log_shot(name):
    """A small copy of the picture in the log as well: the artifacts are not always at hand."""
    shot(name)
    log_img(name, f"{out}/{name}.png")


def log_img(name, path):
    import base64, io
    from PIL import Image
    im = Image.open(path).convert("RGB")
    im.thumbnail((400, 900))
    b = io.BytesIO()
    im.save(b, "JPEG", quality=50)
    print(f"@@IMG {name} {base64.b64encode(b.getvalue()).decode()}", flush=True)


def dump_raw():
    for _ in range(4):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null 2>&1")
        t = sh("cat /sdcard/ui.xml 2>/dev/null")
        if t.startswith("<?xml"):
            return t
        time.sleep(1)
    return ""


def foreign_anr(rows):
    """Where to tap „Wait“ when the emulator's own launcher or system hangs over the app; never for Multi-App itself."""
    title = next((t for t, *_ in rows if t.endswith("isn't responding")), None)
    if title is None or title.startswith("Multi-App"):
        return None
    return next(((x, y, title) for t, d, x, y, ok in rows if ok and t == "Wait"), None)


def nodes():
    r = read_nodes()
    p = foreign_anr(r)
    if p:
        step(f"Vom Emulator, nicht von der App: {p[2]}")
        sh(f"input tap {p[0]} {p[1]}")
        time.sleep(2)
        r = read_nodes()
    return r


def read_nodes():
    t = dump_raw()
    if not t:
        return []
    r = []
    for n in ET.fromstring(t).iter("node"):
        m = re.findall(r"\d+", n.get("bounds", ""))
        if len(m) == 4:
            x1, y1, x2, y2 = map(int, m)
            r.append((n.get("text") or "", n.get("content-desc") or "", (x1 + x2) // 2, (y1 + y2) // 2, y2 > y1 and x2 > x1))
    return r


def find(texts, exact=True):
    texts = [texts] if isinstance(texts, str) else texts
    ns = nodes()
    for want in texts:
        for t, d, x, y, ok in ns:
            if ok and any((s.lower() == want.lower()) if exact else (want.lower() in s.lower()) for s in (t, d) if s):
                return x, y
    return None


def shows(text, wait=20):
    """The app may still be starting: looks again until [wait] seconds are over."""
    end = time.time() + wait
    while time.time() < end:
        if find(text, exact=False):
            return True
        time.sleep(1)
    return False


def tasks_show(where):
    """Aufgaben opens on Mein Tag; the test's task has no day, so it is under Alle."""
    start("AUFGABEN")
    tap(["Alle", "All"], wait=25)
    if not shows(TASK):
        fail(f"Nach dem {where} zeigt Aufgaben die Aufgabe nicht")


def screen():
    """Width and height; the emulator's default screen is small, so swipes must not use fixed places."""
    m = re.findall(r"(\d+)x(\d+)", sh("wm size"))
    return tuple(map(int, m[-1])) if m else (320, 640)


def tap(texts, exact=True, wait=15, scroll=False, need=True):
    end = time.time() + (max(wait, 60) if scroll else wait)
    while time.time() < end:
        p = find(texts, exact)
        if p:
            sh(f"input tap {p[0]} {p[1]}")
            time.sleep(1.2)
            return True
        if scroll:
            w, h = screen()
            sh(f"input swipe {w // 2} {h * 7 // 10} {w // 2} {h * 4 // 10} 400")
        time.sleep(0.8)
    if need:
        fail(f"„{texts}“ nicht gefunden")
    return False


def start(area=None):
    # with these flags (new task, single top, clear top) a running app gets the area; without them it only comes to the front
    sh(f"am start -W -n {PKG}/.MainActivity" + (f" -f 0x34000000 --es open {area}" if area else ""))
    time.sleep(3)


def home():
    sh("input keyevent KEYCODE_HOME")
    time.sleep(2)


def alive(where):
    if not sh(f"pidof {PKG}").strip():
        fail(f"Multi-App läuft nicht mehr: {where}")


def setup():
    """First start: Weiter, Rest überspringen, Los geht's. Nothing to do once the setup was finished."""
    start()
    tap(["Weiter", "Continue"], wait=25)
    tap(["Rest überspringen", "Skip the rest"])
    tap(["Los geht's", "Let's go"], scroll=True)
    time.sleep(2)
    # questions Android asks once (notifications …)
    tap(["Allow", "Zulassen"], wait=3, need=False)


def quick_setup():
    """All six steps of „Schnell“ with every answer for the tiles and „Wechseln zu“ (picked 1C, 2B)."""
    def saved():
        time.sleep(2)
        d = data()
        return set(d["settings"]["hidden"]), d["prefs"]

    def top():
        w, h = screen()
        for _ in range(3):
            sh(f"input swipe {w // 2} {h * 4 // 10} {w // 2} {h * 8 // 10} 300")
        time.sleep(1)

    for _ in range(4):
        tap(["Weiter", "Continue"], wait=25)
    tap(["Alltag", "Everyday"], scroll=True)
    hidden, _ = saved()
    if len(hidden) != 8 or "KALENDER" in hidden:
        fail(f"Einrichtung: „Alltag“ blendet das Falsche aus: {hidden}")
    shot("einrichtung-startseite")
    top()
    tap(["Vorschlag", "Suggestion"])
    hidden, _ = saved()
    if hidden != {"GEWOHNHEITEN"}:
        fail(f"Einrichtung: „Vorschlag“ blendet das Falsche aus: {hidden}")
    tap(["Weiter", "Continue"])
    shot("einrichtung-wechseln")
    for want, texts in ((0, ["Genau wie die Startseite", "Just like the start page"]), (2, ["Selbst wählen", "Choose yourself"])):
        tap(texts, scroll=True)
        _, p = saved()
        if p["switchMode"] != want:
            fail(f"Einrichtung: {texts[0]} ergibt {p['switchMode']}")
    if set(p["switchOff"]) != {"GEWOHNHEITEN"}:
        fail(f"Einrichtung: „Selbst wählen“ beginnt nicht mit der Startseite: {p['switchOff']}")
    shot("einrichtung-selbst")
    top()
    tap(["Vorschlag", "Suggestion"])
    _, p = saved()
    if p["switchMode"] != 2 or len(p["switchOff"]) != 5:
        fail(f"Einrichtung: „Vorschlag“ in „Wechseln zu“: {p['switchMode']} {p['switchOff']}")
    alive("Einrichtung")
    step("Einrichtung „Schnell“: Zusammenstellungen und „Wechseln zu“")


def data():
    sh("sync")
    t = sh(f"cat /data/data/{PKG}/files/data.json")
    try:
        return json.loads(t)
    except ValueError:
        fail(f"data.json ist nicht lesbar: {t[:200]!r}")


def expect(where):
    d = data()
    tasks = [t.get("title") for t in d.get("tasks", [])]
    notes = json.dumps(d.get("notes", []), ensure_ascii=False)
    if TASK not in tasks:
        fail(f"{where}: die Aufgabe fehlt (da sind: {tasks})")
    if NOTE not in notes:
        fail(f"{where}: die Notiz fehlt")
    step(f"OK {where}: Aufgabe und Notiz sind da")


def write_things():
    sh(f"am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{TASK}' -n {PKG}/.ShareAsTasks")
    time.sleep(3)
    tap(["1 importieren", "Import 1"])
    sh(f"am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{NOTE}' -n {PKG}/.ShareAsNote")
    time.sleep(4)
    home()


def docs_ui_save():
    tap(["SAVE", "Save", "SPEICHERN", "Speichern"], wait=20)


CALENDARS = "content://com.android.calendar/calendars"
AS_SYNC = "'" + CALENDARS + "?caller_is_syncadapter=true&account_name=test&account_type=LOCAL'"
EVENTS = "content://com.android.calendar/events"


def phone_event():
    """A calendar of the phone with one event."""
    sh(f"content insert --uri {AS_SYNC} --bind account_name:s:test --bind account_type:s:LOCAL --bind name:s:Test --bind calendar_displayName:s:Testkalender"
       " --bind calendar_color:i:255 --bind calendar_access_level:i:700 --bind ownerAccount:s:test --bind visible:i:1 --bind sync_events:i:1")
    m = re.search(r"_id=(\d+)", sh(f"content query --uri {CALENDARS} --projection _id --where \"account_name='test'\""))
    if not m:
        fail("Der Testkalender lässt sich nicht anlegen")
    day = int(time.time()) * 1000 + 30 * 86_400_000
    sh(f"content insert --uri {EVENTS} --bind calendar_id:i:{m[1]} --bind title:s:Zahnarzt --bind dtstart:l:{day} --bind dtend:l:{day + 3_600_000} --bind eventTimezone:s:Europe/Berlin")
    if phone_events() != 1:
        fail("Der Termin im Testkalender fehlt")


def phone_events():
    return len(re.findall(r"^Row:", sh(f"content query --uri {EVENTS} --projection _id --where \"title='Zahnarzt' AND deleted=0\""), re.M))


def backup_and_restore():
    sh("rm -f /sdcard/Download/Multi-App-*.zip")
    phone_event()
    start("EINSTELLUNGEN")
    tap(["Sicherung", "Backup"], scroll=True)
    tap(["Handy-Kalender mitsichern", "Include phone calendars"], scroll=True)
    w, h = screen()
    for _ in range(6):
        sh(f"input swipe {w // 2} {h * 4 // 10} {w // 2} {h * 8 // 10} 300")
    tap(["Jetzt sichern", "Back up now"], scroll=True)
    docs_ui_save()
    for _ in range(30):
        time.sleep(1)
        size = sh("stat -c %s /sdcard/Download/Multi-App-*.zip 2>/dev/null").strip()
        if size.isdigit() and int(size) > 500:
            break
    else:
        fail("Die Sicherung wurde nicht geschrieben")
    step(f"Sicherung geschrieben: {size} Bytes")
    time.sleep(2)
    sh(f"content delete --uri {EVENTS} --where \"title='Zahnarzt'\"")
    if phone_events():
        fail("Der Termin im Testkalender lässt sich nicht löschen")
    sh(f"pm clear {PKG}")
    grant()
    start()
    quick_setup()
    sh(f"pm clear {PKG}")
    grant()
    start()
    tap(["Aus Sicherung wiederherstellen", "Restore from backup"], wait=25, scroll=True)
    time.sleep(3)
    if not find("Multi-App-", exact=False):
        tap(["Show roots", "Navigation anzeigen"], need=False, wait=5)
        tap(["Downloads", "Download"], need=False, wait=5)
    # the file itself, not its „Preview the file …“ button
    name = sh("ls /sdcard/Download/ | grep -E '^Multi-App-(Sicherung|Backup)-'").strip().splitlines()[0]
    tap(name)
    tap(["Wiederherstellen", "Restore"], wait=30)
    time.sleep(5)
    tap(["Los geht's", "Let's go"], wait=8, need=False)
    if not find(["Eintragen", "Add"]):
        tap(["Los geht's", "Let's go"], scroll=True, need=False)
    shot("handy-kalender")
    tap(["Eintragen", "Add"])
    time.sleep(3)
    if phone_events() != 1:
        fail(f"Termin aus dem Handy-Kalender: {phone_events()} statt 1 nach dem Wiederherstellen")
    step("Handy-Kalender: Termin gesichert und wieder eingetragen")
    # the pictures below are compared with older ones
    sh(f"content delete --uri {EVENTS} --where \"title='Zahnarzt'\"")
    sh(f"content delete --uri {AS_SYNC} --where \"account_name='test'\"")
    home()
    expect("nach dem Wiederherstellen")


def grant():
    for p in ["POST_NOTIFICATIONS", "READ_CALENDAR", "WRITE_CALENDAR", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "READ_MEDIA_AUDIO", "CAMERA", "READ_CONTACTS"]:
        sh(f"pm grant {PKG} android.permission.{p} 2>/dev/null")
    sh(f"appops set {PKG} MANAGE_EXTERNAL_STORAGE allow")


def language(pick):
    """Sets „Sprache der App“ like the settings do: DE, EN or AUTO."""
    sh(f"am force-stop {PKG}")
    d = f"/data/data/{PKG}/shared_prefs"
    xml = f"<map><string name='pick'>{pick}</string></map>"
    sh(f"o=$(stat -c %u:%g {d}); echo \"{xml}\" > {d}/language.xml; chown $o {d}/language.xml; chmod 660 {d}/language.xml; restorecon {d}/language.xml")


def english():
    """Every area once more in English."""
    language("EN")
    start()
    if not shows("Calendar") or find("Kalender"):
        fail("Die Startseite ist nicht auf Englisch")
    for a in AREAS:
        if a != "START":
            start(a)
        time.sleep(1)
        alive(f"{a} auf Englisch")
        shot(f"en-{a}")
    step("Englisch: alle Bereiche geöffnet")


def pictures(ref):
    from PIL import Image, ImageChops
    odd, last = [], None
    for a in AREAS:
        if a == "START":
            sh(f"am force-stop {PKG}")
            start()
        else:
            start(a)
        time.sleep(2)
        alive(a)
        shot(a)
        im = Image.open(f"{out}/{a}.png").convert("L")
        w, h = im.size
        im = im.crop((0, h // 14, w, h - h // 14)).resize((135, 270))
        if last is not None and max(ImageChops.difference(im, last).histogram()[25:]) == 0:
            fail(f"{a}: zeigt dasselbe wie der Bereich davor, wurde also nicht geöffnet")
        last = im
        hist = im.histogram()
        if max(hist) > 0.995 * sum(hist):
            fail(f"{a}: der Bildschirm ist leer")
        if ref and os.path.exists(f"{ref}/{a}.png"):
            o = Image.open(f"{ref}/{a}.png").convert("L")
            o = o.crop((0, h // 14, w, h - h // 14)).resize((135, 270))
            d = ImageChops.difference(im, o).histogram()
            part = sum(d[25:]) / sum(d)
            if part > 0.12:
                odd.append((a, part))
    rows = "".join(f"<tr><td>{html.escape(a)} · {p:.0%} anders</td><td><img src='vorher/{a}.png' width=300></td><td><img src='{a}.png' width=300></td></tr>" for a, p in odd)
    with open(f"{out}/report.html", "w") as f:
        f.write(f"<meta charset=utf-8><title>Bereiche im Vergleich</title><table><tr><th>Bereich<th>vorher<th>jetzt</tr>{rows}</table>" + ("" if rows else "<p>Keine großen Unterschiede.</p>"))
    if odd:
        os.makedirs(f"{out}/vorher", exist_ok=True)
        for a, _ in odd:
            subprocess.run(["cp", f"{ref}/{a}.png", f"{out}/vorher/{a}.png"])
            log_img(f"{a}-vorher", f"{ref}/{a}.png")
            log_img(f"{a}-jetzt", f"{out}/{a}.png")
        print("::warning::Sieht anders aus als in der Version davor (gewollt? report.html im Artefakt bilder): " + ", ".join(f"{a} {p:.0%}" for a, p in odd))
    step(f"{len(AREAS)} Bilder, {len(odd)} deutlich anders")


def front():
    """The activity in front, e.g. „com.multiapp/.AreaActivity“."""
    m = re.search(r"topResumedActivity=.*? ([\w.]+/[\w.$]+)", sh("dumpsys activity activities"))
    return m[1] if m else ""


def in_front(want, where, wait=15):
    """[want]: the end of the activity's name, or None when no window of Multi-App may be in front."""
    end = time.time() + wait
    while time.time() < end:
        f = front()
        if (not f.startswith(PKG + "/")) if want is None else f == f"{PKG}/.{want}":
            return
        time.sleep(1)
    fail(f"{where}: vorne ist {front()}")


def back():
    sh("input keyevent KEYCODE_BACK")
    time.sleep(2)


def own_window():
    """An area opened by a widget runs like an app of its own (mockup 2026-12-22, picks 1B 3A 4A 5A)."""
    def area(m):
        # as data/AreaWin.kt does it: new task and new document
        sh(f"am start -W -n {PKG}/.AreaActivity -a com.multiapp.AREA -d multiapp://area/{m} -f 0x10080000 --es open {m}")
        time.sleep(3)

    start("RECHNER")
    home()
    area("GALERIE")
    in_front("AreaActivity", "Galerie im eigenen Fenster")
    shot("fenster-galerie")
    sh("input keyevent KEYCODE_APP_SWITCH")
    time.sleep(3)
    shot("fenster-letzte-apps")
    home()
    area("GALERIE")
    back()
    in_front(None, "Zurück in der Galerie beendet sie nicht")
    area("GALERIE")
    tap(["Modul wechseln", "Switch module"])
    tap("Notizen")
    back()
    in_front("AreaActivity", "Zurück nach dem Wechseln")
    back()
    in_front(None, "Zurück aus dem ersten Bereich")
    # the area's own symbol in the app list
    sh(f"pm enable {PKG}/com.multiapp.Area_UHR")
    time.sleep(2)
    sh(f"am start -n {PKG}/com.multiapp.Area_UHR")
    in_front("AreaActivity", "Eigenes Symbol der Uhr")
    back()
    in_front(None, "Zurück in der Uhr")
    start()
    in_front("MainActivity", "Multi-App nach den Fenstern")
    sh(f"pm default-state {PKG}/com.multiapp.Area_UHR")
    alive("eigene Fenster")
    step("Eigene Fenster: Zurück beendet, Wechseln führt erst zurück")


def switcher():
    """The pencil in „Wechseln zu“ takes an area out of the list and puts it back (mockup 2026-12-23, pick 2C)."""
    def pencil(area):
        tap("Bereiche wählen")
        tap(area)
        tap("Fertig")

    start("RECHNER")
    tap("Modul wechseln")
    if not find("Kalender"):
        fail("„Wechseln zu“ zeigt den Kalender nicht")
    pencil("Kalender")
    if find("Kalender"):
        fail("Der Kalender steht noch in „Wechseln zu“")
    shot("wechseln-eigene")
    pencil("Kalender")
    if not find("Kalender"):
        fail("Der Kalender kommt nicht zurück")
    # hold and drag (picked 2026-12-23, 1A)
    tap("Bereiche wählen")
    a, b = find("Notizen"), find("Aufgaben")
    sh(f"input draganddrop {a[0]} {a[1]} {b[0]} {b[1]} 1500")
    time.sleep(1.5)
    shot("wechseln-gezogen")
    n = find("Notizen")
    if n is None or abs(n[0] - b[0]) > 8 or abs(n[1] - b[1]) > 8:
        fail(f"Notizen lässt sich nicht an die Stelle von Aufgaben ziehen: {a} nach {b}, jetzt {n}")
    tap("Fertig")
    n, a = find("Notizen"), find("Aufgaben")
    if n is None or a is None or (n[1] // 20, n[0]) > (a[1] // 20, a[0]):
        fail(f"„Wechseln zu“ hat die neue Reihenfolge nicht: Notizen {n}, Aufgaben {a}")
    tap("Notizen")
    alive("Wechseln zu")
    step("Wechseln zu: eigene Auswahl mit dem Stift, Reihenfolge durch Ziehen")


def grips():
    """The ⠿ on the screen, from top to bottom, as (y, x)."""
    return sorted((y, x) for t, d, x, y, ok in nodes() if ok and d == "Verschieben")


def handles():
    """The ⠿ at the right end of a row moves it (picked 2026-12-23, 4A and 5A+B)."""
    start("EINSTELLUNGEN")
    tap("Werkzeuge", scroll=True)
    tap("Werkzeuge anpassen", scroll=True)
    g = grips()
    if len(g) < 3:
        fail(f"Werkzeuge anpassen: Griffe {g}")

    def first():
        return min((abs(y - g[0][0]), t) for t, d, x, y, ok in nodes() if ok and t and x < g[0][1])[1]

    was = first()
    sh(f"input swipe {g[0][1]} {g[0][0]} {g[2][1]} {g[2][0]} 1200")
    time.sleep(1.5)
    shot("griff-werkzeuge")
    if first() == was:
        fail(f"Der Griff verschiebt „{was}“ nicht")
    tap("Fertig")
    # a list that only builds the rows on the screen works differently: three places in the world clock
    cities = ("Abu Dhabi", "Accra", "Adelaide")
    start("UHR")
    tap("Weltuhr")
    for q in cities:
        tap(["Ort", "+ Ort"])
        if not shows("Stadt oder Zeitzone"):
            fail("Die Ortsliste geht nicht auf")
        if q == cities[-1]:
            # once by typing: the search box has the same word, the row is below it
            tap("Stadt oder Zeitzone")
            sh(f"input text {q}")
            time.sleep(1.5)
            hit = sorted((y, x) for t, d, x, y, ok in nodes() if ok and t == q)
            if len(hit) < 2:
                fail(f"{q} steht nicht in der Ortsliste")
            sh(f"input tap {hit[-1][1]} {hit[-1][0]}")
            time.sleep(1.5)
        else:
            tap(q)
    if not find("Ort"):
        fail("Nach dem Suchen eines Orts fehlt der Knopf „Ort“")
    w, h = screen()
    sh(f"input swipe {w // 2} {h * 7 // 10} {w // 2} {h * 3 // 10} 400")
    time.sleep(1.5)

    def places():
        return [t for y, t in sorted((y, t) for t, d, x, y, ok in nodes() if ok and t in cities)]

    g, was = grips(), places()
    if len(g) < 2 or len(was) < 2:
        fail(f"Weltuhr: Griffe {g}, Orte {was}")
    sh(f"input swipe {g[0][1]} {g[0][0]} {g[1][1]} {g[1][0] + 10} 1200")
    time.sleep(1.5)
    shot("griff-weltuhr")
    if places()[:2] == was[:2]:
        fail(f"Weltuhr: der Griff verschiebt nicht: {was}")
    alive("Griffe")
    step("Griffe: Zeilen gezogen, in den Einstellungen und in der Weltuhr")


def cutting():
    """Background eraser, erasing and stickers with the real models on the phone (picked 2026-12-23), from a shared photo."""
    import gzip
    from PIL import Image, ImageDraw, ImageFilter
    im = Image.linear_gradient("L").resize((900, 1200)).point(lambda v: 90 + v // 4).convert("RGB")
    d = ImageDraw.Draw(im)
    for k in range(60):  # a lit orange ball, and a small blue one at the top left
        d.ellipse((230 + k, 380 + k, 670 - 2 * k, 820 - 2 * k), fill=(200 + k // 2, 80 + 2 * k, 20 + k))
    d.ellipse((60, 90, 160, 190), fill=(20, 60, 200))
    im.filter(ImageFilter.GaussianBlur(1)).save("/tmp/testfoto.jpg", quality=94)
    adb("push", "/tmp/testfoto.jpg", "/sdcard/Pictures/testfoto.jpg", check=True)
    sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/testfoto.jpg")
    uri = ""
    for _ in range(20):
        sh("content call --uri content://media --method scan_volume --arg external_primary")
        m = re.search(r"_id=(\d+)", sh("content query --uri content://media/external/images/media --projection _id --where \"_display_name='testfoto.jpg'\""))
        if m:
            uri = f"content://media/external/images/media/{m.group(1)}"
            break
        time.sleep(1)
    if not uri:
        fail("Das Testfoto ist nicht in der Medienliste")

    def share(what):
        sh(f"am start -W -a android.intent.action.SEND -t image/jpeg --eu android.intent.extra.STREAM {uri} --grant-read-uri-permission -n {PKG}/.ShareFiles")
        time.sleep(3)
        tap(what)

    def newest(folder):
        return sh(f"ls -t {folder} 2>/dev/null").split()

    def ready(word, wait=90):
        """until the word over the page („… wird gesucht“) is gone"""
        end = time.time() + wait
        time.sleep(1.5)
        while time.time() < end:
            if not find(word, exact=False):
                return
            time.sleep(1.5)
        fail(f"„{word}“ geht nicht weg")

    def on_board(px, py):
        """where a pixel of the photo is on the screen: it stands in the middle of the board, whose size the hint below gives away"""
        hint = find("Tippe auf alles", exact=False)
        if not hint:
            fail("Freistellen: das Motiv ist weg")
        dens = int((re.findall(r"\d+", sh("wm density")) or ["160"])[-1]) / 160
        top, bottom = 84 * dens, hint[1] - 16 * dens
        k = min((bottom - top) / 1200, screen()[0] / 900) * .96
        return screen()[0] / 2 + (px - 450) * k, (top + bottom) / 2 + (py - 600) * k

    share("Freistellen")
    tap("Fertig", wait=30)
    tap("Auto", wait=30)
    ready("wird gesucht")
    shot("frei-auto")
    if not shows("Tippe auf alles", 5):
        fail("Auto findet kein Motiv")
    # beside the ball the squares of the ground must show; in the photo itself it is one even grey
    x, y = map(int, on_board(760, 330))
    sh("screencap -p /sdcard/frei.png")
    adb("pull", "/sdcard/frei.png", "/tmp/frei.png", check=True)
    lo, hi = Image.open("/tmp/frei.png").convert("L").crop((x - 25, y - 25, x + 25, y + 25)).getextrema()
    if hi - lo < 12:
        fail(f"Freistellen: der Hintergrund ist auf der Seite noch da (Helligkeit {lo} bis {hi})")
    tap("Weiter")
    time.sleep(3)
    shot("frei-kanten")
    tap("Weiter")
    tap("Speichern")
    time.sleep(2)
    shot("frei-speichern")
    low = max((y, x) for t, d, x, y, ok in nodes() if ok and t == "Speichern")  # the button, not the title
    sh(f"input tap {low[1]} {low[0]}")
    ready("Einen Moment")
    got = newest("/sdcard/Pictures/Bearbeitet")
    if not got or not got[0].endswith(".png"):
        fail(f"Freigestelltes Bild nicht im Album „Bearbeitet“: {got}")
    adb("pull", f"/sdcard/Pictures/Bearbeitet/{got[0]}", f"{out}/frei-ergebnis.png", check=True)
    r = Image.open(f"{out}/frei-ergebnis.png")
    a = r.convert("RGBA").getchannel("A")
    w, h = r.size
    if not (330 < w < 560 and 330 < h < 560) or a.getpixel((w // 2, h // 2)) < 250 or a.getpixel((2, 2)) > 10:
        fail(f"Freistellen: Ergebnis {w} × {h}, Mitte {a.getpixel((w // 2, h // 2))}, Ecke {a.getpixel((2, 2))}")
    tap("Fertig")
    step(f"Freistellen: Kugel mit {w} × {h} Pixeln, durchsichtig drumherum")

    # the optional model „Genauer antippen“ as the app would load it
    with gzip.open("extra-models/mobile-sam.mapk.gz") as z, open("/tmp/mobile-sam.mapk", "wb") as f:
        f.write(z.read())
    m = f"/data/data/{PKG}/files/models"
    sh(f"mkdir -p {m}")
    adb("push", "/tmp/mobile-sam.mapk", f"{m}/mobile-sam.mapk", check=True)
    sh(f"chown -R $(stat -c %u:%g /data/data/{PKG}/files) {m}; chmod 700 {m}; chmod 600 {m}/mobile-sam.mapk; restorecon -R {m}")
    share("Freistellen")
    tap("Fertig", wait=30)
    tap("Auto", wait=30)
    ready("wird gesucht")
    tap("Genauer antippen")
    raw = dump_raw()
    if "einmal geladen" in raw and "Genauer antippen" in raw and "(18 MB)" in raw:
        fail("Das Modell für „Genauer antippen“ wird nicht gefunden")
    sw, sh_ = screen()
    adb("logcat", "-d", "-t", "1")
    t0 = time.time()
    x, y = on_board(110, 140)  # the small ball
    sh(f"input tap {int(x)} {int(y)}")
    ready("wird gesucht", 120)
    shot("frei-genauer")
    step(f"Genauer antippen: {time.time() - t0:.0f} s")
    if not find("Motiv 2", exact=False) and "Motiv 2" not in dump_raw():
        print("::warning::Genauer antippen: kein zweites Motiv auf der Seite (Bild frei-genauer.png ansehen)")
    alive("Genauer antippen")
    back()
    tap("Später", need=False, wait=5)

    share("Als Sticker")
    tap("Fertig", wait=30)
    tap("Auto", wait=30)
    ready("wird gesucht")
    tap("Weiter")
    time.sleep(3)
    tap("Weiter")
    ready("vorbereitet")
    shot("sticker-machen")
    tap("Fertig", wait=30)
    ready("wird gespeichert")
    time.sleep(2)
    shot("sticker-pakete")
    if not [f for f in newest(f"/data/data/{PKG}/files/stickers") if f.endswith(".webp")]:
        fail("Der Sticker wurde nicht gespeichert")
    if not newest("/sdcard/Pictures/Sticker"):
        fail("Das Album „Sticker“ ist leer")
    step("Sticker: gemacht, im Paket und im Album")
    back()

    # erasing: any photo of the chooser, a stroke in the middle
    start("WERKZEUGE")
    tap("Freistellen", scroll=True)
    tap("Etwas entfernen")
    tap("Foto wählen")
    time.sleep(3)
    shot("entfernen-wahl")
    for y in (.45, .35, .55):
        sh(f"input tap {int(sw * .2)} {int(sh_ * y)}")
        time.sleep(2)
        tap("Fertig", wait=2, need=False)
        if shows("Übermalen, was weg soll. ", 6):
            break
    else:
        fail("Etwas entfernen: das Foto öffnet nicht")
    sh(f"input swipe {int(sw * .4)} {int(sh_ * .4)} {int(sw * .6)} {int(sh_ * .44)} 500")
    time.sleep(1)
    shot("entfernen-markiert")
    if not find("Rot kommt weg", exact=False):
        fail("Etwas entfernen: der Strich wird nicht rot")
    # the button, not the title of the page
    p = max((x, y) for t, d, x, y, ok in nodes() if ok and t == "Entfernen")
    sh(f"input tap {p[0]} {p[1]}")
    ready("Wird entfernt", 120)
    shot("entfernen-fertig")
    if not shows("Entfernt. ", 5):
        fail("Etwas entfernen hat nicht geklappt")
    alive("Entfernen")
    crashes()
    step("Etwas entfernen: gemalt und ergänzt")


def words_tool():
    """Builds words/Words.java and puts it on the emulator; it runs there like „uiautomator dump“."""
    import glob
    sdk = os.environ["ANDROID_HOME"]
    newest = lambda g: max(glob.glob(g), key=lambda f: [int(x) for x in re.findall(r"\d+", os.path.basename(os.path.dirname(f)))])
    android = newest(f"{sdk}/platforms/android-*/android.jar")
    d8 = newest(f"{sdk}/build-tools/*/d8")
    os.makedirs("/tmp/words", exist_ok=True)
    for c in (["javac", "-source", "17", "-target", "17", "-classpath", android, "-d", "/tmp/words", "tools/ci/words/Words.java"],
              [d8, "--lib", android, "--min-api", "29", "--output", "/tmp/words/words.jar", "/tmp/words/Words.class"]):
        q = subprocess.run(c, capture_output=True, text=True)
        if q.returncode:
            fail(f"Wörter messen: {' '.join(c[:1])}: {(q.stdout + q.stderr)[-1500:]}")
    adb("push", "/tmp/words/words.jar", "/data/local/tmp/words.jar", check=True)


#: the pages of the settings (screens/SettingsHub.kt), German
PAGES = re.findall(r'SetGroup\("\w+", "([^"]+)"', open("app/src/main/java/com/multiapp/screens/SettingsHub.kt", encoding="utf-8").read())


def words():
    """Is a word split or a label cut off anywhere, on a screen 360 dp wide?"""
    w = json.load(open("tools/lang/en.json", encoding="utf-8"))
    # labels the app writes itself; names of files, events … may end with „…“
    own = {x for k, v in w["all"].items() if "{" not in k for x in (k, v) if len(x) <= 24}
    words_tool()
    sh("wm size 720x1560; wm density 320")
    bad, seen, count = [], set(), 0

    def look(where, scrolls=0):
        nonlocal count
        o = sh(f"CLASSPATH=/system/framework/uiautomator.jar:/data/local/tmp/words.jar app_process / Words {scrolls} 2>&1", timeout=180)
        n = re.search(r"^TEXTS\t(\d+)", o, re.M)
        if not n:
            fail(f"Wörter messen geht nicht ({where}): {o[-1500:]}")
        count += int(n[1])
        new = False
        for l in o.splitlines():
            x = l.split("\t")
            if len(x) == 3 and (x[0] == "SPLIT" or x[0] == "CUT" and x[1] in own) and tuple(x) not in seen:
                seen.add(tuple(x))
                new = True
                bad.append(f"{where}: " + (f"„{x[1]}“ ist getrennt: {x[2]}" if x[0] == "SPLIT" else f"„{x[1]}“ ist abgeschnitten, zu sehen ist „{x[2]}“"))
        if new:
            shot("wort-" + re.sub(r"\W+", "-", where))

    for lang in ("DE", "EN"):
        language(lang)
        t = (lambda x: x) if lang == "DE" else (lambda x: w["files"].get("SettingsHub.kt", {}).get(x, w["all"].get(x, x)))
        start()
        time.sleep(2)
        look(f"{lang} Startseite")
        for a in AREAS[1:]:
            start(a)
            look(f"{lang} {a}", 2)
            alive(a)
        # the + of the areas and what it opens
        for a, name in (("KALENDER", "Termin"), ("AUFGABEN", "Aufgabe"), ("NOTIZEN", "Notiz"), ("UHR", "Wecker")):
            start(a)
            if tap(t(name), wait=4, need=False):
                look(f"{lang} {a} {name}", 1)
                back()
        start("EINSTELLUNGEN")
        tap(t("Alles"), wait=5, need=False)
        opened = 0
        for page in PAGES:
            start("EINSTELLUNGEN")
            if tap(t(page), wait=1, need=False) or tap_down(t(page)):
                opened += 1
                look(f"{lang} Einstellungen {page}", 8)
                alive(page)
                back()
        if opened < len(PAGES) - 3:
            fail(f"Wörter messen: nur {opened} von {len(PAGES)} Einstellungsseiten gingen auf")
    sh("wm size reset; wm density reset")
    step(f"Wörter: {count} Texte gemessen, {len(bad)} getrennt oder abgeschnitten")
    with open(f"{out}/woerter.txt", "w") as f:
        f.write("\n".join(bad))
    # GitHub shows only the first ten errors of a step: several findings in each
    for i in range(0, len(bad), 20):
        print("::error::" + "%0A".join(b.replace("%", "%25") for b in bad[i:i + 20]))
    if bad:
        raise SystemExit(1)


def tap_down(text):
    """Taps [text] further down the page."""
    w, h = screen()
    for _ in range(5):
        sh(f"input swipe {w // 2} {h * 7 // 10} {w // 2} {h * 4 // 10} 400")
        time.sleep(1)
        p = find(text)
        if p:
            sh(f"input tap {p[0]} {p[1]}")
            time.sleep(1.2)
            return True
    return False


def crashes():
    log = adb("logcat", "-d")
    with open("smoke-logcat.txt", "w") as f:
        f.write(log)
    for m in re.finditer(r"FATAL EXCEPTION.*\n(?:.*\n){0,25}", log):
        if PKG in m.group(0):
            print("::error::" + m.group(0).replace("\n", "%0A")[:3000])
            raise SystemExit(1)
    if f"ANR in {PKG}" in log:
        fail("„App reagiert nicht“ im Protokoll")


def token():
    """The secret that marks Multi-App's own intents (data/OwnIntents.kt); without it a task for an area is ignored."""
    m = re.search(r'name="token">(\w+)<', sh(f"cat /data/data/{PKG}/shared_prefs/intents.xml"))
    if not m:
        fail("Das Kennzeichen der eigenen Intents fehlt")
    return m[1]


def ask(area, action=None, own=True):
    """Opens an area as a widget does ([own]: in its own window), with a task for it."""
    task = f" --es action '{action}' --es multiapp.token {token()}" if action else ""
    if own:
        sh(f"am start -W -n {PKG}/.AreaActivity -a com.multiapp.AREA -d multiapp://area/{area} -f 0x10080000 --es open {area}{task}")
    else:
        sh(f"am start -W -n {PKG}/.MainActivity -f 0x34000000 --es open {area}{task}")
    time.sleep(2)


def plus(word):
    """Presses the + button: its symbol is called like its word, and it is the lowest one of that name."""
    end = time.time() + 15
    while time.time() < end:
        c = [(y, x) for t, d, x, y, ok in nodes() if ok and d == word]
        if c:
            sh(f"input tap {max(c)[1]} {max(c)[0]}")
            time.sleep(1.5)
            return
        time.sleep(1)
    fail(f"Der Plus-Knopf „{word}“ fehlt")


def expect_page(texts, where, wait=12, stop=True):
    """[stop] False only notes in the log what is missing, so one run names every broken place; the caller fails at the end."""
    texts = [texts] if isinstance(texts, str) else texts
    end = time.time() + wait
    while time.time() < end:
        shown = [s for t, d, x, y, ok in nodes() if ok for s in (t, d) if s]
        if all(any(w.lower() in s.lower() for s in shown) for w in texts):
            return True
        time.sleep(1)
    text = f"{where}: {texts} ist nicht zu sehen"
    if stop:
        fail(text)
    print(f"::error::{text}")
    print("Auf dem Bildschirm: " + " | ".join(shown[:60]), flush=True)
    return False


def plus_buttons():
    """Every + button (picked 2026-12-25, 3A): from 21 to 25 December the menus behind them opened invisibly."""
    def leave():
        sh(f"am force-stop {PKG}")

    for own in (False, True):
        where = "im eigenen Fenster" if own else "in Multi-App"
        # the areas whose + opens a menu
        ask("NOTIZEN", own=own)
        plus("Notiz")
        expect_page(["Checkliste", "Zeichnung"], f"+ Notiz {where}")
        shot("plus-notiz" + ("-fenster" if own else ""))
        tap("Notiz")
        expect_page("Titel", f"+ Notiz › Notiz {where}")
        leave()
        for area, action, word, shows_, then in (
                ("NOTIZEN", None, "Notiz", "Aus Vorlage", ("Checkliste", "Eintrag hinzufügen")),
                ("DATEIEN", "dir:/storage/emulated/0", "Neu", "Neue Datei", ("Neuer Ordner", "Abbrechen")),
                ("WERKZEUGE", "ausgaben", "Ausgabe", "Foto vom Beleg", ("Selbst eintragen", "Betrag")),
                ("WERKZEUGE", "karten:", "Karte", "Karte scannen", ("Nummer eintippen", "Name"))):
            ask(area, action, own)
            plus(word)
            expect_page(shows_, f"+ {word} {where}")
            tap(then[0])
            expect_page(then[1], f"+ {word} › {then[0]} {where}")
            leave()
        # the ones that open their page at once
        for area, action, word, then in (("AUFGABEN", None, "Aufgabe", "Hinzufügen"), ("KALENDER", None, "Termin", "Speichern"),
                                         ("UHR", "tab:0", "Wecker", "Abbrechen"), ("UHR", "tab:1", "Ort", "Stadt oder Zeitzone"),
                                         ("GEWOHNHEITEN", None, "Gewohnheit", "Speichern")):
            ask(area, action, own)
            plus(word)
            expect_page(then, f"+ {word} {where}")
            leave()
    start()
    plus("Hinzufügen")
    expect_page(["Checkliste", "Menü anpassen"], "+ auf der Startseite")
    tap("Notiz")
    expect_page("Titel", "+ auf der Startseite › Notiz")
    leave()
    # the Tresor needs a password first
    ask("TRESOR")
    for field in ("Passwort (mind. 4 Zeichen)", "Passwort wiederholen"):
        tap(field)
        sh("input text test1234")
        time.sleep(1)
        if "mInputShown=true" in sh("dumpsys input_method"):
            back()
    tap("Tresor anlegen", scroll=True)
    plus("Hinzufügen")
    expect_page(["Zugangsdaten", "Foto aufnehmen"], "+ Hinzufügen im Tresor")
    leave()
    crashes()
    step("Plus-Knöpfe: alle gedrückt, jedes Menü ist zu sehen")


def deleted_names():
    """A deleted file frees its name in Android's list, which browsers ask before a download (picked 2026-12-26, 1A and 2A)."""
    d = "/storage/emulated/0/Download"

    def listed(name):
        return name in sh(f"content query --uri content://media/external/downloads --projection _display_name --where \"_display_name LIKE '{name}'\"")

    def index(path):
        sh(f"am force-stop {PKG}; content call --uri content://media --method scan_file --arg {path}")
        end = time.time() + 20
        while not listed(path.rsplit("/", 1)[1]):
            if time.time() > end:
                fail(f"Android führt {path} nicht")
            time.sleep(1)

    def gone(name, where):
        end = time.time() + 20
        while listed(name):
            if time.time() > end:
                fail(f"{where}: Android hält den Namen „{name}“ weiter für vergeben")
            time.sleep(1)

    # deleted in the app: the name is free, the bin still shows it and puts it back
    sh(f"mkdir -p {d}; echo probe > {d}/Probe.zip")
    index(f"{d}/Probe.zip")
    ask("DATEIEN", f"dir:{d}", own=False)
    p = find("Probe.zip") or find("Probe.zip", exact=False)
    if not p:
        fail("Probe.zip fehlt im Download-Ordner")
    sh(f"input swipe {p[0]} {p[1]} {p[0]} {p[1]} 900")
    time.sleep(1.5)
    tap("In den Papierkorb")
    gone("Probe.zip", "Nach dem Löschen")
    if sh(f"ls {d}/Probe.zip 2>/dev/null").strip():
        fail("Probe.zip liegt noch im Download-Ordner")
    ask("DATEIEN", "trash", own=False)
    if not shows("Probe.zip"):
        fail("Der Papierkorb zeigt den richtigen Namen nicht")
    shot("papierkorb-name")
    tap("Probe.zip", exact=False)
    tap("Wiederherstellen")
    time.sleep(2)
    if sh(f"cat {d}/Probe.zip").strip() != "probe":
        fail("Probe.zip kam nicht unter seinem Namen zurück")
    # a file that left behind the app's back (or was deleted by a version before this one): free after the next start
    sh(f"am force-stop {PKG}; echo probe > {d}/Alt.zip")
    index(f"{d}/Alt.zip")
    low = d.replace("/storage/emulated", "/data/media")
    sh(f"mv {low}/Alt.zip {low}/../.Papierkorb-MultiApp/Alt.zip")
    if not listed("Alt.zip"):
        fail("Der Test selbst: Alt.zip sollte in Androids Liste noch stehen")
    start()
    gone("Alt.zip", "Nach dem Start")
    # a number that is no longer needed goes with one tap
    sh(f"am force-stop {PKG}; rm {d}/Probe.zip; echo probe > '{d}/Probe (2).zip'")
    ask("DATEIEN", f"dir:{d}", own=False)
    expect_page("Name wieder frei", "Karte im Download-Ordner")
    shot("name-wieder-frei")
    tap("Umbenennen")
    time.sleep(2)
    if sh(f"cat {d}/Probe.zip").strip() != "probe":
        fail("„Umbenennen“ auf der Karte hat die Nummer nicht entfernt")
    sh(f"am force-stop {PKG}; rm -f {d}/Probe.zip")
    crashes()
    step("Papierkorb: gelöschte Namen sind frei, die Karte nimmt Nummern weg")


def targets():
    """What widgets, reminders and shortcuts open (picked 2026-12-25, 3B): each once with the app closed and once with it running."""
    from PIL import Image
    note = next(n["id"] for n in data()["notes"] if NOTE in json.dumps(n, ensure_ascii=False))
    task = next(t["id"] for t in data()["tasks"] if t["title"] == TASK)
    # an event of the app's own calendar, one of a phone calendar and a book that was opened before
    day = int(time.time() // 86_400 + 20) * 86_400_000 + 36_000_000
    sh(f"am start -W -a android.intent.action.INSERT -t vnd.android.cursor.dir/event --es title Friseurtermin --el beginTime {day} --el endTime {day + 3_600_000} -n {PKG}/.AddToCalendar")
    time.sleep(3)
    tap("Speichern", scroll=True)
    time.sleep(2)
    home()
    local = next((e["id"] for e in data().get("localEvents", []) if e.get("t") == "Friseurtermin"), None)
    if local is None:
        fail("Der eigene Termin wurde nicht gespeichert")
    phone_event()
    m = re.search(r"_id=(\d+), dtstart=(\d+)", sh(f"content query --uri {EVENTS} --projection _id:dtstart --where \"title='Zahnarzt' AND deleted=0\""))
    pages = [Image.new("RGB", (600, 800), (250 - 20 * k, 240, 220)) for k in range(6)]
    pages[0].save("/tmp/Probebuch.pdf", save_all=True, append_images=pages[1:])
    sh("mkdir -p /sdcard/Books")
    adb("push", "/tmp/Probebuch.pdf", "/sdcard/Books/Probebuch.pdf", check=True)
    ask("BIBLIOTHEK", "file:/sdcard/Books/Probebuch.pdf")
    w, h = screen()
    sh(f"input swipe {w // 2} {h * 7 // 10} {w // 2} {h * 3 // 10} 200")
    time.sleep(3)
    back()
    back()
    album = re.search(r"bucket_id=(-?\d+)", sh("content query --uri content://media/external/images/media --projection bucket_id --where \"_display_name='testfoto.jpg'\""))
    if not m or not album:
        fail("Termin oder Testfoto fehlen")
    todo = [("NOTIZEN", "new", "Titel"), ("NOTIZEN", "newcheck", "Eintrag hinzufügen"), ("NOTIZEN", f"open:{note}", [NOTE, "Anheften"]),
            ("AUFGABEN", "new", "Hinzufügen"), ("AUFGABEN", f"open:{task}", [TASK, "Schritt"]), ("GEWOHNHEITEN", "new", "Speichern"),
            ("KALENDER", "new", "Speichern"), ("KALENDER", f"event:{m[1]}:{m[2]}", ["Zahnarzt", "Anhang hinzufügen"]),
            ("KALENDER", f"open:{local}", ["Friseurtermin", "Anhang hinzufügen"]),
            ("UHR", "newalarm", "Abbrechen"), ("UHR", "newtimer", "5 Min."), ("DATEIEN", "scan", "Fotos importieren"), ("DATEIEN", "scantext", "Fotos importieren"),
            ("DATEIEN", "trash", "Papierkorb"), ("BIBLIOTHEK", "continue", ["Probebuch", "Seite", "von 6"]), ("GALERIE", f"album:{album[1]}", "Pictures"),
            ("EINSTELLUNGEN", "set:backup", "Sicherung als Datei")]
    # an event's sheet opens half high, so it is recognised by its attachment row; the buttons below come after pulling it up
    missing = 0
    for area, action, texts in todo:
        sh(f"am force-stop {PKG}")
        ask(area, action)
        missing += not expect_page(texts, f"{area} „{action}“ mit geschlossener App", stop=False)
        # then the area on its first page, and the same once more
        sh(f"am force-stop {PKG}")
        ask(area)
        home()
        ask(area, action)
        missing += not expect_page(texts, f"{area} „{action}“ mit laufender App", stop=False)
    if missing:
        fail(f"Widgets und Kurzbefehle: {missing} von {2 * len(todo)} Aufrufen zeigen nicht ihr Ziel")
    sh(f"am force-stop {PKG}")
    sh(f"content delete --uri {EVENTS} --where \"title='Zahnarzt'\"")
    sh(f"content delete --uri {AS_SYNC} --where \"account_name='test'\"")
    crashes()
    step(f"Widgets und Kurzbefehle: {len(todo)} Ziele, je mit geschlossener und laufender App")


def photo_flow():
    """Photos by day, as one flow and by week (picked 2026-12-26): 120 photos, one every third day back from yesterday (13 December 2026)."""
    from datetime import datetime, timedelta, timezone
    from PIL import Image
    os.makedirs("/tmp/fluss", exist_ok=True)
    for i in range(120):
        im = Image.new("RGB", (240, 240), (40 + i * 37 % 200, 60 + i * 71 % 180, 80 + i * 13 % 160))
        ex = Image.Exif()
        at = datetime(2026, 12, 13, 12, tzinfo=timezone(timedelta(hours=1))) - timedelta(days=3 * i)
        when = at.strftime("%Y:%m:%d %H:%M:%S")
        ex[306] = when
        # Android ignores a time without its offset when the file itself is much newer
        ex.get_ifd(0x8769).update({36867: when, 0x9011: "+01:00"})
        im.save(f"/tmp/fluss/fluss{i:03}.jpg", exif=ex)
        os.utime(f"/tmp/fluss/fluss{i:03}.jpg", (at.timestamp(), at.timestamp()))
    adb("push", "/tmp/fluss", "/sdcard/DCIM/", check=True)
    sh("content call --uri content://media --method scan_volume --arg external_primary")
    for _ in range(20):
        n = len(re.findall(r"^Row:", sh("content query --uri content://media/external/images/media --projection _id --where \"_display_name LIKE 'fluss%'\""), re.M))
        if n == 120:
            break
        time.sleep(1)
    else:
        fail(f"Nur {n} von 120 Testfotos sind da")

    def split():
        time.sleep(1)
        return data()["prefs"]["views"].get("photoSplit")

    sh(f"am force-stop {PKG}")
    start("GALERIE")
    tap("Fotos", need=False, wait=10)
    if not shows("Gestern"):
        fail("Die Galerie zeigt am Anfang keine Tage")
    shot("fluss-1-tage")
    tap("Ohne Aufteilung")
    time.sleep(3)
    if split() != "none" or find("Gestern"):
        fail(f"Der Knopf oben schaltet die Datumszeilen nicht aus ({split()})")
    shot("fluss-2-ohne")
    w, h = screen()
    sh(f"input swipe {w // 2} {h * 8 // 10} {w // 2} {h * 6 // 10} 300; screencap -p /sdcard/f3.png; input swipe {w - w // 30} {h * 38 // 100} {w - w // 30} {h * 85 // 100} 900; screencap -p /sdcard/f4.png")
    adb("pull", "/sdcard/f3.png", f"{out}/fluss-3-scrollen.png")
    adb("pull", "/sdcard/f4.png", f"{out}/fluss-4-griff.png")
    time.sleep(3)
    # the headings come back and the photos stay where they were
    tap("Nach Datum aufteilen")
    time.sleep(2)
    shot("fluss-5-wieder-tage")
    if split() != "days":
        fail("Der Knopf oben bringt die Tage nicht zurück")
    tap("Mehr")
    tap("Ansicht …")
    tap("Wochen", scroll=True)
    if split() != "weeks":
        fail("„Ansicht …“ › Wochen wird nicht übernommen")
    tap("Ohne")
    if not find("✓ Griff rechts"):
        sh(f"input swipe {w // 2} {h * 7 // 10} {w // 2} {h * 5 // 10} 400")
        time.sleep(1)
    if not find("✓ Griff rechts"):
        fail("„Ansicht …“ zeigt bei „Ohne“ nicht, wo das Datum steht")
    shot("fluss-6-ansicht")
    tap("Wochen")
    back()
    sh(f"am force-stop {PKG}")
    start("GALERIE")
    if not shows("Letzte Woche"):
        fail("Nach dem Neustart steht keine Woche in der Galerie")
    shot("fluss-7-wochen")
    alive("Fotos als Fluss")
    crashes()
    step("Galerie: Tage, ein Fluss, Wochen")


def type_into(field, text):
    tap(field, scroll=True)
    sh(f"input text {text}")
    time.sleep(1)
    if "mInputShown=true" in sh("dumpsys input_method"):
        back()


def expenses():
    """Fixed costs enter themselves, the budget shows what is left, a deleted expense waits in the Papierkorb (picked 2027-01-02, 6 and 7)."""
    sh("wm size 720x1600; wm density 320")
    time.sleep(2)
    ask("WERKZEUGE", "ausgaben")
    plus("Ausgabe")
    tap("Fixkosten wie Miete oder Abo")
    type_into("Betrag", "750")
    type_into("Wo oder wofür", "Miete")
    log_shot("fixkosten-dialog")
    tap("Speichern")
    expect_page(["Miete", "jeden 1.", "davon 750,00", "Jahr 2026"], "Ausgaben mit Fixkosten")
    tap("Mehr")
    tap("Budget …")
    type_into("Ganzer Monat", "800")
    log_shot("budget-dialog")
    tap("Speichern")
    expect_page(["noch 50,00", "von 800,00"], "Ausgaben mit Budget")
    log_shot("ausgaben")
    # away into the Papierkorb; its fixed cost must not enter it again
    tap("Miete")
    tap("Löschen")
    home()
    sh(f"am force-stop {PKG}")
    ask("WERKZEUGE", "ausgaben")
    expect_page("Keine Ausgaben in diesem Monat", "Ausgaben nach dem Löschen")
    tap("Mehr")
    tap("Papierkorb (1)")
    expect_page(["Miete, 750,00", "Ausgabe · "], "Papierkorb")
    log_shot("papierkorb-ausgaben")
    tap("Miete, 750,00", exact=False)
    tap("Wiederherstellen")
    back()
    expect_page(["Miete", "davon 750,00"], "Ausgaben nach dem Wiederherstellen")
    sh(f"am force-stop {PKG}")
    crashes()
    step("Ausgaben: Fixkosten, Budget, Papierkorb")


def own_rule():
    """Every kind of repeat in the offline calendar too (picked 2027-01-02, 4)."""
    ask("KALENDER")
    plus("Termin")
    tap("Nie", scroll=True)
    expect_page(["Jeden Monat am 14.", "am 2. Montag", "Eigene Regel …"], "Wiederholen im Termin")
    log_shot("termin-wiederholen")
    tap("Eigene Regel …")
    time.sleep(1)
    log_shot("termin-eigene-regel")
    sh(f"am force-stop {PKG}")
    crashes()


def large_text():
    """Android's largest text: the pages must open, and the pictures show whether numbers and names are whole (picked 2027-01-02, 9)."""
    sh("settings put system font_scale 1.8")
    time.sleep(3)
    start()
    log_shot("gross-start")
    for a in ("KALENDER", "DATEIEN", "EINSTELLUNGEN", "WERKZEUGE"):
        ask(a)
        log_shot("gross-" + a.lower())
        alive(f"{a} mit großer Schrift")
    ask("WERKZEUGE", "ausgaben")
    log_shot("gross-ausgaben")
    sh("settings put system font_scale 1.0; wm size reset; wm density reset")
    sh(f"am force-stop {PKG}")
    time.sleep(3)
    crashes()
    step("Große Schrift: Bilder gemacht")


def main():
    new, old, ref = sys.argv[1], opt("--old"), opt("--ref")
    adb("root"); time.sleep(3); adb("wait-for-device")
    # the same day and time for every run, so the pictures can be compared
    sh("settings put global auto_time 0; settings put global auto_time_zone 0; setprop persist.sys.timezone Europe/Berlin; date 121409002026.00")
    sh("settings put system time_12_24 24; settings put global heads_up_notifications_enabled 0")
    adb("logcat", "-c")
    adb("uninstall", PKG)
    first = old if old and os.path.exists(old) else new
    adb("install", "-r", "-g", first, check=True, timeout=300)
    grant()
    setup()
    write_things()
    expect("nach dem Schreiben")
    if first != new:
        adb("install", "-r", "-g", new, check=True, timeout=300)
        tasks_show("Update")
        home()
        expect("nach dem Update von der Version davor")
    else:
        print("::notice::Keine Version davor gefunden, das Update wurde nicht geprüft")
    sh(f"am force-stop {PKG}")
    tasks_show("Neustart")
    home()
    expect("nach dem Neustart")
    backup_and_restore()
    language("DE")
    pictures(ref)
    expenses()
    own_rule()
    large_text()
    own_window()
    switcher()
    handles()
    cutting()
    english()
    crashes()
    words()
    crashes()
    language("DE")
    deleted_names()
    plus_buttons()
    targets()
    photo_flow()
    step("Alles in Ordnung")


main()
