<div align="center">

# R I N O X   P L A Y E R

### BEYOND PLAYBACK. INTO THE EXPERIENCE.

**A more complete way to experience your media on Android.**

<p>
  <img src="https://img.shields.io/badge/PLATFORM-ANDROID-111827?style=for-the-badge&logo=android&logoColor=3DDC84" />
  <img src="https://img.shields.io/badge/BUILT_WITH-KOTLIN-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" />
  <img src="https://img.shields.io/badge/UI-JETPACK_COMPOSE-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" />
  <img src="https://img.shields.io/badge/PLAYBACK-MEDIA3-0B7285?style=for-the-badge" />
  <img src="https://img.shields.io/badge/EXTENSIONS-NEXTLIB_FFMPEG-334155?style=for-the-badge" />
</p>

<p>
  <a href="https://github.com/rifadhasan3429/Rinox-Player/releases">
    <img src="https://img.shields.io/badge/⬇_GET_RINOX-LATEST_RELEASE-16A34A?style=for-the-badge" />
  </a>
  <a href="https://github.com/rifadhasan3429/Rinox-Player">
    <img src="https://img.shields.io/badge/⌘_EXPLORE_SOURCE-CODE-18181B?style=for-the-badge&logo=github" />
  </a>
</p>

**One player. Multiple layers of control. A project built to keep evolving.**

</div>

---

## CONTENTS

