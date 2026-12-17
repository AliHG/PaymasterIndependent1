# Reference analysis: Paymaster 9.5

Source: the JADX export of Paymaster 9.5 (`su.azure.paymaster`, versionName 9.5), about 48,000 decompiled files. It was used to understand the original app's data model and backup format so its users can bring their records across. No code from it is reused in this project. Its licensing, purchase and subscription code (`subscription/`, the `purchase` table, billing clients) was not studied.

The export also bundles a prefilled database (`assets/paymaster.db`, schema version 56) that appears to contain real personal finance records, including thousands of transactions and parsed bank SMS messages. Only its structure was used. A single local run of the importer against it was used as a smoke test; none of its contents were copied into this repository, its tests or its documentation.

## Architecture of the original

- Kotlin/Java, Koin for DI, Room database `paymaster.db` (class `PaymasterDb`, `version = 94`, 62 entities), data binding UI.
- Separate `SystemDb` for internal state.
- Online features: Google Drive and Yandex Disk backup, family sharing ("members"), exchange-rate tracking, SMS and push-notification parsing for automatic transactions, voice input, widgets.

## Database (schema 94)

The generated Room implementation did not decompile, so the v94 schema was rebuilt by taking the v56 schema from the bundled database and replaying every migration from 56 to 94 found in `fa/I.java` (38 steps, all plain SQL apart from one loop that adds tag columns). The result is saved as `app/src/test/resources/paymaster/schema_v94.sql`, structure only, and the import tests build their fixtures from it. The v56 schema is saved next to it for testing older backups.

Tables relevant to migration:

| Table | Meaning |
|---|---|
| `Account` | id TEXT, title, `balance` TEXT, currencyCode, overdraft, color, orderIndex, `member_id`, `account_type` (ENTITY, or SEPARATOR_* for list headings), initial_balance, current_balance, comment |
| `TransactionTable` | One row per income, expense or transfer, plus `DIVIDER` rows used only as list separators. 107 columns because the account, transfer account, category, up to five tags and currency data are embedded as snapshots. |
| `Category` | id, title, type EXPENSE/INCOME, parentId (two levels at most), color, memberId |
| `Tag` | Free labels, up to five per transaction |
| `Budget` | budgetType CATEGORY_BUDGET, TAG_BUDGET, ONE_TIME_BUDGET or **GOAL**; period DAY/WEEK/BIWEEK/MONTH/QUARTER/YEAR/ONE_SHOT/...; startTime/endTime; `budget_list_type` separates real rows from headings |
| `NestedCategory` | Category lists owned by a budget or a project (`ownerId`) |
| `GoalOperation` | Goal history: REPLENISHMENT, EXPENSE, EXECUTION, ADJUSMENT, ADJUSMENT_CURRENCY |
| `project_data` | Projects. A project is defined by its categories through `NestedCategory`. |
| `PeriodicTransaction` | Recurring rules with an embedded template transaction |
| `Fund`, `FundOperation` | Savings envelopes |
| `CurrencyPair` | Latest rates, quote currency per USD |
| `unbalance_account` | Accounts excluded from the total balance |
| `Member`, `sync_*`, `project_member`, `fund_member` | Family sharing |

## Business rules confirmed

From code:

- `Account.balance` is the live balance. `Account.withTransaction` adds every new transaction to it (`Ia/d.java`, `Ia/e.java`).
- Accounts with a `member_id` belong to another family member and their balance is not maintained locally.
- Goals are `Budget` rows with `budgetType = 'GOAL'` (`SELECT * FROM Budget WHERE budgetType = 'GOAL'`), and their history is in `GoalOperation`.
- A project collects transactions by category: `Project` relates `NestedCategory.ownerId` to the project id.
- Recurring rules, from the label builder in `sc/C9979j.java` and `res/values/arrays.xml`: WEEK `days` indexes Monday..Sunday; BIWEEK uses 0..13 across two weeks counted from `biweekStart`; MONTH runs on day `days + 1`; QUARTER on month `month` of each quarter, day `days + 1`; YEAR on month `month + 1`, day `days + 1`.

From the bundled database, checked numerically:

- Amounts are decimal TEXT with up to 20 fraction digits. Expenses are negative, income positive, transfers positive.
- Dates are epoch milliseconds, with an IANA `timezone` on each row.
- For a transfer between currencies, the receiving account gets `amount * price`, or `amount / price` when `reversed = 1`. With that rule the implied rates come out as expected (USD to RUB about 64, USD to THB about 28.5, RUB to EUR about 1/72). Reading the display string in `Transaction.java` suggests the opposite; the data settles it.
- 8 of 49 cross-currency transfers have no stored rate.
- More than half of income/expense rows reference categories no longer in `Category`, and some rows reference deleted accounts. The snapshots embedded in each row still carry the title, type, parent and colour.

## Backup format

`od/c.java` writes backups:

