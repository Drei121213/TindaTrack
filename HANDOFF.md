# TindaTrack — Project Handoff

Prepared 2026-12-03 for continuation with Claude Code. Project root is the nested `TindaTrack` directory containing `pom.xml`:

```text
C:\Users\andrei\Downloads\CMSC 128 TindaTrack\TindaTrack
```

This document records a read-only inspection of the project and its current working tree. The only file created for this handoff is `HANDOFF.md`; no application code, database, or Git state was changed for it.

## 1. Project overview

### Goal and stack

TindaTrack is a Java desktop application for managing a Philippine sari-sari store. It supports owner accounts, guest read-only browsing, products and stock, expiration dates, a dashboard, and customer credit/utang and payments. The user’s RTM Part D defines the conceptual packages and the MySQL schema; the Java package names follow it.

- Java 21; Maven project `tindatrack:tindatrack:1.0-SNAPSHOT`.
- JavaFX 21.0.12 with FXML and CSS.
- MySQL through JDBC; MySQL Connector/J 9.7.0.
- JUnit Jupiter 5.14.1 for tests.
- Packaged Windows image/installer built with JDK tools (`jlink`/`jpackage`); the installer script also uses the approved portable WiX 3.14.1 tools. MySQL is not in the currently verified installer.

`pom.xml` is the dependency/build configuration. Maven also resolves Protocol Buffers 4.31.1 transitively through Connector/J for the packaged application image; it is not declared as a direct dependency in the POM.

### Install, run, build, and test

Use PowerShell from the project root. The development computer’s tested JDK 21 location was `C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot`; substitute the local JDK 21 path on another machine.

```powershell
Set-Location -LiteralPath 'C:\Users\andrei\Downloads\CMSC 128 TindaTrack\TindaTrack'
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -version
javac -version
mvn -version
mvn compile
mvn verify
mvn javafx:run
```

The README specifies Maven 3.9 or newer. The first build may need internet access to populate this project’s ignored `.m2/repository`; `.mvn/maven.config` points Maven there. `mvn verify` runs the automated test suite and packages the project JAR. `mvn javafx:run` opens the login window and needs a Windows desktop session. Store features need MySQL configured separately; do not point tests at a real store database or reset one.

The last recorded Windows image build command is:

```powershell
.\packaging\build-app-image.ps1 -JdkHome 'C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot'
```

The image build runs offline `mvn -B -o verify` after dependencies are cached. The existing installer build instructions and command are in `docs/WINDOWS_INSTALLER_BUILD.md`; use the approved project-local WiX location/options documented there. A generated installer is not yet cleared for distribution, and clean-machine installation has not been tested.

To configure a development database, copy `config/database.properties.example` to the ignored `config/database.properties`, then set `db.url`, `db.username`, and `db.password`. The schema script is `database/schema.sql`; it must be run intentionally in MySQL Workbench against a suitable database. Do not include real credentials in handoff material or a release package.

### Important project structure

| Path | Purpose |
| --- | --- |
| `pom.xml` | Java 21 release, GPL-2.0-only Maven metadata, dependencies, test and JavaFX plugins. |
| `README.md` | Setup instructions, RTM/package mapping, feature instructions, testing history. Some licensing text at the top is stale; see “Where we left off.” |
| `LICENSE` | Root application license, GPL version 2 only; third-party projects keep their own terms. |
| `.gitignore` | Excludes Maven output, local credentials, IDE state, private import material and generated `dist/` output. |
| `.mvn/maven.config` | Uses the project-local ignored Maven dependency cache. |
| `config/database.properties.example` | Safe blank-credentials example for a local MySQL configuration. |
| `database/schema.sql` | RTM-based MySQL tables, keys, checks and relationships. |
| `src/main/java/tindatrack/TindaTrackApplication.java` | JavaFX application entry point for normal Maven launches. |
| `src/main/java/tindatrack/authentication/` | Registration, login, owner session, authentication service and user DAO. |
| `src/main/java/tindatrack/inventory/` | Product model/DAO, add/edit/delete/search UI, product import utility and expiration logic. |
| `src/main/java/tindatrack/credit/` | Customer credit, recording utang, payment rules/requests, services, DAO and controllers. |
| `src/main/java/tindatrack/guest/` | Read-only guest session, permissions, service and controller. |
| `src/main/java/tindatrack/core/` | Database connection, password hashing, dashboard, owner navigation/session state, formatting and desktop launch configuration. |
| `src/main/resources/tindatrack/fxml/` | JavaFX FXML layouts for welcome, login, registration, owner, guest, inventory, expiration and credit views. |
| `src/main/resources/tindatrack/css/` | Screen styling. |
| `src/test/java/tindatrack/` | Unit, DAO and isolated UI/integration checks. Database-oriented tests require the project’s approved disposable test setup; do not aim them at production/store data. |
| `scripts/` | Day 5 test runner and Day 6/7 report generation. |
| `packaging/` | App-image/installer builders, installer inspector, WiX overrides and read-only MySQL payload auditor. |
| `docs/testing/` | Test results and release-gate evidence, including `day7-task5-license-evidence.json`. |
| `docs/licensing/` | License review and staged third-party notices. |
| `docs/MYSQL_DEPLOYMENT_PLAN.md` | Approved project-local deployment plan and safety/acceptance requirements; deployment is not implemented. |
| `docs/REDISTRIBUTION_REVIEW.md` | Third-party redistribution/source and runtime review; some statements need reconciliation with the adopted license. |
| `docs/WINDOWS_APP_IMAGE.md`, `docs/WINDOWS_INSTALLER_BUILD.md` | Build and use instructions for the Task 3 image and Task 4 installer. |
| `docs/PRODUCT_IMPORT.md` | Approved one-time product import procedure and safeguards. |
| `target/`, `dist/`, `.m2/` | Generated or ignored build/audit/cache areas. Do not treat them as source; `dist/` contains preview artifacts. |

