# TindaTrack

A stand-alone desktop **Sari-Sari Store Management System** for inventory and
customer credit (*utang*), built for CMSC 128.

- **Language / UI:** Java 21, JavaFX 21 with FXML and CSS
- **Database:** H2 2.4 (SQL), built into the app, using the RTM D.3 schema
- **Build:** Maven; Windows installer made with `jpackage` and WiX 3

## Features

| Module | What it does |
|---|---|
| Authentication | One owner account (Create Account on first launch), login and logout. Passwords are stored as hashes. |
| Guest Mode | View-only access to products and customer balances for a substitute caretaker. |
| Dashboard | Time-of-day greeting, four summary cards, and lists for expiring soon, low stock (5 or less), biggest utang balances, and recent utang and payments. |
| Inventory | Add, edit, delete and search products. Colored tags show low stock and expiration. Import Products from a CSV file and Download sample CSV. |
| Expiring Soon | Products that are expired or expire within 7, 14 or 30 days. |
| Credit (Utang) | Record utang and payments, see each customer's balance and history. |

## Installing (for users)

Run **`TindaTrack-Setup.exe`**. Nothing else needs to be installed: Java, JavaFX
and the database are included, and no administrator password is needed.

1. Open TindaTrack from the desktop shortcut or the Start Menu.
2. Click **Create Account** to make the owner account, then log in.
3. Optional: in **Inventory**, click **Download sample CSV**, then **Import Products**
   to load 30 made-up test products.

The database is created automatically in `%LOCALAPPDATA%\TindaTrack\data`.
Uninstalling keeps this folder; delete it to start fresh.

## Running from the source code (for developers)

Requirements: **JDK 21** and **Maven**. The first build downloads the libraries
from the internet into the project's `.m2` folder.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.10.7-hotspot'   # your JDK 21
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

mvn verify          # compile and run all automated tests
mvn javafx:run      # start the app
```

When run from code, the database is kept in the project's `data/` folder
(ignored by Git), separate from the installed app's database.

## Building the Windows installer

```powershell
powershell -ExecutionPolicy Bypass -File packaging\build-installer.ps1 -BuildName v1
```

This runs the tests, builds the app folder (`dist\app-image-installer-v1\TindaTrack\TindaTrack.exe`)
and then the installer (`dist\installer-v1\TindaTrack-Setup.exe`) with a Start Menu
entry and a desktop shortcut (add `-NoDesktopShortcut` to leave it out). It needs
the WiX 3 tools in `target\tools\wix-3.14.1` (or on the PATH). Each build needs a new
`-BuildName`; older builds are never overwritten.

## Project structure (RTM Part D packages)

```
src/main/java/tindatrack/
  TindaTrackApplication.java   main window and screen switching
  authentication/   Login, owner registration, UserDao
  inventory/        Inventory, product form, Expiring Soon, CSV import (ProductImportFile, ProductImportService)
  credit/           Customers, Record Utang, Record Payment, CreditDao
  guest/            Guest Mode (view only)
  core/             Database connection and setup, dashboard, sidebar, shared helpers
src/main/resources/tindatrack/
  fxml/  css/       screen layouts and styles
  database/schema.sql          the five tables, created automatically
  samples/sample-products.csv  made-up products for "Download sample CSV"
src/test/java/      automated tests (database tests use a temporary H2 database)
database/schema.sql copy of the schema for the RTM (D.3)
packaging/          Windows build scripts and license notices
scripts/            scripts that produced the earlier test reports in docs/testing
docs/               test evidence (docs/testing) and Activity 6
```

## Database

TindaTrack originally used MySQL. It now uses **H2**, an SQL database that runs
inside the app, so users do not install or configure a database server. The five
tables (`users`, `products`, `customers`, `credit_transactions`, `payments`) and
their columns are unchanged from the RTM D.3 schema. H2 runs in MySQL compatibility
mode, and names are compared without regard to capital letters, as in MySQL.

### Product CSV format

```
name,price,stock_qty,expiration_date
Sample Rice 1kg,56.00,40,
Sample Eggs (per piece),9.00,5,12/20/2026
```

Price may include `₱` or thousands commas. Expiration may be `YYYY-MM-DD`,
`MM/DD/YYYY`, or blank for no expiration. Every row is checked before anything is
saved, and products that already exist (same name) are skipped. See
`docs/testing/IMPORT_TEST_FILES.md` for the sample and error test files.

## Licenses

TindaTrack's own code: GNU General Public License version 2 (`LICENSE`).
The installed app includes the license notices of H2, JavaFX and the Java runtime in
`app\licenses` and `runtime\legal`.
