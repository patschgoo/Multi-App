# Multi-App

One Android app that combines the most-used features of seven apps, works fully offline, and
shows no ads. The UI is in German, and the app needs Android 10 or newer (64-bit).

| Module | Replaces | What it does |
|---|---|---|
| Start page | – | Heute card (appointments, tasks, pinned note, countdowns), module tiles that fit on one screen, search, QR scanner, + menu |
| Kalender | Google Calendar, Kalenderspeicher | Month, week and list views, holidays for any country, an offline calendar, and sync with the phone's calendars |
| Aufgaben | Microsoft To Do | Mein Tag, Wichtig, Geplant, own lists, steps, reminders, repeats, dates read from the title |
| Notizen | Simple Notepad | Folders, colours, checklists, photos, encrypted lock, templates, versions, trash |
| Dateien | Dateimanager+ | Every storage (internal, all SD cards and USB sticks), file types, viewers, background copy, network, scanner |
| Archive | RAR | Extract RAR4/RAR5, 7z, ZIP, TAR, ISO and more, look inside archives, pack ZIP/7z/TAR |
| Rechner | Google Calculator | Scientific calculator, history, unit and currency converter, tools (VAT, discount, dates, formulas) |
| Apps sichern | APK Extractor | Save installed apps as APK or .apks bundles, share, app info, uninstall |

## Features

### Start page
- Heute card with today's events, tasks, a pinned note and countdowns. Each part can be switched on or off, or the whole card hidden.
- Tiles for every module. You can reorder and hide them, and they always fit on one screen without scrolling.
- Global search across tasks, notes, events and file names.
- QR and barcode scanner: open links, join Wi-Fi, save contacts and events, or keep any code as a note.
- + menu: new event, task, note, checklist or photo note.
- Layout: 2 columns, 3 columns or a list, tile size, neutral or tinted tiles. Long-press a tile for its own colour and symbol.
- Heute card: detailed, compact or off, with the order of its parts and an optional greeting with your name.

### Kalender
- **Views:** Monat, Woche (hours) and Liste (next 90 days). Week numbers and the first weekday (Mon/Sun/Sat) are adjustable.
- **New event** opens in a large window with title, time, repeat, place, reminders, calendar and colour. The note field opens on tap and the window grows with it, up to almost the full screen.
- **Events:** location (route, map, copy), several reminders, calendar, repeat and colour, plus defaults for new events. Events can be edited and moved between calendars.
- **Offline calendar:** "Multi-App (nur auf diesem Handy)" works without an account or internet, with reminders and repeats, and is included in backups. The phone's calendars (e.g. Google Calendar) are used as well when the calendar permission is granted.
- **Holidays for any country and region.** You choose which kinds of days show (legal, Christian, Jewish, Islamic, Hindu, Orthodox, observances), hide single days, and add more countries in their own colour.
- **Own periods** such as holidays or exam weeks, and optional school holidays (online, off by default).
- **Birthdays** from your contacts.
- **From other apps:** Multi-App appears for "Add to calendar", a booking shared with "Als Termin" (flight, train, hotel) becomes a prefilled event, and .ics files can be imported.
- **Countdown** on the Heute card for trips, holidays and events you mark.

### Aufgaben
- Four tiles at the top (Mein Tag, Wichtig, Geplant, Alle) with counts, and own lists as one row of chips.
- Mein Tag, Wichtig, Geplant and own lists, with steps, due dates, notes and reminders on the minute (with "Erledigt" and "10 Min. später").
- Dates are read from the title: "Zahnarzt morgen 9 Uhr !" sets date, time and importance, and "#Einkauf" picks the list.
- "Plane deinen Tag" suggests tasks for Mein Tag, with an optional morning notification.
- Repeats: daily, weekly, monthly, yearly, every N days/weeks/months, chosen weekdays, with an end date or counted from completion.
- Tasks can be imported from text or the share menu.
- Deleting shows "Rückgängig" at the bottom. Deleted tasks stay 7 days under ⋮ › Zuletzt gelöscht.

### Notizen
- Notes and checklists with folders, colours, photos and pinning. Everything saves automatically.
- Search field always at the top. The + button opens a small menu: Notiz, Checkliste, Aus Vorlage, Foto-Notiz.
- The editor has a toolbar at the bottom: colour, reminder, pin, lock and share.
- Locked notes are encrypted with their password (AES-256).
- Templates (packing list, shopping, moving, meeting, week plan, recipe) and your own templates.
- Undo and redo while typing, earlier versions, and a 30-day trash with undo.
- Note reminders, and .txt files or whole folders can be imported.

