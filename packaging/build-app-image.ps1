#requires -Version 5.1
<#
Build the TindaTrack Windows application image (a folder with TindaTrack.exe), without installing anything.
The app uses its built-in H2 database, so the image needs no database server or settings file.
Only explicitly selected build files enter the payload. Never copy the project root.
#>
[CmdletBinding()]
param(
    [string]$JdkHome = $env:JAVA_HOME,
    [ValidatePattern('^[A-Za-z0-9][A-Za-z0-9._-]*$')]
    [string]$BuildName = (Get-Date -Format 'yyyyMMdd-HHmmss-fff')
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
if ([Environment]::OSVersion.Platform -ne 'Win32NT') { throw 'Build this image on Windows x64.' }
if ([string]::IsNullOrWhiteSpace($JdkHome)) { throw 'Select a JDK 21 using JAVA_HOME or -JdkHome.' }
$jdk = (Resolve-Path -LiteralPath $JdkHome).Path
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path

function Assert-InProject([string]$Path) {
    $full = [IO.Path]::GetFullPath($Path)
    $prefix = $project + [IO.Path]::DirectorySeparatorChar
    if (-not $full.StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Build paths must stay inside the project.'
    }
    return $full
}

function Invoke-Checked([string]$Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Build tool failed (exit $LASTEXITCODE): $Executable" }
}

function Require-File([string]$Path) {
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) { throw "Required cached build file is missing: $Path" }
    return (Resolve-Path -LiteralPath $Path).Path
}

$java = Require-File (Join-Path $jdk 'bin/java.exe')
$jlink = Require-File (Join-Path $jdk 'bin/jlink.exe')
$jpackage = Require-File (Join-Path $jdk 'bin/jpackage.exe')
$release = Get-Content -LiteralPath (Join-Path $jdk 'release') -Raw
if ($release -notmatch '(?m)^JAVA_VERSION="21[.\"]' -or $release -notmatch '(?m)^OS_ARCH="x86_64"') {
    throw 'Select a Windows x64 JDK 21; this build uses the JavaFX win (x64) artifacts.'
}
$maven = (Get-Command mvn.cmd -ErrorAction Stop).Source
$work = Assert-InProject (Join-Path $project "target/app-image-$BuildName")
$destination = Assert-InProject (Join-Path $project "dist/app-image-$BuildName")
if ((Test-Path -LiteralPath $work) -or (Test-Path -LiteralPath $destination)) {
    throw 'This build name already exists. Choose a new -BuildName; no previous output is deleted or overwritten.'
}

