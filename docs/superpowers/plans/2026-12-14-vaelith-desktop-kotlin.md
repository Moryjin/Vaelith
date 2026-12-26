# VÆLITH Desktop (`Kotlin` + `Compose Multiplatform Desktop`) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use `superpowers:subagent-driven-development` (recommended) or `superpowers:executing-plans` to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a 100% native Windows desktop edition of **VÆLITH 1.0.0 «رين» (`:desktop`)** in Kotlin + Compose Multiplatform Desktop (`Skia GPU`) with full `1:1` parity across all 13 Android studios, full `SQLCipher` database encryption, brand-new `jpackage + Inno Setup 6` installer/portable distribution, and complete removal of the legacy C#/WebView2 `desktop-windows/` codebase.

**Architecture:** Extract `:core:data` to pure `kotlin-jvm` so `:core:model`, `:core:security`, and `:core:data` are shared verbatim between Android `:app` and Windows `:desktop` with zero drift. Build `:desktop` as a Compose Desktop (`Skia`) application over a `SQLCipher`-encrypted `SQLite` database matching Android's 8-table `v7` schema, paired with a thin `JNA` Win32 layer (`DWM`, `DPAPI`, `System Tray`, `Toast`, `Media Foundation`, `SAPI TTS`), Apache `PDFBox`, and a new `Inno Setup 6` installer built by a rewritten `.github/workflows/windows-ci.yml`.

**Tech Stack:** Kotlin `2.1.20`, JDK `17`, Compose Multiplatform `1.8.2` (`org.jetbrains.compose`), `io.github.willena:sqlite-jdbc:3.53.4.0` (`SQLCipher` AES-256), `net.java.dev.jna:jna:5.16.0` + `jna-platform:5.16.0`, `org.apache.pdfbox:pdfbox:3.0.4`, `kotlinx-coroutines-core` / `swing` `1.10.1`, `kotlinx-serialization-json:1.8.0`, `jpackage` + `Inno Setup 6`.

**Spec:** [2026-12-14-vaelith-desktop-kotlin-design.md](../specs/2026-12-14-vaelith-desktop-kotlin-design.md)

---

## Global Constraints

- **Monorepo Compatibility:** `Kotlin 2.1.20`, `JDK 17`; Android `:app` and all existing `:core:*` unit tests must remain 100% green at every commit.
- **Offline-First & Zero Telemetry:** Zero outbound network calls; zero embedded browser (`WebView2`/HTML/JS/CSS).
- **Arabic RTL & Luxury Identity:** Arabic (`RTL`) primary UI with `BiDi` isolation, `VÆLITH 1.0.0` 5 themes (`VaelithPrimitives` exact hex values), bundled `IBM Plex Sans Arabic` + `Readex Pro` fonts, vector `Material Icons` + `ic_vaelith_emblem` only (zero raw emoji chrome, zero legacy `Moriyumi v6.0.0` UI strings).
- **Security Model:** Full local SQLite encryption via `SQLCipher`; PIN-only unlock (`v3:600000 PBKDF2-HMAC-SHA256`, no Windows Hello); Standard Mode wraps DEK via `Windows DPAPI` (when no PIN) or `PBKDF2-PIN` (when PIN active); Portable Mode wraps DEK + `SEC-03` secret notes via `PBKDF2-PIN` for cross-PC portability.
- **Android `v7 / MYV3` Compatibility:** `.mori` backup bundles strictly match `MoriyumiBackupBundle (version = 7)` JSON schema + `MYV3` (`600k PBKDF2 + AES-256-GCM + AAD`) and read legacy `MYV2`.
- **Clean Slate Windows Distribution:** Delete `desktop-windows/` completely in Phase 5; ship brand-new `Vaelith-1.0.0-Ren-Setup.exe` (`Inno Setup 6`) + `vaelith-1.0.0-windows-x64-portable.zip` (`jpackage`) via rewritten `.github/workflows/windows-ci.yml` (unsigned by default, optional `WIN_SIGNING_CERT_B64` hook).

## Review Focus

1. **Corrupted or wrong-PIN portable keyfile (`vault.key.portable`)**: Must return a structured auth error (`InvalidPin`) and never truncate, re-initialize, or overwrite `vaelith.db` — tested in **Task 2**.
2. **Legacy `v6` vault migration (`MoriyumiData/vault.json`) with corrupt/partial JSON or existing `vaelith.db`**: Must back up the legacy file first, skip cleanly if `vaelith.db` already has notes, and surface a recoverable error without destroying legacy data — tested in **Task 4**.
3. **Android `v7` `.mori` backup containing Android-only `content://` attachment URIs & secret notes**: Must import all 8 entity types cleanly on Windows, store missing-media markers without crashing attachment viewers, and preserve `isSecretLocked` flags — tested in **Task 4 & Task 6**.
4. **Windows paths with Arabic/Unicode characters & spaces (e.g., `<USER_HOME>\فاليث\خزنة`)**: `SQLCipher` DB path, local Markdown mirror, attachment storage, single-instance lock, and `Inno Setup` shortcuts must all handle UTF-16/Unicode paths without mojibake or failures — tested in **Task 2, Task 7 & Task 13**.
5. **High-volume vaults (2,000+ notes, rapid search typing, Knowledge Graph >250 nodes)**: List view must query lightweight `NoteSummary` projections (never full note bodies in lists), search must be debounced/indexed, and Knowledge Graph must cap/auto-settle off the UI thread — tested in **Task 3 & Task 10**.

---

## File Structure Map

- **Shared Core Modifications:**
  - `gradle/libs.versions.toml`, `build.gradle.kts`, `settings.gradle.kts` — register Compose Multiplatform `1.8.2`, `sqlite-jdbc-crypt`, `jna`, `pdfbox`, and `:desktop`.
  - `core/data/build.gradle.kts` — convert from `android-library` to `kotlin-jvm` (zero `.kt` changes needed).
