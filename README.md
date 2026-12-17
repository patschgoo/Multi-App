# Multi-App

One Android app that combines the most-used features of seven apps:

| Module | Replaces | What it does |
|---|---|---|
| Start page | – | Today card (appointments, tasks, pinned note), module tiles, customizable order/visibility, + menu |
| Kalender | Google Calendar, Kalenderspeicher | Month view with day list (grows on empty days), new events; reads/writes Android's calendar storage, so it stays in sync with Google Calendar. Shows up as a choice for "Add to calendar" in other apps; share a booking email (flight, train, hotel) "Als Termin" to get a prefilled event |
| Aufgaben | Microsoft To Do | Mein Tag, Wichtig, Geplant, own lists, steps, due dates, reminders |
| Notizen | Simple Notepad | Folder chips, colored cards, checklists, password lock, pin, photo notes |
| Dateien | Dateimanager+ | Storage by type, 8 places, recent files, browser with breadcrumb, copy/move/rename, recycle bin, no ads |
| Archive | RAR | Pack ZIP, 7z (AES-256) or TAR; extract RAR4/RAR5, 7z, ZIP, TAR, GZ, BZ2, XZ, ISO, CAB and more (7-Zip), with passwords and split volumes; archive test |
| Rechner | Google Calculator | Calculator with history, converter with 15 categories incl. ECB currency rates |
| Apps sichern | APK Extractor | App list, multi-select export/share, detail sheet with .apks bundle or base APK |

Also: home screen widgets (Heute, Aufgaben, Schnelle Notiz), global search on the start page, imports
(.txt notes and folders, .ics files, tasks from text or the share menu, contact birthdays), repeating
tasks and note reminders, backup/restore to one ZIP, an optional app or notes lock (fingerprint or
password), and storage analysis (big and duplicate files).

Built with Kotlin and Jetpack Compose (Material 3), German UI, min. Android 10.

## Install and updates

Download the APK from the latest [release](https://github.com/patschgoo/Multi-App/releases/latest).
After that the app updates itself: Einstellungen › Über has "Nach Updates suchen" and an
"Automatisch aktualisieren" switch (checks twice a day on Wi-Fi). On Android 12+ updates
install without a prompt from the second update on.

## Build and release

The "Build APK" workflow builds a release APK on every push and pull request. Every push to
`main` publishes a GitHub release `v1.0.<run number>` (versionCode = run number), signed
with the release key from two repository secrets:

- `KEYSTORE_BASE64`: the PKCS12 keystore (alias `multiapp`), base64-encoded
- `KEYSTORE_PASSWORD`: its store and key password

Without them the APK is signed with a throwaway debug key and no release is made.
Every release must use the same key, or Android refuses the update.

Locally: `gradle :app:assembleRelease` with the Android SDK installed.

## Also included

- **Document scanner** (Dateien › Dokument scannen): live page outline, auto capture, crop with magnifier, clean-up presets, saved as PDF in Dokumente/Scans. Edge detection and clean-up come from [Docs+](https://github.com/patschgoo/docs-).
- **QR and barcode scanner** (start page): links, WLAN, contacts, events, phone numbers; save any result as a note or event.
- **Quick settings tiles**: new note, new task, calculator, scan, QR code (Einstellungen › Schnelleinstellungen).
- **Countdown** on the Heute card for trips, holidays and events you mark.
- **Templates** for notes and checklists (packing lists, shopping, moving, meeting, week plan, recipe) plus your own.
