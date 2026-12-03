# Day 7 Task 4 — Windows EXE installer build

## Current status

**The Windows EXE installer has been created:**

```text
dist/installer-day7-task4-v4/TindaTrack-Setup.exe
dist/installer-day7-task4-v4/installer-manifest.json
```

This is the verified Task 4 build; earlier failed/superseded output is not the
current candidate. It wraps the verified Task 3 Java 21 image. The EXE/MSI were
not installed or executed. MySQL deployment remains Task 5; clean installation,
shortcuts on an installed system and uninstall testing remain Task 6.

The owner explicitly approved downloading/extracting/using the official
**WiX 3.14.1 portable binaries**, now in ignored `target/tools/wix-3.14.1/`.
Both tools report `3.14.1.8722`. This is a build-time dependency; end users do
not need WiX. The existing .NET Framework was sufficient. No system tool
installation, permanent PATH edit or MySQL change was performed.

Archive SHA-256:
`6ac824e1642d6f7277d0ed7ea09411a508f6116ba6fae0aa5f2c7daa2ff43d31`.
It was downloaded over HTTPS from the official release URL. The hash records
the downloaded archive; it is not a claim that a separately published checksum
or a digital signature was verified. The portable candle/light binaries are
unsigned. Tool acquisition details stay under ignored `target/tools/`.

This installed JDK 21 packager uses the WiX 3 candle/light interface; modern
WiX-only commands cannot replace it directly. WiX 3 is out of community support.
That limitation must be considered before publishing a release; the proposed
tools are used for building the current development preview with the requested
Java 21 toolchain. A newer packaging-toolchain decision would need review.

References: [JDK 21 packaging prerequisites](https://docs.oracle.com/en/java/javase/21/jpackage/packaging-overview.html),
[official WiX 3.14.1 release](https://github.com/wixtoolset/wix3/releases/tag/wix3141rtm),
[WiX support lifecycle notice](https://www.firegiant.com/blog/2025/2/6/wix-v3-and-wix-v4-are-no-longer-in-community-support/).

## Review the proposed build without creating an installer

Run from the existing project root:

```powershell
.\packaging\build-installer.ps1 -JdkHome 'C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot' -AppImage '.\dist\app-image-day7-task3-v6\TindaTrack' -CheckOnly
```

This validates the existing image's file hashes and payload and reports whether
WiX is present. It does not download tools, run the application, touch MySQL or
create an installer. An added/changed/unreviewed image file causes an error.

## Build after approval and tool preparation

To package the already verified Task 3 image:

```powershell
.\packaging\build-installer.ps1 -JdkHome 'C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot' -WixBin '.\target\tools\wix-3.14.1' -AppImage '.\dist\app-image-day7-task3-v6\TindaTrack'
```

To rebuild the application image from the current source before making a new installer:

```powershell
.\packaging\build-installer.ps1 -JdkHome 'C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot' -WixBin '.\target\tools\wix-3.14.1'
```

Add `-DesktopShortcut` when a desktop shortcut is wanted. A Start Menu entry in
the TindaTrack group is requested in every build. No custom ICO exists in the
project, so the verified application's default icon is retained.

Each build uses a fresh timestamped output directory. `-BuildName my-build` can
select another unique label. Existing output is never overwritten or deleted.
The generated versioned EXE is renamed inside its new output directory to:

```text
dist/installer-<build-name>/TindaTrack-Setup.exe
dist/installer-<build-name>/installer-manifest.json
```

The manifest records version, installer hash/size and configuration choices.
Temporary packaging files and logs stay under `target/installer-<build-name>/`.
`target/` and `dist/` are already ignored; do not stage generated binaries or tools.

The build script checks JDK 21, validates WiX 3 versions, checks every image file
against its manifest, rejects private data additions, then invokes
`jpackage --type exe --app-image ...`. It inspects the generated MSI in read-only
mode before accepting/renaming the EXE. It does not run the resulting setup program.
Its temporary PATH change is limited to the build process and restored afterward.

`packaging/inspect-installer.ps1` uses Windows Installer's read-only database API,
not an installation command. It checks name/version, product upgrade identity,
per-user scope, separate application directory, shortcuts and their launcher
target, bundled runtime/JavaFX/JARs, absence of data/config files, and downgrade
blocking. `packaging/windows/overrides.wxi` disables jpackage's default downgrade
permission while retaining normal upgrades. Keep this resource with the script.

## Installation design

- Install scope: current user, using standard Windows Installer behavior.
- Default program directory: `%LOCALAPPDATA%\TindaTrackApp`.
- External settings directory: `%LOCALAPPDATA%\TindaTrack\config`.
- The installer includes a directory chooser. Keep program files separate from
  the settings/data directory when choosing another location.
- The stable upgrade UUID is `73a1767c-fbb5-4b33-8563-07e488bc114d`; retain it in
  later versions of this same product. Upgrade/data-preservation behavior still
  needs its own installation testing.
- Downgrades are blocked; a newer installed version should not be replaced by an
  older one. This policy was checked in generated metadata; an actual downgrade
  attempt has not been performed.
- Normal uninstall is provided by the generated Windows Installer package. No
  custom action is added to delete external settings, customer records or MySQL.

Bundled Java 21, JavaFX modules/native libraries, JDBC and FXML/CSS come from the
Task 3 image. No build JDK, Maven or editor is needed on the destination computer.
The installer contains no private database configuration, store CSV, customers,
backups, MySQL data directory or MySQL server. Data is never written to Program
Files by the application configuration path. MySQL deployment remains Task 5.

## Tests and remaining work

Task 4 checks passed:

- PowerShell syntax, image integrity, JDK/WiX compatibility and native EXE build.
- All **14 read-only MSI metadata checks**, covering 271 included files.
- Correct application identity/version, Start Menu shortcut targeting TindaTrack.exe,
  per-user program location and external configuration separation.
- No real database config, SQL/CSV store files, MySQL server or credentials in
  the audited image payload. No application Java/schema/credentials were changed.
- Installer hash/size and the final build evidence are recorded in
  `docs/testing/day7-task4-results.json` and the generated installer manifest.

The initial `docs/testing/day7-task4-preflight.json` retains the pre-approval
snapshot, when WiX was absent and a nested program directory was proposed.
Windows Installer validation rejected that nested folder's cleanup metadata;
the final single-level `TindaTrackApp` directory passed validation. The final
package retained one WiX ICE69 warning about a shortcut target belonging to a
different component in the same feature. Inspection confirmed the shortcut
points to the packaged launcher; actual shortcut behavior is untested.

The resulting installer is unsigned. Creating an EXE and inspecting its metadata
do not prove installation, shortcut creation, upgrades or uninstall on a clean
machine. Those results must be recorded only after execution. Do not install on
the development computer merely to claim a clean-machine test.

To repeat metadata inspection after a build, use a new report filename:

```powershell
$msi = Get-ChildItem '.\target\installer-day7-task4-v4' -Recurse -Filter '*.msi' -File
.\packaging\inspect-installer.ps1 -MsiPath $msi.FullName -ExpectedVersion '1.0.0'
```

For a build created with `-DesktopShortcut`, pass `-ExpectDesktopShortcut` to the
inspection command too. The current installer has a Start Menu shortcut and no
desktop shortcut; the desktop-enabled build variant has not been executed.

After an installer is generated, review its recorded metadata and, on an approved
disposable Windows environment, check installation, shortcuts, launch, uninstall
and preservation of external settings/data. Do not use real store data for these
tests. Unsigned development builds and dependency redistribution must be reviewed
before publishing. Automatic MySQL setup and Task 5 must not start automatically.