- **New `:desktop` Module (`desktop/`):**
  - `desktop/build.gradle.kts` — Compose Desktop app configuration, `jpackage` app-image task, JUnit tests.
  - `desktop/src/main/resources/fonts/` — copied `ibm_plex_sans_arabic_*.ttf`, `readex_pro_*.ttf`; `desktop/src/main/resources/icons/vaelith_icon.ico` + `vaelith_emblem.svg` / `.png`.
  - `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/`
    - `storage/VaultKeyManager.kt` — `DEK` generation, `DPAPI` standard wrapping, `PBKDF2-PIN` portable/PIN wrapping, re-wrapping for portable export.
    - `storage/VaelithDesktopDatabase.kt` — `SQLCipher` connection pool + 8-table `v7` schema + `NoteSummary` queries + CRUD DAOs.
    - `storage/DesktopVaultRepository.kt` — reactive `StateFlow` repository over `VaelithDesktopDatabase`, settings/gamification persistence, `SEC-03` secret note encryption, attachment file store.
    - `storage/VaelithBackupAndMigration.kt` — `MYV3`/`MYV2` `.mori` export/import, `LegacyV6VaultMigrator`, `DesktopMarkdownMirrorService`, `PortableBundleExporter`.
    - `win32/WindowsDpapiBridge.kt`, `win32/DwmWindowEffects.kt`, `win32/WindowsTrayAndToast.kt`, `win32/WindowsStartupRegistry.kt`, `win32/WindowsFileDialogs.kt` — JNA/Win32 native integrations.
    - `media/WindowsMediaFoundationPlayer.kt`, `media/WindowsSapiTtsEngine.kt`, `media/DesktopAmbientSoundEngine.kt`, `media/DesktopAudioRecorder.kt`, `media/DesktopPdfEngine.kt` — audio, TTS, ambient synthesis, and Apache PDFBox engine.
    - `state/DesktopVaultController.kt`, `state/TabsCoordinator.kt`, `state/FocusAndReminderScheduler.kt` — desktop coordinators & tab workspace state.
    - `ui/theme/VaelithDesktopTheme.kt`, `ui/theme/VaelithDesktopComponents.kt` — exact 5 `VÆLITH` palettes, Arabic typography, glass cards, vector emblem, resizable split pane.
    - `ui/shell/VaelithDesktopApp.kt`, `ui/shell/CustomTitlebarAndTabs.kt`, `ui/shell/ActivityRail.kt`, `ui/shell/CommandPaletteDialog.kt`, `ui/shell/Statusbar.kt`, `ui/shell/LockOverlay.kt`, `ui/shell/OnboardingTourOverlay.kt`.
    - `ui/studios/NotesWorkspaceStudio.kt`, `ui/studios/NoteInspectorPane.kt`, `ui/studios/BookCompilerDialog.kt` — Studio 1 & 2.
    - `ui/studios/CalendarKanbanStudio.kt`, `ui/studios/OrganizeAndTrashStudio.kt`, `ui/studios/FocusAndAchievementsStudio.kt`, `ui/studios/SettingsAndBackupStudio.kt` — Studios 3, 11, 12, 13.
    - `ui/studios/IdeaForestStudio.kt`, `ui/studios/SolarSystemAndEarthStudio.kt`, `ui/studios/KnowledgeGraphStudio.kt`, `ui/studios/DiagramStudio.kt` — Studios 4, 5, 6, 7 (60fps Skia Canvas).
    - `ui/studios/InkNotebookStudio.kt`, `ui/studios/PdfViewerStudio.kt`, `ui/studios/FlashcardsAndQuoteStudio.kt` — Studios 8, 9, 10.
    - `app/Main.kt`, `app/SingleInstanceBridge.kt` — entry point, `.mori` arg forwarding, Tray minimize-on-close lifecycle.
  - `desktop/packaging/windows/vaelith-setup.iss` — brand-new `Inno Setup 6` Arabic RTL/EN installer with legacy `Moriyumi` cleanup & `.mori` HKCU association.
  - `.github/workflows/windows-ci.yml` — rewritten Gradle + `jpackage` + `Inno Setup 6` CI/Release pipeline.

---

## Phase 1: Foundation, Encrypted SQLite `v7`, Native Shell & Notes Studio

### Task 1: Convert `:core:data` to Pure JVM & Scaffold `:desktop` Gradle Module

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `build.gradle.kts`
- Modify: `settings.gradle.kts`
- Modify: `core/data/build.gradle.kts`
- Create: `desktop/build.gradle.kts`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/app/Main.kt` (minimal launchable entry point)
- Create: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/CoreSharedWiringTest.kt`
- Copy assets: `core/ui/src/main/res/font/*.ttf` → `desktop/src/main/resources/fonts/`

**Interfaces:**
- Consumes: `:core:model`, `:core:security`, `:core:data` (`MoriyumiReleaseInfo`, `MoriyumiSecurityEngine`, `BookCompilerEngine`, `GraphPhysicsSolver`, `RenEngines`)
- Produces: Buildable `:desktop` Compose Multiplatform module + pure-JVM `:core:data`

- [ ] **Step 1: Add Compose Multiplatform `1.8.2`, `sqlite-jdbc-crypt` (`3.53.4.0`), `jna` (`5.16.0`), `pdfbox` (`3.0.4`), and `kotlinx-coroutines-swing` to `gradle/libs.versions.toml`, register plugin in root `build.gradle.kts`, and `include(":desktop")` in `settings.gradle.kts`.**
- [ ] **Step 2: Convert `core/data/build.gradle.kts` to `libs.plugins.kotlin.jvm` (`jvmToolchain(17)`), depending on `:core:model`, `:core:security`, `kotlinx-coroutines-core`, `kotlinx-serialization-json`.**
- [ ] **Step 3: Create `desktop/build.gradle.kts` (`kotlin("jvm")`, `org.jetbrains.compose`, `org.jetbrains.kotlin.plugin.compose`) targeting `com.moryjin.vaelith.desktop.app.MainKt` and configuring `compose.desktop.application.nativeDistributions` (`packageName = "Vaelith"`, `packageVersion = "1.0.0"`, `modules("java.sql", "java.desktop", "java.naming", "java.logging", "jdk.unsupported")`). Copy the 6 Arabic `.ttf` fonts into `desktop/src/main/resources/fonts/`.**
- [ ] **Step 4: Write `CoreSharedWiringTest.kt` asserting `:desktop` can invoke `MoriyumiReleaseInfo.VERSION_NAME == "1.0.0"`, `MoriyumiSecurityEngine.encryptAesGcmHex/decryptAesGcmHex`, `BookCompilerEngine`, and `GraphPhysicsSolver` on JVM.**
- [ ] **Step 5: Run Gradle verification for BOTH desktop and Android core tests.**
  Run: `.\gradlew.bat :core:model:test :core:security:test :core:data:test :desktop:test :app:compileDebugKotlin`
  Expected: `BUILD SUCCESSFUL` with all tests PASS and zero Android regressions.
