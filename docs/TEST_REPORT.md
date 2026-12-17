# Test report

Run on 17 December 2026 with `./gradlew :app:testDebugUnitTest` (JDK 21, Robolectric 4.14.1 on Android SDK 34). Result: 60 tests, 60 passed, 0 failed. Android Lint (`:app:lintDebug`) reports no errors and no warnings.

Every test runs on the JVM with Robolectric, which runs a real SQLite engine, so Room queries, foreign keys, transactions and file-based backups are exercised for real. The same command runs in GitHub Actions on every push and pull request.

## Money parsing, precision and CSV safety

`MoneyTest`

| Test | Result |
|---|---|
| percent and progress | pass |
| csv escapes and blocks formulas | pass |
| respects currency precision | pass |
| parses common formats | pass |
| rejects garbage | pass |
| no floating point drift | pass |

## Scheduled transaction recurrence

`RecurrenceTest`

| Test | Result |
|---|---|
| custom intervals | pass |
| month end does not drift | pass |
| due dates catch up and respect limits | pass |

## Budget periods and states

`BudgetPeriodTest`

| Test | Result |
|---|---|
| history stops at start | pass |
| weekly yearly and custom | pass |
| monthly periods are contiguous even from the31st | pass |
| calendar month | pass |
| status states | pass |

## Goal progress and project summary math

`GoalAndProjectMathTest`

| Test | Result |
|---|---|
| goal progress | pass |
| project summary | pass |

## Accounts, transactions, transfers, budgets, goals, projects and schedules against a real Room database

`RepositoryTest`

| Test | Result |
|---|---|
| cross currency transfer | pass |
| search and filters | pass |
| budget spending and alerts | pass |
| transfer moves money atomically | pass |
| transaction validation | pass |
| account validation | pass |
| custom budget validation | pass |
| deleting account removes its transfers on both sides | pass |
| scheduled transactions catch up pause and end | pass |
| deleting category keeps transactions uncategorized | pass |
| budget without categories covers all expenses in its currency | pass |
| project summary from links and dedicated accounts | pass |
| goal contributions withdrawals and completion | pass |
| scheduled transfer | pass |
| create and edit account | pass |
| manual schedules only remind and skip works | pass |
| transfer validation | pass |
| income and expense update balance | pass |

## Backup creation, restore, validation and rollback

`BackupEngineTest`

| Test | Result |
|---|---|
| rejects path traversal entries | pass |
| rejects non backup files | pass |
| failed preparation never touches live data | pass |
| rejects backup from newer schema | pass |
| failed verification rolls back everything | pass |
| rejects tampered database | pass |
| restore replaces data and attachments | pass |
| rejected staging leaves no files behind | pass |
| backup contains consistent database and attachments | pass |

## Schema validation, foreign keys and starter-database import

`MigrationTest`

| Test | Result |
|---|---|
| foreign keys are enforced | pass |
| exported schema matches entities and all migrations validate | pass |
| imports starter database without losing records | pass |

## Paymaster 9.5 backup import

`PaymasterImportTest`

| Test | Result |
|---|---|
| balances match paymaster exactly | pass |
| older schema version56 imports | pass |
| history details survive | pass |
| archive paths cannot escape the work folder | pass |
| reads encrypted pbk without changing it | pass |
| transfers use paymaster rate conventions | pass |
| end to end replaces live data through staged restore | pass |
| every record is accounted for | pass |
| rejects other files | pass |
| budgets goals and schedules | pass |
| accepts bare database file | pass |

## UI journeys through the real app (Hilt, Compose, Room)

`CriticalJourneysTest`

| Test | Result |
|---|---|
| invalid amount shows error and saves nothing | pass |
| transfer between accounts moves money | pass |
| first run add account then expense updates dashboard | pass |

The Paymaster import tests build their source databases from the real Paymaster 9.5 table definitions (schema 94 and 56) filled with synthetic data, and package them as AES-256 `.pbk` files the same way Paymaster does.

In addition, the importer was run once, locally and outside the test suite, against the database bundled inside the Paymaster export (schema 56, 2,821 income and expense rows, 507 transfers, 33 accounts). Every row was accounted for, all 29 live account balances matched Paymaster exactly, and the source file was unchanged. That run is not part of the repository because the bundled database appears to hold someone's real financial records.

## Coverage against the brief

| Required area | Where it is tested |
|---|---|
| Account creation and editing | RepositoryTest: create and edit account, account validation; UI: first run journey |
| Income and expense calculations | RepositoryTest: income and expense update balance; MoneyTest |
| Transfers | RepositoryTest: transfer moves money atomically, cross currency transfer, deleting account removes its transfers; UI: transfer journey |
| Budget calculations | RepositoryTest: budget spending and alerts, budget without categories; BudgetPeriodTest |
| Goal progress | RepositoryTest: goal contributions, withdrawals and completion; GoalAndProjectMathTest |
| Scheduled transactions | RepositoryTest: catch up, pause and end, manual reminders and skip, scheduled transfer; RecurrenceTest |
| Project summaries | RepositoryTest: project summary from links and dedicated accounts; GoalAndProjectMathTest |
| Database migrations | MigrationTest |
| Backup creation | BackupEngineTest |
| Backup restoration | BackupEngineTest: restore replaces data and attachments |
| Failed restoration and rollback | BackupEngineTest: failed verification rolls back, failed preparation never touches live data, tampered and unsafe files rejected |
| Data migration from Paymaster | PaymasterImportTest; MigrationTest for the starter build |
| UI tests for critical journeys | CriticalJourneysTest |

## Bugs the checks caught during development

- Amount parsing called `BigInteger.longValueExact()`, which only exists on Android 12 and newer, so entering any amount would have crashed on Android 8 to 11. Lint flagged it; it now uses `BigDecimal.longValueExact()`.
- Editing a transfer originally deleted and recreated its two ledger rows, which would have silently dropped attachments. Transfers are now updated in place, and a test checks the row ids survive an edit.
- Monthly budgets anchored on the 31st could leave a day uncovered at the end of February. Periods are now computed from the anchor date and a test walks every day of a year to prove they are contiguous.
- The first real-data run of the Paymaster importer showed it skipped zero-limit budgets without saying so and left out categories that had never been used. Both are now handled and covered by tests.

## What is not covered

- No instrumented tests on a physical device or emulator: this build environment has no hardware virtualization. Robolectric covers the same code paths, but real-device behaviour (the system file picker, notification delivery, WorkManager timing in Doze, per-app language switching on Android 12 and older) has not been exercised.
- The minified release build was built but not launched.
- No real Paymaster 9.5 `.pbk` file was available, only the app's code and its older bundled database. The `.pbk` path is tested with files made the same way the app makes them.
- One UI step (choosing the Transfer tab) triggers the button's click action directly instead of a synthetic tap, because Robolectric drops the first injected tap on that Material 3 segmented button. A comment in the test explains it.
