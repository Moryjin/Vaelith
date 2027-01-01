# VÆLITH 1.2.0 Linux Desktop Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver full-feature-parity `VÆLITH 1.2.0 «نيون»` on Linux (`x86_64`) from the unified `:desktop` Kotlin/Compose Multiplatform module, with native Linux key protection, XDG paths, dialogs, autostart, notifications, media/TTS, `.desktop` MIME associations, and automated `AppImage` + `.deb` + `.rpm` + `.tar.gz` CI builds plus starter `Flatpak` and `AUR` recipes.

**Architecture:** Keep the single `:desktop` module shared across Windows 11 and Linux by introducing a small `com.moryjin.vaelith.desktop.platform` package (`DesktopOs`, `DesktopPaths`, `LinuxSecretProtector`, `LinuxFileDialogs`, `LinuxAutostart`, `LinuxNotifications`) while preserving all existing public Windows entrypoints and unit tests untouched. Wire OS-aware branching into `VaultKeyManager`, `Main.kt`, `WindowsFileDialogs`, `WindowsStartupRegistry`, `WindowsTrayAndToast`, `WindowsMediaFoundationPlayer`, `WindowsSapiTtsEngine`, `WindowsSpeechToTextEngine`, `SettingsAndBackupStudio`, and `desktop/build.gradle.kts`, then ship `desktop/packaging/linux/` and `.github/workflows/linux-ci.yml` on `ubuntu-latest`.

**Tech Stack:** Kotlin 2.1.20, Compose Multiplatform 1.8.2, JDK 17 (Temurin), SQLCipher (`io.github.willena:sqlite-jdbc:3.53.4.0`), Apache PDFBox 3.0.4, JNA 5.16.0 (`libsecret-1.so.0`), JUnit 4, Bash packaging (`dpkg-deb`, `rpmbuild`, `appimagetool`, `tar`), GitHub Actions (`ubuntu-latest`).

**Spec:** `docs/superpowers/specs/2026-12-31-vaelith-linux-desktop-design.md`

## Global Constraints

- Zero regressions to Windows 11 (`:desktop:test` 92+ tests green, `windows-ci.yml` intact) or Android (`ci.yml` intact).
- 100% offline runtime: zero network requests, zero telemetry, zero external cloud services.
- Never truncate, overwrite, or re-initialize `vaelith.db` or existing keyfiles on wrong PIN, locked keyring, or protector error.
- Never use `sh -c` or shell interpolation when invoking Linux CLI tools (`secret-tool`, `zenity`, `kdialog`, `notify-send`, `ffplay`, `mpv`, `gst-play-1.0`, `paplay`, `spd-say`, `espeak-ng`); always use `ProcessBuilder` argument arrays with UTF-8 decoding and concurrent stdout/stderr draining.
- Keep `MYV4` backups, `.vaelith` packages, `vault.key.pin`, and `vault.key.portable` 100% cross-compatible across Android, Windows 11, and Linux.
- Graceful degradation with zero uncaught crashes on headless hosts, Wayland/GNOME without `SystemTray`, or minimal distros missing optional CLI helpers or audio devices.
- Never commit `AUDIT.md` or `FINDINGS.md`, and never publish or mutate a public GitHub Release automatically without explicit user approval.

## Review Focus

1. **AppImage `$APPIMAGE` portable & autostart path trap:** AppImage extracts itself into ephemeral `/tmp/.mount_*`; portable detection (`portable.flag`) and `~/.config/autostart/vaelith.desktop` `Exec=` MUST resolve from `$APPIMAGE` first, never `/tmp/.mount_*`. (Pinned in Task 1 & Task 3.)
2. **Legacy `~/.vaelith` vault continuity on Linux:** Existing Linux dev/early vaults in `~/.vaelith/vaelith.db` must remain discovered when `$XDG_DATA_HOME/vaelith` is empty so upgrading never makes a user's notes vanish. (Pinned in Task 1.)
3. **Locked Secret Service vs. corrupted keyfile (`Fail Closed`):** A temporarily locked GNOME Keyring/KWallet at login (`--minimized`) must surface recoverable `UnlockResult.KeyringUnavailable` (with Retry) rather than `CorruptedKeyFile`, and `protect()` must NEVER silently downgrade to `VLF1` when `org.freedesktop.secrets` is active but locked/cancelled. (Pinned in Task 2.)
4. **Percent-encoded Arabic `file://` URIs from Linux file managers:** Nautilus/Dolphin/Thunar often pass `file:///home/user/%D9%85%D9%84%D9%81.pdf` on Open-With or drag-and-drop; CLI argument parsers must decode `file://` URIs cleanly without corrupting normal paths containing `%` or spaces. (Pinned in Task 5.)
5. **Wayland/GNOME missing `SystemTray` close trap:** When `tray.install()` returns `false` on Linux, clicking window close (`×`) MUST call `exitAppCleanly()` even if `minimizeToTrayOnClose` is true, so the app never becomes an unreachable zombie process. (Pinned in Task 5.)

