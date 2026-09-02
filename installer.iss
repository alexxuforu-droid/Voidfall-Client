; Voidfall per-user installer. Requires the launcher exe in dist\
; and the icon in launcher\res. Build with ISCC (Inno Setup 6).
; Per-user: no admin, installs to %LOCALAPPDATA%\Voidfall, own uninstaller.

#define MyAppName "Voidfall"
#define MyAppVersion "4.6.0"
#define MyAppPublisher "Voidfall"
#define MyAppExeName "VoidfallLauncher.exe"

[Setup]
AppId={{9C1F0E47-3DB6-4A6B-9B36-VOIDFALLLAUNCH}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={localappdata}\Voidfall
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
OutputDir=dist
OutputBaseFilename=VoidfallSetup-{#MyAppVersion}
SetupIconFile=launcher\res\icon.ico
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
ArchitecturesInstallIn64BitMode=x64compatible
CloseApplications=no

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "Create a &desktop shortcut"; GroupDescription: "Shortcuts:"; Flags: checkedonce

[Files]
Source: "dist\VoidfallLauncher.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "launcher\libs\*"; DestDir: "{app}\launcher\libs"; Flags: ignoreversion recursesubdirs
Source: "launcher\res\icon.ico"; DestDir: "{app}\res"; Flags: ignoreversion

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\res\icon.ico"
Name: "{group}\Uninstall {#MyAppName}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\res\icon.ico"; Tasks: desktopicon

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "Launch {#MyAppName}"; Flags: nowait postinstall skipifsilent

[UninstallDelete]
; Runtime state lives inside the install dir on per-user installs; the
; uninstaller removes the whole tree (game data in the repo/dev copy is
; never touched by this installer).
Type: filesandordirs; Name: "{app}\launcher-data"
