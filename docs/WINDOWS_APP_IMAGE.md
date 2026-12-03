# Day 7 Task 3 — Windows application image

This task produces **TindaTrack.exe with a bundled Java 21 runtime**. It is an
application folder, not `TindaTrack-Setup.exe`. MySQL Server is neither bundled
nor installed. Automatic database deployment and a clean Windows installation
test remain later tasks. Do not describe this stage as a complete standalone
MySQL installation.

## Verified output

The verified build for this task is:

```text
dist/app-image-day7-task3-v6/TindaTrack/
  TindaTrack.exe
  build-manifest.json
  app/
    tindatrack.jar
    mysql-connector-j-9.7.0.jar
    protobuf-java-4.31.1.jar
    TindaTrack.cfg
    APP_IMAGE_README.txt
    config/database.properties.example
  runtime/
    bin/java.exe
    bin/server/jvm.dll
    bin/javafx/*.dll
    lib/modules
    legal/...
```

Keep the entire `TindaTrack` folder together. Copying just the EXE will not work.
Earlier failed/superseded build folders were retained as ignored development
output; use the verified **v6** folder above. They are not release candidates.

The image targets Windows x64. It was tested on the current development computer;
a supported clean Windows VM without development tools has not been tested yet.
Maven version remains `1.0-SNAPSHOT`; the numeric jpackage version is `1.0.0`.
This is a development preview, not a completed final release.

## Rebuild

The build computer needs Windows x64, JDK 21, Maven and the existing cached Maven
dependencies. WiX is not needed for this app-image task. No new tool was installed.

From the folder containing `pom.xml`:

```powershell
.\packaging\build-app-image.ps1 -JdkHome 'C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot'
```

Replace the JDK path with the installed JDK 21 on another build computer. The
script checks the JDK version/architecture and supplies its tools explicitly,
even if a different Java version is on PATH. The path is not stored in launcher
settings or required on a user's computer.

Each run creates `dist/app-image-<timestamp>/TindaTrack/TindaTrack.exe`, with build
work under `target/app-image-<timestamp>/`. You can supply a unique label:

```powershell
.\packaging\build-app-image.ps1 -JdkHome $env:JAVA_HOME -BuildName my-next-build
```

An existing build name is rejected. The script does not recursively delete or
overwrite previous output. Keep generated output out of Git. Offline Maven mode
is intentional; missing dependencies must first be resolved through the normal
approved development setup. The script performs these steps:

1. Run `mvn -B -o verify`, with database fixture tests disabled.
2. Read versions from the existing POM. Audit the application JAR and stage an
   explicit allowlist: that JAR, Connector/J, its required protobuf dependency,
   a safe blank-credential example, and image instructions. It never copies the
   project root, real config, schema/seed files, private imports or test classes.
3. Link the four Windows JavaFX modules from their cached platform JARs into a
   Java 21 runtime with Java SE, crypto, locales and JavaFX's optional Unsafe support.
4. Place the native libraries extracted from those same JavaFX artifacts in
   `runtime/bin/javafx`, the Windows directory used by JavaFX 21's linked-runtime
   loader. This avoids depending on a developer's `.openjfx` cache.
5. Run `jpackage --type app-image` with that runtime, the real application JAR,
   the desktop entry point and image-relative paths.
6. Verify the launcher, required runtime modules and native files, reject private
   payload files and build-computer paths in launcher settings, and write a
   relative-path/SHA-256 file manifest.

If Connector/J's required dependencies change, the script stops for a reviewed
allowlist update rather than silently omitting a new dependency. Its optional
cloud-authentication integration is not part of this local MySQL application.

## Important code

`DesktopLauncher` is the packaged entry point. It selects external user settings,
marks the process as packaged, then calls the existing application's main method.
It does not create a database, copy credentials or import any products.