---

### Task 1: Platform OS Detection, XDG Paths, POSIX Permissions & AppImage Portable Resolution

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/platform/DesktopPlatform.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/platform/DesktopPlatformTest.kt`

**Interfaces:**
- Consumes: `VaultStorageMode` (`desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/VaultKeyManager.kt`)
- Produces:
  - `enum class DesktopOs { WINDOWS, LINUX, MACOS, OTHER }`
  - `object DesktopPlatform`: `fun currentOs(osName: String = System.getProperty("os.name", "")): DesktopOs`, `val isWindows: Boolean`, `val isLinux: Boolean`, `fun defaultOsKeyFileName(os: DesktopOs = currentOs()): String` (`"vault.key.dpapi"` on Windows, `"vault.key.linux"` on Linux/other)
  - `data class ResolvedVaultLocation(val vaultDir: Path, val mode: VaultStorageMode)`
  - `object DesktopPaths`:
    - `fun resolveVaultLocation(os: DesktopOs = DesktopPlatform.currentOs(), env: Map<String, String> = System.getenv(), userHome: Path = ..., executablePath: Path? = ..., userDir: Path = ...): ResolvedVaultLocation`
    - `fun resolveConfigDir(os: DesktopOs = DesktopPlatform.currentOs(), env: Map<String, String> = System.getenv(), userHome: Path = ...): Path`
    - `fun resolveAutostartDir(env: Map<String, String> = System.getenv(), userHome: Path = ...): Path`
    - `fun resolveCanonicalExecutablePath(env: Map<String, String> = System.getenv(), processCommand: String? = ...): Path?`
    - `fun enforcePrivateDirectoryPermissions(dir: Path)` (`0700` on POSIX, no-op on Windows)
    - `fun enforcePrivateFilePermissions(file: Path)` (`0600` on POSIX, no-op on Windows)

- [ ] **Step 1: Write failing unit tests in `DesktopPlatformTest.kt`**
  - `resolveVaultLocation_linuxUsesXdgDataHomeByDefault`: verifies `$XDG_DATA_HOME/vaelith` when set and `~/.local/share/vaelith` when unset.
  - `resolveVaultLocation_linuxPreservesLegacyHomeDotVaelithIfDbExists`: creates `~/.vaelith/vaelith.db` with empty XDG dir and asserts `~/.vaelith` is returned.
  - `resolveVaultLocation_appImagePortableFlagResolvedFromAppImageParentNotTmpMount`: sets `APPIMAGE=/opt/apps/Vaelith.AppImage` with `portable.flag` in `/opt/apps`, `executablePath=/tmp/.mount_Vaelith123/usr/bin/Vaelith`, and asserts `PORTABLE` mode with `/opt/apps/VaelithData`.
  - `resolveCanonicalExecutablePath_prefersAppImageEnvOverTmpMount`: asserts `APPIMAGE` takes priority over `/tmp/.mount_*`.
  - `resolveVaultLocation_windowsPreservesAppDataBehavior`: sets `APPDATA` on `DesktopOs.WINDOWS` and asserts `%APPDATA%/Vaelith`.
  - `defaultOsKeyFileName_separatesWindowsAndLinux`: asserts `"vault.key.dpapi"` on Windows and `"vault.key.linux"` on Linux.

- [ ] **Step 2: Run test to verify it fails**
  - Run: `.\gradlew.bat :desktop:test --tests "com.moryjin.vaelith.desktop.platform.DesktopPlatformTest" --console=plain`
  - Expected: FAIL (unresolved `DesktopPlatform` / `DesktopPaths`).

- [ ] **Step 3: Implement `DesktopPlatform.kt`**
  - Implement `DesktopOs`, `DesktopPlatform`, `ResolvedVaultLocation`, and `DesktopPaths` with `PosixFilePermissions.fromString("rwx------")` / `"rw-------"` wrapped safely in `runCatching` (so non-POSIX filesystems like FAT32 USB drives or Windows never throw).

- [ ] **Step 4: Run tests and confirm pass**
  - Run: `.\gradlew.bat :desktop:test --tests "com.moryjin.vaelith.desktop.platform.DesktopPlatformTest" --console=plain`
  - Expected: PASS (6/6).

- [ ] **Step 5: Commit**
  - `git add desktop/src/main/kotlin/com/moryjin/vaelith/desktop/platform/DesktopPlatform.kt desktop/src/test/kotlin/com/moryjin/vaelith/desktop/platform/DesktopPlatformTest.kt`
  - `git commit -m "feat(linux): add DesktopPlatform OS detection, XDG paths, and AppImage portable resolution"`

---

### Task 2: Linux Secret Protection (`VLS1` JNA `libsecret` + `secret-tool`, `VLF1` `0600` Fallback) & Recoverable `KeyringUnavailable`

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/platform/LinuxSecretProtector.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/VaultKeyManager.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/VaelithBackupAndMigration.kt:438-445`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/platform/LinuxSecretProtectorTest.kt`

**Interfaces:**
- Consumes: `SecretProtector` (`win32/WindowsDpapiBridge.kt`), `DesktopPlatform` & `DesktopPaths` (Task 1)
- Produces:
  - `class KeyringUnavailableException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)`
  - `enum class LinuxKeyProtectionBackend { SECRET_SERVICE, LOCAL_KEYFILE_0600, PIN_ONLY }`
  - `interface LinuxKeyringBackend` (injectable for deterministic JVM tests):
    - `fun isServiceAvailable(): Boolean`
    - `fun lookupMasterKeyHex(vaultId: String): String?` (throws `KeyringUnavailableException` if daemon active but locked/cancelled)
    - `fun storeMasterKeyHex(vaultId: String, keyHex: String)` (throws `KeyringUnavailableException` if daemon active but locked/cancelled)
  - `class LinuxSecretProtector(vaultDir: Path, configDir: Path = ..., keyringBackend: LinuxKeyringBackend = ..., machineIdProvider: () -> String = ..., userNameProvider: () -> String = ...) : SecretProtector`
    - Produces `VLS1` blobs (4-byte header `"VLS1"` + 12-byte IV + AES-256-GCM ciphertext with AAD `"VLS1"`) when `keyringBackend.isServiceAvailable()` is true.
    - Produces `VLF1` blobs (4-byte header `"VLF1"` + 12-byte IV + AES-256-GCM ciphertext with AAD `"VLF1"`) ONLY when `keyringBackend.isServiceAvailable()` is false, storing random 32-byte key in `configDir/vault-master-<vaultId>.key` with `0600` permissions mixed via SHA-256 with `machineId` + `userName`.
    - `fun inspectActiveBackend(): LinuxKeyProtectionBackend`
  - `object PlatformSecretProtectorFactory`: `fun createDefault(vaultDir: Path, os: DesktopOs = DesktopPlatform.currentOs()): SecretProtector`
  - `UnlockResult.KeyringUnavailable(val reason: String) : UnlockResult` added to sealed `UnlockResult` in `VaultKeyManager.kt`.
  - `VaultKeyManager` constructor adds default param `osKeyFileName: String = DesktopPlatform.defaultOsKeyFileName()` and uses `PlatformSecretProtectorFactory.createDefault(vaultDir)` as default `dpapi` when not injected, returning `UnlockResult.KeyringUnavailable` on `KeyringUnavailableException` (both `unlockOrInitialize` and `disablePin` fail closed without deleting `pinKeyFile` or touching `vaelith.db`).

- [ ] **Step 1: Write failing unit tests in `LinuxSecretProtectorTest.kt`**
  - `vls1_roundTripUsesSecretServiceAndRejectsTamperedCiphertext`
  - `vls1_lockedKeyringThrowsKeyringUnavailableWithoutDowngradingToVlf1`: fake backend returns `isServiceAvailable() = true` and throws `KeyringUnavailableException` on `storeMasterKeyHex` and `lookupMasterKeyHex`; asserts `protect()` fails closed (no `vault-master-*.key` file created) and `unprotect()` propagates `KeyringUnavailableException`.
  - `vlf1_fallbackRoundTripWhenNoSecretServiceDaemonAndBindsToMachineId`: fake backend `isServiceAvailable() = false`; asserts `VLF1` header, `vault-master-*.key` created, round-trip succeeds, and changing `machineIdProvider` fails with `AEADBadTagException`.
  - `vaultKeyManager_onLinuxUsesVaultKeyLinuxAndPreservesPinAndPortableCompatibility`: initializes Linux vault -> verifies `vault.key.linux` (not `vault.key.dpapi`), enables PIN -> `vault.key.pin` unlocks cleanly with Windows-compatible PIN envelope, locked keyring on `disablePin` fails closed with `UnlockResult.KeyringUnavailable` while keeping `vault.key.pin` intact!

- [ ] **Step 2: Run test to verify it fails**
  - Run: `.\gradlew.bat :desktop:test --tests "com.moryjin.vaelith.desktop.platform.LinuxSecretProtectorTest" --console=plain`
  - Expected: FAIL.

- [ ] **Step 3: Implement `LinuxSecretProtector.kt` (including JNA `libsecret-1.so.0` + `secret-tool` CLI fallback) and update `VaultKeyManager.kt` + `VaelithBackupAndMigration.kt`**
  - In `LinuxSecretProtector.kt`: implement `CompositeLinuxKeyringBackend` trying JNA `libsecret-1` (`secret_password_lookup_sync` / `secret_password_store_sync` with `SecretSchema` for `application`, `key`, `vault_id`), falling back to `secret-tool` via `ProcessBuilder` (sending secret over stdin, never argv!).
  - In `VaultKeyManager.kt`: add `UnlockResult.KeyringUnavailable(val reason: String)`, route `KeyringUnavailableException` cleanly in `unlockDpapiFile`, `generateAndPersistWithDpapi`, and `disablePin` (preserving `activePinFile` when `wrapPayloadWithDpapi` throws `KeyringUnavailableException`), and enforce `0600` on newly written keyfiles via `DesktopPaths.enforcePrivateFilePermissions`.

- [ ] **Step 4: Run full `:desktop:test` suite to confirm zero Windows regressions**
  - Run: `.\gradlew.bat :desktop:test --console=plain`
  - Expected: PASS (all existing 92 tests + new tests pass).

- [ ] **Step 5: Commit**
  - `git add desktop/src/main/kotlin/com/moryjin/vaelith/desktop/platform/LinuxSecretProtector.kt desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/VaultKeyManager.kt desktop/src/main/kotlin/com/moryjin/vaelith/desktop/storage/VaelithBackupAndMigration.kt desktop/src/test/kotlin/com/moryjin/vaelith/desktop/platform/LinuxSecretProtectorTest.kt`
  - `git commit -m "feat(linux): add JNA libsecret/VLF1 LinuxSecretProtector and recoverable KeyringUnavailable"`

---

### Task 3: Linux Native File Dialogs, Autostart (`~/.config/autostart`), Notifications (`notify-send`) & Unicode Arabic Tray

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/platform/LinuxDesktopIntegrations.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsFileDialogs.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsStartupRegistry.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsTrayAndToast.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/platform/LinuxDesktopIntegrationsTest.kt`