- [ ] **Step 6: Commit.**
  ```powershell
  git add gradle/libs.versions.toml build.gradle.kts settings.gradle.kts core/data/build.gradle.kts desktop/
  git commit -m "build(desktop): convert :core:data to pure JVM and scaffold :desktop Compose Multiplatform module"
  ```

---

### Task 2: `VaultKeyManager` & `WindowsDpapiBridge` (Full-DB Encryption Key Hierarchy)

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsDpapiBridge.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/VaultKeyManager.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/storage/VaultKeyManagerTest.kt`

**Interfaces:**
- Consumes: `MoriyumiSecurityEngine` (`PBKDF2-HMAC-SHA256`, `AES-256-GCM`), `JNA Crypt32Util`
- Produces:
  - `interface SecretProtector { fun protect(plain: ByteArray): ByteArray; fun unprotect(blob: ByteArray): ByteArray }`
  - `class WindowsDpapiBridge : SecretProtector`
  - `enum class VaultStorageMode { STANDARD, PORTABLE }`
  - `sealed interface UnlockResult { data class Success(val dbKeyHex: String, val secretNoteKey: ByteArray) : UnlockResult; data object PinRequired : UnlockResult; data object InvalidPin : UnlockResult; data class CorruptedKeyFile(val reason: String) : UnlockResult }`
  - `class VaultKeyManager(vaultDir: Path, mode: VaultStorageMode, dpapi: SecretProtector)` with:
    - `fun inspectState(): VaultKeyState`
    - `fun unlockOrInitialize(pin: String? = null): UnlockResult`
    - `fun enableOrChangePin(currentPin: String?, newPin: String): UnlockResult`
    - `fun disablePin(currentPin: String): UnlockResult`
    - `fun exportPortableKeyBundle(targetDir: Path, currentDbKeyHex: String, currentSecretKey: ByteArray, portablePin: String)`

- [ ] **Step 1: Write failing tests in `VaultKeyManagerTest.kt`:**
  - `standardModeAutoCreatesDpapiWrappedDekAndReopens()`
  - `enablingPinRewrapsDekWithPbkdf2AndRejectsWrongPinWithoutModifyingFiles()` *(Review Focus #1)*
  - `corruptedPortableKeyFileReturnsCorruptedKeyFileAndPreservesDbFile()` *(Review Focus #1)*
  - `portableExportRewrapsSameDekSoAnotherMachineWithoutDpapiUnlocksWithPin()`
  - `unicodeArabicVaultPathWorksCleanly()` *(Review Focus #4)*
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*VaultKeyManagerTest"` — verify FAIL.**
- [ ] **Step 3: Implement `WindowsDpapiBridge` (`Crypt32Util.cryptProtectData`/`cryptUnprotectData` with entropy `"VAELITH-DESKTOP-V1"`) and `VaultKeyManager` using atomic `.tmp` + `ATOMIC_MOVE` keyfile writes, `PBKDF2-HMAC-SHA256 (600_000)` + `AES-256-GCM` with AAD for `vault.key.portable` / `vault.key.pin`, and zeroing sensitive byte arrays in `finally`.**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test --tests "*VaultKeyManagerTest"` — verify PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsDpapiBridge.kt desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/VaultKeyManager.kt desktop/src/test/kotlin/com/moryjin/vaelith/desktop/storage/VaultKeyManagerTest.kt
  git commit -m "feat(desktop): add SQLCipher DEK VaultKeyManager with Windows DPAPI and portable PBKDF2-PIN wrapping"
  ```

---

### Task 3: Full-DB Encrypted `SQLCipher` `v7` Schema & `DesktopVaultRepository`

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/VaelithDesktopDatabase.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/DesktopVaultRepository.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/storage/VaelithDesktopDatabaseTest.kt`

**Interfaces:**
- Consumes: `:core:model` (`NoteItem`, `NoteSummary`, `FolderItem`, `TagItem`, `NoteSnapshot`, `DiagramDocument`, `InkNotebook`, `FlashcardItem`, `CustomPlanetRecord`, `GamificationState`, `MoriyumiSettings`), `VaultKeyManager`
- Produces:
  - `class VaelithDesktopDatabase(dbPath: Path, dbKeyHex: String) : AutoCloseable` — creates all 8 Android `v7` tables (`notes`, `folders`, `tags`, `note_snapshots`, `diagrams`, `ink_notebooks`, `flashcards`, `custom_planets`) + `kv_meta` table, WAL mode, SQLCipher `PRAGMA cipher = 'sqlcipher'` + `PRAGMA key`.
  - `class DesktopVaultRepository(vaultDir: Path, db: VaelithDesktopDatabase, secretNoteKey: ByteArray)` exposing `StateFlow<List<NoteSummary>>`, `StateFlow<List<NoteItem>>` (trashed), `StateFlow<List<FolderItem>>`, `StateFlow<List<TagItem>>`, `StateFlow<List<DiagramDocument>>`, `StateFlow<List<InkNotebook>>`, `StateFlow<List<FlashcardItem>>`, `StateFlow<List<CustomPlanetRecord>>`, `StateFlow<GamificationState>`, `StateFlow<DesktopAppSettings>`, plus full CRUD, `searchNoteIds(query)`, `getNoteById(id, unlockSecret)`, `saveNote(note)`, `saveSnapshot(noteId)`, `saveAttachmentFromFile(source: Path): NoteAttachment`.

- [ ] **Step 1: Write failing tests in `VaelithDesktopDatabaseTest.kt`:**
  - `databaseFileOnDiskIsCiphertextAndDoesNotContainPlaintextNoteText()` (reads raw bytes of `vaelith.db`, asserts note title/body absent and SQLite plaintext header `"SQLite format 3"` absent!)
  - `wrongCipherKeyCannotOpenDatabase()`
  - `allEightV7TablesRoundTripLosslessly()` (verifies every `v7` field: `colorHex`, `noteKind`, `checklistItems`, `moodEmoji`, `kanbanStatus`, `reminderAtMs`, `planetId`, `countryCode`, `isSecretLocked`, `timeCapsuleUnlockAtMs`, `inkNotebooks`, `flashcards`, `customPlanets`, `diagrams`, `snapshots`)
  - `secretLockedNoteSummaryRedactsTitleAndExcerptAndEncryptsPayload()`
  - `summaryQueryAcross2000NotesCompletesUnder250MsWithoutReadingFullBodies()` *(Review Focus #5)*
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*VaelithDesktopDatabaseTest"` — verify FAIL.**
- [ ] **Step 3: Implement `VaelithDesktopDatabase` (via `io.github.willena:sqlite-jdbc` `SQLCipher` pragma config + prepared statements + exact Android indices) and `DesktopVaultRepository` (coroutines `Dispatchers.IO` serialized write mutex + reactive `MutableStateFlow` updates + local `attachments/` store).**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test --tests "*VaelithDesktopDatabaseTest"` — verify PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/ desktop/src/test/kotlin/com/moryjin/vaelith/desktop/storage/
  git commit -m "feat(desktop): implement SQLCipher v7 8-table database and reactive DesktopVaultRepository"
  ```

