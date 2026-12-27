; =============================================================================
; VÆLITH 1.2.0 «نيون» (Neon) — Windows Native Installer (Inno Setup 6)
; Native Kotlin + Compose Multiplatform Desktop installer (zero legacy code)
; =============================================================================

#define MyAppName "Vaelith"
#ifndef MyAppVersion
  #define MyAppVersion "1.2.0"
#endif
#define MyAppDisplayName "VÆLITH " + MyAppVersion + " «نيون» — فاليث"
#define MyAppPublisher "Moryjin"
#define MyAppURL "https://moryjin.github.io/Vaelith/"
#define MyAppExeName "Vaelith.exe"
#define MyAssocExt ".mori"
#define MyAssocProgId "Vaelith.EncryptedVault"
#define MyVaelithPkgExt ".vaelith"
#define MyVaelithPkgProgId "Vaelith.NotePackage"
#ifndef SourceAppDir
  #define SourceAppDir "..\..\build\compose\binaries\main\app\Vaelith"
#endif
#ifndef OutputDistDir
  #define OutputDistDir "..\..\build\release-assets"
#endif

[Setup]
AppId={{5F7E8D2A-9B4C-4F31-91A2-3E4C6F8B1024}
AppName={#MyAppDisplayName}
AppVersion={#MyAppVersion}
AppVerName={#MyAppDisplayName}
AppPublisher={#MyAppPublisher}
AppPublisherURL={#MyAppURL}
AppSupportURL={#MyAppURL}
AppUpdatesURL={#MyAppURL}
DefaultDirName={autopf}\{#MyAppName}
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir={#OutputDistDir}
OutputBaseFilename=Vaelith-{#MyAppVersion}-Neon-Setup
SetupIconFile=vaelith.ico
UninstallDisplayIcon={app}\{#MyAppExeName}
UninstallDisplayName={#MyAppDisplayName}
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
ChangesAssociations=yes
CloseApplications=yes
RestartApplications=no

[Languages]
Name: "arabic"; MessagesFile: "compiler:Languages\Arabic.isl"
Name: "english"; MessagesFile: "compiler:Default.isl"

[CustomMessages]
arabic.TaskDesktopIcon=إنشاء اختصار VÆLITH على سطح المكتب
english.TaskDesktopIcon=Create a VÆLITH desktop shortcut
arabic.TaskMoriAssoc=ربط ملفات فاليث المشفّرة (.vaelith و .mori) بتطبيق VÆLITH
english.TaskMoriAssoc=Associate VÆLITH note packages (.vaelith) and encrypted backups (.mori)
arabic.TaskStartWithWindows=التشغيل التلقائي مصغّراً في شريط النظام عند بدء ويندوز
english.TaskStartWithWindows=Start VÆLITH minimized in System Tray on Windows login
arabic.TaskCleanLegacy=تنظيف اختصارات وتثبيت Moriyumi v6 القديم تلقائياً (مع حفظ بيانات الخزنة للترحيل)
english.TaskCleanLegacy=Clean up legacy Moriyumi v6 shortcuts/installer entries (vault data preserved for auto-migration)
arabic.LaunchAfterInstall=تشغيل VÆLITH 1.2.0 «نيون» الآن
english.LaunchAfterInstall=Launch VÆLITH 1.2.0 "Neon" now

[Tasks]
Name: "desktopicon"; Description: "{cm:TaskDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"
Name: "moriassoc"; Description: "{cm:TaskMoriAssoc}"; GroupDescription: "{cm:AdditionalIcons}"
Name: "autostart"; Description: "{cm:TaskStartWithWindows}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked
Name: "cleanlegacy"; Description: "{cm:TaskCleanLegacy}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "{#SourceAppDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\{#MyAppName}\Vaelith"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\{#MyAppExeName}"
Name: "{autoprograms}\{#MyAppName}\Uninstall Vaelith"; Filename: "{uninstallexe}"
Name: "{autodesktop}\Vaelith"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\{#MyAppExeName}"; Tasks: desktopicon

[Registry]
; Encrypted .mori backup & .vaelith note package associations (HKA respects both per-user HKCU and All Users HKLM installs)
Root: HKA; Subkey: "Software\Classes\{#MyAssocExt}"; ValueType: string; ValueName: ""; ValueData: "{#MyAssocProgId}"; Flags: uninsdeletevalue; Tasks: moriassoc
Root: HKA; Subkey: "Software\Classes\{#MyAssocProgId}"; ValueType: string; ValueName: ""; ValueData: "VÆLITH Encrypted Vault Backup (.mori)"; Flags: uninsdeletekey; Tasks: moriassoc
Root: HKA; Subkey: "Software\Classes\{#MyAssocProgId}\DefaultIcon"; ValueType: string; ValueName: ""; ValueData: """{app}\{#MyAppExeName}"",0"; Tasks: moriassoc
Root: HKA; Subkey: "Software\Classes\{#MyAssocProgId}\shell\open\command"; ValueType: string; ValueName: ""; ValueData: """{app}\{#MyAppExeName}"" ""%1"""; Tasks: moriassoc

Root: HKA; Subkey: "Software\Classes\{#MyVaelithPkgExt}"; ValueType: string; ValueName: ""; ValueData: "{#MyVaelithPkgProgId}"; Flags: uninsdeletevalue; Tasks: moriassoc
Root: HKA; Subkey: "Software\Classes\{#MyVaelithPkgProgId}"; ValueType: string; ValueName: ""; ValueData: "VÆLITH Portable Note Package (.vaelith)"; Flags: uninsdeletekey; Tasks: moriassoc
Root: HKA; Subkey: "Software\Classes\{#MyVaelithPkgProgId}\DefaultIcon"; ValueType: string; ValueName: ""; ValueData: """{app}\{#MyAppExeName}"",0"; Tasks: moriassoc
Root: HKA; Subkey: "Software\Classes\{#MyVaelithPkgProgId}\shell\open\command"; ValueType: string; ValueName: ""; ValueData: """{app}\{#MyAppExeName}"" ""%1"""; Tasks: moriassoc

; Optional Start with Windows (minimized to System Tray)
Root: HKA; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "Vaelith"; ValueData: """{app}\{#MyAppExeName}"" --minimized"; Flags: uninsdeletevalue; Tasks: autostart

[Run]
; Always launch un-elevated (runasoriginaluser) so Windows 11 RedirectionGuard (NTFS junctions) and UIPI Drag-and-Drop work properly
Filename: "{app}\{#MyAppExeName}"; Description: "{cm:LaunchAfterInstall}"; Flags: nowait postinstall skipifsilent runasoriginaluser

[Code]
procedure CleanupLegacyMoriyumiV6();
var
  LegacyProgDir: String;
  LegacyDesktopLnk: String;
  LegacyStartDir: String;
begin
  // Remove legacy Moriyumi v6 registry uninstall & ProgId entries while keeping vault data intact for auto-migration
  RegDeleteKeyIncludingSubkeys(HKCU, 'Software\Microsoft\Windows\CurrentVersion\Uninstall\Moriyumi');
  RegDeleteKeyIncludingSubkeys(HKCU, 'Software\Classes\Moriyumi.EncryptedVault');

  LegacyDesktopLnk := ExpandConstant('{userdesktop}\Moriyumi.lnk');
  if FileExists(LegacyDesktopLnk) then
    DeleteFile(LegacyDesktopLnk);

  LegacyStartDir := ExpandConstant('{userprograms}\Moriyumi');
  if DirExists(LegacyStartDir) then
    DelTree(LegacyStartDir, True, True, True);

  // Remove legacy desktop binaries under %LOCALAPPDATA%\Programs\Moriyumi (never touches %APPDATA%\Moriyumi vault data)
  LegacyProgDir := ExpandConstant('{localappdata}\Programs\Moriyumi');
  if DirExists(LegacyProgDir) then
    DelTree(LegacyProgDir, True, True, True);
end;

procedure CurStepChanged(CurStep: TSetupStep);
var
  ExePath: String;
begin
  if (CurStep = ssPostInstall) and WizardIsTaskSelected('cleanlegacy') then
  begin
    CleanupLegacyMoriyumiV6();
  end;
  if CurStep = ssPostInstall then
  begin
    // Clear stale Windows Explorer MuiCache entry so "Open with" immediately reflects updated FileDescription
    ExePath := ExpandConstant('{app}\{#MyAppExeName}');
    RegDeleteValue(HKCU, 'Software\Classes\Local Settings\Software\Microsoft\Windows\Shell\MuiCache', ExePath + '.FriendlyAppName');
    RegDeleteValue(HKCU, 'Software\Classes\Local Settings\Software\Microsoft\Windows\Shell\MuiCache', ExePath + '.ApplicationCompany');
  end;
end;
