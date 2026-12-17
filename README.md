# Multi-App

One Android app that combines the most-used features of seven apps:

| Module | Replaces | What it does |
|---|---|---|
| Start page | – | Today card (appointments, tasks, pinned note), module tiles, customizable order/visibility, + menu |
| Kalender | Google Calendar, Kalenderspeicher | Month view with day list (grows on empty days), new events; reads/writes Android's calendar storage, so it stays in sync with Google Calendar |
| Aufgaben | Microsoft To Do | Mein Tag, Wichtig, Geplant, own lists, steps, due dates, reminders |
| Notizen | Simple Notepad | Folder chips, colored cards, checklists, password lock, pin, photo notes |
| Dateien | Dateimanager+ | Storage by type, 8 places, recent files, browser with breadcrumb, copy/move/rename, recycle bin, no ads |
| Archive | RAR | ZIP pack/extract with AES password, RAR (RAR4) extract, archive test |
| Rechner | Google Calculator | Calculator with history, converter with 15 categories incl. ECB currency rates |
| Apps sichern | APK Extractor | App list, multi-select export/share, detail sheet with .apks bundle or base APK |

Built with Kotlin and Jetpack Compose (Material 3), German UI, min. Android 10.

## Build

GitHub Actions builds a debug APK on every push (see the "Build APK" workflow; download the `Multi-App-apk` artifact).
Locally: `gradle :app:assembleDebug` with the Android SDK installed.