---

### Task 4: `MYV3`/`MYV2` Backup Compatibility, Legacy `v6` Vault Migrator & Local Markdown Mirror

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/VaelithBackupAndMigration.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/storage/VaelithBackupAndMigrationTest.kt`

**Interfaces:**
- Consumes: `DesktopVaultRepository`, `VaultKeyManager`, `MoriyumiSecurityEngine`, `MoriyumiMarkdownVaultEngine`, `MoriyumiDocxEngine`, `BookCompilerEngine`
- Produces:
  - `class VaelithBackupService(repo: DesktopVaultRepository)`:
    - `suspend fun exportMoriV3(targetFile: Path, passphrase: String)`
    - `suspend fun importMoriOrJson(sourceFile: Path, passphrase: String?): BackupImportReport`
    - `suspend fun exportObsidianZip(targetZip: Path)`
    - `suspend fun exportPortableBundle(appImageDir: Path, targetDir: Path, dbKeyHex: String, secretKey: ByteArray, portablePin: String)`
  - `class LegacyV6VaultMigrator`:
    - `fun detectLegacyVaults(): List<Path>`
    - `suspend fun migrateIfNeeded(legacyFile: Path, repo: DesktopVaultRepository, legacyPassphrase: String? = null): MigrationReport`
  - `class DesktopMarkdownMirrorService(repo: DesktopVaultRepository)`:
    - `suspend fun syncAllToFolder(targetDir: Path): Int`
    - `suspend fun syncNoteToFolder(note: NoteItem, targetDir: Path)`

- [ ] **Step 1: Write failing tests in `VaelithBackupAndMigrationTest.kt`:**
  - `exportAndImportMoriV3RoundTripsAllV7EntitiesAndAndroidContentUrisGracefully()` *(Review Focus #3)*
  - `importLegacyMyv2AndV6JsonRestoresNotesFoldersAndGamification()`
  - `legacyV6MigratorBacksUpSourceSkipsNonEmptyDbAndRejectsCorruptJsonSafely()` *(Review Focus #2)*
  - `markdownMirrorWritesUtf8ArabicFilenamesAndFrontmatterInUnicodeDirectory()` *(Review Focus #4)*
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*VaelithBackupAndMigrationTest"` — verify FAIL.**
- [ ] **Step 3: Implement `VaelithBackupService`, `LegacyV6VaultMigrator`, and `DesktopMarkdownMirrorService` using `MoriyumiSecurityEngine` (`MYV3`/`MYV2`), `MoriyumiBackupBundle (version = 7)`, and safe Unicode filename sanitization.**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test --tests "*VaelithBackupAndMigrationTest"` — verify PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/VaelithBackupAndMigration.kt desktop/src/test/kotlin/com/moryjin/vaelith/desktop/storage/VaelithBackupAndMigrationTest.kt
  git commit -m "feat(desktop): add MYV3 v7 backup engine, legacy v6 migrator, and local Markdown folder mirror"
  ```

---

