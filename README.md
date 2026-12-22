# R I N O X   P L A Y E R
### BEYOND PLAYBACK. INTO THE EXPERIENCE.

**A more complete way to experience your media on Android.**

![Platform](https://img.shields.io/badge/PLATFORM-ANDROID-111827?style=for-the-badge&logo=android&logoColor=3DDC84)
![Kotlin](https://img.shields.io/badge/BUILT_WITH-KOTLIN-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/UI-JETPACK_COMPOSE-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![Media3](https://img.shields.io/badge/PLAYBACK-MEDIA3-0B7285?style=for-the-badge)
![FFmpeg](https://img.shields.io/badge/EXTENSIONS-NEXTLIB_FFMPEG-334155?style=for-the-badge)

[![Latest Release](https://img.shields.io/github/v/release/rifadhasan3429/Rinox-Player?logo=github&label=Latest%20Release)](https://github.com/rifadhasan3429/Rinox-Player/releases)
[![Downloads](https://img.shields.io/github/downloads/rifadhasan3429/Rinox-Player/total?logo=github&label=GitHub%20downloads)](https://github.com/rifadhasan3429/Rinox-Player/releases)
[![Stars](https://img.shields.io/github/stars/rifadhasan3429/Rinox-Player?style=social)](https://github.com/rifadhasan3429/Rinox-Player/stargazers)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)

<div align="center">

[**⬇ DOWNLOAD LATEST RELEASE**](https://github.com/rifadhasan3429/Rinox-Player/releases)
&nbsp; · &nbsp;
[**⌘ EXPLORE SOURCE CODE**](https://github.com/rifadhasan3429/Rinox-Player)

</div>

**One player. Multiple layers of control. A project built to keep evolving.**

Rinox Player is an Android media player focused on bringing playback controls, subtitle tools, audio customization, media-library management and privacy-oriented features into one cohesive experience.

Built with Kotlin and Jetpack Compose, Rinox uses AndroidX Media3 / ExoPlayer with NextLib FFmpeg extensions as its playback foundation.

---

# CONTENTS

- [Experience Rinox](#experience-rinox)
- [Real-Device Performance](#real-device-performance)
- [Playback Experience](#playback-experience)
- [Playback Engine](#playback-engine)
- [Decoder Modes](#decoder-modes)
- [Video Controls](#video-controls)
- [Subtitle Experience](#subtitle-experience)
- [AI-Assisted Translation](#ai-assisted-subtitle-translation)
- [Audio Experience](#audio-experience)
- [Media Library](#media-library)
- [Media Organization](#media-organization)
- [Privacy Vault](#privacy-vault)
- [Themes and Interface](#themes-and-interface)
- [Picture-in-Picture](#picture-in-picture)
- [Background Audio](#background-audio)
- [Capability Overview](#capability-overview)
- [Playback Architecture](#playback-architecture)
- [Technology Stack](#technology-stack)
- [Privacy and Network Transparency](#privacy-and-network-transparency)
- [Download and Installation](#download-and-installation)
- [Troubleshooting](#troubleshooting)
- [Reporting Issues](#reporting-issues)
- [Project Direction](#project-direction)
- [License](#license)

---

# EXPERIENCE RINOX

<div align="center">

<!-- Keep the existing screenshot filenames unchanged. -->
<img src="s1.jpg" width="24%" alt="Rinox Player screenshot 1" />
<img src="s2.jpg" width="24%" alt="Rinox Player screenshot 2" />
<img src="s3.jpg" width="24%" alt="Rinox Player screenshot 3" />
<img src="s4.jpg" width="24%" alt="Rinox Player screenshot 4" />

<br/>

<img src="s5.jpg" width="90%" alt="Rinox Player screenshot 5" />

</div>

Rinox is designed around a simple idea: the player should stay easy to use while giving users meaningful control over the viewing experience.

The interface brings common playback actions together instead of making users move through multiple screens for every adjustment.

---

# REAL-DEVICE PERFORMANCE

### Tested across different performance tiers.

Rinox Player has been tested on devices representing **LOW**, **MID** and **HIGH** performance tiers.

During these tests, the core playback interactions were observed to remain responsive across the tested devices.

<div align="center">

![Low tier](https://img.shields.io/badge/TESTED-LOW_TIER-64748B?style=for-the-badge)
![Mid tier](https://img.shields.io/badge/TESTED-MID_TIER-0EA5E9?style=for-the-badge)
![High tier](https://img.shields.io/badge/TESTED-HIGH_TIER-16A34A?style=for-the-badge)

</div>

## Performance observations

| Test area | Observation |
|:--|:--|
| Timeline seeking | Fast response to seek-bar input |
| Playback controls | Responsive interaction during testing |
| Player interaction | No noticeable control freeze observed |
| Stability | No crash observed during these test sessions |
| Device tiers | LOW, MID and HIGH |

## A responsive interaction cycle

```mermaid
flowchart TD
    A(["Media playing"]) --> B["User interaction"]
    B --> C{"Interaction type"}
    C --> D["Timeline seek"]
    C --> E["Playback control"]
    C --> F["Player gesture"]
    D --> G["Playback state update"]
    E --> G
    F --> G
    G --> H["Interface feedback"]
    H --> I{"More interaction?"}
    I -->|Yes| B
    I -->|No| A

    classDef start fill:#102a43,stroke:#38bdf8,color:#fff,stroke-width:2px
    classDef action fill:#172554,stroke:#818cf8,color:#fff
    classDef result fill:#064e3b,stroke:#34d399,color:#fff
    class A start
    class B,C,D,E,F action
    class G,H,I result
```

## What was observed

- The seek bar responded quickly to user input.
- Playback controls remained responsive during the test sessions.
- No crashes were observed during the described tests.
- No freezes were observed during the described tests.

> **Designed for responsive everyday playback across performance tiers.**

<sub>Testing note: These are qualitative observations from a limited set of real devices, not standardized benchmark results. Performance can vary with device hardware, Android version, media codec, resolution, frame rate, file condition and decoder configuration.</sub>

---

# PLAYBACK EXPERIENCE

## Your media. Your pace. Your frame.

Rinox brings playback interactions together in one player interface.

| Feature | Description |
|:--|:--|
| Timeline seeking | Move through the current media timeline |
| Brightness gesture | Adjust screen brightness during playback |
| Volume gesture | Adjust playback volume |
| Pinch zoom | Magnify the video view |
| Pan | Reposition a zoomed video |
| Crop | Change how the video is framed |
| Stretch | Adjust video display proportions |
| Playback speed | Change playback rate |
| A–B repeat | Repeat a selected section |
| Audio track selection | Switch between available audio tracks |
| Decoder selection | Choose an available decoding mode |
| Picture-in-Picture | Continue viewing in supported PiP mode |

## Playback interaction map

```mermaid
flowchart TD
    P["Rinox Player"] --> G["Gesture controls"]
    P --> T["Timeline controls"]
    P --> V["Video view controls"]
    P --> A["Audio controls"]
    P --> O["Playback options"]

    G --> B["Brightness"]
    G --> C["Volume"]
    G --> S["Swipe seeking"]

    T --> SK["Seek position"]
    T --> AB["A-B repeat"]

    V --> Z["Pinch zoom"]
    V --> PN["Pan"]
    V --> CR["Crop / Stretch"]

    A --> AT["Audio track"]
    A --> EQ["Equalizer settings"]

    O --> SP["Playback speed"]
    O --> DM["Decoder mode"]
    O --> PP["Picture-in-Picture"]
```

## Timeline seeking

The seek bar provides direct access to the playback timeline.

Users can move to another position in the current media without navigating away from the player.

Seeking responsiveness may depend on the media file, decoder, device and playback pipeline.

## Playback speed

Change the playback rate to match the content and viewing preference.

Playback speed is part of the player controls and can be adjusted during supported playback sessions.

## A–B repeat

A–B repeat allows a selected section of media to be played repeatedly.

This is useful when revisiting a particular scene, line or segment.

## Audio track selection

When a media file contains multiple audio tracks, Rinox provides an option to switch between available tracks.

The tracks shown depend on the media file and playback support.

---

# PLAYBACK ENGINE

## A layered playback foundation

Rinox uses:

- **AndroidX Media3 / ExoPlayer** as the playback framework.
- **NextLib FFmpeg extensions** for additional media-decoding integration.
- **Android media codecs** where available through the device.
- **Software decoding paths** where supported by the installed build and media pipeline.

The actual decoder and playback compatibility depend on the installed build, Android version, available extensions, device decoder capabilities and the media file itself.

## Engine overview

```mermaid
flowchart TD
    FILE["Local media file"] --> MEDIA3["AndroidX Media3 / ExoPlayer"]
    MEDIA3 --> SELECT{"Available decoding path"}
    SELECT --> HW["Hardware decoder"]
    SELECT --> SW["Software decoding path"]
    HW --> RENDER["Playback output"]
    SW --> RENDER
    NEXT["NextLib FFmpeg extensions"] --> MEDIA3
    ANDROID["Android media codec support"] --> HW
```

## Playback layers

| Layer | Responsibility |
|:--|:--|
| Media3 / ExoPlayer | Playback framework and media pipeline |
| NextLib FFmpeg extensions | Additional decoding integration |
| Android media codecs | Device-provided hardware decoding |
| Software decoding | Alternative decoding path where supported |
| Player interface | Controls and user interaction |
| Media file | Source audio and video streams |

---

# DECODER MODES

Rinox exposes available decoder choices through the player experience.

## HW — Hardware decoding

Uses an available device hardware-decoding path.

Hardware decoding capability depends on the device, Android version, codec and media profile.

## HW+ — Enhanced hardware mode

Provides an additional hardware-oriented decoder choice where available in the app's playback configuration.

Actual behaviour depends on device and media support.

## SW — Software decoding

Uses a software decoding path where supported.

Software decoding can be useful when a hardware path does not handle a particular media file as expected, but it can require more processing resources.

## Decoder selection overview

| Mode | General role |
|:--|:--|
| HW | Hardware decoding path |
| HW+ | Enhanced hardware mode where available |
| SW | Software decoding path where supported |

```mermaid
flowchart TD
    START["Open media"] --> CHECK["Check available playback paths"]
    CHECK --> CHOOSE{"Select decoder"}
    CHOOSE --> H["HW"]
    CHOOSE --> HP["HW+"]
    CHOOSE --> S["SW"]
    H --> PLAY["Start playback"]
    HP --> PLAY
    S --> PLAY
    PLAY --> RESULT["Observe playback behaviour"]
```

**Compatibility note:** No single decoder mode is guaranteed to be best for every device or every file.

---

# VIDEO CONTROLS

## Brightness gesture

Adjust display brightness through the player gesture interface.

This allows brightness changes while remaining in the playback screen.

## Volume gesture

Adjust playback volume using the player gesture controls.

The available volume range and behaviour can be affected by Android audio handling and device configuration.

## Pinch zoom

Use a pinch gesture to magnify the video view.

## Pan

After zooming, reposition the visible video area using pan interaction.

## Crop and stretch

Adjust how the video is fitted to the available screen area.

These options provide alternatives to the default aspect presentation.

## Video control summary

- Brightness adjustment.
- Volume adjustment.
- Timeline seeking.
- Pinch-to-zoom.
- Pan after zoom.
- Crop display.
- Stretch display.
- Playback speed control.
- A–B repeat.
- Audio track selection.
- Decoder mode selection.
- Picture-in-Picture support.

---

# SUBTITLE EXPERIENCE

## Find it. Load it. Make it yours.

Rinox brings subtitle discovery and subtitle playback customization into the media-player workflow.

Subtitle tools include online search, local subtitle loading, appearance customization and timing adjustment.

## Subtitle discovery

- Search for subtitles through supported online sources.
- Use automatic title and episode information detection.
- Find subtitle options related to the current media.
- Download a selected subtitle where supported.

Online subtitle discovery requires network access and depends on supported sources.

## Subtitle loading

Rinox supports subtitle workflows that include:

- Local subtitle loading.
- External subtitle loading.
- Downloaded subtitle application.
- Supported subtitle formats such as SRT, VTT and ASS.

The exact rendering and styling behaviour can vary by subtitle format and file.

## Subtitle appearance

Customize the subtitle presentation through available settings.

| Setting | Purpose |
|:--|:--|
| Size | Adjust subtitle text size |
| Color | Change subtitle text color |
| Shadow | Configure text shadow |
| Outline | Configure text outline |
| Position | Adjust subtitle placement |
| Delay | Synchronize subtitle timing |

## Subtitle synchronization

Subtitle delay controls help adjust timing when subtitle text and spoken dialogue do not line up.

The user can adjust the subtitle timing during playback.

## Subtitle workflow

```mermaid
flowchart TD
    VIDEO["Current video"] --> SEARCH["Subtitle search"]
    SEARCH --> DETECT["Title / episode detection"]
    DETECT --> RESULTS["Available subtitle results"]
    RESULTS --> PICK["Choose subtitle"]
    PICK --> LOAD["Load subtitle"]
    LOAD --> STYLE["Customize appearance"]
    STYLE --> SYNC["Adjust timing"]
    SYNC --> VIEW["Continue playback"]

    PICK --> TRANSLATE["AI-assisted translation"]
    TRANSLATE --> OUTPUT["Translated subtitle"]
    OUTPUT --> LOAD
```

---

# AI-ASSISTED SUBTITLE TRANSLATION

## Make subtitle content more accessible.

Rinox includes an AI-assisted subtitle translation workflow.

The feature is designed to help users work with subtitle content across different languages.

Languages represented in the project experience include:

**বাংলা · English · Hindi · Korean · Japanese · Arabic · Spanish · and more.**

Translation availability depends on the configured translation service and network access.

## Translation workflow

1. Start with subtitle content in a supported workflow.
2. Open the AI-assisted translation feature.
3. Choose or configure the available translation option.
4. Process the subtitle content through the configured service.
5. Use the translated subtitle in the playback workflow where supported.

## Important notes

- Translation requires network access when using an online service.
- Availability depends on the configured service.
- Translation quality can vary by language and subtitle context.
- AI translation should be reviewed when exact wording matters.

---

# AUDIO EXPERIENCE

## More control over what you hear.

Rinox includes audio-related settings and playback controls in the same media experience.

## Equalizer

Use the built-in equalizer presets to adjust the audio experience.

The available presets and their effect depend on the app's audio processing configuration and the playback output path.

## Software volume boost

Rinox includes a software volume boost control.

The effective output can depend on the source media, Android audio path, connected device and current audio configuration.

## Multiple audio tracks

Switch between available audio tracks when the media file contains more than one supported track.

## Audio settings

Audio-related controls include:

- Equalizer presets.
- Software volume boost.
- Audio track selection.
- Background audio playback.
- Configurable audio settings.

## Audio signal overview

```mermaid
flowchart TD
    SOURCE["Media audio stream"] --> PLAYER["Rinox playback"]
    PLAYER --> TRACK["Audio track selection"]
    TRACK --> PROCESS["Available audio processing"]
    PROCESS --> EQ["Equalizer presets"]
    EQ --> BOOST["Software volume boost"]
    BOOST --> OUTPUT["Android audio output"]
    OUTPUT --> DEVICE["Speaker / headphones / Bluetooth"]
```

Audio output is affected by Android's audio path, device hardware, connected headphones or speakers, source encoding and selected playback configuration.

---

# MEDIA LIBRARY

## A player should understand your collection.

Rinox includes a media-browsing experience built around folders and video files.

## Folder browsing

Browse local media through the available folder-based interface.

## Video listing

View video files discovered through the app's media-library workflow.

## Search

Search within the available media collection to locate content.

## Cached library information

Rinox uses cached library information as part of its media-browsing experience, helping the app return to the collection without rebuilding every piece of displayed information from scratch.

## Media library overview

```mermaid
flowchart TD
    STORAGE["Device storage"] --> SCAN["Media discovery"]
    SCAN --> LIB["Rinox media library"]
    LIB --> FOLDERS["Folder browsing"]
    LIB --> VIDEOS["Video listing"]
    FOLDERS --> SELECT["Select media"]
    VIDEOS --> SELECT
    SELECT --> PLAYER["Open in player"]
    PLAYER --> SESSION["Playback session"]
    SESSION --> BACK["Return to library"]
```

---

# MEDIA ORGANIZATION

## Keep the collection manageable.

Rinox includes media organization workflows for browsing and managing a local video collection.

Available capabilities described in the project include:

- Folder-based browsing.
- Video-file listing.
- Media search.
- Sorting and organization.
- Natural episode sorting.
- Batch media-management workflows.
- Cached library information.

## Natural episode sorting

Episode names can contain numbers that should be interpreted naturally.

For example, a natural episode order places:

```text
S01E01
S01E02
S01E03
...
S01E09
S01E10
S01E11
```

This avoids treating the episode number only as a plain text sequence.

## Batch media management

Rinox includes batch media-management workflows for supported library operations.

The available operations depend on the current app implementation and Android storage permissions.

---

# PRIVACY VAULT

## A separate place for selected media.

Rinox includes a PIN-protected Privacy Vault workflow for media the user wants to keep separate from the regular browsing experience.

The vault is designed as a privacy-oriented area within the app.

## Privacy Vault notes

- Access is protected through a PIN workflow.
- Keep the PIN secure.
- The vault should not be treated as a guarantee of device-level encryption unless that implementation is separately documented and verified.
- Media access and storage behaviour depend on Android permissions and the app's implementation.

---

# THEMES AND INTERFACE

## A viewing experience that feels personal.

Rinox includes dark and light appearance options alongside player controls and configurable media settings.

## Dark appearance

The dark interface follows an AMOLED-oriented visual approach.

## Light appearance

A light theme is also available for users who prefer a brighter interface.

## Interface direction

- Jetpack Compose-based Android interface.
- Material 3 components.
- Dark appearance.
- Light appearance.
- Player-focused controls.
- Configurable playback and subtitle settings.

---

# PICTURE-IN-PICTURE

Rinox includes a Picture-in-Picture workflow for supported Android environments.

PiP allows supported playback sessions to continue in a floating player window while the user interacts with other parts of the device.

Availability and behaviour depend on Android version, device support and app state.

---

# BACKGROUND AUDIO

Rinox includes background audio playback.

This workflow is intended for audio listening when the user leaves the regular video-viewing experience.

Actual behaviour can depend on the media type, app state, Android background-execution rules and device configuration.

---

# CAPABILITY OVERVIEW

| Category | Capability |
|:--|:--|
| Platform | Android |
| UI | Jetpack Compose |
| Design system | Material 3
| Playback framework | AndroidX Media3 / ExoPlayer |
| Extended media integration | NextLib FFmpeg extensions |
| Decoder choices | HW / HW+ / SW modes in the app |
| Timeline | Seek navigation |
| Gestures | Brightness and volume |
| Video view | Pinch zoom and pan |
| Display fitting | Crop and stretch |
| Playback | Playback speed |
| Repeat | A–B repeat |
| Audio | Audio track selection |
| Audio processing | Equalizer presets |
| Volume | Software volume boost |
| Audio playback | Background audio |
| Floating playback | Picture-in-Picture |
| Subtitles | Online subtitle search |
| Subtitle detection | Title and episode information detection |
| Subtitle loading | Local and external subtitle workflows |
| Subtitle formats | SRT, VTT and ASS workflows |
| Subtitle styling | Size, color, shadow and outline |
| Subtitle placement | Position adjustment |
| Subtitle timing | Delay / synchronization |
| Translation | AI-assisted subtitle translation |
| Library | Folder and video browsing |
| Search | Media search |
| Organization | Sorting and batch workflows |
| Episode ordering | Natural episode sorting |
| Privacy | PIN-protected Privacy Vault |
| Appearance | Dark and light themes |
| Updates | GitHub release / application update checks |

**Compatibility note:** Feature availability and playback results may vary with the installed version, Android version, device hardware, decoder support, permissions, source media and network/service availability.

---

# PLAYBACK ARCHITECTURE

The following diagram represents high-level application responsibilities. It is not a claim that every feature runs in one linear pipeline.

```mermaid
flowchart TB
    subgraph APP["RINOX PLAYER · ANDROID APPLICATION"]
        UI["Jetpack Compose UI"]
        LIB["Media Library"]
        PLAYER["Player Screen & Controls"]
        SUB["Subtitle Features"]
        AUDIO["Audio Controls"]
        VAULT["Privacy Vault"]
        SETTINGS["Playback & App Settings"]
    end

    subgraph ENGINE["PLAYBACK FOUNDATION"]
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
    SETTINGS --> PLAYER
```

## Application layers

| Layer | Responsibility |
|:--|:--|
| Presentation | Screens, controls, navigation and visual feedback |
| Media library | Folder and file discovery / organization |
| Playback | Media session and playback control |
| Decoder integration | Media3 and available extension paths |
| Subtitle workflow | Discovery, loading, styling and translation |
| Audio workflow | Equalizer and audio-related controls |
| Privacy workflow | PIN-protected private media area |
| Settings | User-configurable app and playback options |

---

# TECHNOLOGY STACK

Rinox is built with modern Android development technologies.

<div align="center">

![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Material 3](https://img.shields.io/badge/Material_3-6750A4?style=flat-square)
![Media3](https://img.shields.io/badge/AndroidX_Media3-3DDC84?style=flat-square&logo=android&logoColor=white)
![Gradle](https://img.shields.io/badge/Gradle_Kotlin_DSL-02303A?style=flat-square&logo=gradle&logoColor=white)
![GitHub Actions](https://img.shields.io/badge/GitHub_Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white)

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

# PRIVACY AND NETWORK TRANSPARENCY

Rinox includes local media workflows and features that require internet access.

## Local media

Local playback and media browsing use media available on the device, subject to Android permissions and the access granted by the user.

## Network-dependent functionality

Internet connectivity may be used for supported online features, including:

- Online subtitle search.
- Subtitle downloads.
- AI-assisted subtitle translation.
- GitHub release and application update checks.

## Privacy considerations

- Local media access depends on Android permissions.
- Online subtitle features require network access.
- Translation availability depends on the configured service.
- The Privacy Vault is PIN-protected.
- A PIN feature should not be interpreted as a guarantee of device-level encryption unless separately documented and verified.

For exact permissions, network endpoints and data-handling behaviour, refer to the current source code and release build.

---

# DOWNLOAD AND INSTALLATION

<div align="center">

### GET THE LATEST RINOX PLAYER BUILD

[![Download](https://img.shields.io/badge/OPEN_OFFICIAL_RELEASES-DOWNLOAD-16A34A?style=for-the-badge&logo=github&logoColor=white)](https://github.com/rifadhasan3429/Rinox-Player/releases)

**Download only from the official repository release page.**

</div>

## Installation steps

1. Open the official GitHub Releases page.
2. Choose the latest available release.
3. Download the APK asset provided for that release.
4. Open the downloaded APK.
5. Follow Android's installation flow.
6. If Android requests permission to install from that source, review the prompt and allow it only if you trust the file and its origin.

## Official project links

- [Rinox Player — Official Releases](https://github.com/rifadhasan3429/Rinox-Player/releases)
- [Rinox Player — Source Repository](https://github.com/rifadhasan3429/Rinox-Player)
- [Rinox Player — Issues](https://github.com/rifadhasan3429/Rinox-Player/issues)

---

# TROUBLESHOOTING

Playback behaviour can vary between devices and media files.

If a file does not play as expected, consider checking the following:

- Confirm that the file itself plays correctly in another compatible player.
- Try another available decoder mode.
- Check whether the issue affects one file or multiple files.
- Check whether the file uses an unusual codec, profile or container.
- Confirm that the app has the required media access permission.
- Check whether the issue changes after restarting the playback session.

These checks are general troubleshooting suggestions, not guarantees that a particular file or codec is supported.

---

# REPORTING ISSUES

Found a bug or unexpected playback behaviour?

Open an issue in the GitHub repository and include enough information to reproduce the problem.

## Helpful diagnostic information

- Rinox version and build.
- Android version.
- Device model.
- Media container and codec, if known.
- Resolution and frame rate, if known.
- Selected decoder mode.
- Whether the issue happens with one file or multiple files.
- Steps required to reproduce the issue.
- Screenshots or screen recordings where useful and safe to share.

## Issue reporting flow

```mermaid
flowchart TD
    A["Unexpected behaviour"] --> B["Reproduce the issue"]
    B --> C["Collect device and media details"]
    C --> D["Record selected decoder mode"]
    D --> E["Open GitHub issue"]
    E --> F["Describe reproduction steps"]
    F --> G["Investigation"]
    G --> H["Fix / follow-up"]
```

Clear technical reports make it easier to investigate real problems.

[**→ Report an issue on GitHub**](https://github.com/rifadhasan3429/Rinox-Player/issues)

---

# PROJECT DIRECTION

Rinox is being developed as an evolving Android media player.

The long-term direction is centered on several engineering priorities:

- Playback reliability across a broad range of Android devices.
- Better use of available hardware and software decoding paths.
- Responsive player controls and a consistent interface.
- A more integrated subtitle workflow.
- Useful audio customization.
- Dependable media-library management.
- Careful privacy and permission handling.
- Continued real-device validation.

## Engineering priorities

| Priority | Direction |
|:--|:--|
| Reliability | Investigate and reduce playback failures |
| Compatibility | Validate behaviour across device capabilities |
| Responsiveness | Keep player interactions immediate and consistent |
| Subtitles | Improve discovery, loading and customization |
| Audio | Continue refining available audio controls |
| Library | Improve browsing and media organization |
| Privacy | Keep permissions and network behaviour transparent |

## The principle

**Build the experience. Verify the engineering. Improve every layer.**

Rinox does not claim to outperform every established media player in every category. It aims to earn its place through thoughtful engineering, useful features and continuous improvement.

---

# OPEN SOURCE AND CONTRIBUTION

Rinox Player is maintained in this repository:

**[github.com/rifadhasan3429/Rinox-Player](https://github.com/rifadhasan3429/Rinox-Player)**

You can explore the source, review changes, report reproducible issues and follow future releases through GitHub.

Contributions and constructive technical feedback are welcome.

## Ways to contribute

- Report reproducible bugs.
- Suggest practical improvements.
- Review the source code.
- Help investigate device-specific playback issues.
- Share clear feedback about the user experience.

---

# LICENSE

Rinox Player identifies its license as **GNU General Public License v3.0**.

See the [`LICENSE`](LICENSE) file in the repository for the full license text.

The license badge and this statement should match the actual LICENSE file distributed with the source.

---

<div align="center">

# R I N O X   P L A Y E R

### ENGINEERED FOR THE WAY YOU WATCH.

**A media experience in progress. A bigger vision in motion.**

Crafted by **Rifad Hasan**

[**DOWNLOAD**](https://github.com/rifadhasan3429/Rinox-Player/releases)
&nbsp; · &nbsp;
[**SOURCE CODE**](https://github.com/rifadhasan3429/Rinox-Player)
&nbsp; · &nbsp;
[**REPORT ISSUE**](https://github.com/rifadhasan3429/Rinox-Player/issues)

<sub>© Rinox Player · Built for Android</sub>

</div>
