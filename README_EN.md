<div align="center">

<img src="docs/images/vaelith-github-hero.svg" alt="VÆLITH — 1.2.0" width="100%" />

<br />
<br />

<p>
  <a href="https://github.com/Moryjin/Vaelith/releases/latest"><img src="https://img.shields.io/badge/Release-v1.2.0-A78BFA?style=for-the-badge&labelColor=101019" alt="VÆLITH 1.2.0" /></a>
  <a href="https://github.com/Moryjin/Vaelith/releases/latest"><img src="https://img.shields.io/badge/Platforms-Android_%26_Windows_11-E8E2D8?style=for-the-badge&labelColor=171B31" alt="Android and Windows 11" /></a>
  <a href="https://groups.google.com/g/vlith-vlith"><img src="https://img.shields.io/badge/Google_Play-Closed_Beta-5AD9A8?style=for-the-badge&logo=googleplay&logoColor=white&labelColor=101019" alt="Google Play Closed Beta" /></a>
  <a href="SECURITY.md"><img src="https://img.shields.io/badge/Network-Zero_INTERNET_Permission-38BDF8?style=for-the-badge&labelColor=101019" alt="Zero Internet Permission" /></a>
  <a href="https://github.com/Moryjin/Vaelith/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/Moryjin/Vaelith/ci.yml?branch=main&style=for-the-badge&label=CI&labelColor=101019&color=5AD9A8" alt="CI Status" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-D9D7E2?style=for-the-badge&labelColor=171B31" alt="MIT License" /></a>
</p>

<p>
  <a href="https://github.com/Moryjin/Vaelith/releases/latest"><strong>Download VÆLITH 1.2.0</strong></a> &nbsp;|&nbsp;
  <a href="https://moryjin.github.io/Vaelith/"><strong>Official Site</strong></a> &nbsp;|&nbsp;
  <a href="https://groups.google.com/g/vlith-vlith"><strong>Google Play Beta</strong></a> &nbsp;|&nbsp;
  <a href="https://t.me/+N6sdjGl-5nEyMzE8"><strong>Telegram Group</strong></a> &nbsp;|&nbsp;
  <a href="SECURITY.md"><strong>Security &amp; Verification</strong></a> &nbsp;|&nbsp;
  <a href="CHANGELOG.md"><strong>Changelog</strong></a>
</p>

<p>
  🌐 <a href="README.md">العربية</a> &nbsp;·&nbsp; <strong>English</strong> &nbsp;·&nbsp; <a href="docs/readme/README.it.md">Italiano</a> &nbsp;·&nbsp; <a href="docs/readme/README.tr.md">Türkçe</a> &nbsp;·&nbsp; <a href="docs/readme/README.fr.md">Français</a> &nbsp;·&nbsp; <a href="docs/readme/README.de.md">Deutsch</a> &nbsp;·&nbsp; <a href="docs/readme/README.zh-CN.md">简体中文</a> &nbsp;·&nbsp; <a href="docs/readme/README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="docs/readme/README.es.md">Español</a> &nbsp;·&nbsp; <a href="docs/readme/README.pt-BR.md">Português</a> &nbsp;·&nbsp; <a href="docs/readme/README.ru.md">Русский</a> &nbsp;·&nbsp; <a href="docs/readme/README.ko.md">한국어</a>
</p>

</div>

<p align="center"><img src="docs/images/vaelith-divider.svg" alt="" width="100%" /></p>

## What is VÆLITH?

I built **VÆLITH** because most note apps have turned into subscription services that ask you to sign in and upload your drafts to someone else's servers. I wanted one quiet app on Android and Windows where I can write a novel chapter, organize study notes, or annotate a PDF by hand, with every file staying on my own device.

VÆLITH is free, open source (`MIT`), translated into **12 languages**, and requests **zero `INTERNET` permission** in its Android manifest.