1. `VACUUM INTO` a copy of `paymaster.db`.
2. Zip it with `shared_prefs/prefs.xml` using zip4j: AES encryption, 256-bit key, password `"retsamyap"` ("paymaster" reversed).
3. Save it as `Paymaster_<timestamp>.pbk` through the Storage Access Framework, Google Drive or Yandex Disk.

Restore accepts any ZIP containing `paymaster.db` or `prefs.xml`, sets the same password when the ZIP is encrypted, and extracts it.

### Why the importer reads the encrypted file

An earlier version of this document said an import would not be built if the backup turned out to be encrypted with a key tied to the original app. Having seen the format, that line was drawn in the wrong place. The password is one constant compiled into every copy of Paymaster and is the same for every user. It is not tied to an account, a device, a purchase or a licence, and it does not stand between anyone and the vendor's content: the only thing it covers is the user's own financial records, which the original app hands back to anyone who restores the file. Reading it is format compatibility, so the user can take their own data elsewhere. Nothing here touches Paymaster's subscription or purchase checks.

That is a technical reading, not legal advice. Rules on reverse engineering for interoperability differ between countries. If this app is going to be distributed commercially, it is worth a short check with a lawyer before shipping the import feature.

## Migration as implemented

Package `com.alifinance.paymaster.migration.paymaster`:

- `PaymasterBackupReader` accepts a `.pbk` (encrypted or plain ZIP) or a bare `paymaster.db`. It copies the input into private storage, reads only the entry named `paymaster.db` into a fixed file (so archive paths cannot escape the work folder), and never writes to the source.
- `PaymasterImporter` opens the extracted database read-only and maps it into an empty database. It reads only columns that exist, so schemas 56 to 94 work.
- `PaymasterImportManager` builds the converted database in a separate file, copies this app's own settings into it, and passes it to `BackupEngine.stageDatabase`. From there it follows the normal restore path: integrity checks, a confirmation dialog with the import report, atomic swap and automatic rollback.

| Paymaster | Paymaster Independent |
|---|---|
| Account (ENTITY, own) | Account. Opening balance = Paymaster's live balance minus all imported movements, so every balance matches. Overdraft > 0 becomes a credit account with that limit. `unbalance_account` becomes "exclude from total". |
| Account of another member | Not imported, reported. |
| Deleted account still used by history | Archived account rebuilt from the row snapshot, excluded from totals. |
| Category / child category | Category / subcategory, merged by name per type. Deleted ones rebuilt from snapshots and archived. Unused categories of other members are counted and reported, not imported. |
| EXPENSES / INCOMES | Expense or income. The sign decides the direction so balances stay right; a mismatch with the declared type is reported. |
| TRANSFER | Transfer with both amounts, using the rate rule above. A missing rate is estimated from `CurrencyPair` and reported. |
| DIVIDER | Ignored (UI only). |
| Comment | First line becomes the note; the full comment goes into the description. |
| Tags | Added to the description as `#tag`, so search finds them. |
| project_data + its categories | Project. Transactions whose category or parent category belongs to the project are linked; when several projects match, the first is used and the overlap reported. |
| CATEGORY_BUDGET (WEEK, MONTH, YEAR) | Budget with the same period, anchored on the earliest imported entry. A subcategory in a budget widens to its parent, since budgets here track top-level categories. |
| ONE_TIME_BUDGET | Custom-dates budget. |
| TAG_BUDGET, DAY/BIWEEK/QUARTER budgets, zero limits | Not imported, reported. |
| GOAL + GoalOperation | Goal with target and target date. REPLENISHMENT and EXECUTION add, EXPENSE subtracts, adjustments keep their sign. Operations in another currency are converted with their stored rate and reported. |
| PeriodicTransaction (DAY, WEEK, BIWEEK, MONTH, QUARTER, YEAR) | Scheduled transaction anchored on the exact rule day, starting at the first occurrence after the import, so nothing Paymaster already posted is posted twice. |
| Fund | Not imported (no equivalent), reported. |
| Members, SMS/voice/Google Pay parsing data, widgets, filters, chart state, rate tracking, purchases | Not imported. These are app features or cached data, not financial records. |

## Verification

- 11 automated tests (`PaymasterImportTest`) on synthetic databases built from the real v94 and v56 schemas, including an AES `.pbk` made the way Paymaster makes it. They cover balances, transfer rates in both directions and an estimated one, deleted accounts and categories, tags, projects, budgets, goals, every recurrence type, the zip-slip guard, wrong passwords and an end-to-end swap into a live database.
- One local run against the bundled v56 database (2,821 income/expense rows, 507 transfers, 33 accounts): every row accounted for, 29 of 29 live account balances matching Paymaster to the kopeck, source file unchanged, about 2 seconds.

## Still unverified

- The sign convention for `GoalOperation.amount`. The bundled database predates goals and the summing code did not decompile cleanly. Imported goal totals should be compared with the original app once.
- The exact behaviour for categories with `external = 1` that belong to the user rather than another member.
- Backups larger than 512 MB, the importer's cap, have not been seen.
- Paymaster versions newer than 9.5 may add columns. Unknown columns are ignored, but new meanings for existing values would not be picked up.
