![Rinox Player](banner.jpg)

# Rinox Player

[![GitHub release][release-badge]][releases-url]
[![Orion Store][orion-badge]][releases-url]
[![GitHub downloads][downloads-badge]][releases-url]
[![GitHub stars][stars-badge]][stargazers-url]
[![License][license-badge]](LICENSE)

Rinox Player is a modern Android video player written in Kotlin with Jetpack Compose and Material 3. Powered by AndroidX Media3 and NextLib FFmpeg extensions, it offers smooth local playback, online subtitle discovery with AI-assisted translation, audio customization, and a PIN-protected Privacy Vault.

<a href="https://github.com/rifadhasan3429/Rinox-Player/releases">
  <img src="https://img.shields.io/badge/Get_it_on-GitHub_Releases-181717?style=for-the-badge&logo=github&logoColor=white" height="45" alt="Get it on GitHub Releases" />
</a>
<a href="https://github.com/rifadhasan3429/Rinox-Player/releases">
  <img src="https://img.shields.io/badge/Get_it_on-Orion_Store-0EA5E9?style=for-the-badge&logo=android&logoColor=white" height="45" alt="Get it on Orion Store" />
</a>

## Screenshots

### App & Library UI

<p float="left">
  <img src="s1.jpg" width="24%" />
  <img src="s2.jpg" width="24%" />
  <img src="s3.jpg" width="24%" />
  <img src="s4.jpg" width="24%" />
</p>

<p float="left">
  <img src="s5.jpg" width="24%" />
  <img src="s6.jpg" width="24%" />
  <img src="s7.jpg" width="24%" />
</p>

### Pro Settings & Appearance

<p float="left">
  <img src="s8.jpg" width="24%" />
  <img src="s9.jpg" width="24%" />
  <img src="s10.jpg" width="24%" />
</p>

### Privacy Vault

<p float="left">
  <img src="s11.jpg" width="24%" />
</p>

### Player UI

<p float="left">
  <img src="s12.jpg" width="49%" />
  <img src="s13.jpg" width="49%" />
</p>

<p float="left">
  <img src="s14.jpg" width="49%" />
  <img src="s15.jpg" width="49%" />
</p>

<p float="left">
  <img src="s16.jpg" width="24%" />
</p>
## Supported formats

* **Video:** H.263, H.264 AVC, H.265 HEVC, MPEG-4 SP, VP8, VP9, AV1
  * *Hardware (`HW` / `HW+`) and software (`SW`) support depends on Android device and chipset*
* **Audio:** Vorbis, Opus, FLAC, ALAC, PCM/WAVE, MP1, MP2, MP3, AMR, AAC, AC-3, E-AC-3, DTS, DTS-HD, TrueHD
  * *Extended decoding support provided by NextLib FFmpeg extensions*
* **Subtitles:** SRT, SSA, ASS, TTML, VTT

## Features

* Native Android app built with Kotlin, Jetpack Compose, and Material 3 (AMOLED Dark & Flagship Light themes with 6 accent colors)
* Hybrid decoder switching (**HW**, **HW+**, and **SW** via NextLib FFmpeg) with **Smooth Performance Mode** for mid-range devices
* Audio and subtitle track selection with multi-track container support
* Vertical edge swipe gestures to change brightness (left) and volume (right)
* Responsive timeline seek bar with configurable **Tap-to-Seek** steps (`5s`, `10s`, `15s`, `30s`) and playback position resume
* Pinch-to-zoom, live percentage zoom (`50%`–`127%+`), pan, crop, and stretch display fitting
* Playback speed control, **A–B Repeat**, **Night Mode**, **In-Player Screenshot**, **Screen Rotation**, **Shuffle**, and **Screen Lock**
* Picture-in-Picture (PiP) mode and Background Audio playback
* Smart headphone controls (**Auto-Pause on Headphone Unplug** and **Auto Headphone Background Mode**)
* Built-in **Equalizer** presets and **Software Volume Boost**
* Online subtitle search across 27+ sources with automatic title/episode detection, local subtitle auto-loading, styling controls, and **AI-assisted subtitle translation**
* Flexible media library with **Folders**, **Files**, and **All Videos** views, List/Grid layouts, 10 sort modes, natural episode sorting (`S01E02` before `S01E10`), and customizable card badges
* **4-digit PIN Privacy Vault** to keep selected local videos separate from the main library
* Built-in GitHub release update checker

## Device compatibility & performance

Rinox Player has been qualitatively tested across real Android devices spanning **LOW**, **MID**, and **HIGH** performance tiers:

* Responsive timeline seeking and overlay gesture controls without UI freezes
* Built-in **Smooth Performance Mode** to optimize frame pacing on mid-range hardware
* *Note: Actual playback performance and codec support vary depending on device hardware, Android version, resolution, frame rate, and selected decoder (`HW` / `HW+` / `SW`).*

## Privacy & network transparency

* **Local Media Processing:** Library indexing, video playback, and the Privacy Vault run locally on your device using standard Android media permissions.
* **Privacy Vault Scope:** Protected by a 4-digit PIN workflow to separate selected videos from the main library (not full-disk or cryptographic file encryption).
* **Network Usage:** Internet access is used only when you invoke **online subtitle search/download**, **AI-assisted subtitle translation**, or **in-app GitHub release update checks**.

## Contributing

Contributions, bug reports, and feature suggestions are welcome! Please feel free to open an issue in the [Issues][issues-url] section with your device model, Android version, app version, and selected decoder mode.

## License

Rinox Player is licensed under the GNU General Public License v3.0. See the [LICENSE](LICENSE) file for more information.

[release-badge]: https://img.shields.io/github/v/release/rifadhasan3429/Rinox-Player?logo=github&label=GitHub&color=orange
[orion-badge]: https://img.shields.io/badge/Orion%20Store-Available-0EA5E9?logo=android&logoColor=white
[downloads-badge]: https://img.shields.io/github/downloads/rifadhasan3429/Rinox-Player/total?logo=github&label=downloads&color=brightgreen
[stars-badge]: https://img.shields.io/github/stars/rifadhasan3429/Rinox-Player?logo=github&label=stars&color=yellow
[license-badge]: https://img.shields.io/github/license/rifadhasan3429/Rinox-Player?label=license&color=blue
[releases-url]: https://github.com/rifadhasan3429/Rinox-Player/releases
[stargazers-url]: https://github.com/rifadhasan3429/Rinox-Player/stargazers
[issues-url]: https://github.com/rifadhasan3429/Rinox-Player/issues