**Interfaces:**
- Consumes: `DesktopPlatform`, `DesktopPaths` (Task 1)
- Produces:
  - `object LinuxFileDialogs`:
    - `fun buildZenityOpenArgs(title: String, normalizedExts: List<String>, initialDirectory: Path?): List<String>`
    - `fun buildZenitySaveArgs(title: String, defaultFileName: String, normalizedExts: List<String>, initialDirectory: Path?): List<String>`
    - `fun buildZenityDirectoryArgs(title: String, initialDirectory: Path?): List<String>`
    - `fun buildKdialogOpenArgs(title: String, normalizedExts: List<String>, initialDirectory: Path?): List<String>`
    - `fun buildKdialogSaveArgs(title: String, defaultFileName: String, normalizedExts: List<String>, initialDirectory: Path?): List<String>`
    - `fun buildKdialogDirectoryArgs(title: String, initialDirectory: Path?): List<String>`
    - `fun pickOpenFile(title: String, allowedExtensions: List<String>, initialDirectory: Path?): Path?`
    - `fun pickSaveFile(title: String, defaultFileName: String, allowedExtensions: List<String>, initialDirectory: Path?): Path?`
    - `fun pickDirectory(title: String, initialDirectory: Path?): Path?`
  - `object LinuxAutostartManager`:
    - `fun isEnabled(autostartDir: Path = DesktopPaths.resolveAutostartDir()): Boolean`
    - `fun setEnabled(enabled: Boolean, executablePath: Path, autostartDir: Path = DesktopPaths.resolveAutostartDir()): Boolean`
    - `fun renderDesktopEntry(executablePath: Path): String`
  - `object LinuxNotifier`:
    - `fun buildNotifySendArgs(title: String, message: String): List<String>` (`listOf("notify-send", "-a", "VÆLITH", "-i", "vaelith", "--", title, message)`)
    - `fun send(title: String, message: String): Boolean`