### Task 5: `VÆLITH` Desktop Theme, Custom Frameless Window (`DWM`), Multi-Tabs & `Ctrl+K` Command Palette

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/DwmWindowEffects.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsFileDialogs.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/theme/VaelithDesktopTheme.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/theme/VaelithDesktopComponents.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/state/TabsCoordinator.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/CustomTitlebarAndTabs.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/ActivityRail.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/CommandPaletteDialog.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/Statusbar.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/LockOverlay.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/state/TabsCoordinatorTest.kt`

**Interfaces:**
- Consumes: `MoriyumiThemeMode`, `NoteSummary`, `VaultKeyManager`
- Produces:
  - `enum class DesktopStudio(val labelAr: String, val shortcutHint: String)` (all 13 studios)
  - `sealed interface WorkspaceTab { data class NoteTab(val noteId: String, val title: String); data class StudioTab(val studio: DesktopStudio) }`
  - `class TabsCoordinator` (`openTab`, `closeTab`, `selectTab`, `nextTab`, `prevTab`, `updateNoteTitle`)
  - `@Composable fun VaelithDesktopTheme(mode: MoriyumiThemeMode, reduceMotion: Boolean, content: @Composable () -> Unit)` (loads bundled `IBM Plex Sans Arabic` & `Readex Pro`, sets `LocalLayoutDirection provides LayoutDirection.Rtl`)
  - `@Composable fun ResizableSplitPane(...)`, `CustomTitlebarAndTabs(...)`, `ActivityRail(...)`, `CommandPaletteDialog(...)`, `Statusbar(...)`, `LockOverlay(...)`
  - `object DwmWindowEffects { fun applyWindowsBackdrop(window: java.awt.Window, isDark: Boolean) }` (sets `DWMWA_USE_IMMERSIVE_DARK_MODE = 20`, `DWMWA_WINDOW_CORNER_PREFERENCE = 33`, `DWMWA_SYSTEMBACKDROP_TYPE = 38` safely with Windows 10 fallback)

- [ ] **Step 1: Write failing tests in `TabsCoordinatorTest.kt` verifying tab open deduplication, `Ctrl+W` close fallback to neighbor tab, `Ctrl+Tab` cycling, and pinned studio switching.**
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*TabsCoordinatorTest"` — verify FAIL.**
- [ ] **Step 3: Implement `TabsCoordinator`, `VaelithDesktopTheme` (exact `VaelithPrimitives` hex colors for all 5 themes + bundled Arabic fonts), `DwmWindowEffects`, `WindowsFileDialogs`, `ResizableSplitPane`, `CustomTitlebarAndTabs`, `ActivityRail` (vector icons only, zero raw emojis), `CommandPaletteDialog` (`Ctrl+K`), `Statusbar`, and `LockOverlay` (PIN-only).**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test --tests "*TabsCoordinatorTest"` and `.\gradlew.bat :desktop:compileKotlin` — verify PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/ desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/ desktop/src/main/kotlin/com/moryjin/vaelith/desktop/state/TabsCoordinator.kt desktop/src/test/kotlin/com/moryjin/vaelith/desktop/state/TabsCoordinatorTest.kt
  git commit -m "feat(desktop): build VÆLITH desktop theme, DWM frameless shell, multi-tabs, and Ctrl+K command palette"
  ```

---

### Task 6: Notes Studio, Split Markdown Editor, Checklists, Inspector Pane & Book Compiler (Studios 1 & 2)

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/state/DesktopVaultController.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/NotesWorkspaceStudio.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/NoteInspectorPane.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/BookCompilerDialog.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/VaelithDesktopApp.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/app/Main.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/state/DesktopVaultControllerTest.kt`

**Interfaces:**
- Consumes: `DesktopVaultRepository`, `TabsCoordinator`, `VaelithBackupService`, `BookCompilerEngine`, `MoriyumiKnowledgeEngine`, `MoriyumiDocxEngine`
- Produces:
  - `class DesktopVaultController(...)` (unified desktop state controller: debounced search, folder/color/mood filtering, note CRUD, checklist ops, snapshots, secret lock, time capsule unlock check, drag-and-drop file import, book compilation)
  - Full interactive **Notes Workspace Studio**: 3-pane RTL layout (Search/Folder/Note Cards Feed with ColorNote tints & context menus + Split Markdown Editor/Live Reading Preview + Collapsible Inspector for Backlinks, Snapshots, Checklist, Color/Mood, Attachments with missing-Android-URI relink button, Secret Lock, Time Capsule, and Templates).

- [ ] **Step 1: Write failing tests in `DesktopVaultControllerTest.kt` verifying debounced search, checklist toggle progress updates, snapshot create/restore, time capsule lock enforcement until timestamp, secret note unlock flow, missing Android `content://` attachment detection *(Review Focus #3)*, and `compileFolderIntoBookNote(...)` via `BookCompilerEngine`.**
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*DesktopVaultControllerTest"` — verify FAIL.**
- [ ] **Step 3: Implement `DesktopVaultController`, `NotesWorkspaceStudio` (including drag-and-drop handler for `.png/.jpg/.webp/.pdf/.docx/.md/.txt/.mori` + right-click menus + `Ctrl+N`/`Ctrl+Shift+N`/`Ctrl+E`/`Ctrl+S`/`F11`), `NoteInspectorPane`, `BookCompilerDialog`, `VaelithDesktopApp`, and wire `Main.kt` so the app launches end-to-end.**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test` — verify ALL tests PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/
  git commit -m "feat(desktop): implement Notes Studio, split Markdown editor, Inspector, checklists, and Book Compiler"
  ```

---

## Phase 2: Productivity, Windows Native Integration, Media & Settings

### Task 7: Windows System Tray, Start with Windows, Single-Instance `.mori` Forwarding & Toast Reminders

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsTrayAndToast.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsStartupRegistry.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/app/SingleInstanceBridge.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/state/FocusAndReminderScheduler.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/app/Main.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/state/FocusAndReminderSchedulerTest.kt`

**Interfaces:**
- Consumes: `DesktopVaultRepository`, `ReminderRepeat`
- Produces:
  - `class WindowsTrayAndToast(onShowWindow, onQuickNote, onLockNow, onExitApp)` — System Tray icon (`×` minimizes to tray; explicit Exit quits process) + Windows notifications.
  - `object WindowsStartupRegistry { fun isEnabled(): Boolean; fun setEnabled(enabled: Boolean, exePath: String) }` (`HKCU\Software\Microsoft\Windows\CurrentVersion\Run\Vaelith`).
  - `class SingleInstanceBridge(lockDir: Path)` — loopback local-file/pipe single-instance guard that forwards `.mori` double-click file paths (including Arabic Unicode paths) to the running window.
  - `class FocusAndReminderScheduler(repo, onNotify)` — fires due reminders and advances `DAILY` / `WEEKLY` repeat timestamps automatically + Pomodoro countdown timer.

- [ ] **Step 1: Write failing tests in `FocusAndReminderSchedulerTest.kt` verifying due reminder detection, `DAILY` (+24h) and `WEEKLY` (+7d) rescheduling, `NONE` clearing, and `SingleInstanceBridge` Unicode `.mori` path round-trip *(Review Focus #4)*.**
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*FocusAndReminderSchedulerTest"` — verify FAIL.**
- [ ] **Step 3: Implement `WindowsTrayAndToast`, `WindowsStartupRegistry`, `SingleInstanceBridge`, `FocusAndReminderScheduler`, and wire minimize-on-close (`×` → Tray) into `Main.kt`.**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test --tests "*FocusAndReminderSchedulerTest"` — verify PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/
  git commit -m "feat(desktop): add System Tray minimize-on-close, startup registry, single-instance .mori bridge, and reminder scheduler"
  ```