No `AGENTS.md` was found in the project tree during inspection.

## 2. What has been completed

### Application features

- **JavaFX/Maven foundation:** FXML entry window and styling; package layout aligned with RTM Part D.
- **Authentication and registration:** owner login/registration, password hashing, owner session and validation in `tindatrack.authentication` and `tindatrack.core.PasswordHasher`.
- **Guest access:** separate read-only guest flow. Guest access does not expose owner controls, and service-level checks reject protected writes.
- **Inventory:** add, edit, delete, list, search and stock handling through `Product`, `ProductDao`, `ProductFormController`, and `InventoryController`. Product names are checked for duplicates; prepared statements are used. An import utility is separate from normal startup.
- **Expiration management:** optional dates, date validation, expiring-soon listing/filter behavior through `ExpirationDates` and `ExpiringSoonController`.
- **Credit management:** customer credit/utang recording and payments, transaction rules, cancellation/error recovery, and owner-only operations under `tindatrack.credit`.
- **Day 6 integration/UI:** shared owner navigation and dashboard state, consistent responsive forms, validation/error feedback, guest cleanup, and screen refresh/recovery improvements.
- **Dashboard:** total products, total credits and expiring-soon summary, via `DashboardDao`, `DashboardSummary`, and owner-home/navigation views.
- **Actual inventory import (Day 7 Task 2.5):** after PDF review and explicit approval, 42 approved products were imported with 30 units each, following the approved row-8 data rule; earlier duplicate/variant corrections were incorporated. The conversation reports database verification and that a repeat import does not duplicate entries. The import was not configured as startup seeding. See `docs/PRODUCT_IMPORT.md` and the Day 7 results. No B4 seed file was imported.

Feature and regression details are in `README.md`, `docs/testing/day5-results.json`, the Day 6 reports, and the Day 7 Task 2 evidence. The README’s inventory/login flow assumes a valid configured MySQL instance.

### Packaging and licensing work

- **Task 3 app image:** a Windows x64 image was built and recorded under `dist/app-image-day7-task3-v6/TindaTrack/`. It contains a bundled Java runtime, JavaFX runtime, TindaTrack application, Connector/J 9.7.0, and transitive protobuf-java 4.31.1. MySQL Server is not bundled. Task 3 evidence is `docs/testing/day7-task3-results.json`.
- **Task 4 installer:** `dist/installer-day7-task4-v4/TindaTrack-Setup.exe` was generated using project-local WiX tools and read-only MSI metadata checks. It is a preview. Installer execution, installation/uninstallation, shortcut behavior on a clean system and clean-Windows acceptance are not verified. Evidence is in `docs/testing/day7-task4-results.json`; earlier preflight is preserved separately.
- **Application license:** user approved GPLv2-only for TindaTrack’s own code. Root `LICENSE` and the `<licenses>` block in `pom.xml` reflect `GPL-2.0-only`. Third-party software remains under its own terms. Do not silently change the selected license.
- **Notices staged:** MySQL Community Server 8.4.13.1, Connector/J 9.7.0, and 14 OpenJFX 21.0.12 legal files. The OpenJFX files were extracted from the inspected official SDK archive and all 14 SHA-256 checks passed; that verification is recorded in the Task 5 evidence.
- **Deployment/privacy decisions:** project-local deployment work was approved, but changes to existing services, protected locations, or databases require separate approval. The installer must not include the user’s store database, customer records, credentials, or development database. End-user internet during initial setup was accepted. The user has only VS Code, not a Visual Studio license; do not redistribute Microsoft runtime DLLs or install system-level prerequisites without separate approval. The existing app image contains Microsoft runtime DLLs and must be rebuilt/handled before release.