- [ ] **Step 1: Write failing unit tests in `LinuxDesktopIntegrationsTest.kt`**
  - `zenityAndKdialogArgBuilders_supportArabicTitlesAndFiltersWithoutShell`: tests Arabic titles, multiple extensions (`pdf`, `docx`, `md`), save default filename, and directory mode.
  - `linuxAutostart_writesReadsAndDeletesDesktopEntryWithQuotedExec`: writes `vaelith.desktop` to temp dir with path containing spaces (and `$APPIMAGE`), asserts `isEnabled()` toggles `false -> true -> false` and `Exec=` quotes path cleanly with `--minimized`.
  - `linuxNotifier_usesDoubleDashGuardAgainstTitleInjection`: passes `title = "-u critical"` and verifies `--` precedes `title` and `message` in `buildNotifySendArgs`.

- [ ] **Step 2: Run test to verify it fails**
  - Run: `.\gradlew.bat :desktop:test --tests "com.moryjin.vaelith.desktop.platform.LinuxDesktopIntegrationsTest" --console=plain`
  - Expected: FAIL.

- [ ] **Step 3: Implement `LinuxDesktopIntegrations.kt` and wire Linux dispatch in `WindowsFileDialogs.kt`, `WindowsStartupRegistry.kt`, `WindowsTrayAndToast.kt`**
  - `WindowsFileDialogs`: when `DesktopPlatform.isLinux`, try `LinuxFileDialogs` (`zenity` → `kdialog`) before falling back to Swing/AWT; preserve existing Win32 behavior 100% on Windows.
  - `WindowsStartupRegistry`: when `DesktopPlatform.isLinux`, delegate `isEnabled()`, `setEnabled()`, `resolveCurrentExecutablePath()` (honoring `$APPIMAGE`) to `LinuxAutostartManager` / `DesktopPaths`.
  - `WindowsTrayAndToast`: load bundled `fonts/ibm_plex_sans_arabic_regular.ttf` via `Font.createFont` for Arabic Swing menu on Linux (no tofu squares!), route `showNotification()` on Linux to `LinuxNotifier.send()` first with tray fallback, and expose `val isInstalled: Boolean` so `Main.kt` knows when tray is unavailable (e.g., GNOME/Wayland).

