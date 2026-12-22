#!/usr/bin/env python3
"""Writes the example layouts shown in Android's widget list (res/layout/widget_prev_*.xml).

Each preview is built from a few kinds of lines, all with fixed ids so the app can colour them in the widget's look
(Widgets.publishPreviews): title (accent), p1.. (text), s1.. (secondary), c1.. (round buttons), b1 (big text).
Run from the repository root, then run tools/gen_widget_variants.py.
"""
import os
OUT = "app/src/main/res/layout"
A = 'xmlns:android="http://schemas.android.com/apk/res/android"'

PREVIEWS = {
    "today": [("t", "Montag, 21. Dezember"), ("s", "Termine"), ("p", "09:30  Zahnarzt"), ("p", "19:00  Weihnachtsfeier"),
              ("s", "Aufgaben für heute"), ("p", "○  Geschenk kaufen"), ("p", "○  Müll rausbringen")],
    "tasks": [("th", "Mein Tag · 3", "+"), ("p", "★  Geschenk kaufen"), ("p", "○  Müll rausbringen"), ("p", "○  Steuer abgeben")],
    "tasklist": [("th", "Aufgaben · 4", "+"), ("p", "○  Geschenk kaufen · heute"), ("p", "○  Müll rausbringen · heute"),
                 ("p", "○  Steuer abgeben · Fr., 25. Dez."), ("p", "○  Paket holen")],
    "quicktask": [("center", "+", "Aufgabe")],
    "note": [("t", "Einkaufsliste"), ("p", "☐  Milch"), ("p", "☐  Brot"), ("p", "☑  Eier"), ("chips", ["+ Notiz", "+ Checkliste"])],
    "agenda": [("th", "Termine", "+"), ("s", "HEUTE"), ("p", "09:30  Zahnarzt"), ("s", "MI., 23. DEZ."), ("p", "14:00  Friseur"),
               ("s", "DO., 24. DEZ."), ("p", "Ganztägig  Heiligabend")],
    "month": [("th", "Dezember 2026", "‹ ›"), ("grid", None)],
    "week": [("t", "Diese Woche · KW 52"), ("week", None)],
    "habits": [("t", "Gewohnheiten · 1 von 3"), ("chips", ["💧", "✓", "📖"]), ("cols", ["Wasser", "Laufen", "Lesen"])],
    "music": [("t", "Last Christmas"), ("s", "Wham!"), ("chips", ["⏮", "⏯", "⏭"])],
    "clock": [("big", "10:18"), ("s", "Montag, 21. Dezember   ⏰ Di 06:30"), ("pair", "New York", "Mo 05:18"), ("pair", "Tokio", "Mo 18:18")],
    "scan": [("chips_fill", ["Scannen", "Text", "Letzter"])],
    "bookmarks": [("t", "Lesezeichen"), ("p", "📁  Download"), ("p", "📁  Documents"), ("p", "📁  Pictures/Urlaub")],
    "todayweek": [("week", None), ("s", "Termine"), ("p", "09:30  Zahnarzt"), ("s", "Aufgaben für heute"), ("p", "○  Geschenk kaufen")],
    "countdown": [("s", "🎄 Weihnachten"), ("big", "3"), ("p", "Tage · Do., 24. Dez.")],
    "timer": [("th", "⏱ Timer", "Stoppuhr ▶"), ("chips", ["1 min", "5 min", "10 min", "15 min"])],
    "card": [("t", "Drogerie-Karte"), ("center", "▌▎█▍▌▎▌█▎▍", "4 006381 333931")],
    "photo": [("center", "🖼", "Ein Foto am Tag aus deinem Album")],
    "launch": [("chips_fill", ["📝", "✅", "📄", "▦", "🧮"])],
    "notelist": [("th", "Notizen", "+"), ("p", "Einkaufsliste · Milch, Brot"), ("p", "WLAN Gäste"), ("p", "Ideen Geburtstag")],
}


def tv(id_, text, color, size, extra=""):
    ml = "" if "maxLines" in extra else 'android:maxLines="1" '
    return (f'<TextView android:id="@+id/{id_}" android:layout_width="match_parent" android:layout_height="wrap_content" '
            f'android:textColor="@color/{color}" android:textSize="{size}sp" {ml}android:ellipsize="end" '
            f'android:text="{text}" {extra}/>')