---

### Task 8: Native Windows Audio (`Media Foundation`), `SAPI TTS`, Ambient Sound Synth & Voice Recorder

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/WindowsMediaFoundationPlayer.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/WindowsSapiTtsEngine.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/DesktopAmbientSoundEngine.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/DesktopAudioRecorder.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/NoteInspectorPane.kt` (wire audio playback, voice recording & Read Aloud button)
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/media/DesktopAmbientSoundEngineTest.kt`

**Interfaces:**
- Consumes: `AmbientSoundPreset` (`:core:model`), `JNA` (`mfplay.dll` / `ole32.dll` COM `SpVoice`), `javax.sound.sampled`
- Produces:
  - `class WindowsMediaFoundationPlayer : AutoCloseable` (`play(file: Path)`, `pause()`, `seekTo(ms: Long)`, `stop()`, `state: StateFlow<AudioPlaybackState>`) supporting `.m4a`, `.mp3`, `.wav`.
  - `class WindowsSapiTtsEngine : AutoCloseable` (`speak(text: String)`, `stop()`, `isSpeaking: StateFlow<Boolean>`).
  - `class DesktopAmbientSoundEngine : AutoCloseable` (`setPreset(preset, volume)`, `stop()`, pure procedural PCM buffer generator for Rain, Brown Noise, Night, Café).
  - `class DesktopAudioRecorder` (`startRecording(targetWav: Path)`, `stopRecording(): Duration`).

- [ ] **Step 1: Write failing tests in `DesktopAmbientSoundEngineTest.kt` asserting procedural PCM sample generation produces non-silent bounded 16-bit samples for every `AmbientSoundPreset` and respects volume `0f..1f`, plus `WindowsMediaFoundationPlayer` graceful missing-file handling.**
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*DesktopAmbientSoundEngineTest"` — verify FAIL.**
- [ ] **Step 3: Implement `DesktopAmbientSoundEngine` (procedural `SourceDataLine` synthesizer), `WindowsMediaFoundationPlayer` (`MFPlay` JNA COM wrapper with `javax.sound` WAV fallback), `WindowsSapiTtsEngine` (COM `SAPI.SpVoice` async `SVSFlagsAsync`), and `DesktopAudioRecorder`; connect them to `NoteInspectorPane` & `Statusbar`.**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test` — verify PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/
  git commit -m "feat(desktop): add Windows Media Foundation .m4a audio, SAPI TTS, recorder, and ambient sound synthesizer"
  ```

---

### Task 9: Calendar, Kanban, Organize/Trash, Focus/Achievements & Full Settings Studios (Studios 3, 11, 12, 13)

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/CalendarKanbanStudio.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/OrganizeAndTrashStudio.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/FocusAndAchievementsStudio.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/SettingsAndBackupStudio.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/OnboardingTourOverlay.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/VaelithDesktopApp.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/state/ProductivityStudiosTest.kt`

**Interfaces:**
- Consumes: `DesktopVaultController`, `FocusAndReminderScheduler`, `DesktopAmbientSoundEngine`, `VaelithBackupService`, `DesktopMarkdownMirrorService`, `WindowsStartupRegistry`, `MoriyumiEngines` (25 achievements/badges)
- Produces: Complete desktop UI for **Calendar + 3-Column Kanban Board + Reminders**, **Folders & Tags Manager + Trash**, **Focus Timer + Daily Word Goal + Ambient Audio + 25 Quiet Achievements**, **Full Settings** (5 themes, font size, PIN setup/change, Tray & Startup toggles, Local Markdown Mirror folder picker & live sync toggle, `MYV3` backup/restore, `Obsidian ZIP`, Portable USB Export, Credits), and **First-Run Onboarding Tour**.

- [ ] **Step 1: Write failing tests in `ProductivityStudiosTest.kt` verifying Kanban status transitions (`IDEA → IN_PROGRESS → DONE`), Calendar date-key grouping + Daily Note creation, Trash soft-delete/restore/empty, and Gamification streak + badge unlock calculations.**
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*ProductivityStudiosTest"` — verify FAIL.**
- [ ] **Step 3: Implement all 5 UI files and register their routes in `VaelithDesktopApp.kt`.**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test` — verify PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/
  git commit -m "feat(desktop): implement Calendar, Kanban, Organize/Trash, Focus/Achievements, Settings, and Onboarding"
  ```

---

## Phase 3: Visual 60fps GPU Studios (`Skia Canvas`)

### Task 10: Idea Forest Studio (`RPG` + 4 Shapes) & Knowledge Graph Studio (Studios 4 & 6)

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/IdeaForestStudio.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/KnowledgeGraphStudio.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/VaelithDesktopApp.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/state/ForestAndGraphLogicTest.kt`

**Interfaces:**
- Consumes: `IdeaTreeAndDiagramEngines` (`:core:data`), `GraphPhysicsSolver` (`:core:data`), `DesktopVaultController`
- Produces:
  - `IdeaForestStudio`: unlimited trees switcher, `SKILL_TREE_RPG` + `ORGANIC_TREE` + `PIE_SUNBURST` + `INVERTED_PYRAMID` + `SPHERE_3D` GPU `Skia` renderers, mouse drag node placement (`treeNodePosX`/`treeNodePosY`), node image picker & circular image clip rendering, side panel with stage progress bar & branch creator.
  - `KnowledgeGraphStudio`: `GraphPhysicsSolver` running off-main (`Dispatchers.Default`) with `250`-node RC1 cap and automatic settle (`auto-settle`), scroll-wheel zoom + drag pan + node hover preview card + click to open note in tab.

- [ ] **Step 1: Write failing tests in `ForestAndGraphLogicTest.kt` verifying RPG/4-shape layout bounds, custom drag-coordinate persistence, and Knowledge Graph node-cap (`<=250`) + `auto-settle` termination on a 2,000-note synthetic vault *(Review Focus #5)*.**
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*ForestAndGraphLogicTest"` — verify FAIL.**
- [ ] **Step 3: Implement `IdeaForestStudio` and `KnowledgeGraphStudio` using Compose Desktop `Canvas` (`TextMeasurer` for Arabic RTL labels on Skia, zero `android.graphics.Paint`) and wire into `VaelithDesktopApp`.**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test` — verify PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/
  git commit -m "feat(desktop): implement Idea Forest RPG/4-shape studio and 60fps Knowledge Graph studio"
  ```

