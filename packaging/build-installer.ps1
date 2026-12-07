#requires -Version 5.1
<#
Build TindaTrack-Setup.exe from a verified app image. Does not download tools,
run the installer, or copy any development data. A desktop shortcut is added unless
-NoDesktopShortcut is given.

Usage (from the project folder):
  powershell -ExecutionPolicy Bypass -File packaging\build-installer.ps1 -BuildName v1
#>
[CmdletBinding()]
param(
    [string]$JdkHome = $env:JAVA_HOME,
    [string]$WixBin,
    [string]$AppImage,
    [ValidatePattern('^[A-Za-z0-9][A-Za-z0-9._-]*$')]
    [string]$BuildName = (Get-Date -Format 'yyyyMMdd-HHmmss-fff'),
    [switch]$NoDesktopShortcut,
    [switch]$CheckOnly
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$DesktopShortcut = -not $NoDesktopShortcut
# Keep this identity unchanged for future releases of the same product.
$upgradeUuid = '73a1767c-fbb5-4b33-8563-07e488bc114d'

function In-Project([string]$Path) {
    $full = [IO.Path]::GetFullPath($Path)
    if (-not $full.StartsWith($project + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Application images and build output must stay inside the project.'
    }
    return $full
}

function Require-File([string]$Path) {
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) { throw "Missing required file: $Path" }
    return (Resolve-Path -LiteralPath $Path).Path
}

function Check-Image([string]$Path) {
    $root = In-Project ((Resolve-Path -LiteralPath $Path).Path)
    $links = @(Get-ChildItem -LiteralPath $root -Recurse -Force | Where-Object {
        ($_.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0
    })
    if ($links.Count -ne 0 -or ((Get-Item -LiteralPath $root).Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) {
        throw 'Review links/reparse points before packaging this image.'
    }
    $null = Require-File (Join-Path $root 'TindaTrack.exe')
    $manifestPath = Require-File (Join-Path $root 'build-manifest.json')
    $manifest = Get-Content -LiteralPath $manifestPath -Raw | ConvertFrom-Json
    if ($manifest.java -notmatch '^21\.' -or $manifest.databaseServerBundled -ne $false -or
        $manifest.credentialsBundled -ne $false -or $manifest.storeDataBundled -ne $false) {
        throw 'Use an audited Java 21 image without a database, credentials or store data.'
    }
    $expected = @{}
    foreach ($entry in $manifest.files) {
        $file = [IO.Path]::GetFullPath((Join-Path $root $entry.path))
        if (-not $file.StartsWith($root + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
            throw 'Image manifest paths must remain inside the image.'
        }
        $expected[$file] = $true
        if ((Get-FileHash -LiteralPath (Require-File $file) -Algorithm SHA256).Hash -ne $entry.sha256) {
            throw "An image file changed; rebuild/review the image before packaging: $($entry.path)"
        }
    }
    $expected[$manifestPath] = $true
    foreach ($file in Get-ChildItem -LiteralPath $root -Recurse -File -Force) {
        if (-not $expected.ContainsKey($file.FullName)) { throw 'Unreviewed file was added to the image.' }
        if ($file.Name -eq 'database.properties' -or $file.Extension -in @('.csv', '.sql') -or
            $file.FullName -match '[\\/](private-import|\.git|\.m2|test-classes)[\\/]') {
            throw 'Private/development data cannot enter the installer.'
        }
    }
    $cfg = Get-Content -LiteralPath (Join-Path $root 'app/TindaTrack.cfg') -Raw
    if ($cfg.Contains($project) -or $cfg.Contains($jdk)) { throw 'Launcher configuration contains build-computer paths.' }
    return $manifest
}

if ([Environment]::OSVersion.Platform -ne 'Win32NT') { throw 'Build the Windows installer on Windows x64.' }
if ([string]::IsNullOrWhiteSpace($JdkHome)) { throw 'Select JDK 21 with -JdkHome or JAVA_HOME.' }
$jdk = (Resolve-Path -LiteralPath $JdkHome).Path
$jpackage = Require-File (Join-Path $jdk 'bin/jpackage.exe')
$release = Get-Content -LiteralPath (Join-Path $jdk 'release') -Raw
if ($release -notmatch '(?m)^JAVA_VERSION="21[.\"]' -or $release -notmatch '(?m)^OS_ARCH="x86_64"') {
    throw 'This installer script uses the Windows x64 JDK 21 packager.'
}

if ([string]::IsNullOrWhiteSpace($WixBin)) {
    $localTools = Join-Path $project 'target/tools/wix-3.14.1'
    if (Test-Path -LiteralPath (Join-Path $localTools 'candle.exe')) { $WixBin = $localTools }
    else {
        $candleCommand = Get-Command candle.exe -ErrorAction SilentlyContinue
        if ($null -ne $candleCommand) { $WixBin = Split-Path -Parent $candleCommand.Source }
    }
}
$toolsPresent = -not [string]::IsNullOrWhiteSpace($WixBin)
if ($toolsPresent) {
    $WixBin = (Resolve-Path -LiteralPath $WixBin).Path
    foreach ($tool in @('candle.exe', 'light.exe')) {
        $toolPath = Require-File (Join-Path $WixBin $tool)
        $version = [Diagnostics.FileVersionInfo]::GetVersionInfo($toolPath).FileVersion
        if ($version -notmatch '^3\.') { throw 'The installed JDK 21 packager requires WiX 3 candle/light tools.' }
    }
}

Push-Location $project
try {
    if ([string]::IsNullOrWhiteSpace($AppImage)) {
        if ($CheckOnly) { throw 'Supply -AppImage to check an already built image.' }
        if (-not $toolsPresent) { throw 'WiX 3 is missing. Obtain approval before downloading/configuring build tools.' }
        & (Join-Path $PSScriptRoot 'build-app-image.ps1') -JdkHome $jdk -BuildName "installer-$BuildName"
        $AppImage = Join-Path $project "dist/app-image-installer-$BuildName/TindaTrack"
    }
    $image = In-Project ((Resolve-Path -LiteralPath $AppImage).Path)
    $manifest = Check-Image $image
    $null = Require-File (Join-Path $PSScriptRoot 'windows/overrides.wxi')
    $null = Require-File (Join-Path $PSScriptRoot 'inspect-installer.ps1')
    if ($CheckOnly) {
        [pscustomobject]@{
            Image = $image; AppVersion = $manifest.appVersion; ImageIntegrity = 'Pass'
            Jdk = '21 x64'; Wix3ToolsPresent = $toolsPresent
            InstallDirectory = '%LOCALAPPDATA%\TindaTrackApp'
            DataDirectory = '%LOCALAPPDATA%\TindaTrack\data'
            StartMenu = $true; DesktopShortcut = [bool]$DesktopShortcut
            UpgradeUuid = $upgradeUuid; InstallerCreated = $false
        }
        return
    }
    if (-not $toolsPresent) { throw 'WiX 3 is missing. Obtain approval before downloading/configuring build tools.' }

    $work = In-Project (Join-Path $project "target/installer-$BuildName")
    $destination = In-Project (Join-Path $project "dist/installer-$BuildName")
    if ((Test-Path -LiteralPath $work) -or (Test-Path -LiteralPath $destination)) {
        throw 'Use a new build name. Previous installers and build output are never overwritten.'
    }
    New-Item -ItemType Directory -Path $work, $destination | Out-Null
    $arguments = @('--type', 'exe', '--name', 'TindaTrack', '--app-image', $image,
        '--app-version', [string]$manifest.appVersion, '--description', 'Sari-sari store management application',
        '--dest', $destination, '--temp', (Join-Path $work 'jpackage-temp'),
        '--resource-dir', (Join-Path $PSScriptRoot 'windows'),
        '--icon', (Require-File (Join-Path $PSScriptRoot 'windows/TindaTrack.ico')),
        '--win-per-user-install', '--install-dir', 'TindaTrackApp', '--win-dir-chooser',
        '--win-menu', '--win-menu-group', 'TindaTrack', '--win-upgrade-uuid', $upgradeUuid, '--verbose')
    if ($DesktopShortcut) { $arguments += '--win-shortcut' }
    $originalPath = $env:Path
    try {
        # Process-local PATH only. No machine/user environment setting is changed.
        $env:Path = $WixBin + ';' + (Join-Path $jdk 'bin') + ';' + $env:Path
        & $jpackage @arguments 2>&1 | Tee-Object -FilePath (Join-Path $work 'jpackage-build.log')
        if ($LASTEXITCODE -ne 0) { throw "jpackage installer build failed (exit $LASTEXITCODE)." }
    } finally { $env:Path = $originalPath }

    $msiFiles = @(Get-ChildItem -LiteralPath $work -Recurse -File -Filter '*.msi')
    if ($msiFiles.Count -ne 1) { throw 'Expected one generated MSI to inspect before accepting the installer.' }
    $inspection = & (Join-Path $PSScriptRoot 'inspect-installer.ps1') -MsiPath $msiFiles[0].FullName `
        -ExpectedVersion ([string]$manifest.appVersion) -ExpectDesktopShortcut:$DesktopShortcut `
        -ReportPath (Join-Path $work 'msi-inspection.json')
    $generated = @(Get-ChildItem -LiteralPath $destination -File -Filter '*.exe')
    if ($generated.Count -ne 1) { throw 'Expected one generated Windows EXE installer.' }
    $setup = In-Project (Join-Path $destination 'TindaTrack-Setup.exe')
    if (Test-Path -LiteralPath $setup) { throw 'Do not overwrite an existing setup executable.' }
    $originalName = $generated[0].Name
    Move-Item -LiteralPath $generated[0].FullName -Destination $setup
    $metadata = [ordered]@{
        appVersion = $manifest.appVersion; java = $manifest.java; javafx = $manifest.javafx
        originalInstallerName = $originalName; filename = 'TindaTrack-Setup.exe'
        sha256 = (Get-FileHash -LiteralPath $setup -Algorithm SHA256).Hash
        bytes = (Get-Item -LiteralPath $setup).Length; upgradeUuid = $upgradeUuid
        perUserInstall = $true; installDirectory = '%LOCALAPPDATA%\TindaTrackApp'; downgradesAllowed = $false
        dataDirectory = '%LOCALAPPDATA%\TindaTrack\data'; startMenu = $true; desktopShortcut = [bool]$DesktopShortcut
        database = "H2 $($manifest.h2) (built in, created on first launch)"
        databaseServerIncluded = $false; credentialsIncluded = $false; storeRecordsIncluded = $false
        msiChecksPassed = $inspection.checks.Count
        installerExecuted = $false
    }
    $metadata | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $destination 'installer-manifest.json') -Encoding UTF8
    Write-Host "Installer created: $setup"
    Write-Host 'Test it: run the installer, open TindaTrack from the desktop shortcut, create an account, then uninstall.'
} finally { Pop-Location }