def build(key, spec):
    n = {"p": 0, "s": 0, "c": 0}
    def nid(k):
        n[k] += 1
        return f"{k}{n[k]}"
    body = []
    for item in spec:
        k = item[0]
        if k == "t":
            body.append(tv("title", item[1], "w_accent", 15, 'android:textStyle="bold" '))
        elif k == "th":
            body.append('<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:gravity="center_vertical">'
                        + tv("title", item[1], "w_accent", 15, 'android:textStyle="bold" ').replace('android:layout_width="match_parent"', 'android:layout_width="0dp" android:layout_weight="1"')
                        + f'<TextView android:id="@+id/{nid("c")}" android:layout_width="wrap_content" android:minWidth="32dp" android:layout_height="32dp" android:gravity="center" android:paddingStart="8dp" android:paddingEnd="8dp" '
                        f'android:background="@drawable/widget_chip" android:textColor="@color/w_fg" android:textSize="16sp" android:text="{item[2]}" /></LinearLayout>')
        elif k == "p":
            body.append(tv(nid("p"), item[1], "w_fg", 14, 'android:paddingTop="3dp" '))
        elif k == "s":
            body.append(tv(nid("s"), item[1], "w_sub", 12, 'android:paddingTop="6dp" '))
        elif k == "big":
            body.append(tv("b1", item[1], "w_fg", 44, 'android:fontFamily="sans-serif-light" android:includeFontPadding="false" '))
        elif k == "pair":
            body.append('<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:paddingTop="3dp">'
                        + tv(nid("p"), item[1], "w_fg", 14).replace('android:layout_width="match_parent"', 'android:layout_width="0dp" android:layout_weight="1"')
                        + tv(nid("p"), item[2], "w_fg", 14).replace('android:layout_width="match_parent"', 'android:layout_width="wrap_content"')
                        + '</LinearLayout>')
        elif k in ("chips", "chips_fill"):
            fill = k == "chips_fill"
            cells = []
            for i, t in enumerate(item[1]):
                # the gap is a margin: a plain <View> spacer is not allowed in widget layouts (RemoteViews)
                gap = 'android:layout_marginStart="8dp" ' if i else ""
                h = "match_parent" if fill else "40dp"
                cells.append(f'<TextView android:id="@+id/{nid("c")}" android:layout_width="0dp" android:layout_weight="1" android:layout_height="{h}" {gap}android:gravity="center" '
                             f'android:background="@drawable/widget_chip" android:textColor="@color/w_fg" android:textSize="14sp" android:maxLines="1" android:text="{t}" />')
            lh = 'android:layout_height="0dp" android:layout_weight="1"' if fill else 'android:layout_height="wrap_content" android:paddingTop="8dp"'
            body.append(f'<LinearLayout android:layout_width="match_parent" {lh} android:orientation="horizontal">' + "".join(cells) + '</LinearLayout>')
        elif k == "cols":
            body.append('<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:paddingTop="3dp">'
                        + "".join(tv(nid("s"), t, "w_sub", 12, 'android:gravity="center" ').replace('android:layout_width="match_parent"', 'android:layout_width="0dp" android:layout_weight="1"') for t in item[1])
                        + '</LinearLayout>')
        elif k == "center":
            body.append('<LinearLayout android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="vertical" android:gravity="center">'
                        + tv("title", item[1], "w_accent", 28, 'android:gravity="center" ') + tv(nid("p"), item[2], "w_fg", 12, 'android:gravity="center" ') + '</LinearLayout>')
        elif k == "grid":
            rows = [["M", "D", "M", "D", "F", "S", "S"]]
            day = 1
            for w in range(5):
                r = []
                for _ in range(7):
                    r.append(str(day) if day <= 31 else str(day - 31))
                    day += 1
                rows.append(r)
            for ri, r in enumerate(rows):
                body.append('<LinearLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" android:orientation="horizontal">'
                            + "".join(tv(nid("s") if ri == 0 else nid("p"), t, "w_sub" if ri == 0 else "w_fg", 12, 'android:gravity="center" ')
                                      .replace('android:layout_width="match_parent"', 'android:layout_width="0dp" android:layout_weight="1"') for t in r)
                            + '</LinearLayout>')
        elif k == "week":
            cells = []
            for i, (d, c) in enumerate(zip(["Mo", "Di", "Mi", "Do", "Fr", "Sa", "So"], ["2", "·", "1", "2", "·", "1", "·"])):
                cells.append(tv(nid("p"), f"{d}&#10;{c}", "w_fg", 12, 'android:gravity="center" android:maxLines="2" ')
                             .replace('android:layout_width="match_parent"', 'android:layout_width="0dp" android:layout_weight="1"'))
            body.append('<LinearLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" android:orientation="horizontal" android:gravity="center_vertical">' + "".join(cells) + '</LinearLayout>')
    xml = (f'<?xml version="1.0" encoding="utf-8"?>\n<!-- generated by tools/gen_widget_previews.py: example content for the widget list -->\n'
           f'<LinearLayout {A} android:id="@+id/root" android:layout_width="match_parent" android:layout_height="match_parent" '
           f'android:orientation="vertical" android:padding="12dp" android:background="@drawable/widget_bg">\n    '
           + "\n    ".join(body) + "\n</LinearLayout>\n")
    open(os.path.join(OUT, f"widget_prev_{key}.xml"), "w").write(xml)
    return n


if __name__ == "__main__":
    for k, s in PREVIEWS.items():
        c = build(k, s)
        print(k, c)