`DatabaseConnection.configurationPath()` accepts the optional JVM property
`tindatrack.config.file`. Without it, ordinary Maven runs still use the original
project-relative `config/database.properties`. The desktop launcher supplies a
per-user default:

```text
%LOCALAPPDATA%\TindaTrack\config\database.properties
```

The fallback is the current user's `AppData/Local` directory if LOCALAPPDATA is
unavailable. No settings directory/file is created automatically in this task.
This keeps future writable settings outside Program Files and removes a dependency
on File Explorer's current working directory. Credentials stay in the local file,
not in command-line arguments or the EXE. No application data is written to the
installation directory by this configuration change.

`LoginController` keeps existing development-mode feedback and shows a clear
MySQL setup/connection message when the packaged startup account check fails.
No password or raw driver error is displayed. `DesktopConfigurationTest` checks
development compatibility, user-specific defaults, explicit-path preservation
and fallback selection without reading credentials or opening a database.

`jlink` creates the runtime containing the Java/JavaFX modules the app needs.
`jpackage` combines it with the application and dependencies and generates the
native Windows launcher. The end user needs the resulting folder, not the build
JDK, Maven, JavaFX SDK or editor. See the
[JDK 21 packaging reference](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jpackage.html)
and [OpenJFX runtime-image guide](https://openjfx.io/openjfx-docs/modular).

## Test the EXE manually

1. Open `dist/app-image-day7-task3-v6/TindaTrack` in Windows File Explorer.
2. Double-click **TindaTrack.exe**. Confirm the styled sign-in screen appears.
3. With no external MySQL settings, expect:
   **Cannot connect to MySQL. Check the database setup and try again.**
   This is an expected database-setup limitation, not a JavaFX startup failure.
4. Close the window and launch it again directly. No Maven or editor should be
   needed to start it. Keep the bundled `runtime` and `app` folders beside the EXE.

The safe example is `app/config/database.properties.example`, with blank username
and password. Do not copy the development configuration into a shared image.
Successful store operations still require a correctly configured MySQL server
and the existing empty schema. Do not point tests at or reset a working store
database. Automatic setup is reserved for Day 7 Task 5.

Normal development commands remain:

```powershell
mvn verify
mvn javafx:run
```

## Executed checks

See `docs/testing/day7-task3-results.json` for recorded results.

- Maven verification: **112 passed, zero failures; 24 opt-in database tests skipped**.
- Corrected EXE opened through File Explorer, without invoking Maven.
- Actual styled FXML sign-in screen and clear missing-MySQL-setup feedback observed.
- The visible process loaded `jvm.dll`, `glass.dll`, `prism_d3d.dll` and
  `javafx_font.dll` from the corrected image's own runtime.
- Offline runtime probe verified bundled Java 21, JavaFX modules, registered JDBC
  driver, protobuf and all eleven FXML resources. It opened no database connection.
- Existing **8 authentication/controller checks** and **20 layout checks** passed
  against the packaged JAR and bundled runtime. They used fake/in-memory data,
  with an empty test home; no JavaFX user-home native cache was created.
- Payload review found no actual database config, SQL/CSV records, private import,
  test classes, Maven cache or Git metadata. The real database was not modified.

Offscreen layout images and temporary smoke-test classes remain in ignored
`target/day7-task3-smoke/`; they are not distribution files. No existing Day 6 or
Day 7 test reports were overwritten.

## Remaining work

This stage does not verify a clean Windows machine, a working packaged MySQL
deployment, record persistence through installation, an EXE installer, shortcuts,
updates or uninstall. It does not include a live edit-save test on imported
products. Redistribution licenses/notices and any MySQL redistribution plan must
be reviewed in the deployment task before publishing a distribution.

The generated runtime retains its JDK legal notices, and dependency JARs retain
their embedded notices. This development image is not a claim that the later
redistribution review is finished. No MySQL server or private store inventory
was bundled, and new users still require their own initially empty database.

Stop here for the owner's test and approval before Day 7 Task 4 (EXE installer).