> **Getting `VÆLITH 1.2.0`:**
> - **Direct download for Android and Windows 11:** [VÆLITH `v1.2.0` on GitHub Releases](https://github.com/Moryjin/Vaelith/releases/latest). Upgrading over `v1.1.1` or any earlier build keeps all of your notes and settings intact.
> - **Google Play Closed Beta:** Join the [testers Google Group](https://groups.google.com/g/vlith-vlith) first, opt in on [Google Play Testing](https://play.google.com/apps/testing/com.moryjin.moriyumi), then install from the [Play Store](https://play.google.com/store/apps/details?id=com.moryjin.moriyumi).
> - **Community:** [Telegram Testers Group](https://t.me/+N6sdjGl-5nEyMzE8) · [Official Website](https://moryjin.github.io/Vaelith/)

---

## What is new in `VÆLITH 1.2.0`

Version `1.2.0` is our largest update since `1.0`, landing across Android and native Windows 11 together.

### Fresh look and workspace modes
We redesigned the app icon and cleaned up the interface for longer reading and writing sessions. You can pick from `4` workspace modes (`Simple`, `Writer`, `Student`, and `Full`), search through settings instantly, and explore sharper 3D planets (including an updated Jupiter view) in the Solar System screen.

### Writing, formatting, and book export
- Per-paragraph alignment (`Right`, `Center`, `Left`, `Justify`) that only updates the active paragraph or selection, along with numbered lists, Arabic diacritics, dialogue punctuation, and two-column poetry layout.
- Custom font imports (`TTF` and `OTF`) that work inside both the editor and exported documents.
- Author Studio tools (dual timeline, scene corkboard, daily word goals, character and world bible, and `52` built-in templates), vault-wide find and replace, and live `![[note transclusions]]`.
- Selective `PDF` export with page frames and optional watermarks, plus offline book compilation to `EPUB 3`, print-ready `PDF`, and `DOCX`.

### Open PDFs and documents directly ("Open with")
- VÆLITH now appears in the system **"Open with"** menu on both Android and Windows 11. Opening a `PDF` launches the built-in PDF reader and ink annotator directly, while opening `DOCX`, `Markdown`, or `TXT` files imports them straight into an editable note.
- On Windows 11, the rebuilt continuous `PDF` reader supports full-width pages, `Ctrl` + scroll zoom up to `300%`, drag panning, rotation, page jumping, text search, ink annotation, and drag-and-drop for files and folders (including Arabic filenames).

### 13 offline focus sounds
The built-in soundscape studio now holds `13` open-licensed `OGG` recordings that run completely offline: rain, fireplace, café, forest night, ocean waves, night train, old AC, ceiling fan, typewriter, and more. Layer up to `3` sounds with individual volume sliders, set a sleep timer, and control playback or your writing timer from the interactive top notch capsule.

### Vault migration, backups, and privacy
- Import existing notes locally from `Google Keep` (`Takeout`), `Obsidian` Markdown vaults, `Notion` exports, `DOCX`, and `PDF` files.
- Cross-platform encrypted backups (`MYV4`) work between Android and Windows 11, comparing `updatedAt` timestamps on restore so an older backup never overwrites newer edits.
- Share single notes offline as `.vaelith` files (with an optional password) or scan them across devices via offline `QR` codes.
- Set a separate **Decoy Vault PIN** inside the app lock, unlock **57 milestones** and **200 stickers** with optional achievement chimes, and switch cleanly across **12 reviewed languages**.

---

## Real Screenshots from `VÆLITH 1.2.0`

### Android

<div align="center">
<table>
  <tr>
    <td align="center" width="33%"><img src="docs/images/showcase/v12_en_01_vault.webp" alt="VÆLITH 1.2 Private Vault on Android" width="260" /><br /><sub><strong>Private Vault</strong> · Instant search and color folders</sub></td>
    <td align="center" width="33%"><img src="docs/images/showcase/v12_en_02_editor.webp" alt="VÆLITH 1.2 Editor on Android" width="260" /><br /><sub><strong>Writer's Editor</strong> · Paragraph alignment, lists, and 52 templates</sub></td>
    <td align="center" width="33%"><img src="docs/images/showcase/v12_en_03_soundscapes.webp" alt="13 Offline Focus Sounds" width="260" /><br /><sub><strong>13 Offline Focus Sounds</strong> · 3-layer mixer and sleep timer</sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/images/showcase/v12_en_04_solar.webp" alt="3D Solar System in VÆLITH 1.2" width="260" /><br /><sub><strong>3D Solar System</strong> · Sharper planets and Kepler orbits</sub></td>
    <td align="center" width="33%"><img src="docs/images/showcase/v12_en_05_drawer.webp" alt="Sidebar and Studios" width="260" /><br /><sub><strong>Studios &amp; Drawer</strong> · Ink notebooks, graph, and author tools</sub></td>
    <td align="center" width="33%"><img src="docs/images/showcase/v12_en_06_settings.webp" alt="Settings and Privacy in VÆLITH 1.2" width="260" /><br /><sub><strong>Calm Settings</strong> · 12 languages and local encryption</sub></td>
  </tr>
</table>
</div>

### Windows 11

<div align="center">
<table>
  <tr>
    <td align="center" width="33%"><img src="docs/images/showcase/v12_pc_01_workspace.webp" alt="VÆLITH 1.2 on Windows 11" width="100%" /><br /><sub><strong>Windows 11 Workspace</strong> · Native Compose Desktop and MYV4 backups</sub></td>
    <td align="center" width="33%"><img src="docs/images/showcase/v12_pc_04_pdf.webp" alt="Interactive PDF Reader on Windows 11" width="100%" /><br /><sub><strong>Interactive PDF Reader</strong> · Up to 300% zoom, search, and ink</sub></td>
    <td align="center" width="33%"><img src="docs/images/showcase/v12_pc_02_solar.webp" alt="3D Solar System on Windows 11" width="100%" /><br /><sub><strong>3D Solar System</strong> · Smooth desktop rendering</sub></td>
  </tr>
</table>
</div>

---

## Measured on Real Hardware (`10,000` Notes · `R8`)

Every number below was measured on a real Android phone against a 10,000-note vault (reproduction steps in [`docs/perf/STAGE5_RESULTS.md`](docs/perf/STAGE5_RESULTS.md)):

| Scenario (`10,000` notes) | Before | After |
| :--- | :---: | :---: |
| **Cold Startup (median)** | `309 ms` | **`203 ms`** (`min 168 ms`) |
| **Notes List (16-fling stress)** | `9.50%` jank · `P90 = 57 ms` | **`0.27%` jank · `P90 = 14 ms`** |
| **200,000-char Manuscript Editor** | `4.17%` jank · `P90 = 18 ms` | **`1.30–1.84%` · `P50 = 8 ms`** |
| **Memory Footprint (`dumpsys meminfo`)** | — | **`139 MB PSS` · `20.8 MB JavaHeap`** |

---

## Verifiable Offline Privacy

You can verify every security claim from the source code and build output:
- **Zero `INTERNET` permission:** Checked automatically in CI against the merged Android manifest.
- **Local encryption:** `AES-256-GCM` secret notes backed by `AndroidKeyStore + PIN`, `MYV4` encrypted backups (`600,000` PBKDF2 rounds), and full `SQLCipher` + `Windows DPAPI` database encryption on Windows 11.
- **Docs & licenses:** [`SECURITY.md`](SECURITY.md) · [`docs/security/THREAT_MODEL.md`](docs/security/THREAT_MODEL.md) · [`docs/security/PROTECTION_PLAN.md`](docs/security/PROTECTION_PLAN.md) · [Privacy Policy](https://moryjin.github.io/Vaelith/privacy.html) · [Audio Licenses](AUDIO_LICENSES.md).

---

## 12 Languages

All screens, templates, stickers, widgets, and planets are localized across 12 languages with instant switching, automatic `RTL / LTR` direction, and an automated contract test (`VaelithI18nContractTest`):

| **[العربية (`ar`)](README.md)** | **[English (`en`)](README_EN.md)** | **[Italiano (`it`)](docs/readme/README.it.md)** | **[Türkçe (`tr`)](docs/readme/README.tr.md)** |
| :---: | :---: | :---: | :---: |
| **[Français (`fr`)](docs/readme/README.fr.md)** | **[Deutsch (`de`)](docs/readme/README.de.md)** | **[简体中文 (`zh-CN`)](docs/readme/README.zh-CN.md)** | **[日本語 (`ja`)](docs/readme/README.ja.md)** |
| **[Español (`es`)](docs/readme/README.es.md)** | **[Português (`pt-BR`)](docs/readme/README.pt-BR.md)** | **[Русский (`ru`)](docs/readme/README.ru.md)** | **[한국어 (`ko`)](docs/readme/README.ko.md)** |

---

## Build & Run Locally

Requires **`JDK 17`** (plus **`Android SDK API 36`** for Android):

```powershell
# Run shared core, Android, and native Windows Desktop unit tests
.\gradlew.bat :core:model:test :core:security:test :core:data:test :core:database:testDebugUnitTest :app:testDebugUnitTest :desktop:test

# Run the Android security verification suite (tests + Lint + manifest/secret checks)
powershell -ExecutionPolicy Bypass -File .\scripts\security\run_security_suite.ps1

# Launch native Windows Desktop directly
.\gradlew.bat :desktop:run
```

---

## Support VÆLITH (Optional)

VÆLITH is completely free and open source with no ads and no subscriptions, and it will stay that way. If the app has been useful to you and you would like to support ongoing development, you can send an optional tip via **`Binance Pay`**:

- **`Binance ID`:** `974491417`

---

## People Behind VÆLITH

- **Creator & Lead Developer:** **Abdelazim Al-Shuraiki / Mory (`عبدالعظيم الشريقي / موري`)**
- **Ideas & Feature Contributors:** **Barnes (`بارنيس`)** · **Ali Al-Saadawi (`علي السعداوي`)** · **Hassan Al-Wahishi (`حسن الوحيشي`)** · **Sufyan Aknir (`سفيان اكنير`)** · **Marwan Abloul (`مروان ابلول`)** · **`morax21hp`** · **Rania Talhan (`رانيا طلحان`)** · **Ziad Mofreh (`زياد مفرح`)** · **Rayan Falaki (`ريان فلكي`)**
- **Bug Hunters & QA:** **Mohamed Amine (`محمد أمين`)** · **Moussa Ali (`موسى علي`)**

Questions, bug reports, and ideas are always welcome. See [`CONTRIBUTING.md`](CONTRIBUTING.md). Licensed under [`MIT License`](LICENSE).

---

<sub>Legal notice: Third-party product names mentioned above for file compatibility and import purposes (such as Google Keep, Obsidian, Notion, Google Play, and Windows) are trademarks of their respective owners. VÆLITH is an independent project and is not affiliated with or endorsed by any of them.</sub>