- [ ] **Step 4: Run `:desktop:test`**
  - Run: `.\gradlew.bat :desktop:test --console=plain`
  - Expected: PASS.

- [ ] **Step 5: Commit**
  - `git add desktop/src/main/kotlin/com/moryjin/vaelith/desktop/platform/LinuxDesktopIntegrations.kt desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsFileDialogs.kt desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsStartupRegistry.kt desktop/src/main/kotlin/com/moryjin/vaelith/desktop/win32/WindowsTrayAndToast.kt desktop/src/test/kotlin/com/moryjin/vaelith/desktop/platform/LinuxDesktopIntegrationsTest.kt`
  - `git commit -m "feat(linux): add Linux native dialogs, XDG autostart, libnotify, and bundled Arabic tray font"`

---

### Task 4: Linux Media Playback (`.m4a`/`.mp3`/`.aac`/`.wav`) & Offline Linux TTS (`spd-say`/`espeak-ng`)

**Files:**
- Create: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/LinuxMediaSupport.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/WindowsMediaFoundationPlayer.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/WindowsSapiTtsEngine.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/WindowsSpeechToTextEngine.kt`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/media/LinuxMediaSupportTest.kt`

**Interfaces:**
- Consumes: `DesktopPlatform` (Task 1)
- Produces:
  - `object LinuxMediaSupport`:
    - `fun buildAudioPlayCommand(file: Path, toolResolver: (String) -> String? = ...): List<String>?` (priority: `ffplay`, `mpv`, `gst-play-1.0`, `paplay` for wav/ogg/flac)
    - `fun buildTtsCommand(text: String, toolResolver: (String) -> String? = ...): List<String>?` (priority: `spd-say` with `-w -l ar|en`, `espeak-ng` with `-v ar|en`, `espeak` with `-v ar|en`; detects Arabic script in `text`)

- [ ] **Step 1: Write failing unit tests in `LinuxMediaSupportTest.kt`**
  - `buildAudioPlayCommand_prefersFfplayThenMpvThenGstPlayAndPassesExactPath`: verifies argument array priority, `--` separator before file path, and `null` when no tool installed.
  - `buildTtsCommand_selectsArabicLanguageForArabicTextAndEnglishForLatin`: tests Arabic vs English language flag for `spd-say` and `espeak-ng`, and `--` injection guard.

