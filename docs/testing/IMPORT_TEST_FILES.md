# Product import test files

## `src/main/resources/tindatrack/samples/sample-products.csv`

The sample that **Inventory → Download sample CSV** saves. 30 made-up products, every
name starting with "Sample" so it never matches a real store product. Prices are made up.

- Low stock (5 or less): Chocolate Drink Sachet (4), Salted Crackers (3), Eggs (5).
- Short expiration dates: Pandesal (2026-12-07), Salted Crackers (2026-12-09), Eggs (2026-12-20).
  After those dates they show as expired, which still demonstrates the red tags.
- Blank expiration (no expiration): salt, sugar, rice, soaps, shampoo, toothpaste.

Expected on an inventory without these products: **30 new, 0 skipped**.
Importing it a second time: **"Nothing to import"** (all 30 already exist).

## `docs/testing/sample-products-with-errors.csv`

Not shipped with the app. Use **Import Products** with this file to see the error window.
Nothing should be imported. Expected problems (header row is row 1):

| Row | Problem |
|---|---|
| 5 | price is missing |
| 6 | price must be a number like 15.00 |
| 7 | stock must be a whole number, 0 or more (-3) |
| 8 | stock is missing |
| 9 | expiration must be a real date (Feb 30 does not exist) |
| 10 | expiration must be a real date (31/12/2027 is day-first; use 12/31/2027) |
| 11 | same product name as row 2 (names ignore capital letters) |
| 12 | expected 4 columns but found 3 |

Rows 2–4 are valid on purpose: a capitalized header, a `₱` price, a `1,200.00` price, a
blank expiration and an Excel-style `12/31/2027` date are all accepted. Row 13 (`,,,`)
is a blank row and is ignored. Delete rows 5–12 and the file imports 3 products.