- [The Rinox Philosophy](#-the-rinox-philosophy)
- [Experience Rinox](#-experience-rinox)
- [Inside the Player](#-inside-the-player)
- [Playback Architecture](#-playback-architecture)
- [Subtitle Intelligence](#-subtitle-intelligence)
- [Audio Experience](#-audio-experience)
- [Your Media Library](#-your-media-library)
- [Personalization & Privacy](#-personalization--privacy)
- [System Architecture](#-system-architecture)
- [Capability Overview](#-capability-overview)
- [Download & Install](#-download--install)
- [Technology Stack](#-technology-stack)
- [Project Direction](#-project-direction)
- [Privacy & Network Transparency](#-privacy--network-transparency)
- [License](#-license)

---

# ◈ THE RINOX PHILOSOPHY

A media player should do more than open a file.

It should give you control over how media is rendered, how sound is experienced, how subtitles are discovered and customized, and how your collection is organized.

**Rinox Player** is an Android media player project bringing these parts together in one experience.

Built with Kotlin and Jetpack Compose, its playback stack is based on AndroidX Media3 / ExoPlayer with NextLib FFmpeg extensions. Around that foundation, Rinox combines playback controls, subtitle tools, audio customization, media-library management and privacy-oriented features.

> **The ambition:** make powerful media controls feel like a natural part of everyday playback.

Rinox is an evolving project. Its goal is not to make unsupported promises or chase feature counts. Its goal is to build a cohesive player where the engine, interface and everyday workflow work together.

---

# ◈ EXPERIENCE RINOX

<div align="center">

<!-- KEEP THESE EXISTING SCREENSHOT REFERENCES AND FILENAMES UNCHANGED -->
<img src="s1.jpg" width="24%" />
<img src="s2.jpg" width="24%" />
<img src="s3.jpg" width="24%" />
<img src="s4.jpg" width="24%" />

<br/>

<img src="s5.jpg" width="90%" />

</div>

---

# ◈ INSIDE THE PLAYER

## 01 / PLAYBACK CONTROL

**Your media. Your pace. Your frame.**

Rinox brings essential playback interactions together so the viewing experience can be adjusted without turning every action into a complicated workflow.

| Control | Experience |
|:--|:--|
| Brightness gesture | Adjust display brightness during playback |
| Volume gesture | Adjust playback volume |
| Seek navigation | Move through the current media timeline |
| Pinch zoom | Magnify the video view |
| Pan | Reposition a zoomed video |
| Crop & Stretch | Change how video content fits the screen |
| Playback speed | Adjust playback rate |
| A–B repeat | Repeat a selected segment |
| Audio track selection | Switch between available audio tracks |
| Picture-in-Picture | Continue viewing in supported PiP mode |

### THE CONTROL LOOP

```mermaid
flowchart LR
    A["▶ Media playing"] --> B["User interaction"]
    B --> C{"Control type"}
    C --> D["Timeline / Seek"]
    C --> E["Display / Zoom"]
    C --> F["Audio / Volume"]
    C --> G["Playback options"]
    D --> H["Updated playback state"]
    E --> H
    F --> H
    G --> H
    H --> A
```

---

## 02 / PLAYBACK ENGINE

### A layered playback foundation

Rinox uses AndroidX Media3 / ExoPlayer as its playback foundation and integrates NextLib FFmpeg extensions for additional media-decoding capabilities.

The app exposes available decoding choices through its playback experience:

- **HW** — hardware decoding path.
- **HW+** — enhanced hardware mode where available.
- **SW** — software decoding path where supported.

The actual decoder selected and the formats that can be played depend on the installed build, available extensions, Android version, device decoder capabilities and the media file itself.

### ENGINE AT A GLANCE

| Layer | Role |
|:--|:--|
| Media3 / ExoPlayer | Playback framework and media pipeline |
| NextLib FFmpeg extensions | Additional decoding/rendering integration |
| Android media codecs | Device-provided hardware decoding |
| Software decoding | Alternative path where supported |
| Player interface | Playback controls and user interaction |

**No universal compatibility claim:** high-resolution, high-frame-rate, codec and container support can vary by device and file. Rinox aims to use the available playback paths rather than pretend every device has identical capabilities.

---

## 03 / SUBTITLE INTELLIGENCE

### Find it. Load it. Make it yours.

Subtitles are part of the viewing experience, not an afterthought.

Rinox brings subtitle discovery and playback customization into the player workflow.

**Subtitle tools include:**

- Online subtitle search from supported sources.
- Automatic title and episode information detection.
- Subtitle download and application.
- Local and external subtitle loading.
- Subtitle appearance customization.
- Size, color, shadow and outline controls.
- Subtitle position adjustment.
- Subtitle delay / synchronization adjustment.
- Supported SRT, VTT and ASS subtitle workflows.

### AI-ASSISTED SUBTITLE TRANSLATION

Rinox also includes an AI subtitle translation workflow designed to help make subtitle content accessible across languages.

Languages represented in the project experience include:

**বাংলা · English · Hindi · Korean · Japanese · Arabic · Spanish · and more.**

Translation availability depends on the configured translation service and network access.

```mermaid
flowchart TD
    A["Current video"] --> B["Subtitle discovery"]
    B --> C["Choose a subtitle"]
    C --> D["Load into playback"]
    D --> E["Customize appearance"]
    E --> F["Adjust synchronization"]
    F --> G["Viewing experience"]
    C --> H["AI translation workflow"]
    H --> I["Translated subtitle"]
    I --> D
```

---

## 04 / AUDIO EXPERIENCE

### More control over what you hear.

Rinox brings audio-related controls into the same media experience.

- Built-in equalizer presets.
- Software volume boost control.
- Multi-track audio switching.
- Background audio playback.
- Configurable audio settings.

Audio output is affected by the Android audio path, device hardware, connected headphones or speakers, source encoding and the selected playback configuration.

**The objective:** useful control without compromising the stability of playback.

---

## 05 / YOUR MEDIA LIBRARY

### A player should understand your collection.

Rinox includes a media-browsing experience built around folders and video files.

- Folder-based media browsing.
- Video-file listing.
- Search and media organization.
- Natural episode sorting, such as `S01E02` before `S01E10`.
- Batch media-management workflows.
- Cached library information for a faster return to the collection.

### FROM COLLECTION TO PLAYBACK

```mermaid
flowchart TD
    A["Device media"] --> B["Rinox media library"]
    B --> C["Folder browser"]
    B --> D["Video browser"]
    C --> E["Select media"]
    D --> E
    E --> F["Rinox Player"]
    F --> G["Playback session"]
    G --> H["Return to library"]
```

---

# ◈ PERSONALIZATION & PRIVACY

## A viewing experience that feels personal

Rinox includes a dark and light appearance direction, alongside player controls and configurable media settings.

- Dark interface with an AMOLED-oriented visual approach.
- Light theme.
- Customizable player experience.
- Configurable playback and subtitle settings.

## PIN-PROTECTED PRIVACY VAULT

Rinox includes a PIN-protected Privacy Vault workflow for media the user wants to keep separate from the regular browsing experience.

Use privacy features responsibly and keep your PIN secure.

---

# ◈ PLAYBACK ARCHITECTURE

The following diagram represents the high-level application responsibilities, not a claim that every feature runs in one linear pipeline.

```mermaid
flowchart TB
    subgraph APP["RINOX PLAYER · ANDROID APPLICATION"]
        UI["Jetpack Compose UI"]
        LIB["Media Library"]
        PLAYER["Player Screen & Controls"]
        SUB["Subtitle Features"]
        AUDIO["Audio Controls"]
        VAULT["Privacy Vault"]
    end

    subgraph PLAYBACK["PLAYBACK FOUNDATION"]
        M3["AndroidX Media3 / ExoPlayer"]
        NEXT["NextLib FFmpeg Extensions"]
        CODECS["Available Android Decoders"]
    end

    DEVICE["Local Media Files"]
    NETWORK["Supported Online Services"]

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
```

## THE EXPERIENCE, BROKEN INTO LAYERS

| Layer | Responsibility |
|:--|:--|
| Presentation | Screens, controls, navigation and visual feedback |
| Media library | Folder and file discovery / organization |
| Playback | Media session and playback control |
| Decoder integration | Media3 and available extension paths |
| Subtitle workflow | Discovery, loading, styling and translation |
| Audio workflow | Equalizer and audio-related controls |
| Privacy workflow | PIN-protected private media area |

---

# ◈ CAPABILITY OVERVIEW

A concise overview of the current project feature set described in this README.

| Area | Capability |
|:--|:--|
| Playback | Media3 / ExoPlayer foundation |
| Decoder integration | NextLib FFmpeg extensions |
| Decoder choices | HW / HW+ / SW modes in the app |
| Playback controls | Seek, speed, A–B repeat |
| Video interaction | Zoom, pan, crop and stretch |
| Audio | Equalizer presets and track selection |
| Volume | Software volume boost control |
| Subtitles | Online search and local/external loading |
| Subtitle styling | Size, color, shadow, outline and position |
| Subtitle timing | Delay / synchronization control |
| Translation | AI-assisted subtitle translation |
| Media library | Folder and video browsing |
| Organization | Search, sorting and batch workflows |
| Privacy | PIN-protected Privacy Vault |
| Display | Dark and light appearance |
| PiP | Picture-in-Picture workflow |

**Compatibility note:** feature availability and playback results may vary with the installed version, Android version, device hardware, decoder support, permissions, source media and network/service availability.

---

# ◈ DOWNLOAD & INSTALL

<div align="center">

### GET THE LATEST RINOX PLAYER BUILD

<a href="https://github.com/rifadhasan3429/Rinox-Player/releases">
  <img src="https://img.shields.io/badge/OPEN_OFFICIAL_RELEASES-DOWNLOAD-16A34A?style=for-the-badge&logo=github&logoColor=white" />
</a>

**Download only from the official repository release page.**

</div>

1. Open the official Releases page.
2. Choose the latest available release.
3. Download the APK asset that matches your device architecture, if multiple variants are provided.
4. Install the APK using Android's installation flow.
5. If Android asks for permission to install from that source, review the prompt and allow it only if you trust the file and its origin.

[**→ Rinox Player — Official Releases**](https://github.com/rifadhasan3429/Rinox-Player/releases)

[**→ Rinox Player — Source Repository**](https://github.com/rifadhasan3429/Rinox-Player)

---

# ◈ BUILT WITH MODERN ANDROID TECHNOLOGY

<div align="center">

<img src="https://img.shields.io/badge/Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white" />
<img src="https://img.shields.io/badge/Jetpack_Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" />
<img src="https://img.shields.io/badge/Material_3-6750A4?style=flat-square" />
<img src="https://img.shields.io/badge/AndroidX_Media3-3DDC84?style=flat-square&logo=android&logoColor=white" />
<img src="https://img.shields.io/badge/Gradle_Kotlin_DSL-02303A?style=flat-square&logo=gradle&logoColor=white" />
<img src="https://img.shields.io/badge/GitHub_Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white" />

</div>

| Component | Technology |
|:--|:--|
| Primary language | Kotlin |
| UI framework | Jetpack Compose |
| UI components | Material 3 |
| Playback framework | AndroidX Media3 / ExoPlayer |
| Extended media integration | NextLib FFmpeg extensions |
| Build configuration | Gradle Kotlin DSL |
| Automation | GitHub Actions |

---

# ◈ PROJECT DIRECTION

Rinox is being developed as an evolving Android media player.

The long-term direction is centered on several engineering priorities:

- Playback reliability across a broad range of Android devices.
- Better use of available hardware and software decoding paths.
- Responsive player controls and a consistent interface.
- A more integrated subtitle workflow.
- Useful audio customization.
- Dependable media-library management.
- Careful privacy and permission handling.

The project will continue to evolve through implementation, testing and real-device validation.

### THE PRINCIPLE

**Build the experience. Verify the engineering. Improve every layer.**

Rinox does not claim to outperform every established media player in every category. It aims to earn its place through thoughtful engineering, useful features and continuous improvement.

---

# ◈ PRIVACY & NETWORK TRANSPARENCY

Rinox includes both offline media workflows and features that require internet access.

Internet connectivity may be used for supported online functionality, including:

- Online subtitle search and downloads.
- AI subtitle translation.
- GitHub release / application update checks.

Local media access depends on Android permissions and the access granted by the user.

The Privacy Vault is PIN-protected. A PIN feature should not be interpreted as a guarantee of device-level encryption unless that implementation is separately documented and verified.

For the exact permissions, network endpoints and data-handling behaviour, refer to the current source code and release build.

---

# ◈ OPEN SOURCE & CONTRIBUTION

Rinox Player is maintained in this repository:

**[github.com/rifadhasan3429/Rinox-Player](https://github.com/rifadhasan3429/Rinox-Player)**

You can explore the source, review changes, report reproducible issues and follow future releases through GitHub.

When reporting a playback issue, useful details include:

- Rinox version and build.
- Android version and device model.
- Media container and codec.
- Resolution, frame rate and bit depth, if known.
- Selected decoder mode.
- A short description of the steps that reproduce the issue.

Clear technical reports make it easier to investigate real problems.

---

# ◈ LICENSE

This project identifies its license as **GNU General Public License v3.0**.

See the [`LICENSE`](LICENSE) file in the repository for the full license text. The license badge and this statement should match the actual LICENSE file distributed with the source.

---

<div align="center">

# R I N O X   P L A Y E R

### ENGINEERED FOR THE WAY YOU WATCH.

**A media experience in progress. A bigger vision in motion.**

Crafted by **Rifad Hasan**

[**DOWNLOAD**](https://github.com/rifadhasan3429/Rinox-Player/releases)
&nbsp; · &nbsp;
[**SOURCE CODE**](https://github.com/rifadhasan3429/Rinox-Player)

<sub>© Rinox Player · Built for Android</sub>

</div>