---

### Task 11: Solar System `3D` + Earth Countries Map & Diagram Studio (Studios 5 & 7)

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/SolarSystemAndEarthStudio.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/DiagramStudio.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/VaelithDesktopApp.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/state/SolarAndDiagramLogicTest.kt`

**Interfaces:**
- Consumes: `SolarSystemAndWorldModels` (`DefaultSolarSystem`, `EarthWorldMap`, `CustomPlanetRecord`), `IdeaTreeAndDiagramModels` (`DiagramDocument`, `DiagramNode`, `DiagramEdge`), `DesktopVaultController`
- Produces:
  - `SolarSystemAndEarthStudio`: interactive 3D orbital Skia renderer with mouse orbit drag, scroll zoom, planet/moon focus inspector, Earth Countries Map mode (pin/filter notes by `countryCode` & `geoLat`/`geoLon`), and Custom Planet/Moon editor persisted to `custom_planets`.
  - `DiagramStudio`: multi-document flowchart & architecture editor with draggable typed nodes (`PROCESS`, `DECISION`, `START_END`, `DATABASE`, `NOTE_LINK`), mouse edge linking, color picker, linked note navigation, and `PNG` export.

- [ ] **Step 1: Write failing tests in `SolarAndDiagramLogicTest.kt` verifying custom planet/moon CRUD + Earth country note filtering + Diagram node/edge creation, deletion cascade of connected edges, and linked note resolution.**
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*SolarAndDiagramLogicTest"` — verify FAIL.**
- [ ] **Step 3: Implement `SolarSystemAndEarthStudio` and `DiagramStudio` on Skia `Canvas` and wire into `VaelithDesktopApp`.**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test` — verify PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/
  git commit -m "feat(desktop): implement 3D Solar System + Earth Map and interactive Diagram Studio"
  ```

---

## Phase 4: Ink Notebook, PDF Studio & Study Tools

### Task 12: `Jnotes`-Style Ink Notebook, `PDFBox` Viewer/Annotator, `SM-2` Flashcards & Quote Cards (Studios 8, 9, 10)

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/DesktopPdfEngine.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/InkNotebookStudio.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/PdfViewerStudio.kt`
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/FlashcardsAndQuoteStudio.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/shell/VaelithDesktopApp.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/media/InkPdfAndStudyTest.kt`

**Interfaces:**
- Consumes: `RenFeatureModels` (`InkNotebook`, `InkPage`, `InkStroke`, `StudyTapeStrip`, `PaperTemplate`, `PenPreset`, `FlashcardItem`, `FlashcardGrade`), `RenEngines` (SM-2), `Apache PDFBox 3.0.4`, `DesktopVaultController`
- Produces:
  - `class DesktopPdfEngine`: `getPageCount(pdfPath)`, `renderPageToImageBitmap(pdfPath, pageIndex, dpi)`, `exportInkNotebookToPdf(notebook: InkNotebook, sourcePdf: Path?, outputPdf: Path)`.
  - `InkNotebookStudio`: normalized `0f..1f` vector drawing matching Android pixel-for-pixel, all 6 `InkToolType` tools (Fountain Pen, Ballpoint, Highlighter, Eraser, interactive peel/cover `StudyTapeStrip`, fading Laser Pointer), all 5 `PaperTemplate` backgrounds, undo/redo, page bookmarks, and PDF export.
  - `PdfViewerStudio`: page navigation, zoom, linked note creation (`sourcePdfUri`/`sourcePdfPage`), and synchronized ink annotation overlay + annotated PDF export.
  - `FlashcardsAndQuoteStudio`: `SM-2` review deck with keyboard shortcuts (`Space` flip, `1`–`4` grade `AGAIN`/`HARD`/`GOOD`/`EASY`) + luxury Quote Card designer exporting crisp `1080×1350` / `1920×1080` `PNG` via Skia `Surface`.

- [ ] **Step 1: Write failing tests in `InkPdfAndStudyTest.kt` verifying normalized `0f..1f` ink stroke round-trip + Study Tape toggle, `DesktopPdfEngine.exportInkNotebookToPdf` generating a valid readable multi-page PDF verified back via `PDFBox` `Loader.loadPDF`, and `SM-2` interval progression across all 4 grades.**
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*InkPdfAndStudyTest"` — verify FAIL.**
- [ ] **Step 3: Implement `DesktopPdfEngine`, `InkNotebookStudio`, `PdfViewerStudio`, and `FlashcardsAndQuoteStudio`, and wire all 3 into `VaelithDesktopApp`.**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test` — verify PASS.**
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/src/
  git commit -m "feat(desktop): implement Ink Notebook, PDFBox Viewer/Annotator, SM-2 Flashcards, and Quote Card PNG Studio"
  ```

---

## Phase 5: Brand-New Installer, Clean Slate Removal & CI Verification

### Task 13: Brand-New `Inno Setup 6` Installer, Portable `jpackage` Build & Complete Deletion of Legacy `desktop-windows/`

