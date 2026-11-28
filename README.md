<div align="center">

```
 ███╗   ███╗ ██████╗  █████╗ ███╗   ██╗
 ████╗ ████║██╔═══██╗██╔══██╗████╗  ██║
 ██╔████╔██║██║   ██║███████║██╔██╗ ██║
 ██║╚██╔╝██║██║   ██║██╔══██║██║╚██╗██║
 ██║ ╚═╝ ██║╚██████╔╝██║  ██║██║ ╚████║
 ╚═╝     ╚═╝ ╚═════╝ ╚═╝  ╚═╝╚═╝  ╚═══╝
```

**One app. Every tool. Nothing in the way.**

A standalone Android tools hub — sound, power, orientation, floating ball,
network, clipboard, secret camera, and live screen sharing — in black and white.

[![Latest release](https://img.shields.io/github/v/release/masudibnbelat/moan?style=flat-square)](https://github.com/masudibnbelat/moan/releases)
[![Downloads](https://img.shields.io/github/downloads/masudibnbelat/moan/total?style=flat-square)](https://github.com/masudibnbelat/moan/releases)
[![Last commit](https://img.shields.io/github/last-commit/masudibnbelat/moan?style=flat-square)](https://github.com/masudibnbelat/moan/commits/main)
[![Android](https://img.shields.io/badge/Android-API_26%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.x-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-BOM_2025.09.00-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Material 3](https://img.shields.io/badge/Material_3-✓-757575?style=flat-square)](https://m3.material.io)
[![Gradle](https://img.shields.io/badge/Gradle-9.3.1-02303A?style=flat-square&logo=gradle&logoColor=white)](https://gradle.org)
[![Made in Bangladesh](https://img.shields.io/badge/Made_in-Bangladesh-006A4E?style=flat-square)](https://github.com/masudibnbelat/moan)

[⬇️ Download the latest APK](https://github.com/masudibnbelat/moan/releases/latest) •
[🐞 Report an issue](https://github.com/masudibnbelat/moan/issues)

</div>

---

## What is Moan?

Moan is the standalone home of the tools that used to live inside the
calculator app — rebuilt as their own app, with nothing extra.

|                      |                                                                     |
| -------------------- | ------------------------------------------------------------------- |
| 🚫 **No accounts**   | Nothing to sign up for, nothing to sign in to                       |
| 📵 **No ads**        | No banners, no popups, no "premium"                                 |
| 👁️ **No tracking**   | Nothing leaves the phone, except the live stream you start yourself |
| 🪶 **Lightweight**   | Fast, smooth, small APK — release builds are minified with R8       |
| 🎨 **Black & white** | One palette, % sizes, English only — no screen ever breaks          |

---

## 🧰 Tools

|       Tool       | What it does                                                                                                                         |
| :--------------: | ------------------------------------------------------------------------------------------------------------------------------------ |
|   🎵 **Moan**    | Sound, vibrate, silent — ringer modes plus Media, Ringtone, Alarm and Call sliders                                                   |
| ⚡ **Hardcore**  | Power Menu, Lock Screen, and Screen Orientation — Up 0°, Down 180°, Auto, Normal                                                     |
|   ⚪ **Balls**   | The floating ball — size, opacity, White / Dark colour, tuck at the edge, reset position, and auto-hide in fullscreen apps and games |
|  📶 **Network**  | Network Switcher and Open in WhatsApp — type a number, or tap any number in any app and pick Moan to open its WhatsApp chat          |
| 📋 **Clipboard** | Auto-saved copies, kept offline in SQLite — retention 1, 2, 7, 30, 90 or 365 days                                                    |
|    🎥 **Spy**    | Secret camera recorder (front / back) and screen recording — saved privately, export to Movies/Moan                                  |
| 👁️ **Third Eye** | Screen Share and Camera Live — 1-to-1 live video through a relay, Room ID + password                                                 |
|  🔄 **Update**   | Check GitHub releases and install the new APK from inside the app — last item in the drawer                                          |

---

## ⚪ The floating ball

The ball is always there when you need it, gone when you don't.

| Gesture                    | What happens                                                                                              |
| -------------------------- | --------------------------------------------------------------------------------------------------------- |
| 👆 **Tap**                 | Opens the quick panel — Power, Ringtone, Screen Record, Lock, Call, Flashlight, Rotate, Media, Screenshot |
| 👆 **Long-press (600 ms)** | Starts / stops screen recording without opening the panel                                                 |
| ✋ **Drag**                | Moves it — release and it glides to the nearest edge, then tucks itself two-thirds inside                 |
| 🔴 **Red dot**             | Appears on the ball while any recording runs                                                              |
| 🙈 **Auto-hide**           | Hides itself in games and fullscreen apps, and comes back when you leave them (Balls → Auto-hide)         |
| 🚫 **Hide it**             | Balls → Floating Ball off. There is no Hide button on the panel itself, on purpose                        |

---

## 💬 Open in WhatsApp

Tap a phone number in **any** app — Messenger, Signal, WhatsApp, Telegram,
the browser — and Moan appears in the chooser as **Open in WhatsApp**.
Pick it and that number's WhatsApp chat opens directly.

Numbers are normalized automatically: `01XXXXXXXXX` → `8801XXXXXXXXX`.
A copied number can also be pasted into Network → Open in WhatsApp.

---

## 👁️ Live sharing — Third Eye

Screen Share and Camera Live stream **1-to-1** through a tiny relay server.
Every session gets a brand-new random Room ID; the password stays the same.
Video only, no audio. About 1–2 seconds of latency.

```mermaid
flowchart LR
    A[📱 Host phone<br/>Screen / Camera] -->|WebSocket| B[🖥️ Relay<br/>Rust + Axum]
    B -->|WebSocket| C[👀 Viewer<br/>Browser / App]
    C -->|Room ID + Password| B
```

|              |                                                                              |
| ------------ | ---------------------------------------------------------------------------- |
| **Relay**    | Rust + Axum — [`moan-server.onrender.com`](https://moan-server.onrender.com) |
| **Protocol** | WebSocket at `/stream`, `GET /health` → `ok`                                 |
| **Limits**   | 1 viewer per Room, 480p by default, 720p max, password min. 4 chars          |

> The relay sleeps when idle on the free tier — the first connection after
> sleep takes 30–60 seconds to wake up.

---

## 🔄 In-app update

No need to open the browser to update. Drawer → **Update** (last item):

1. The page checks GitHub releases when it opens
2. If a newer version exists, tap **Download & Install**
3. The APK downloads with a progress bar, then the system installer opens
4. First time only, Android asks to allow Moan to install apps

If the GitHub API is rate-limited (60 requests/hour), the check falls back
to the releases page redirect — the same trick CalNyx uses. And if the
download fails, **Open releases page** takes you to the APK by hand.

---

## 📸 Screenshots

Drop phone screenshots into `docs/screenshots/` and they will show here:

|                Home                |                Balls                 |               Spy                |                  Third Eye                  |
| :--------------------------------: | :----------------------------------: | :------------------------------: | :-----------------------------------------: |
| ![Home](docs/screenshots/home.png) | ![Balls](docs/screenshots/balls.png) | ![Spy](docs/screenshots/spy.png) | ![Third Eye](docs/screenshots/thirdeye.png) |

---

## 🚀 Getting started

**Requirements**

|                            |                                            |
| -------------------------- | ------------------------------------------ |
| 📱 **Android**             | 8.0+ (API 26)                              |
| 🫧 **Overlay permission**  | For the floating ball                      |
| ♿ **Accessibility**       | For Power Menu, Lock Screen and Screenshot |
| 📷 **Camera + microphone** | For Spy and Third Eye                      |

**Build & install**

```bash
skoll run
```

or with Gradle directly:

```bash
./gradlew installDebug
```

Release builds are minified with R8 (`isMinifyEnabled = true`) and signed
with the release keystore (`skoll release`).

---

<details>
<summary><b>🔐 Permissions — why each one is needed</b></summary>

| Permission              | Why                                                     |
| ----------------------- | ------------------------------------------------------- |
| Display over other apps | The floating ball                                       |
| Accessibility           | Power Menu, Lock Screen, official Screenshot, auto-hide |
| Camera / Microphone     | Spy recording, Camera Live                              |
| Modify system settings  | Orientation lock, show-touches during recording         |
| Foreground service      | Ball, recordings, live streams                          |
| Notifications           | Foreground-service notice for the ball                  |
| Install packages        | In-app update (install the downloaded APK)              |

Moan does **not** read IMEI, IMSI, or phone numbers. Clipboard and Spy
recordings never leave the phone. There is no encryption anywhere in the
app — files are hidden by being private to the app, not by scrambling
them — because speed and lightness come first.

</details>

<details>
<summary><b>🎨 Design principles</b></summary>

- **Black and white only** — red marks a recording, nothing else
- **% sizes only** — no fixed dp / sp, except 1 dp hairlines
- **English only** — no Banglish anywhere in the UI
- **Title only** — no descriptions cluttering the pages
- **Colours from one place** — `Color.kt` / `Theme.kt` are the single source
  of truth; the light theme stays purple, the dark theme is pure black with
  three greys (`#1F1F1F`, `#333333`, `#434343`)

</details>

<details>
<summary><b>🗂️ Project structure</b></summary>

```
moan/
├── app/src/main/java/com/masud/moan/
│   ├── MainActivity.kt          # Drawer, theme toggle, navigation
│   ├── home/                    # Home grid (watermark cards)
│   ├── moan/                    # Sound
│   ├── hardcore/                # Power, orientation, floating ball, panel
│   ├── balls/                   # Ball settings + auto-hide
│   ├── network/                 # Switcher, WhatsApp opener
│   ├── clipboard/               # Auto-saved copies (SQLite)
│   ├── spy/                     # Camera + screen recording
│   ├── thirdeye/                # Screen Share + Camera Live
│   ├── update/                  # In-app update (GitHub releases)
│   ├── applock/                 # Accessibility service (slim)
│   └── ui/theme/                # Colours, theme, shared components
└── app/src/main/res/
    └── xml/app_lock_service_config.xml
```

</details>

---

<div align="center">

**Moan** — made for one phone, one thumb, and no patience for clutter.

</div>