### Dateien
- **Overview order:** a slim storage bar with "Analysieren", then the file types, then Scannen and Netzwerk side by side, then recent files.
- **Storage:** internal storage, every SD card and every USB stick or card reader (OTG, hubs), each with its name and free space. They appear and disappear live, and "Auswerfen" opens Android's storage settings.
- **File types across all storages:** Bilder, Videos, Audio, Dokumente, Installierbar (APK/APKS/XAPK/APKM with install status), Archive, E-Books, Screenshots, Neu and Groß, each with one row of filters.
- **View:** sort by name, date, size or type, hidden files, and a grid with thumbnails.
- **Built-in viewers:** image viewer, text editor and music player.
- **Copy and move** in the background with progress, pause and cancel. Conflicts can be skipped, replaced, kept as both, or replaced only if newer.
- **Organize:** bookmarks (also on SD and network), folder shortcuts on the home screen, and properties with folder size and checksums.
- **Clean-up:** trash in `/.Papierkorb-MultiApp` (emptied after 30 days, survives reinstalling) and a storage analysis for big and duplicate files.
- **Document scanner:** live page outline, auto capture, crop with magnifier, clean-up presets, on-device text recognition, searchable PDFs with a suggested name. Edge detection and clean-up come from [Docs+](https://github.com/patschgoo/docs-).
- **Netzwerk:**
  - Browse and transfer files on a Raspberry Pi or Linux (SFTP), Windows/NAS shares (SMB), FTP and Nextcloud (WebDAV).
  - "Zugriff vom PC" turns the phone into an FTP drive.
  - "WLAN-Übertragung" lets any browser on the same Wi-Fi upload and download with a 6-digit code.
  - Both run only while switched on.

### Archive
- Extract RAR4/RAR5, 7z, ZIP, TAR, GZ, BZ2, XZ, ISO, CAB and more (7-Zip), with passwords and split volumes.
- Tap an archive to look inside, open single files or extract only some.
- Pack as ZIP, 7z (AES-256) or TAR, and test archives.

### Rechner
- Scientific functions (sin/cos/tan with INV, ln, log, roots, powers, DEG/RAD), a short tape of the last calculations, and a history.
- Converter with 15 categories. Currency uses ECB rates, either loaded once or automatically (opt-in).
- Tools: VAT for any country, discount, split a bill, percent, date and working days, age, and your own formulas.
- Settings: round, square or flat keys, vibration and key sound, comma or point as decimal separator, number of decimals.

### Apps sichern
- Lists user or system apps, with search and sorting.
- Exports one or several apps as base APK or .apks bundles, and shares them.
- Opens app info or uninstalls.

### Backup
- **One file:** tasks, notes with photos, offline events, templates and settings in one ZIP, optionally password-protected (AES-256). Restore from any file, including from Google Drive.
- **Backup jobs** for app data and chosen folders. Targets:
  - Google Drive, Dropbox or OneDrive (one ZIP via their apps)
  - a folder (SD card, USB stick, Nextcloud app; mirrored)
  - a server (SFTP/SMB/FTP/WebDAV; mirrored)

  Jobs run by hand, daily or weekly, optionally only on Wi-Fi. Mirroring never deletes anything at the target.

### Look and settings
- System, light or dark theme, true black, 8 accent colours or your own colour.
- Wallpaper colours (Android 12+) with a colour style (vivid, pastel, neutral, mono), a see-through mode that shows the phone wallpaper, and an optional gradient.
- Corner roundness, font (system, rounded, serif, mono) and text size.
- Designs: ready-made presets, save your own and share or load them as a code.
- App icon style and colour. Calendar month view (dots, bars or titles, weekend tint, dim past days) and notes view (tiles, list or large, preview length, colours, sorting).
- Feel: animation speed, vibration strength, swipe between areas, confetti when a list is done.
- **Settings** are grouped into 12 pages (Aussehen und Designs, Startseite, Kalender und Feiertage, Aufgaben und Notizen, Dateien, Rechner, Bedienung, Widgets und Schnelleinstellungen, Sperre und Berechtigungen, Sicherung, Online-Funktionen, Hilfe und Über). Each row shows the current state. A search at the top finds any setting, and four quick switches (Dunkel, Sperre, Updates, Sichern) sit above the groups.
- First-start setup: choose "Schnell" (look, calendar, lock) or "Ausführlich" (also holidays, permissions, online features and start page), with "Schritt 3 von 8" and the step name at the top. It ends on an "Alles bereit" page with what you set and three tips. It can be run again from Einstellungen › Hilfe und Über.
- Optional lock for the whole app or only notes, with fingerprint or password.
- Widgets: Heute, Mein Tag, Schnelle Notiz and Lesezeichen, with opacity, light/dark colours and text size. Quick settings tiles: new note, new task, calculator, scanner and QR code.
- **In-app help** (Einstellungen › Hilfe und Über, or "Hilfe zu …" in every area's ⋮ menu and the area switcher): a "Neu in Version" card, topics with icons, search that shows matching tips with the words highlighted and a button that jumps to the setting, and numbered steps with "Hinführen".
- Empty screens show a symbol and a short hint instead of a blank page.

## Offline by default

Everything works without internet. These online features stay off until you switch them on
(Einstellungen › Online-Funktionen, or the first-start setup):

| Feature | Goes to |
|---|---|
| Automatic updates (recommended) | GitHub releases of this repository |
| Currency rates (recommended) | European Central Bank |
| School holidays | public school-holiday data |
| Backup jobs and network connections | only the targets you set up |

## Install and updates

Download the APK from the latest [release](https://github.com/patschgoo/Multi-App/releases/latest).
Einstellungen › Hilfe und Über has "Nach Updates suchen". With automatic updates switched on, the app
checks twice a day, daily or weekly (optionally only on Wi-Fi) and installs silently. On
Android 12+ this needs no tap from the second update on.

## Build and release

The "Build APK" workflow builds a release APK and runs the unit tests on every push and pull
request. Every push to `main` publishes a GitHub release `v1.0.<run number>` (versionCode = run
number) with the squash commit message as release notes. The release is signed with the
release key from two repository secrets:

- `KEYSTORE_BASE64`: the PKCS12 keystore (alias `multiapp`), base64-encoded
- `KEYSTORE_PASSWORD`: its store and key password

Without them, the APK is signed with a throwaway debug key and no release is made. Every
release must use the same key, or Android refuses the update.

To build locally, run `gradle :app:assembleRelease` with the Android SDK installed.

Built with Kotlin 2.0 and Jetpack Compose (Material 3). Libraries: 7-Zip-JBinding, zip4j,
Commons Compress, OpenCV, CameraX, ML Kit text recognition, Google code scanner, JSch, smbj,
Commons Net, OkHttp and WorkManager.