**Files:**
- Delete: `desktop-windows/` *(entire directory — old C#, `.sln`, `WebView2`, `www/`, `SetupWizardWindow.xaml`)*
- Create: `desktop/packaging/windows/vaelith-setup.iss`
- Create: `desktop/packaging/windows/README-Portable.txt`
- Create: `desktop/packaging/windows/build-windows-dist.ps1`
- Modify: `desktop/build.gradle.kts` (icon resource + `createReleaseDistributable` / `jpackage` configuration)
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/packaging/InstallerScriptContractTest.kt`

**Interfaces:**
- Consumes: `:desktop:createDistributable` (`jpackage` app-image containing `Vaelith.exe` + slimmed `jlink` JRE)
- Produces:
  - `vaelith-setup.iss`: Arabic RTL + English Inno Setup 6 wizard, `VÆLITH` Obsidian/Violet artwork, user-level install (`%LOCALAPPDATA%\Vaelith`) with optional per-machine install, Desktop & Start Menu shortcuts, `HKCU` `.mori` file association forwarding `"%1"` to `Vaelith.exe`, legacy `Moriyumi v6` (`%LOCALAPPDATA%\Programs\Moriyumi` + `HKCU\...\Uninstall\Moriyumi` + `Moriyumi.lnk`) detector & clean uninstaller hook, and clean uninstall option preserving vault data.
  - `build-windows-dist.ps1`: builds `createDistributable`, generates `vaelith-1.0.0-windows-x64-portable.zip` (with `portable.flag`), runs `iscc vaelith-setup.iss` (when available) to produce `Vaelith-1.0.0-Ren-Setup.exe`, and emits `SHA256SUMS.txt`.

- [ ] **Step 1: Write `InstallerScriptContractTest.kt` validating `vaelith-setup.iss` defines `Vaelith`, `.mori` ProgId registration, Arabic language support, `PrivilegesRequiredOverridesAllowed=dialog`, legacy `Moriyumi` cleanup hook, and zero references to `WebView2` or `Moriyumi.exe` as target binary *(Review Focus #4 Unicode-safe paths verified too)*.**
- [ ] **Step 2: Run `.\gradlew.bat :desktop:test --tests "*InstallerScriptContractTest"` — verify FAIL.**
- [ ] **Step 3: Author `vaelith-setup.iss`, `README-Portable.txt`, `build-windows-dist.ps1`, copy `app.ico` asset (regenerated cleanly for `VÆLITH`), and delete `desktop-windows/` completely via `git rm -r desktop-windows`.**
- [ ] **Step 4: Run `.\gradlew.bat :desktop:test` and `.\gradlew.bat :desktop:createDistributable` locally to verify `jpackage` produces a working standalone `Vaelith.exe` app-image.**
  Expected: `desktop/build/compose/binaries/main/app/Vaelith/Vaelith.exe` created cleanly with zero errors.
- [ ] **Step 5: Commit.**
  ```powershell
  git add desktop/packaging/ desktop/build.gradle.kts desktop/src/test/
  git rm -r desktop-windows
  git commit -m "feat(windows): replace legacy desktop-windows with jpackage + Inno Setup 6 VÆLITH installer"
  ```

---

### Task 14: Rewrite `.github/workflows/windows-ci.yml`, Full Verification & Project Memory Update

**Files:**
- Modify: `.github/workflows/windows-ci.yml` (complete rewrite — JDK 17 + Gradle + `jpackage` + `Inno Setup 6` + optional `WIN_SIGNING_CERT_B64` Authenticode hook + `SHA-256` Release upload; zero `.NET`)
- Modify: `الذكريات.md` (append verified architecture transition to Change History)
- Modify: `README.md` and `README_EN.md` (update Windows edition section from `.NET/WebView2` to native `Kotlin + Compose Desktop`)

**Interfaces:**
- Consumes: `:core:*`, `:desktop`, `desktop/packaging/windows/build-windows-dist.ps1`, `vaelith-setup.iss`
- Produces: Green end-to-end Windows & Android Gradle verification + CI workflow ready for `windows-latest`.

- [ ] **Step 1: Rewrite `.github/workflows/windows-ci.yml` triggering on `desktop/**`, `core/**`, `gradle/**`, and `workflow_dispatch(release_tag)`, running `.\gradlew.bat :core:model:test :core:security:test :core:data:test :desktop:test`, building `createDistributable`, optionally signing with `WIN_SIGNING_CERT_B64` if set, compiling `Vaelith-1.0.0-Ren-Setup.exe` via `iscc`, zipping `vaelith-1.0.0-windows-x64-portable.zip`, uploading artifacts & optional GitHub Release assets.**
- [ ] **Step 2: Run full repository verification locally (both Android and Desktop test suites + Desktop distributable packaging):**
  Run: `.\gradlew.bat :core:model:test :core:security:test :core:data:test :desktop:test :app:testDebugUnitTest :desktop:createDistributable`
  Expected: `BUILD SUCCESSFUL`, 0 failures, 0 legacy `desktop-windows/` files remaining.
- [ ] **Step 3: Update `الذكريات.md`, `README.md`, and `README_EN.md` to record the confirmed migration to native Kotlin Compose Desktop.**
- [ ] **Step 4: Commit.**
  ```powershell
  git add .github/workflows/windows-ci.yml الذكريات.md README.md README_EN.md
  git commit -m "ci(windows): migrate windows-ci.yml to Kotlin Compose Desktop + jpackage + Inno Setup 6"
  ```

---

## Self-Review Checklist (Completed)

- **Spec Coverage:** All 13 studios, all 8 `v7` SQLite tables, full `SQLCipher` DB encryption, `DPAPI` + Portable `PBKDF2-PIN` key hierarchy, PIN-only (no Windows Hello), System Tray minimize-on-close + Startup registry, Local Markdown folder mirror, Windows Media Foundation `.m4a/.mp3/.wav`, Windows SAPI TTS, `BookCompilerEngine`, `LegacyV6VaultMigrator`, brand-new `Inno Setup 6` + `jpackage` installer with legacy `Moriyumi` cleanup, full deletion of `desktop-windows/`, and rewritten `windows-ci.yml` are all explicitly mapped to tasks.
- **Type Consistency:** `VaultKeyManager`, `VaelithDesktopDatabase`, `DesktopVaultRepository`, `VaelithBackupService`, `TabsCoordinator`, `DesktopVaultController`, `FocusAndReminderScheduler`, and `DesktopPdfEngine` signatures match cleanly across `Consumes`/`Produces` blocks.
- **Review Focus Coverage:** All 5 failure modes are explicitly pinned to unit tests in Tasks 2, 3, 4, 6, 7, 10, and 13.