- [ ] **Step 2: Run test to verify it fails**
  - Run: `.\gradlew.bat :desktop:test --tests "com.moryjin.vaelith.desktop.media.LinuxMediaSupportTest" --console=plain`
  - Expected: FAIL.

- [ ] **Step 3: Implement `LinuxMediaSupport.kt` and add clean Linux branches to `WindowsMediaFoundationPlayer.kt`, `WindowsSapiTtsEngine.kt`, and `WindowsSpeechToTextEngine.kt`**
  - `WindowsMediaFoundationPlayer`: keep `.wav` on `javax.sound.sampled`; on Linux for `.m4a`/`.mp3`/`.aac`, launch resolved `LinuxMediaSupport.buildAudioPlayCommand` process, track active `Process`, terminate cleanly on `stop()`/`close()`, and set clear Arabic status message if no audio decoder CLI is found.
  - `WindowsSapiTtsEngine`: on Linux, dispatch `LinuxMediaSupport.buildTtsCommand` off-UI-thread, kill process immediately on `stop()`/`close()`, degrade silently if neither `spd-say` nor `espeak-ng` is installed.
  - `WindowsSpeechToTextEngine`: on Linux, return helpful OS-appropriate Arabic message instead of "Windows only / Win + H".

- [ ] **Step 4: Run `:desktop:test`**
  - Run: `.\gradlew.bat :desktop:test --console=plain`
  - Expected: PASS.

- [ ] **Step 5: Commit**
  - `git add desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/LinuxMediaSupport.kt desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/WindowsMediaFoundationPlayer.kt desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/WindowsSapiTtsEngine.kt desktop/src/main/kotlin/com/moryjin/vaelith/desktop/media/WindowsSpeechToTextEngine.kt desktop/src/test/kotlin/com/moryjin/vaelith/desktop/media/LinuxMediaSupportTest.kt`
  - `git commit -m "feat(linux): add Linux audio playback, offline TTS, and clean dictation fallback"`

---

### Task 5: Wire `Main.kt` (`XDG`, `file://` URI Decoding, `KeyringUnavailable` Retry UI, Safe Close on Wayland/GNOME) & OS-Aware `SettingsAndBackupStudio` + `desktop/build.gradle.kts`

**Files:**
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/app/Main.kt`
- Modify: `desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/SettingsAndBackupStudio.kt`
- Modify: `desktop/build.gradle.kts`
- Test: `desktop/src/test/kotlin/com/moryjin/vaelith/desktop/app/LinuxLaunchArgsTest.kt`

**Interfaces:**
- Consumes: `DesktopPlatform`, `DesktopPaths`, `LinuxSecretProtector`, `UnlockResult.KeyringUnavailable`, `WindowsTrayAndToast.isInstalled` (Tasks 1–3)
- Produces:
  - `internal fun normalizeCliFileArgToPath(raw: String): Path?` in `Main.kt` (handles both normal OS paths and percent-encoded `file://` URIs with Arabic characters and spaces).
  - `VaultAppSession.KeyringLocked(val message: String)` in `Main.kt` with Retry button calling `keyManager.unlockOrInitialize()` again (never touching `vaelith.db`).
  - Safe close-to-tray check: only hide window on close if `minimizeToTrayOnClose && tray.isInstalled`, else `exitAppCleanly()`.

- [ ] **Step 1: Write failing unit tests in `LinuxLaunchArgsTest.kt`**
  - `extractImportableFilePathsFromArgs_decodesPercentEncodedArabicFileUris`: passes `file:///home/mori/%D9%83%D8%AA%D8%A7%D8%A8%20%D9%81%D8%A7%D9%84%D9%8A%D8%AB.pdf` and asserts decoded path ends with `كتاب فاليث.pdf`.
  - `extractVaelithPackageAndMoriArgs_decodeFileUrisAndKeepPlainPathsWithPercent`: verifies `.vaelith`, `.mori`, and plain paths containing literal `%` (e.g. `report 100%.pdf`).

- [ ] **Step 2: Run test to verify it fails**
  - Run: `.\gradlew.bat :desktop:test --tests "com.moryjin.vaelith.desktop.app.LinuxLaunchArgsTest" --console=plain`
  - Expected: FAIL (`file://` URI not decoded).