### Git inspection and current worktree

The branch is `main`, currently at `4c5e4d8` (`tests and record inventory verification`), with `origin/main` shown at the same commit. Recent commits include the product import, bug/error recovery, UI consistency, owner navigation, and credit-payment work. The inspected history was read-only; no Git write command was run.

At handoff, tracked modifications are in `.gitignore`, `README.md`, `pom.xml`, `src/main/java/tindatrack/authentication/LoginController.java`, and `src/main/java/tindatrack/core/DatabaseConnection.java`. Untracked items include `LICENSE`, deployment/release docs, licensing and test evidence, `packaging/`, `DesktopLauncher.java`, and `DesktopConfigurationTest.java`. The exact current list is obtained with `git status --short`; do not assume any of these are committed.

## 3. Where we left off

The exact active task is **Day 7, Task 5 — third-party licensing and release readiness**, specifically the Protocol Buffers license notice requirement. The user last instructed that the notice be matched to the exact dependency/version, staged, verified and recorded, then to stop for review.

Current state of that step:

- The packaged image manifest and `packaging/build-app-image.ps1` identify `protobuf-java-4.31.1.jar`; Maven gets it transitively from Connector/J 9.7.0.
- `docs/licensing/third-party/protobuf-java-4.31.1/LICENSE` currently exists (1,732 bytes). It was copied from the upstream Protocol Buffers v31.1 `LICENSE` source; a local audit copy exists under ignored `target/task5-license-review-v1/`.
- The previous verification attempt failed because it expected Maven `pom.properties` metadata at a location that this JAR does not contain. That failure did **not** establish a mismatch in the staged license, but the version/source verification was not completed by that check.
- `docs/testing/day7-task5-license-evidence.json` still says `thirdPartyNoticesStaged.protobuf: "Pending staging"`; it does not yet record this file/source/hash. Do not report this requirement complete until the official-source/version linkage and staged-file hash are verified and the evidence is properly updated.
- No next release requirement has been started after this protobuf notice step.

Other known inconsistencies and release limitations:

- `README.md` still says GPLv2-only is “proposed for final approval, not yet applied,” which contradicts the approved root `LICENSE` and Maven metadata.
- The Task 5 evidence JSON’s `proposal.activeRootLicenseCreated` is `false` even though `LICENSE` exists, and its protobuf status is pending. It needs a careful evidence update when the specific work is authorized/completed.
- `docs/MYSQL_DEPLOYMENT_PLAN.md` includes older proposal wording in its “Recommendation” section, despite its newer opening correctly saying GPLv2-only was adopted. `docs/REDISTRIBUTION_REVIEW.md` also has older claims that no application license has been applied. Reconcile documentation without rewriting historical evidence unnecessarily.
- Public distribution is not cleared. Required remaining work includes complete corresponding source archives for TindaTrack and bundled GPL components, source/notice integration into the packaging allowlist, full notice audit for the actual runtime image (including native components), MySQL GPG signature verification before use/bundling, rebuilding to remove Microsoft runtime redistribution, and a direct-from-Microsoft prerequisite process with user acceptance.
- The Day 4 installer has not been installed or uninstalled on a clean Windows system; no clean-machine Windows acceptance/persistence/upgrade test is recorded. Installer is unsigned and still a preview.
- The integrated local MySQL deployment is planned but not implemented. No MySQL service was started and no existing database was changed as part of the Task 5 release review. Do not do either without the approvals already specified by the user.
- The POM uses `1.0-SNAPSHOT`; packaging uses a numeric jpackage version. A public release versioning decision remains.
- `rg` found no literal TODO/FIXME/XXX markers. “Pending” hits are release gates and historical test notes; important ones above remain open.
- No build or test command was run during this handoff inspection. Use the existing result JSON/Markdown reports as the last recorded evidence, not as a fresh test claim.

## 4. What we planned next

Priority order, preserving the user’s stop-and-review workflow:

1. **Finish the protobuf notice requirement only.** Verify `protobuf-java` 4.31.1 from the resolved dependency/build manifest and cached Maven metadata; obtain the original upstream notice/license for the matching v31.1 source; compare SHA-256; check that only the intended file exists/changed; update Task 5 evidence after all checks pass. Then stop and present source, version, paths and hashes for user review.
2. **After review, prepare corresponding source archives and complete notice staging.** Include exact source for the app and GPL-distributed components as required by the selected license and each dependency’s terms. Audit every bundled library/native component, preserve its exact notice and exceptions, and add required files to installer packaging with an explicit allowlist. Do not claim release clearance until complete.
3. **Resolve Microsoft runtime prerequisite handling.** Keep proprietary Microsoft runtime files out of distributed payloads. Implement an initial-setup route that obtains prerequisites directly from Microsoft and presents Microsoft’s terms for user acceptance. Do not install system-level prerequisites or redistribute Microsoft files without separate approval.
4. **Verify MySQL provenance and deployment candidate.** Complete the pinned MySQL archive’s GPG verification; build/test deployment only in an isolated project-local test area. Preserve empty-database support and never bundle the development store DB, real products/customers, backups, or credentials. Ask separately before touching existing services, protected directories or databases.
5. **Run clean Windows install, run, upgrade/uninstall and persistence tests** in a suitable clean environment. Record actual checks and leave unavailable manual checks marked not run. Only after all applicable gates pass should the installer be considered for public release.
6. **Reconcile stale licensing/docs and release versioning** after the review evidence is accurate; avoid changing historical test artifacts just to make past reports look current.

### User constraints that remain active

- Work only inside the TindaTrack project; no GitHub access and no Git workflow changes/commands unless the user specifically authorizes them. The user manually handles Git.
- Work one task at a time. Explain intended changes before edits, then stop for user testing/review/approval before moving to the next task.
- Do not modify application functionality while doing release licensing work. Do not import B4 seed data.
- Preserve existing product/customer/database records; no database reset, destructive overwrite, service start, protected-folder change, or system prerequisite installation without separate approval.
- Keep credentials and actual store/customer data out of installers and source/publication artifacts.
- Keep GPL-2.0-only for TindaTrack’s own application code and retain all third-party license terms/notices. Do not present the installer as public-release-ready until applicable source, notices, runtime and clean-install requirements pass.
- Use readable, beginner-friendly Java when future implementation work is approved; explain important classes/methods and give exact run/test instructions.

### Open decisions

- A suitable isolated/clean Windows test host is still needed; current evidence says clean-machine acceptance has not happened.
- Confirm source-archive contents/hosting approach and the final release version before a public distribution build.
- If Microsoft’s direct download/acceptance workflow or required clean Windows test environment cannot be implemented as planned, ask the user before substituting a different distribution approach.

## 5. Gotchas

- **Database settings:** names are `db.url`, `db.username`, `db.password` in `config/database.properties` for development. This local file is ignored. The app-image launcher uses `%LOCALAPPDATA%\TindaTrack\config\database.properties` by default.
- **JVM configuration:** `tindatrack.config.file` overrides the database settings path. `tindatrack.packaged=true` enables packaged-specific login feedback. Do not put secrets on JVM command lines.
- **Build/test environment:** `JAVA_HOME` must point to JDK 21; `.mvn/maven.config` uses the nested project’s `.m2` cache. `TINDATRACK_ISOLATED_TESTS` is manipulated by the packaging script so database fixture tests are disabled during its offline build; do not enable database tests against a real store DB. `TINDATRACK_MYSQL_BIN` is referenced by the documented Day 5 isolated test workflow for locating MySQL binaries.
- **Packaging:** keep the complete `TindaTrack` app-image folder beside its EXE. Build scripts use explicit file allowlists and reject credentials, SQL/CSV store data and private imports. Do not copy the project root into a distribution image.
- **Ignored artifacts:** `target/`, `.m2/`, and `dist/` are ignored. The current app image and installer are previews; generated files in `dist/` may not be present on another checkout and must not be assumed to be release-cleared.
- **Product import:** importing is a separate explicit operation; never run it at application start. It is designed to avoid duplicate products and preserve existing records. Do not use the import against a different live database without first checking the target and backup.
- **Release evidence:** `docs/testing/day7-task5-license-evidence.json` is partly stale and not a source of truth for the just-downloaded protobuf file until updated. Compare evidence to the actual files and hashes before concluding.
- **No AGENTS.md:** none was found under the project root. Follow the user’s written workflow constraints in this handoff and the latest task-specific instructions.
