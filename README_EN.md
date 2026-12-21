<div align="center">

<img src="docs/images/vaelith-github-hero.svg" alt="VÆLITH" width="100%" />

<br />
<br />

<p>
  <a href="https://github.com/Moryjin/Vaelith/releases/latest"><img src="https://img.shields.io/badge/v1.1.1-Android_%26_Windows-A78BFA?style=flat-square&labelColor=101019" alt="VÆLITH 1.1.1 for Android and Windows" /></a>
  <a href="SECURITY.md"><img src="https://img.shields.io/badge/Network-Zero_INTERNET-38BDF8?style=flat-square&labelColor=101019" alt="Zero Internet Permission" /></a>
  <a href="https://github.com/Moryjin/Vaelith/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/Moryjin/Vaelith/ci.yml?branch=main&style=flat-square&label=CI&labelColor=101019&color=5AD9A8" alt="CI Status" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-D9D7E2?style=flat-square&labelColor=171B31" alt="MIT License" /></a>
</p>

<p>
  <a href="https://moryjin.github.io/Vaelith/">Website</a> &nbsp;·&nbsp;
  <a href="https://github.com/Moryjin/Vaelith/releases/latest">Downloads (v1.1.1)</a> &nbsp;·&nbsp;
  <a href="https://groups.google.com/g/vlith-vlith">Google Play Beta</a> &nbsp;·&nbsp;
  <a href="https://t.me/+N6sdjGl-5nEyMzE8">Telegram Testers</a> &nbsp;·&nbsp;
  <a href="https://moryjin.github.io/Vaelith/privacy.html">Privacy Policy</a> &nbsp;·&nbsp;
  <a href="SECURITY.md">Security</a> &nbsp;·&nbsp;
  <a href="CHANGELOG.md">Changelog</a>
</p>

<p>
  <a href="README.md">العربية</a> &nbsp;·&nbsp; <strong>English</strong> &nbsp;·&nbsp; <a href="docs/readme/README.it.md">Italiano</a> &nbsp;·&nbsp; <a href="docs/readme/README.tr.md">Türkçe</a> &nbsp;·&nbsp; <a href="docs/readme/README.fr.md">Français</a> &nbsp;·&nbsp; <a href="docs/readme/README.de.md">Deutsch</a> &nbsp;·&nbsp; <a href="docs/readme/README.zh-CN.md">简体中文</a> &nbsp;·&nbsp; <a href="docs/readme/README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="docs/readme/README.es.md">Español</a> &nbsp;·&nbsp; <a href="docs/readme/README.pt-BR.md">Português</a> &nbsp;·&nbsp; <a href="docs/readme/README.ru.md">Русский</a> &nbsp;·&nbsp; <a href="docs/readme/README.ko.md">한국어</a>
</p>

</div>

## What is VÆLITH?

I built VÆLITH to be a quiet place to write every day, organize long projects, and keep personal notes private without subscriptions or cloud servers reading them. It runs completely offline on **Android** and **Windows**, requests zero `INTERNET` permission, and works in 12 languages.

The current stable release here is **`VÆLITH 1.1.1 "Ren"` (`Build 80003`)**. If you already have `Moriyumi`, `VÆLITH 1.0`, or `1.1.0` installed, you can install `1.1.1` right over it without losing your notes: the package ID (`com.moryjin.moriyumi`), Room migration path, and signing key stay the same.

### Trying v1.1.1