- [ ] **Step 3: Update `Main.kt`, `SettingsAndBackupStudio.kt`, and `desktop/build.gradle.kts`**
  - `Main.kt`:
    - Use `DesktopPaths.resolveVaultLocation()` + `DesktopPaths.enforcePrivateDirectoryPermissions(vaultDir)`.
    - Add `normalizeCliFileArgToPath(raw)` and wire into `extractMoriPathFromArgs`, `extractVaelithPackagePathFromArgs`, `extractImportableFilePathsFromArgs`.
    - Handle `UnlockResult.KeyringUnavailable` → `VaultAppSession.KeyringLocked` screen with **«إعادة المحاولة»** button + **«إغلاق التطبيق بأمان»**.
    - Guard `minimizeToTrayOnClose` with `tray.isInstalled` so GNOME/Wayland users never get trapped.
  - `SettingsAndBackupStudio.kt`:
    - Conditionally hide Windows-11-only Mica/Acrylic backdrop picker when `!DesktopPlatform.isWindows`.
    - Adapt OS integration labels cleanly (`تكامل النظام والمزامنة المحلية` / `التشغيل التلقائي مع لينكس` on Linux vs `ويندوز` on Windows).
    - On Linux, show a subtle security recommendation banner in the Vault Security section when running on `VLF1` (`LOCAL_KEYFILE_0600`) without a Vault PIN.
  - `desktop/build.gradle.kts`:
    - Select `targetFormats` cleanly based on host OS (`Msi`, `Exe` on Windows; `Deb`, `Rpm`, `AppImage` on Linux) and add `linux { iconFile.set(project.file("src/main/resources/icons/vaelith_a1_256.png")); packageName = "vaelith"; debMaintainer = "Moryjin"; menuGroup = "Office;Utility;"; appCategory = "Office" }`.

- [ ] **Step 4: Run full `:desktop:test` + `:core:*:test` locally**
  - Run: `.\gradlew.bat :core:model:test :core:security:test :core:data:test :desktop:test --console=plain`
  - Expected: PASS (100% green).

- [ ] **Step 5: Commit**
  - `git add desktop/src/main/kotlin/com/moryjin/vaelith/desktop/app/Main.kt desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui/studios/SettingsAndBackupStudio.kt desktop/build.gradle.kts desktop/src/test/kotlin/com/moryjin/vaelith/desktop/app/LinuxLaunchArgsTest.kt`
  - `git commit -m "feat(linux): wire XDG paths, file:// URI decoding, keyring retry UI, and Linux Gradle config"`

---

### Task 6: Linux Packaging (`AppImage` + `.deb` + `.rpm` + `.tar.gz` + `Flatpak`/`AUR` Recipes) & `linux-ci.yml` Verification on `ubuntu-latest`

**Files:**
- Create: `desktop/packaging/linux/io.github.moryjin.Vaelith.desktop`
- Create: `desktop/packaging/linux/vaelith-mime.xml`
- Create: `desktop/packaging/linux/io.github.moryjin.Vaelith.metainfo.xml`
- Create: `desktop/packaging/linux/README-Linux.txt`
- Create: `desktop/packaging/linux/install-desktop-entry.sh`
- Create: `desktop/packaging/linux/build-linux-dist.sh`
- Create: `desktop/packaging/linux/flatpak/io.github.moryjin.Vaelith.yml`
- Create: `desktop/packaging/linux/flatpak/README.md`
- Create: `desktop/packaging/linux/aur/PKGBUILD`
- Create: `.github/workflows/linux-ci.yml`

**Interfaces:**
- Consumes: `:desktop:createDistributable` app-image (`desktop/build/compose/binaries/main/app/Vaelith`), `desktop/src/main/resources/icons/vaelith_a1_256.png`.
- Produces in `desktop/build/release-assets-linux/`:
  1. `Vaelith-1.2.0-Neon-x86_64.AppImage`
  2. `vaelith_1.2.0_amd64.deb`
  3. `vaelith-1.2.0-1.x86_64.rpm`
  4. `vaelith-v1.2.0-linux-x64-portable.tar.gz`
  5. `SHA256SUMS-linux.txt`

- [ ] **Step 1: Author desktop entry, MIME XML, AppStream metainfo, README, and portable helper scripts**
  - Ensure `io.github.moryjin.Vaelith.desktop` registers `application/pdf;application/vnd.openxmlformats-officedocument.wordprocessingml.document;text/markdown;text/plain;application/x-vaelith-note;application/x-vaelith-vault;` and `StartupWMClass=com-moryjin-vaelith-desktop-app-MainKt`.
  - Ensure LF (`\n`) line endings on all `.sh`, `.desktop`, `.xml`, `.yml`, `PKGBUILD` files (never CRLF!).

