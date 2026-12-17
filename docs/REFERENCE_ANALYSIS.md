# Reference analysis

## Status of the JADX export

The brief names two inputs: the starter project and `export.zip` (a JADX export of Paymaster 9.5). Only the starter project was supplied. `export.zip` was never provided, so nothing in this repository was derived from the original app's code, schema, resources or backup format.

Everything below therefore comes from two sources: the starter project, and the functional requirements in the brief. Where the brief describes behaviour of the original app, this app implements that behaviour from scratch with its own data model.

The export would only ever be used as a reference for features and data compatibility. Its licensing, purchase verification and subscription code are out of scope and would not be studied or reproduced.

## What the starter project contained

One Java activity (`MainActivity.java`) with an embedded `SQLiteOpenHelper` creating `finance.db`, schema version 1:

| Table | Columns |
|---|---|
| accounts | id, name, balance REAL |
| transactions | id, type TEXT ('income'/'expense'), amount REAL, note, account_id (no FK), created_at (epoch seconds) |
| budgets | id, category TEXT, amount REAL |
| goals | id, name, target REAL, saved REAL |
| projects | id, name, description |

Problems found and addressed in the rewrite:

- Money stored as REAL, so sums drift (0.1 + 0.2). Replaced with integer minor units.
- `accounts.balance` was a stored number that transactions never updated. Balances are now derived from the ledger.
- No foreign keys, no indexes, no categories table (budgets matched categories by free text).
- `onUpgrade` was empty, so any version bump would have left users on a broken schema.
- Backup copied the live database file while it could be mid-write, and there was no restore.
- UI built from raw views in one activity, no localization, no RTL handling beyond the manifest flag.

## Entities and relationships in the new model

Full column-level detail is in DATABASE_SCHEMA.md. In short:

- An account has many transactions. Deleting an account deletes its transactions and any transfer touching it (both sides).
- A transfer has exactly two ledger rows. Deleting either removes the whole transfer.
- Categories have subcategories. Deleting a category leaves its transactions uncategorized rather than deleting them.
- A budget tracks a set of expense categories (or all of them), optionally limited to one project.
- A goal has many contributions; positive adds, negative withdraws.
- A project collects transactions linked to it directly, plus every transaction on an account dedicated to it.
- A scheduled transaction posts ordinary transactions or transfers and records which schedule produced them.

## Business rules implemented

- Amounts must be positive; the type decides the sign.
- An income transaction can only use an income category, and the same for expenses.
- Transfers need two different accounts. Different currencies need both amounts entered, since the app does no exchange-rate lookups (it is offline).
- Budgets count expenses in the budget's currency only. Warning at a configurable percentage, overspend above 100%. At most one warning and one overspend alert per budget period.
- Recurrence is computed from the start date, so a monthly rule on the 31st posts on Feb 28 and returns to the 31st in March. Missed occurrences are caught up when the app or worker next runs. Manual schedules remind instead of posting.
- A goal completes automatically at its target and reopens if a withdrawal drops it below. It can also be completed by hand.
- Withdrawals cannot take a goal below zero.

## Data migration opportunities

From the starter build: implemented. `finance.db` is imported once on first launch, with record counts compared and a report shown on the Backup screen. See BACKUP_AND_MIGRATION.md.

From Paymaster 9.5 backups: not implemented. Doing it safely needs the original backup format and database schema, which would come from the JADX export. With the export available the work would be:

1. Identify the backup container (plain SQLite, ZIP, encrypted or not) and the database schema version.
2. Map accounts, categories, transactions, transfers, budgets, goals, projects and schedules onto this schema, converting amounts to minor units with BigDecimal.
3. Build it as a separate import path that reads a copy of the file, never the original, writes into a fresh staging database, compares record counts per table, and reuses the existing restore swap and rollback.

If the original format turns out to be encrypted with a key tied to the original app or account, importing it would mean working around its protection, and that path will not be pursued. Users can still move data across with the CSV route, with a CSV importer added.

## Unknown or unverified

Because the export was not available, none of the following could be checked against the original:

- Exact category set, colours and icons.
- How the original handles multi-currency totals and exchange rates.
- Whether its budgets roll over unspent amounts.
- Whether projects in the original own accounts, transactions, or both. This app supports both.
- The original backup file format and whether it is encrypted.
- Chart types and filters beyond those listed in the brief.
