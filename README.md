![Rinox Player Banner](banner.jpg)

# R I N O X &nbsp; P L A Y E R
### BEYOND PLAYBACK. INTO THE EXPERIENCE.

**A more complete way to experience your media on Android.**

![Platform](https://shields.io)
![Kotlin](https://shields.io)
![Compose](https://shields.io)
![Media3](https://shields.io)
![FFmpeg](https://shields.io)

[![Latest Release](https://shields.io)](https://github.com)
[![Downloads](https://shields.io)](https://github.com)
[![Stars](https://shields.io)](https://github.com)
[![Orion Store](https://shields.io)](https://github.com)
[![License](https://shields.io)](LICENSE)

<div align="center">

[**⬇ DOWNLOAD LATEST RELEASE**](https://github.com)
&nbsp; · &nbsp;
[**⌘ EXPLORE SOURCE CODE**](https://github.com)
&nbsp; · &nbsp;
[**🐛 REPORT ISSUE**](https://github.com)

</div>

**One player. Multiple layers of control. A project built to keep evolving.**

Rinox Player is an open-source Android media player built with **Kotlin**, **Jetpack Compose**, and **Material 3**, using **AndroidX Media3 / ExoPlayer** with **NextLib FFmpeg** extensions as its playback foundation. It brings precision playback controls, 27+ source subtitle discovery with AI-assisted translation, audio customization, flexible media-library organization, and a 4-digit PIN Privacy Vault into one cohesive experience.

---

## CONTENTS

- [Visual Showcase](#visual-showcase)
  - [App & Library UI](#app--library-ui)
  - [Player Screen & Controls](#player-screen--controls)
  - [Pro Settings & Appearance](#pro-settings--appearance)
  - [Privacy Vault](#privacy-vault)
- [Real-Device Performance](#real-device-performance)
- [Playback Experience](#playback-experience)
- [Playback Engine & Decoder Modes](#playback-engine--decoder-modes)
- [Subtitle Experience & AI Translation](#subtitle-experience--ai-translation)
- [Audio & Headphone Experience](#audio--headphone-experience)
- [Media Library & Organization](#media-library--organization)
- [Privacy Vault & Themes](#privacy-vault--themes)
- [Architecture & Technology Stack](#architecture--technology-stack)
- [Privacy & Network Transparency](#privacy--network-transparency)
- [Download, Installation & Troubleshooting](#download-installation--troubleshooting)
- [Contributing & License](#contributing--license)

---
## VISUAL SHOWCASE

### App & Library UI

<div align="center">
  <img src="s1.jpg" width="24%" alt="Folders Light Theme" />
  <img src="s2.jpg" width="24%" alt="Folders AMOLED Dark Theme" />
  <img src="s3.jpg" width="24%" alt="Video List Light Theme" />
  <img src="s4.jpg" width="24%" alt="Video List AMOLED Dark Theme" />
</div>

<br/>

<div align="center">
  <img src="s5.jpg" width="32%" alt="View and Sort Controls" />
  <img src="s6.jpg" width="32%" alt="Customizable Card Badges" />
  <img src="s7.jpg" width="32%" alt="All Videos Library View" />
</div>

> Clean folder browsing and All Videos views across **Flagship Light** and **AMOLED Dark** themes, paired with **View & Sort** controls and customizable card metadata badges.

---

### Player Screen & Controls

<div align="center">
  <img src="s12.jpg" width="49%" alt="Landscape Player Controls and 110% Zoom" />
  <img src="s13.jpg" width="49%" alt="Player Zoom Control at 50%" />
</div>

<br/>

<div align="center">
  <img src="s14.jpg" width="49%" alt="Online Subtitle Search with Auto Episode Detection" />
  <img src="s15.jpg" width="49%" alt="Expanded Player Quick Tools Toolbar" />
</div>

<br/>

<div align="center">
  <img src="s16.jpg" width="32%" alt="Portrait Player Mode at 127% Zoom" />
</div>

> Distraction-free landscape and portrait playback with quick toolbar actions (**Equalizer**, **Night Mode**, **Speed**, **Screenshot**, **Background Play**, **Rotation**, **Shuffle**), live zoom percentage controls, and built-in online subtitle search.

---

### Pro Settings & Appearance

<div align="center">
  <img src="s8.jpg" width="32%" alt="Pro Settings Appearance and 6 Accent Colors" />
  <img src="s9.jpg" width="32%" alt="Pro Settings Player Controls and Hybrid Decoder" />
  <img src="s10.jpg" width="32%" alt="Pro Settings Audio, Subtitle Engine and Updates" />
</div>

> Granular customization across **6 Accent Theme Colors**, card metadata toggles, **Tap-to-Seek** steps, **Hybrid Decoder Priority**, **Smooth Performance Mode**, headphone rules, and in-app update checks.

---

### Privacy Vault

<div align="center">
  <img src="s11.jpg" width="32%" alt="Create 4-Digit Privacy Vault PIN" />
</div>

> Dedicated **4-digit PIN-protected Privacy Vault** to keep selected local videos separate from the regular library view.

---

## REAL-DEVICE PERFORMANCE

### Tested across LOW, MID, and HIGH device tiers.

<div align="center">

![Low tier](https://shields.io)
![Mid tier](https://shields.io)
![High tier](https://shields.io)

</div>

| Evaluation Area | Observed Behaviour |
| :--- | :--- |
| **Timeline Seeking** | Immediate seek-bar response across tested local media files |
| **Playback Controls & Gestures** | Responsive overlay interaction and edge swipes without UI freezes |
| **Frame Pacing** | Built-in **Smooth Performance Mode** for mid-range device optimization |
| **Session Stability** | No crashes or control locks observed during test sessions |

> **Designed for responsive everyday playback across performance tiers.**

<sub>Testing note: These are qualitative observations from real devices rather than standardized synthetic benchmarks. Performance varies with device hardware, Android version, media codec, resolution, frame rate, and decoder configuration.</sub>

---

## PLAYBACK EXPERIENCE

### Your media. Your pace. Your frame.

| Control / Feature | Capability |
| :--- | :--- |
| **Timeline & Tap-to-Seek** | Direct seek-bar navigation with configurable **Tap-to-Seek steps** (`5s`, `10s`, `15s`, `30s`) and playback position resume |
| **Vertical Edge Swipes** | Left-edge swipe for **screen brightness** and right-edge swipe for **volume** |
| **Zoom, Pan & Fit** | Pinch-to-zoom, live percentage zoom (`50%`–`127%+`), pan, **crop**, and **stretch** display modes |
| **Quick Player Toolbar** | Instant access to **Playback Speed**, **A–B Repeat**, **Night Mode**, **In-Player Screenshot**, **Screen Rotation**, **Shuffle**, and **Screen Lock** |
| **Picture-in-Picture (PiP)** | Continue watching in a floating window on supported Android versions |
| **Background Audio** | Listen to media audio when leaving the video screen or via **Auto Headphone Background Mode** |

---

## PLAYBACK ENGINE & DECODER MODES

Rinox Player pairs **AndroidX Media3 / ExoPlayer** with **NextLib FFmpeg extensions** to balance power-efficient hardware decoding with broad software compatibility.

```mermaid
flowchart TD
    FILE["Local Media File"] --> M3["AndroidX Media3 / ExoPlayer"]
    M3 --> DEC{"Decoder Selection"}
    DEC -->|HW / HW+| CODECS["Android Device Hardware Codecs"]
    DEC -->|SW| FFMPEG["NextLib FFmpeg Software Path"]
    CODECS --> OUT["Audio & Video Render Output"]
    FFMPEG --> OUT
```

| Decoder Mode | Role & Behaviour |
| :--- | :--- |
| **HW** | Uses the device's standard hardware decoding path for energy-efficient playback |
| **HW+** | Enhanced hardware-oriented decoding mode where supported by the device pipeline |
| **SW** | Software decoding backed by **NextLib FFmpeg**—helpful when hardware codecs struggle with specific profiles, at higher CPU usage |

> **Compatibility note:** Actual codec support and decoder availability depend on your Android version, device chipset, and source media profile.

---


## SUBTITLE EXPERIENCE & AI TRANSLATION

### Find it. Load it. Translate it.

- **Online Subtitle Search:** Search across **27+ verified subtitle sources** with automatic movie/series title and episode detection (e.g., `S01E08`) and language filters.
- **Local & Auto-Loading:** Automatically loads matching `.srt`, `.ass`, `.ssa`, and `.vtt` subtitle files alongside manual external subtitle loading.
- **Appearance & Sync:** Customize font size (e.g., `18sp`), text color, shadow, outline, screen placement, and subtitle timing delay during playback.
- **AI-Assisted Subtitle Translation:** Translate subtitle content across multiple languages—including **বাংলা · English · Hindi · Korean · Japanese · Arabic · Spanish**, and more—via supported translation services.

<sub>Note: Online subtitle search and AI-assisted translation require network access and depend on configured service availability. AI translations should be reviewed when exact wording matters.</sub>

---

## AUDIO & HEADPHONE EXPERIENCE

- **Multi-Track Selection:** Switch seamlessly between embedded audio tracks when a media container includes multiple streams.
- **Equalizer & Volume Boost:** Customize sound output with built-in **Equalizer** presets and **Software Volume Boost**.
- **Smart Headphone Controls:** Configure **Auto-Pause on Headphone Unplug** and **Auto Headphone Background Mode** directly in **Pro Settings**.

---

## MEDIA LIBRARY & ORGANIZATION

- **Flexible Views & Layouts:** Browse by **Folders**, **Files**, or **All Videos** in **List** or **Grid** layout across Flagship Light and AMOLED Dark themes.
- **10 Sort Modes & Natural Episode Ordering:** Sort by Title, Date, Played time, Status, Length, Size, Resolution, Path, Frame rate, or Type (`A to Z` / `Z to A`), with **natural episode sorting** (`S01E01`, `S01E02`, ..., `S01E10`).
- **Customizable Card Badges:** Toggle individual metadata pills on or off—**Resolution (`1080p/4K`)**, **File Size (`MB/GB`)**, **Frame Rate (`FPS`)**, **File Extension (`MKV/MP4`)**, **Folder Path**, **Folder Total Duration**, **Subtitle Badges (`SRT/ASS`)**, and **`NEW` Video Tags**.
- **Cached Library & Re-Scan:** Fast cached library loading with manual **Re-scan Storage Library** support in settings.

---

## PRIVACY VAULT & THEMES

- **4-Digit PIN Privacy Vault:** Keep selected videos separated from the main library behind a **4-digit PIN** workflow. *(Note: The Privacy Vault provides PIN access control and should not be treated as full-disk or cryptographic file encryption unless separately documented.)*
- **AMOLED Dark & Flagship Light Themes:** Switch between true AMOLED black dark mode and clean light mode, customized with **6 Accent Theme Colors**.

---


## ARCHITECTURE & TECHNOLOGY STACK

```mermaid
flowchart TB
    subgraph APP["RINOX PLAYER · ANDROID APPLICATION"]
        UI["Jetpack Compose & Material 3 UI"]
        LIB["Media Library & View/Sort Engine"]
        PLAYER["Player Screen & Gesture Controls"]
        SUB["Subtitle Search & AI Translation"]
        AUDIO["Audio & Headphone Controls"]
        VAULT["4-Digit PIN Privacy Vault"]
        SETTINGS["Pro Settings"]
    end

    subgraph ENGINE["PLAYBACK FOUNDATION"]
        M3["AndroidX Media3 / ExoPlayer"]
        NEXT["NextLib FFmpeg Extensions"]
        CODECS["Android Device Hardware Codecs"]
    end

    DEVICE["Local Media Files"]
    NETWORK["Online Subtitle & Translation Services"]

    DEVICE --> LIB
    LIB --> PLAYER
    UI --> LIB
    UI --> PLAYER
    PLAYER --> M3
    M3 --> NEXT
    M3 --> CODECS
    SUB <--> PLAYER
    SUB <--> NETWORK
    AUDIO --> PLAYER
    VAULT --> LIB
    SETTINGS --> PLAYER
```

<div align="center">

![Kotlin](https://shields.io)
![Jetpack Compose](https://shields.io)
![Material 3](https://shields.io)
![Media3](https://shields.io)
![Gradle](https://shields.io)
![GitHub Actions](https://shields.io)

</div>

| Component | Technology |
| :--- | :--- |
| **Primary Language** | Kotlin |
| **UI & Design System** | Jetpack Compose · Material 3 (AMOLED Dark & Flagship Light) |
| **Playback Framework** | AndroidX Media3 / ExoPlayer |
| **Extended Decoding** | NextLib FFmpeg Extensions |
| **Target Architecture** | 64-Bit ARM64 |
| **Build & CI** | Gradle Kotlin DSL · GitHub Actions |

---

## PRIVACY & NETWORK TRANSPARENCY

Rinox Player processes local media on-device while using internet connectivity strictly for optional online features:

- **Local Media Access:** Library browsing, playback, and the Privacy Vault operate on local storage subject to Android media permissions.
- **Network-Dependent Features:** Internet connectivity is used only when invoking **online subtitle search/downloads**, **AI-assisted subtitle translation**, or **in-app GitHub release update checks**.
- **Privacy Vault Scope:** The Privacy Vault is protected via a **4-digit PIN** workflow and should not be interpreted as full-disk or cryptographic file encryption unless separately documented.

---

## DOWNLOAD, INSTALLATION & TROUBLESHOOTING

### Download & Installation

1. Open the [**Official GitHub Releases**](https://github.com) page (or install via **Orion Store**).
2. Download the latest `.apk` asset (64-Bit ARM64).
3. Open the downloaded APK on your Android device and allow installation from your browser/file manager if prompted.

### Troubleshooting

If a media file does not play as expected:
- Switch between **HW**, **HW+**, and **SW** decoder modes in the player or **Pro Settings**.
- Confirm that storage/media permissions are granted and test whether the issue is isolated to a specific codec, container, or file.
- Toggle **Smooth Performance Mode** if you experience frame-pacing issues on mid-range hardware.

### Reporting Issues

Found a bug or playback issue? [**Open a GitHub Issue**](https://github.com) and include:
- **Rinox version & build** (e.g., `v1.0.345`)
- **Android version** & **device model**
- **Media container, codec, resolution & frame rate**
- **Selected decoder mode** (`HW` / `HW+` / `SW`) and **steps to reproduce**

---

## CONTRIBUTING & LICENSE

Contributions, bug reports, and constructive technical feedback are welcome via [**GitHub Issues**](https://github.com) and Pull Requests.

Rinox Player is licensed under the **GNU General Public License v3.0**. See the [`LICENSE`](LICENSE) file in this repository for full license terms.

---

<div align="center">

# R I N O X &nbsp; P L A Y E R
### ENGINEERED FOR THE WAY YOU WATCH.

**Crafted by [Rifad Hasan](https://github.com)**

[**DOWNLOAD**](https://github.com)
&nbsp; · &nbsp;
[**SOURCE CODE**](https://github.com)
&nbsp; · &nbsp;
[**ORION STORE**](https://github.com)
&nbsp; · &nbsp;
[**REPORT ISSUE**](https://github.com)

<sub>© Rinox Player · Built for Android</sub>

</div>