- [ ] **Step 2: Author `build-linux-dist.sh` and `flatpak/` + `aur/` starter templates**
  - `build-linux-dist.sh`:
    - Runs `./gradlew :desktop:createDistributable --no-daemon` (unless `--skip-gradle`).
    - Builds `.tar.gz` portable archive with `portable.flag`, `vaelith.sh`, `install-desktop-entry.sh`, `README-Linux.txt`.
    - Builds `.deb` via `dpkg-deb --build --root-owner-group` with `/opt/vaelith`, `/usr/bin/vaelith`, `.desktop`, icon, MIME XML, and `postinst`/`postrm` hooks (`update-desktop-database` + `update-mime-database`).
    - Builds `.rpm` via `rpmbuild -bb` from generated `.spec` with the exact same layout and `%post`/`%postun` hooks.
    - Builds `.AppImage` from `AppDir` (`AppRun`, `.desktop`, `vaelith.png`, `usr/share/metainfo/io.github.moryjin.Vaelith.metainfo.xml`, `usr/lib/vaelith/...`) via `appimagetool-x86_64.AppImage --appimage-extract-and-run` (verifying `APPIMAGETOOL_SHA256`).
    - Emits `SHA256SUMS-linux.txt`.
  - Verify bash syntax locally or in CI (`bash -n`).

- [ ] **Step 3: Author `.github/workflows/linux-ci.yml`**
  - Triggers on `push`/`pull_request` to `main` touching `desktop/**`, `core/**`, `gradle/**`, `build.gradle.kts`, `settings.gradle.kts`, `.github/workflows/linux-ci.yml`, plus `workflow_dispatch` (optional `release_tag` — NEVER auto-publishes on push).
  - Installs `rpm`, `desktop-file-utils`, `appstream`, `libsecret-1-0`, `libfuse2` (or `--appimage-extract-and-run`), sets up JDK 17 Temurin.
  - Runs `:core:model:test :core:security:test :core:data:test :desktop:test --no-daemon` on real Linux (verifying native `SQLCipher` `.so` + `LinuxSecretProtector`!).
  - Runs `desktop/packaging/linux/build-linux-dist.sh 1.2.0`, validates `.desktop` (`desktop-file-validate`), validates `metainfo.xml` (`appstreamcli validate --no-net`), verifies all 4 packages (`dpkg-deb --info`, `rpm -qpi`, `tar -tzf`, `AppImage --appimage-extract`), and uploads artifact `vaelith-v1-linux-x64-releases`.

- [ ] **Step 4: Commit, push to `main`, and watch BOTH `linux-ci.yml` AND `windows-ci.yml` on GitHub Actions**
  - Verify `AUDIT.md` and `FINDINGS.md` remain untracked/excluded.
  - Confirm BOTH `VÆLITH Linux Desktop CI` (`ubuntu-latest`) AND `VÆLITH Windows Desktop CI` (`windows-latest`) pass 100% green, and download the 4 verified Linux packages into `C:\Users\mori\.gemini\antigravity\scratch\Vaelith-1.2.0-Linux-Release` (without touching the published GitHub Release until user approves).

---

## Self-Review Check (Completed)

1. **Spec Coverage:** Every section of `2026-12-31-vaelith-linux-desktop-design.md` (§5.1–§5.7) maps directly to Tasks 1–6 (XDG + AppImage portable → Task 1; `VLS1` JNA `libsecret` + `VLF1` `0600` + `KeyringUnavailable` → Task 2; `zenity`/`kdialog` + autostart + `notify-send` + Arabic tray font → Task 3; Linux audio + TTS + dictation fallback → Task 4; `Main.kt` `file://` URI decoding + Retry UI + Wayland close guard + Settings UI + `desktop/build.gradle.kts` → Task 5; `AppImage`/`.deb`/`.rpm`/`.tar.gz` + `Flatpak`/`AUR` + `linux-ci.yml` → Task 6). Zero gaps.
2. **Step Scan & Type Consistency:** `DesktopOs`, `DesktopPlatform`, `DesktopPaths`, `LinuxSecretProtector`, `KeyringUnavailableException`, `UnlockResult.KeyringUnavailable`, `LinuxFileDialogs`, `LinuxAutostartManager`, `LinuxNotifier`, `LinuxMediaSupport`, `normalizeCliFileArgToPath` match identically across every task's Consumes/Produces blocks.
3. **Review Focus:** All 5 failure modes (`$APPIMAGE` path, legacy `~/.vaelith`, locked keyring fail-closed, percent-encoded Arabic `file://` URIs, Wayland missing tray close trap) have explicit unit tests or code guards pinned to their owning tasks.
