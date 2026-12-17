# Backup, restore and migration

## Backup file format

A backup is a ZIP file with the extension `.pmbackup`:

```
manifest.json        format id, format version, schema version, app version, created time,
                     SHA-256 of the database, row counts, list of attachments with size and SHA-256
database.sqlite      a self-contained SQLite file (WAL folded in, journal mode DELETE)
attachments/<name>   copies of attachment files
```

`formatVersion` (currently 1) describes the container. `schemaVersion` is the Room database version inside it. A newer app can read older backups; an older app refuses newer ones with a clear message instead of guessing.

The user picks where the file goes through the Storage Access Framework, so it can land in Google Drive, a USB stick or any document provider. The app itself never uploads anything and has no internet permission.

## Creating a backup

1. Copy the database file and its WAL while holding the database write lock, so nothing changes mid-copy.
2. Fold the WAL into the copy and switch it to rollback-journal mode, giving one self-contained file.
3. Run `PRAGMA integrity_check`, `PRAGMA foreign_key_check` and a check that every required table exists. A damaged database is never written out as a backup.
4. Hash the database and every attachment, write the manifest, then stream everything into the ZIP.

## Restoring

Restore runs in two phases and the user confirms in between.

Staging and validation touch nothing the user owns:

1. Copy the chosen file into private storage, capped at 512 MB.
2. Reject it if it is not a ZIP, has no valid manifest, has an unknown format version, or comes from a newer schema.
3. Reject any entry other than `manifest.json`, `database.sqlite` and `attachments/<safe name>`. This blocks path traversal (`../`) and stray files.
4. Extract, then check the database SHA-256 and every attachment's size and hash against the manifest.
5. Run integrity, foreign-key and required-table checks on the extracted database and compare its `user_version` with the manifest.

The confirmation dialog shows when the backup was made and how many accounts, transactions, budgets, goals, projects and attachments it holds. Nothing is replaced unless the user taps "Replace my data".

The swap:

1. Copy the staged database next to the live one and open it with Room, so any schema migrations for older backups run on the copy. If that fails, the live data has not been touched.
2. Validate the copy again.
3. Close the live database. Move the current database files and attachments folder into a rollback folder.
4. Rename the new database into place. The rename stays within one directory, so it is atomic. Move the new attachments in.
5. Validate the live file. If anything in steps 3 to 5 throws, the rollback folder is moved back and the user sees "Your previous data was put back unchanged".
6. On success the previous data is kept in `no_backup/backup-work/previous` until the next restore, and the app restarts to reopen the database.

Android's own cloud backup and device transfer are switched off (`allowBackup=false`, data extraction rules exclude everything), so financial data only leaves the device in a file the user chose to create.

## Tests covering this

`BackupEngineTest` runs against real SQLite files under Robolectric:

- backup contains a consistent database and the attachments, with correct counts
- restore replaces data and attachments, keeps the safety copy, and the result opens with Room
- a failure after the swap rolls back database and attachments exactly
- a failure while preparing the copy never closes or touches the live database
- non-ZIP files and ZIPs without a manifest are rejected
- a database with one byte changed is rejected (checksum)
- a `../../evil.so` entry is rejected
- a backup from a newer schema is rejected
- rejected files leave nothing behind in the staging folder

## Migration from the starter build

The starter build used the same application id and stored data in `finance.db` with REAL amounts. On first launch, if that file exists, `LegacyStarterImporter`:

1. Opens it read-only. The file is never modified, only renamed to `finance.db.imported` after a successful import.
2. Converts every amount with `BigDecimal(double.toString())` rounded half-up to the default currency's minor units, so 1250.55 becomes exactly 125055.
3. Maps accounts to cash accounts with their balance as the opening balance, transactions to income or expense on the same account (rows with no valid account go into a new "Imported" account), budgets to monthly budgets with a matching expense category, goals to goals plus one contribution for the saved amount, and projects to projects.
4. Converts `created_at` epoch seconds to a local date.
5. Writes everything in one database transaction and compares source and imported counts per table.

The report (OK or PARTIAL, counts per table, and notes on anything skipped, such as a budget with a zero limit) is stored and shown on the Backup screen. `MigrationTest.importsStarterDatabaseWithoutLosingRecords` checks counts, exact amounts, dates and that the source file is byte-for-byte unchanged.

## Migration from Paymaster 9.5

Backup screen, "Import from Paymaster 9.5". Pick a `Paymaster_<date>.pbk` file (from the phone, Google Drive or anywhere the document picker reaches) or a bare `paymaster.db`.

1. The file is copied into private storage. The original is only read.
2. `PaymasterBackupReader` opens the AES-256 ZIP with Paymaster's fixed format password and extracts `paymaster.db` to a fixed path. Unknown files, damaged archives and wrong passwords are rejected with a clear message.
3. `PaymasterImporter` converts it into a brand-new database file (never the live one), counting every record found, imported and skipped, with a reason for each skip. Account opening balances are worked back from Paymaster's live balances, so every balance matches exactly; the report states how many matched.
4. This app's own settings (theme, language, currency, notifications) are copied into the converted database.
5. The converted database goes through `BackupEngine.stageDatabase`: integrity, foreign-key and table checks, exactly as for a `.pmbackup`.
6. A dialog shows the report. Nothing changes unless the user taps "Replace my data". Then the same atomic swap and rollback as a normal restore runs, and the app restarts.

The report is also saved and shown on the Backup screen afterwards. REFERENCE_ANALYSIS.md has the full mapping table and the reasons behind each rule.

Tests: `PaymasterImportTest` (11 tests). See TEST_REPORT.md.
