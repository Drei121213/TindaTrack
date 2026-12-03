#requires -Version 5.1
<# Read generated MSI metadata in read-only mode. Never runs an installation. #>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$MsiPath,
    [Parameter(Mandatory = $true)][string]$ExpectedVersion,
    [switch]$ExpectDesktopShortcut,
    [string]$ReportPath
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$msi = (Resolve-Path -LiteralPath $MsiPath).Path
if (-not $msi.StartsWith($project + '\', [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Inspect only an MSI in this project.'
}
$installer = New-Object -ComObject WindowsInstaller.Installer
$database = $null

function Read-Rows([string]$Sql, [string[]]$Columns) {
    $view = $database.OpenView($Sql)
    try {
        $null = $view.Execute()
        while ($null -ne ($record = $view.Fetch())) {
            try {
                $values = [ordered]@{}
                for ($i = 0; $i -lt $Columns.Count; $i++) { $values[$Columns[$i]] = $record.StringData($i + 1) }
                [pscustomobject]$values
            } finally { [Runtime.InteropServices.Marshal]::ReleaseComObject($record) | Out-Null }
        }
    } finally {
        $null = $view.Close()
        [Runtime.InteropServices.Marshal]::ReleaseComObject($view) | Out-Null
    }
}

function Long-Name([string]$Value) { return ($Value.Split(':')[0].Split('|'))[-1] }

function Under-Folder([string]$Directory, [string]$Ancestor) {
    for ($depth = 0; $depth -lt 40; $depth++) {
        if ($Directory -eq $Ancestor) { return $true }
        if (-not $directoryMap.ContainsKey($Directory)) { return $false }
        $parent = $directoryMap[$Directory].Parent
        if ([string]::IsNullOrEmpty($parent) -or $parent -eq $Directory) { return $false }
        $Directory = $parent
    }
    throw 'Unexpected cyclic directory metadata.'
}

try {
    # Mode 0 is msiOpenDatabaseModeReadOnly: no persistent changes.
    $database = $installer.OpenDatabase($msi, 0)
    $properties = @{}
    $propertyRows = @(Read-Rows 'SELECT `Property`,`Value` FROM `Property`' @('Key','Value'))
    foreach ($row in $propertyRows) { $properties[$row.Key] = $row.Value }
    $directories = @(Read-Rows 'SELECT `Directory`,`Directory_Parent`,`DefaultDir` FROM `Directory`' @('Key','Parent','Name'))
    $directoryMap = @{}
    foreach ($row in $directories) { $directoryMap[$row.Key] = $row }
    $files = @(Read-Rows 'SELECT `File`,`FileName` FROM `File`' @('Key','Name'))
    $shortcuts = @(Read-Rows 'SELECT `Name`,`Directory_`,`Target` FROM `Shortcut`' @('Name','Directory','Target'))
    $upgrades = @(Read-Rows 'SELECT `ActionProperty`,`Attributes` FROM `Upgrade`' @('Property','Attributes'))
    $actions = @(Read-Rows 'SELECT `Action` FROM `CustomAction`' @('Name'))
    $names = @($files | ForEach-Object { Long-Name $_.Name })
    $mainExe = @($files | Where-Object { (Long-Name $_.Name) -eq 'TindaTrack.exe' })
    $menu = @($shortcuts | Where-Object { Under-Folder $_.Directory 'ProgramMenuFolder' })
    $desktop = @($shortcuts | Where-Object { Under-Folder $_.Directory 'DesktopFolder' })
    $badFiles = @($names | Where-Object { $_ -eq 'database.properties' -or $_ -match '\.(csv|sql)$' -or $_ -eq 'mysqld.exe' })
    $scope = [string]$properties['ALLUSERS']
    $perUser = [string]::IsNullOrEmpty($scope) -or ($scope -eq '2' -and $properties['MSIINSTALLPERUSER'] -eq '1')
    $downgradeRows = @($upgrades | Where-Object { $_.Property -eq 'JP_DOWNGRADABLE_FOUND' -and ([int]$_.Attributes -band 2) -ne 0 })
    $checks = [ordered]@{
        productName = ($properties['ProductName'] -eq 'TindaTrack')
        version = ($properties['ProductVersion'] -eq $ExpectedVersion)
        upgradeIdentity = ($properties['UpgradeCode'] -eq '{73A1767C-FBB5-4B33-8563-07E488BC114D}')
        perUserScope = $perUser
        separateProgramDirectory = ($directoryMap['INSTALLDIR'].Parent -eq 'LocalAppDataFolder' -and (Long-Name $directoryMap['INSTALLDIR'].Name) -eq 'TindaTrackApp')
        startMenu = ($menu.Count -ge 1)
        desktopChoice = ($desktop.Count -eq $(if ($ExpectDesktopShortcut) { 1 } else { 0 }))
        launcher = ($mainExe.Count -eq 1)
        shortcutTargetsLauncher = ($mainExe.Count -eq 1 -and @($shortcuts | Where-Object { $_.Target -ne ('[#' + $mainExe[0].Key + ']') }).Count -eq 0)
        bundledRuntime = ('jvm.dll' -in $names -and 'java.exe' -in $names)
        bundledJavaFx = ('glass.dll' -in $names -and 'prism_d3d.dll' -in $names -and 'javafx_font.dll' -in $names)
        requiredJars = ('tindatrack.jar' -in $names -and @($names -match '^mysql-connector-j-.+\.jar$').Count -eq 1 -and @($names -match '^protobuf-java-.+\.jar$').Count -eq 1)
        noPrivateDataFiles = ($badFiles.Count -eq 0)
        downgradeBlocked = ($downgradeRows.Count -eq 1 -and @($actions | Where-Object Name -eq 'JpDisallowDowngrade').Count -eq 1)
    }
    $failed = @($checks.Keys | Where-Object { -not $checks[$_] })
    $report = [ordered]@{
        mode = 'Read-only MSI metadata; installation was not executed'
        product = $properties['ProductName']; version = $properties['ProductVersion']; upgradeCode = $properties['UpgradeCode']
        fileCount = $files.Count; shortcuts = $shortcuts; installDirectory = '%LOCALAPPDATA%\TindaTrackApp'
        configDirectory = '%LOCALAPPDATA%\TindaTrack\config'; checks = $checks; failedChecks = $failed
        installationTest = 'Not Run'; uninstallationTest = 'Not Run'; mysqlDeployment = 'Not included'
    }
    if (-not [string]::IsNullOrWhiteSpace($ReportPath)) {
        $output = [IO.Path]::GetFullPath($ReportPath)
        if (-not $output.StartsWith($project + '\',[StringComparison]::OrdinalIgnoreCase) -or (Test-Path -LiteralPath $output)) {
            throw 'Use a new report path inside the project.'
        }
        $report | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $output -Encoding UTF8
    }
    if ($failed.Count -ne 0) { throw ('Installer metadata checks failed: ' + ($failed -join ', ')) }
    [pscustomobject]$report
} finally {
    if ($null -ne $database) { [Runtime.InteropServices.Marshal]::ReleaseComObject($database) | Out-Null }
    [Runtime.InteropServices.Marshal]::ReleaseComObject($installer) | Out-Null
}