For Android, download the signed `APK` from the [v1.1.1 release page](https://github.com/Moryjin/Vaelith/releases/latest) (Windows `v1.1.0` installers are also listed on the [releases page](https://github.com/Moryjin/Vaelith/releases)).

If you prefer installing through the Google Play Closed Beta, join the [VÆLITH Google Group](https://groups.google.com/g/vlith-vlith), opt in on the [Google Play testing page](https://play.google.com/apps/testing/com.moryjin.moriyumi), and install from [Google Play](https://play.google.com/store/apps/details?id=com.moryjin.moriyumi). Feedback and bug reports are always welcome in the [Telegram Testers Group](https://t.me/+N6sdjGl-5nEyMzE8).

## Inside VÆLITH 1.1

<div align="center">
<table>
  <tr>
    <td align="center" width="33%"><img src="docs/images/showcase/skill_tree_v11.webp" alt="Celestial Astrolabe Skill Tree" width="260" /><br /><sub>Celestial Skill Tree (v1.1)</sub></td>
    <td align="center" width="33%"><img src="docs/images/showcase/en_02_editor.webp" alt="Writer's Atelier and Editor" width="260" /><br /><sub>Writer's Atelier &amp; 52 Templates</sub></td>
    <td align="center" width="33%"><img src="docs/images/showcase/en_01_vault.webp" alt="Private Vault" width="260" /><br /><sub>Private Vault &amp; Folders</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/images/showcase/en_04_solar.webp" alt="3D Solar System" width="260" /><br /><sub>3D Solar System</sub></td>
    <td align="center" width="33%"><img src="docs/images/showcase/en_05_graph.webp" alt="Knowledge Graph" width="260" /><br /><sub>Knowledge Graph</sub></td>
    <td align="center" width="33%"><img src="docs/images/showcase/en_06_settings.webp" alt="12 Languages and Privacy Settings" width="260" /><br /><sub>Settings &amp; 12 Languages</sub></td>
  </tr>
</table>
</div>

## What's new in 1.1.1 & 1.1.0 "Ren"

Hotfix **`v1.1.1`** directly addresses scrolling speed on long documents and large note libraries by adding an **auto-hiding translucent side fast-scrubber** (invisible while reading or typing, fades in smoothly when scrolling, drag to jump `0%..100%` with a floating percentage/heading bubble), smoother fast-fling glide, and full native massive-text `EditText` scrolling support.

Version **`1.1.0`** grew out of daily writing sessions and real feedback from early testers, focusing on four areas:

We rebuilt the **Celestial Astrolabe Skill Tree** with a 36-tick astrolabe ring, octagonal crest, hexagonal sockets, and non-overlapping glass labels. Character counts now match what you actually type, and smooth single-finger pan works alongside two-finger pinch zoom.

The old synthesized ambient tracks were replaced with **9 real offline focus soundscapes** (`2.35 MB` total, mastered at `-18 LUFS` as smooth OGG Vorbis loops with 320 ms fade-in): Soft Rain, Ocean Waves, Gentle Wind, Distant Storm, Warm Fireplace, Forest Night, Cozy Café, Singing Bowl Meditation, and Warm Brown Noise. All open licenses are listed in [`AUDIO_LICENSES.md`](AUDIO_LICENSES.md).

The **Writer's Atelier** gained 52 structured writing and study templates, a calmer Simple Mode, Title-First note entry, a single hideable top toolbar, eye-friendly paper tints with a Classic Document view, live word and character counter modes, local proofreading, voice-to-text with direct voice-clip deletion, and both horizontal book-flip and vertical PDF reading.

Under the hood, we tightened **security and code quality**: biometric unlock (`BIOMETRIC_STRONG`) is crypto-bound and fails closed, `DOCX` imports guard against `XXE`, `PDF` and image imports reject malformed headers and pixel bombs, backups enforce a 50 MB read cap, and SonarQube Cloud reports 0 open issues.

## What else is inside

For everyday writing and organization, the editor handles quick notes and 200,000-character drafts alike, with Markdown, tables, `[[WikiLinks]]`, checklists, sticky grid and Kanban views, a calendar with a 12-week activity heatmap and "On This Day" memories, local reminders, and localized home widgets.

For study and handwriting, you get multi-page Ink Notebooks with 5 vector paper templates and palm rejection, a PDF viewer with live annotation and annotated PDF export, `SM-2` spaced-repetition flashcards, `PNG` quote cards, and local voice notes with timestamps synced to your text.

When you want to step back and see the bigger picture, your writing grows into Idea Trees, connects in an interactive Knowledge Graph, and orbits inside a 3D Solar System built on Kepler's third law alongside a continent-mapped Earth.

## Official v1.1.0 videos

<div align="center">
<table>
  <tr>
    <td align="center" width="50%">
      <a href="https://github.com/Moryjin/Vaelith/releases/download/v1.1.0/Vaelith_Mori_Artyom_L_Debate_1080p_5m08s.mp4">
        <img src="docs/images/showcase/poster_debate_3way.webp" alt="Mori × Artyom × L: The Update Debate" width="100%" />
      </a>
      <br />
      <strong>Mori × Artyom × L: The Update Debate</strong><br />
      <sub>5:08 · 1080p · Five rounds discussing every part of v1.1.0</sub><br />
      <a href="https://github.com/Moryjin/Vaelith/releases/download/v1.1.0/Vaelith_Mori_Artyom_L_Debate_1080p_5m08s.mp4">Watch or download (MP4)</a> &nbsp;·&nbsp;
      <a href="https://moryjin.github.io/Vaelith/#videos">Stream on website</a>
    </td>
    <td align="center" width="50%">
      <a href="https://github.com/Moryjin/Vaelith/releases/download/v1.1.0/Vaelith_Epic_Teaser_3Voices_1080p_3m42s.mp4">
        <img src="docs/images/showcase/poster_teaser_epic.webp" alt="VÆLITH 3-Voice Teaser" width="100%" />
      </a>
      <br />
      <strong>VÆLITH 3-Voice Teaser</strong><br />
      <sub>3:42 · 1080p · Voiced by Mori, Verity, and Artyom</sub><br />
      <a href="https://github.com/Moryjin/Vaelith/releases/download/v1.1.0/Vaelith_Epic_Teaser_3Voices_1080p_3m42s.mp4">Watch or download (MP4)</a> &nbsp;·&nbsp;
      <a href="https://moryjin.github.io/Vaelith/#videos">Stream on website</a>
    </td>
  </tr>
</table>
</div>

## 12 languages

Every screen, planet, sticker, widget, and notification is translated across `1,680` strings in 12 languages, with instant language switching, automatic `RTL / LTR` layout, Android 13+ per-app `LocaleManager` sync, and automated zero-leak checks via `VaelithI18nContractTest`:

| [العربية (`ar`)](README.md) | [English (`en`)](README_EN.md) | [Italiano (`it`)](docs/readme/README.it.md) | [Türkçe (`tr`)](docs/readme/README.tr.md) |
| :---: | :---: | :---: | :---: |
| [Français (`fr`)](docs/readme/README.fr.md) | [Deutsch (`de`)](docs/readme/README.de.md) | [简体中文 (`zh-CN`)](docs/readme/README.zh-CN.md) | [日本語 (`ja`)](docs/readme/README.ja.md) |
| [Español (`es`)](docs/readme/README.es.md) | [Português (`pt-BR`)](docs/readme/README.pt-BR.md) | [Русский (`ru`)](docs/readme/README.ru.md) | [한국어 (`ko`)](docs/readme/README.ko.md) |

## Privacy and security you can verify

The app does not declare the `INTERNET` permission, and CI verifies the merged APK manifest on every build. Secret notes use `AES-256-GCM` backed by `AndroidKeyStore + PIN` and stay redacted from widgets and notifications. Backups use the `MYV3` encrypted format (`600,000` PBKDF2 iterations with AAD) and can be saved locally or handed off through `Google Drive` and `SAF`. On Windows, the entire database is encrypted with `SQLCipher` using `Windows DPAPI` or a portable `PBKDF2-PIN`.

You can read the exact verification commands and threat boundaries in [`SECURITY.md`](SECURITY.md), [`docs/security/THREAT_MODEL.md`](docs/security/THREAT_MODEL.md), [`docs/security/PROTECTION_PLAN.md`](docs/security/PROTECTION_PLAN.md), and the [Privacy Policy](https://moryjin.github.io/Vaelith/privacy.html).

## Measured performance (10,000 notes on real hardware)

Measured on an `R8` benchmark build against a seeded 10,000-note vault (reproduction steps in [`docs/perf/STAGE5_RESULTS.md`](docs/perf/STAGE5_RESULTS.md)):

| Scenario (10,000 notes) | Baseline | After Stage 5 |
| :--- | :---: | :---: |
| Cold startup (median) | `309 ms` | **`203 ms`** (`min 168 ms`) |
| Notes list (16 fast flings) | `9.50%` jank · `P90 = 57 ms` | **`0.27%` jank · `P90 = 14 ms` · `Slow UI = 0`** |
| 200,000-character manuscript editor | `4.17%` jank · `P90 = 18 ms` | **`1.30% to 1.84%` · `P50 = 8 ms` · `P90 = 10 ms`** |
| Memory footprint (`dumpsys meminfo`) | n/a | **`TOTAL PSS = 139 MB` · `JavaHeap = 20.8 MB`** |

<details>
<summary><strong>For developers: build and verification commands</strong></summary>

<br />

Requires **`JDK 17`** (and **`Android SDK API 36`** for Android builds).

```powershell
# Run shared core, Android (12-language i18n + security), and Windows Desktop unit tests
.\gradlew.bat :core:model:test :core:security:test :core:data:test :core:database:testDebugUnitTest :app:testDebugUnitTest :desktop:test

# Run the full Android security verification suite
powershell -ExecutionPolicy Bypass -File .\scripts\security\run_security_suite.ps1

# Launch native Windows Desktop or build Windows distribution packages
.\gradlew.bat :desktop:run
powershell -ExecutionPolicy Bypass -File .\desktop\packaging\windows\build-windows-dist.ps1 -Version 1.1.0
```

</details>

## People behind VÆLITH

Created and maintained by **Abdelazim Al-Shuraiki (Mory)**. Feature ideas and design input came from **Marwan Abloul**, **`morax21hp`**, **Rania Talhan**, **Ziad Mofreh**, and **Rayan Falaki**, with bug hunting and QA help from **Mohamed Amine** and **Moussa Ali**.

To contribute code or translations, check [`CONTRIBUTING.md`](CONTRIBUTING.md). Released under the [`MIT License`](LICENSE).
