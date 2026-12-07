#requires -Version 5.1
<#
Make dist\TindaTrack-source.zip from the last Git commit, for submission.
Only files tracked by Git are included, so the local database (data\), MySQL settings
(config\database.properties), private-import\, target\, .m2\ and dist\ are left out.
Commit your changes first: uncommitted edits are not in the zip.

Usage (from the project folder):
  powershell -ExecutionPolicy Bypass -File packaging\make-source-zip.ps1
#>
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)

$pending = git status --porcelain --untracked-files=no
if ($pending) { Write-Warning 'You have uncommitted changes; they will NOT be in the zip. Commit first if you want them.' }

New-Item -ItemType Directory -Force -Path 'dist' | Out-Null
$zip = 'dist\TindaTrack-source.zip'
if (Test-Path -LiteralPath $zip) { Remove-Item -LiteralPath $zip }
git archive --format=zip --prefix=TindaTrack/ -o $zip HEAD
if ($LASTEXITCODE -ne 0) { throw 'git archive failed.' }
$commit = git log -1 --format='%h %s'
Write-Host "Source zip ready: $((Resolve-Path $zip).Path)"
Write-Host "Contains commit: $commit"
