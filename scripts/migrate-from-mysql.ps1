# ONE-TIME: copy the old MySQL data into TindaTrack's new H2 database (project "data" folder).
#
# Before running:
#   1. Make sure MySQL is running and config\database.properties still has your MySQL account.
#   2. Close TindaTrack (the H2 file must not be open).
#   3. If you already opened the new app once, delete the project's "data" folder first
#      (the tool refuses to copy into a database that already has data).
#
# Run from the project folder (the one with pom.xml):
#   powershell -ExecutionPolicy Bypass -File scripts\migrate-from-mysql.ps1
#
# MySQL is only read, never changed.

$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)

Write-Host 'Compiling and finding the needed libraries...'
mvn -q -B test-compile dependency:build-classpath "-Dmdep.outputFile=target/migration-classpath.txt" "-Dmdep.includeScope=test"
if ($LASTEXITCODE -ne 0) { throw 'Maven build failed.' }

$libraries = Get-Content -Raw 'target/migration-classpath.txt'
$classpath = "target/classes;target/test-classes;$libraries"
java -cp $classpath tindatrack.migration.MigrateFromMySql 'config/database.properties' 'data'
if ($LASTEXITCODE -ne 0) { throw 'The copy did not finish. Nothing was saved.' }
