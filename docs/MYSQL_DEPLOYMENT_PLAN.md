# Day 7 Task 5: proposed local MySQL deployment

Reviewed 2026-11-28. **Project-local implementation approved; integrated installer
not yet implemented or release-cleared.**

The owner approved project-local implementation and internet during initial setup.
See the [license proposal and source obligations](licensing/LICENSE_REVIEW.md).
The new design excludes Microsoft runtime files from our distributed payload and
obtains a missing prerequisite directly from Microsoft on the destination, with
the user accepting its terms. Rebuild the old app image before release; it contains
Microsoft DLLs. No actual prerequisite installation has been authorized/performed.

MySQL and the matching JavaFX SDK have since been downloaded into ignored target
for inspection only. The planning evidence below preserves the earlier plan-only
results; the [current audit](testing/day7-task5-license-evidence.json) adds new evidence.

The owner has chosen open-source distribution with source supplied and approved
GPLv2-only for TindaTrack's own application code. The root LICENSE and Maven
metadata now reflect that decision. Third-party licenses remain separate. No
database connection, service change, protected-folder change or installer
execution has been performed during this Task 5 work.

## Recommendation

Use a dedicated **MySQL Community Server 8.4.13.1 LTS, Windows x64 ZIP** and a
setup wrapper that installs/configures it automatically. The official download
page currently lists `mysql-8.4.13.1-winx64.zip`; exclude the debug/test archive.
Pin and verify the exact vendor archive/signature and record its SHA-256 before
using it. Recheck security updates before a public release rather than silently
changing the pinned version. See the [official download page](https://dev.mysql.com/downloads/mysql/8.4.html).

Keep the existing Java 21 application image, RTM packages and five-table schema.
Connector/J 9.7.0 supports MySQL Server 8.0 and later according to its
[release notes](https://dev.mysql.com/doc/relnotes/connector-j/en/news-9-7-0.html).
Actual application compatibility with the selected server still needs tests.

The intended target is a Windows x64 computer used by one Windows account for
the store. Other Windows accounts will not automatically receive database
credentials. Supporting multiple Windows profiles requires a separate design.

## Redistribution decision

Propose **GPLv2-only for TindaTrack**, with its complete source and build scripts
supplied alongside the release. This is a proposal, not a license already applied.
Oracle offers a GPL distribution route for open-source applications; Connector/J
also carries additional permissions. This does not make every dependency GPL or
remove its own notices/source requirements. See the
[Oracle policy](https://www.mysql.com/about/legal/licensing/oem/) and the detailed
[redistribution review](REDISTRIBUTION_REVIEW.md).

Before distributing a new installer, obtain approval for the application license,
audit the exact MySQL ZIP, complete the license/notice and corresponding-source
payloads, and resolve the Microsoft runtime redistribution terms. The existing
image is missing standalone OpenJFX and protobuf notices. Do not describe either
the old image or a future bundle as cleared for public redistribution yet.

## Installer and permissions

`jpackage` packages the Java application; the present build scripts do not
provision MySQL. Add a setup wrapper with a narrowly scoped elevated database
helper. Keep the existing per-user application installer as the application
component. The wrapper must coordinate success/failure across both components;
Windows Installer transactions cannot be assumed to undo database initialization.

The final wrapper/toolchain choice needs review before adding another build tool.
The approved WiX 3 tools are out of community support. Their approval does not
automatically approve a new bootstrapper engine or its redistribution.

Initial database setup requires administrator approval for the service,
protected directories and permissions. Normal TindaTrack use must not require
administrator access. Capture the original user's Windows identity before
elevation, install the app as that user, and deliver credentials to that user's
profile rather than the administrator's profile. The elevated helper must use
validated inputs and trusted, protected payload files; it must not run arbitrary
commands or load executable code from a user-writable application folder.

For a fully offline installer, bundle prerequisites only after their redistribution
rights are established. MySQL's Windows requirements include a Visual C++ runtime;
its presence on this development computer does not establish clean-PC readiness.
See [MySQL Windows requirements](https://dev.mysql.com/doc/refman/8.4/en/windows-installation.html).
An automatic vendor-download prerequisite mode may be considered subject to its
terms, but it needs internet during setup and must be labeled accordingly.

## Proposed locations

These are future installed-machine locations, not directories created now.

| Purpose | Location |
| --- | --- |
| Existing per-user application | `%LOCALAPPDATA%\TindaTrackApp` |
| Versioned server binaries and trusted maintenance helper | `%ProgramFiles%\TindaTrackDatabase\` |
| MySQL data | `%ProgramData%\TindaTrack\MySQL\data` |
| Server settings, logs and ownership record | `%ProgramData%\TindaTrack\MySQL\` |
| Protected maintenance secret | Separate administrator-only location under `%ProgramData%\TindaTrack\` |
| Existing application's connection settings | `%LOCALAPPDATA%\TindaTrack\config\database.properties` |
| Backups | A private, explicitly selected folder outside the program directory |

The server identity record will contain an instance ID, original user SID,
canonical paths, port, server UUID, schema version/hash and setup checkpoints.
Keep this deployment metadata outside the RTM tables. Protect it against ordinary
user modification; reject unexpected paths, links and ownership mismatches.

## Safe provisioning sequence

1. Check prerequisites, disk access, payload integrity and original user identity.
   Inspect service names, ports and target paths without changing existing MySQL.
   An unknown `TindaTrackMySQL` service or existing unowned directory stops setup.
2. Choose an available loopback port, starting with 3307 and checking alternatives
   in 3307-3399. Persist the chosen port. Availability must be checked again when
   starting the server; never terminate another process to acquire its port.
3. Create protected directories and an ownership/checkpoint record. Initialize
   only a new, verified empty data directory. Use secure `--initialize`, which
   generates a temporary expired root password. Never use `--initialize-insecure`.
   Capture the temporary password privately and rotate it immediately. See
   [MySQL initialization](https://dev.mysql.com/doc/refman/8.4/en/data-directory-initialization.html).
4. Configure the separate server for `127.0.0.1` only, disable unneeded X Protocol
   access, and add no public firewall exception. Never expose a network root
   account. Use private initialization settings before normal service settings.
5. Register only the owned `TindaTrackMySQL` service, using the supported
   LocalService option with narrowly scoped directory permissions. Do not default
   to LocalSystem. Configure automatic startup and bounded restart recovery.
   Confirm service identity and permissions on a disposable Windows installation.
   See [MySQL Windows services](https://dev.mysql.com/doc/refman/8.4/en/windows-start-service.html).
6. Wait for authenticated readiness and verify the expected instance identity.
   Apply the existing `database/schema.sql` only to this new owned instance.
   Validate its actual tables, columns, indexes, constraints and storage engines.
   `CREATE TABLE IF NOT EXISTS` alone does not validate existing definitions.
7. Generate a separate random application database password using a cryptographic
   generator (at least 32 random bytes). Grant only SELECT, INSERT, UPDATE and
   DELETE on `tindatrack.*` to its loopback-only account. No administrative, DDL,
   FILE or GRANT permission goes into the application's configuration.
8. Establish verified TLS and write the original user's protected connection
   settings atomically. Test the connection using the limited account. Confirm
   all five tables are empty, then mark provisioning complete.
9. Install/launch the app as the original user. A background readiness check
   confirms the schema is prepared, then the existing first-owner registration
   flow is available. No demo owner, product or customer is inserted.

Schema creation belongs to the setup helper so that ordinary application startup
does not need root or DDL privileges. If first use finds incomplete provisioning,
offer a clear repair action through that helper, with elevation when needed.
Do not silently create objects on a configured external database.

The unchanged schema defines `users`, `products`, `customers`,
`credit_transactions` and `payments`, all InnoDB. No new business tables or
application features are proposed. MySQL DDL and filesystem/service changes are
not undone by a JDBC transaction rollback. Record checkpoints; on failure stop
only the newly owned server and preserve partial data for diagnosis/resume.
Never delete a directory and retry initialization automatically.

## Credentials and local connection

Retain the existing `DatabaseConnection` configuration interface. The generated
application properties file will have access restricted to the intended Windows
user, SYSTEM and administrators. This is access protection, not encryption: the
file remains readable by that user and administrators. Current development
configuration has not been changed or newly secured by this planning task.

Keep the administrative recovery password separate from application settings,
protected by Windows encryption and an administrator-only access list. The exact
Windows protection/helper implementation must be reviewed and tested before use.
Never put passwords in command-line arguments, public logs, source, the installer
or a default/example file. Redact diagnostic output and securely handle private
temporary files. Database credentials and the owner's application password are
different credentials; owner password hashing remains unchanged.

Propose a unique local server CA and a protected application truststore with
Connector/J `sslMode=VERIFY_CA`, with setup additionally recording/verifying the
server UUID. Test the certificate/truststore creation and loopback connection.
Do not use a mode that can fall back to plaintext, disable verification to fix
setup errors, or assume an automatically generated certificate supports hostname
verification. See [Connector/J TLS settings](https://dev.mysql.com/doc/connector-j/en/connector-j-reference-using-ssl.html).

## Existing MySQL, restart and maintenance

An existing developer/user MySQL service and its databases remain untouched.
The installer uses its own service, binary path, data directory and port. It does
not stop another server, change its passwords, import its data, or upgrade its
data directory. This includes the current development MySQL 8.0.44 installation.

On repeated setup, reuse only a positively identified owned instance and its
configuration. Check readiness rather than reinitializing. The Windows service
starts independently of VS Code, Maven and the app. Normal app launch waits for
readiness without repeated elevation; a stopped/broken service gets an actionable
error and a separate repair option. Do not create a second instance on each launch.

Application updates preserve database directories, ports and credentials. Server
updates are separate maintenance: verify compatibility, make a restorable backup,
then obtain approval and test. Never perform an implicit major-version upgrade or
attempt to roll back binaries against an upgraded data directory.

The default application uninstall removes application files only. It must clearly
tell the owner that the database component and data remain. A separate elevated
maintenance action may stop/remove the owned database service and binaries after
explicit selection, preserving records and recovery material. No silent data purge
is permitted. These uninstall behaviors require actual installation tests.

Backups should be consistent logical dumps of the application's InnoDB tables,
with no concurrent schema changes, stored privately outside installer output.
Use a controlled maintenance/backup account or helper rather than expanding the
normal app account's privileges. Test restoration into a fresh isolated instance;
do not test by overwriting the working store. Document where recovery credentials
and backups are kept so a broken Windows profile does not make recovery impossible.

Moving this store to another computer is a separate approved export/import:
back up the source, prepare a fresh destination, validate schema and rows, generate
new destination credentials and verify totals. Never distribute `private-import/`,
development configuration, live database files or actual store data in the EXE or
public source archive. No inventory import runs on startup or installation.

## Implementation and acceptance gates

After approval, work in this order:

1. Apply the approved application license; assemble exact dependency notices and
   corresponding-source materials; resolve redistribution gates in the review.
2. Obtain and verify approved server/prerequisite payloads. Test the existing
   schema and least-privilege account against a disposable server/data directory
   inside this project's ignored `target` folder. No system service is needed
   for these initial tests.
3. Implement the setup helper/wrapper and small startup/configuration integration
   within existing RTM packages, chiefly `tindatrack.core`. Keep authentication,
   inventory, expiration and credit business logic unchanged.
4. Obtain separate approval before any actual service, protected-folder or
   permission changes. Test those operations in an isolated Windows environment,
   not against the development MySQL installation.
5. Build a new candidate only when license and safety gates pass. Record actual
   results; leave unexecuted checks marked Not Run. Stop before Task 6 approval.

Required checks include fresh empty setup, first-owner registration, invalid
payloads, occupied ports, an existing unrelated service, repeated setup, partial
failure/resume, denied elevation, access by another Windows user, unavailable
service/restart, least-privilege rejection of DDL, verified TLS failure cases,
data persistence, updates, uninstall retention and backup restoration. Full clean
Windows/offline and end-user feature acceptance belong to Task 6.

## Current working alternative and planning checks

The Task 4 app-only installer remains available at
`dist/installer-day7-task4-v4/TindaTrack-Setup.exe`. It uses the external MySQL
configuration described in the existing Windows guides. This preserves MySQL but
requires separate server setup and **is not fully automatic deployment**. It is
also still a preview pending redistribution completion and installation tests.

If bundling rights cannot be established, do not add the uncertain binary. A
vendor-download setup mode can be evaluated under applicable terms, or retain the
app-only preview with its stated requirements. Neither silently satisfies an
offline, all-in-one installer requirement.

The plan-only verification command, from the nested project root, is:

```powershell
& .\packaging\build-installer.ps1 `
  -JdkHome 'C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot' `
  -AppImage '.\dist\app-image-day7-task3-v6\TindaTrack' `
  -CheckOnly
```

It passed image integrity and found Java 21 x64 and the approved WiX tools. It
does not build/run an installer or connect to MySQL. The previous installer hash
still matches Task 4. See [planning evidence](testing/day7-task5-planning.json).
No application or database tests were rerun for these documentation-only changes.

**Current approval boundary:** deployment design and project-local work are approved,
subject to redistribution gates. GPLv2-only is adopted for TindaTrack's own code.
No approval authorizes changing this computer's Windows services, protected
folders, permissions or existing databases, or installing system prerequisites.