$originalJava = $env:JAVA_HOME
$originalPath = $env:Path
$originalTests = $env:TINDATRACK_ISOLATED_TESTS
Push-Location $project
try {
    $env:JAVA_HOME = $jdk
    $env:Path = (Join-Path $jdk 'bin') + ';' + $env:Path
    $env:TINDATRACK_ISOLATED_TESTS = 'false'
    # Offline mode uses the project's existing Maven cache; this never runs the database fixture launcher.
    Invoke-Checked $maven @('-B', '-o', 'verify')

    [xml]$pom = Get-Content -LiteralPath 'pom.xml' -Raw
    $fxVersion = [string]$pom.project.properties.'javafx.version'
    $h2Version = [string]$pom.project.properties.'h2.version'
    $projectVersion = [string]$pom.project.version
    if ($projectVersion -notmatch '^\d+\.\d+(\.\d+)?(-SNAPSHOT)?$') {
        throw 'Review the numeric Windows app version for this Maven version.'
    }
    $appVersion = $projectVersion -replace '-SNAPSHOT$', ''
    if (($appVersion -split '\.').Count -eq 2) { $appVersion += '.0' }
    $repository = Join-Path $project '.m2/repository'
    $artifact = [string]$pom.project.artifactId
    $applicationJar = Require-File (Join-Path $project "target/$artifact-$projectVersion.jar")

    $stage = Join-Path $work 'input'
    $fxModules = Join-Path $work 'javafx-modules'
    $native = Join-Path $work 'javafx-native'
    $runtime = Join-Path $work 'runtime'
    New-Item -ItemType Directory -Path $work, $stage, $fxModules, $native, $destination | Out-Null
    Add-Type -AssemblyName System.IO.Compression.FileSystem

    # Audit the built application JAR before staging it: application classes/FXML/CSS, the database schema,
    # the made-up sample product CSV and Maven metadata are expected. Anything else stops the build.
    $archive = [IO.Compression.ZipFile]::OpenRead($applicationJar)
    try {
        foreach ($entry in $archive.Entries) {
            if ($entry.FullName.EndsWith('/')) { continue }
            if ($entry.Name -eq '.gitkeep' -and $entry.Length -eq 0) { continue }
            if ($entry.FullName -notmatch '^tindatrack/.*\.(class|fxml|css)$' -and
                $entry.FullName -ne 'tindatrack/database/schema.sql' -and
                $entry.FullName -ne 'tindatrack/samples/sample-products.csv' -and
                $entry.FullName -notmatch '^tindatrack/images/logo-[a-z0-9-]+\.png$' -and
                $entry.FullName -notmatch '^META-INF/(MANIFEST.MF|maven/[^/]+/[^/]+/pom\.(xml|properties))$') {
                throw "Unexpected application resource; review before packaging: $($entry.FullName)"
            }
        }
        foreach ($required in @('tindatrack/fxml/login.fxml', 'tindatrack/fxml/inventory.fxml',
                                 'tindatrack/css/login.css', 'tindatrack/core/DesktopLauncher.class',
                                 'tindatrack/database/schema.sql', 'tindatrack/samples/sample-products.csv',
                                 'tindatrack/images/logo-full.png', 'tindatrack/images/logo-icon-32.png')) {
            if ($null -eq $archive.GetEntry($required)) { throw "Required application entry is missing: $required" }
        }
    } finally { $archive.Dispose() }
    Copy-Item -LiteralPath $applicationJar -Destination (Join-Path $stage 'tindatrack.jar')

    # These four platform JARs are real JavaFX modules. The tiny unclassified Maven wrapper JARs are not used.
    foreach ($module in @('base', 'graphics', 'controls', 'fxml')) {
        $name = "javafx-$module"
        $jar = Require-File (Join-Path $repository "org/openjfx/$name/$fxVersion/$name-$fxVersion-win.jar")
        Copy-Item -LiteralPath $jar -Destination $fxModules
        $archive = [IO.Compression.ZipFile]::OpenRead($jar)
        try {
            foreach ($entry in $archive.Entries) {
                # Extract the platform libraries for the linked runtime's standard Windows JavaFX directory.
                if ($entry.FullName -match '^[^/\\]+\.dll$') {
                    [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, (Join-Path $native $entry.Name))
                }
                if ($entry.FullName -match '^META-INF/(LICENSE|NOTICE|ADDITIONAL_LICENSE).*[^/]$') {
                    $noticeFolder = Join-Path $stage "licenses/$name"
                    if (-not (Test-Path -LiteralPath $noticeFolder)) { New-Item -ItemType Directory -Path $noticeFolder | Out-Null }
                    [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, (Join-Path $noticeFolder $entry.Name))
                }
            }
        } finally { $archive.Dispose() }
    }
    foreach ($dll in @('glass.dll', 'prism_d3d.dll', 'prism_sw.dll', 'javafx_font.dll', 'javafx_iio.dll')) {
        $null = Require-File (Join-Path $native $dll)
    }

    # The built-in H2 database is one self-contained JAR with no other runtime dependencies.
    $h2 = Require-File (Join-Path $repository "com/h2database/h2/$h2Version/h2-$h2Version.jar")
    Copy-Item -LiteralPath $h2 -Destination $stage

    # License notices shipped with the app (the Java runtime adds its own under runtime\legal).
    $licenses = Join-Path $stage 'licenses'
    if (-not (Test-Path -LiteralPath $licenses)) { New-Item -ItemType Directory -Path $licenses | Out-Null }
    Copy-Item -LiteralPath 'LICENSE' -Destination (Join-Path $licenses 'TindaTrack-LICENSE.txt')
    Copy-Item -LiteralPath (Require-File (Join-Path $PSScriptRoot 'licenses/H2-LICENSE.txt')) -Destination $licenses
    Copy-Item -LiteralPath (Require-File (Join-Path $PSScriptRoot 'licenses/README.txt')) -Destination $licenses
    # The Maven JavaFX JARs carry no notice files, so the official OpenJFX 21 notices are kept in the project.
    $null = Require-File (Join-Path $PSScriptRoot 'licenses/javafx/javafx.base/LICENSE')
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'licenses/javafx') -Destination $licenses -Recurse
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'APP_IMAGE_README.txt') -Destination $stage

    # Keep the complete Java SE APIs plus JavaFX, crypto, locales and JavaFX's optional Unsafe support.
    $modules = 'java.se,javafx.controls,javafx.fxml,jdk.crypto.ec,jdk.localedata,jdk.unsupported'
    Invoke-Checked $jlink @('--module-path', ((Join-Path $jdk 'jmods') + ';' + $fxModules),
        '--add-modules', $modules, '--strip-debug', '--no-header-files', '--no-man-pages', '--output', $runtime)
    # JavaFX 21's loader first searches java.home/bin/javafx for jlinked Windows modules.
    $runtimeNative = Join-Path $runtime 'bin/javafx'
    New-Item -ItemType Directory -Path $runtimeNative | Out-Null
    Copy-Item -Path (Join-Path $native '*.dll') -Destination $runtimeNative
    Invoke-Checked $jpackage @('--type', 'app-image', '--name', 'TindaTrack', '--app-version', $appVersion,
        '--description', 'Sari-sari store management application', '--input', $stage, '--dest', $destination,
        '--runtime-image', $runtime, '--main-jar', 'tindatrack.jar', '--main-class', 'tindatrack.core.DesktopLauncher',
        '--icon', (Require-File (Join-Path $PSScriptRoot 'windows/TindaTrack.ico')),
        '--java-options', '--add-modules=javafx.controls,javafx.fxml',
        '--java-options', '-Djava.library.path=$APPDIR/../runtime/bin/javafx', '--java-options', '-Dfile.encoding=UTF-8',
        '--temp', (Join-Path $work 'jpackage-temp'))

    $image = Join-Path $destination 'TindaTrack'
    $launcher = Require-File (Join-Path $image 'TindaTrack.exe')
    $null = Require-File (Join-Path $image 'runtime/bin/server/jvm.dll')
    $null = Require-File (Join-Path $image 'runtime/bin/javafx/glass.dll')
    $runtimeModules = & (Join-Path $image 'runtime/bin/java.exe') --list-modules
    if ($LASTEXITCODE -ne 0) { throw 'The bundled runtime did not start.' }
    foreach ($module in @('javafx.base', 'javafx.graphics', 'javafx.controls', 'javafx.fxml', 'java.sql', 'jdk.crypto.ec')) {
        if (-not ($runtimeModules -match ('^' + [regex]::Escape($module) + '(@|$)'))) { throw "Runtime module missing: $module" }
    }
    $cfg = Get-Content -LiteralPath (Join-Path $image 'app/TindaTrack.cfg') -Raw
    if ($cfg.Contains($project) -or $cfg.Contains($jdk)) { throw 'Launcher settings contain a build-computer path.' }
    $privateFiles = @(Get-ChildItem -LiteralPath $image -Recurse -File | Where-Object {
        $_.Name -eq 'database.properties' -or $_.Extension -in @('.csv', '.sql') -or
        $_.FullName -match '[\\/](private-import|test-classes|\.m2|\.git)[\\/]'
    })
    if ($privateFiles.Count -ne 0) { throw 'Unexpected private/data files in the image.' }
    $manifest = [ordered]@{
        mavenVersion = $projectVersion; appVersion = $appVersion; java = (& $jpackage --version | Out-String).Trim()
        javafx = $fxVersion; h2 = $h2Version
        databaseServerBundled = $false; credentialsBundled = $false; storeDataBundled = $false
        modules = @($runtimeModules)
        files = @(Get-ChildItem -LiteralPath $image -Recurse -File | ForEach-Object {
            [ordered]@{ path = $_.FullName.Substring($image.Length + 1); sha256 = (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash }
        })
    }
    $manifest | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath (Join-Path $image 'build-manifest.json') -Encoding UTF8
    Write-Host "Application image ready: $launcher"
    Write-Host 'Copy the entire TindaTrack folder. No database or Java installation is needed to run it.'
} finally {
    $env:JAVA_HOME = $originalJava
    $env:Path = $originalPath
    [Environment]::SetEnvironmentVariable('TINDATRACK_ISOLATED_TESTS', $originalTests, 'Process')
    Pop-Location
}
