# Test report

Run on 18 December 2026 with `./gradlew :app:testDebugUnitTest -Pscreenshots=true` (JDK 21, Robolectric 4.14.1 on Android SDK 34), a forced rerun with `--no-build-cache --rerun-tasks` to rule out stale results. Result: 92 tests, 92 passed, 0 failed, 0 skipped. Without `-Pscreenshots=true` the three screenshot runs are skipped, which is how CI runs them. Android Lint (`:app:lintDebug`) reports no issues.

Every test runs on the JVM with Robolectric, which runs a real SQLite engine, so Room queries, foreign keys, transactions and file-based backups are exercised for real. The UI tests start the real `MainActivity` with Hilt and an in-memory database and drive it through Compose semantics.

The screenshot runs render 35 screens each in light English, dark English and light Arabic with synthetic test data, and write PNGs to `app/build/screenshots/`. They check that every screen renders without crashing; the images are compared by eye (see `docs/UI_REDESIGN.md`).

## Money parsing, precision and CSV safety

`MoneyTest`

| Test | Result |
|---|---|
| percent And Progress | pass |
| csv Escapes And Blocks Formulas | pass |
| respects Currency Precision | pass |
| parses Common Formats | pass |
| rejects Garbage | pass |
| no Floating Point Drift | pass |

## Calculator keypad arithmetic

`AmountCalculatorTest`

| Test | Result |
|---|---|
| precedence And Exact Decimals | pass |
| division Keeps Twelve Digits | pass |
| keypad Editing | pass |
| invalid Input Gives Null | pass |

## Scheduled transaction recurrence

`RecurrenceTest`

| Test | Result |
|---|---|
| custom Intervals | pass |
| month End Does Not Drift | pass |
| due Dates Catch Up And Respect Limits | pass |

## Budget periods and states

`BudgetPeriodTest`

| Test | Result |
|---|---|
| history Stops At Start | pass |
| weekly Yearly And Custom | pass |
| monthly Periods Are Contiguous Even From The31st | pass |
| calendar Month | pass |
| status States | pass |

## Goal progress and project summary math

`GoalAndProjectMathTest`

| Test | Result |
|---|---|
| goal Progress | pass |
| project Summary | pass |

## Icon catalog

`IconCatalogTest`

| Test | Result |
|---|---|
| every Key Has A Drawable That Loads | pass |
| pickers Only Offer Known Keys | pass |
| backgrounds Load And Old Names Still Resolve | pass |
| seeded Categories Use Known Icons | pass |

## Accounts, transactions, sorting, transfers, budgets, goals, projects and schedules against a real Room database

`RepositoryTest`

| Test | Result |
|---|---|
| cross Currency Transfer | pass |
| search And Filters | pass |
| budget Spending And Alerts | pass |
| transfer Moves Money Atomically | pass |
| transaction Validation | pass |
| account Validation | pass |
| sort Orders | pass |
| observe Row Follows Edits And Deletion | pass |
| custom Budget Validation | pass |
| deleting Account Removes Its Transfers On Both Sides | pass |
| scheduled Transactions Catch Up Pause And End | pass |
| deleting Category Keeps Transactions Uncategorized | pass |
| budget Without Categories Covers All Expenses In Its Currency | pass |
| project Summary From Links And Dedicated Accounts | pass |
| goal Contributions Withdrawals And Completion | pass |
| scheduled Transfer | pass |
| create And Edit Account | pass |
| manual Schedules Only Remind And Skip Works | pass |
| transfer Validation | pass |
| income And Expense Update Balance | pass |

## Account groups: ordering, visibility, totals and persistence

`AccountGroupTest`

| Test | Result |
|---|---|
| closed Group Hides Its Members Only | pass |
| set Group Closed Persists | pass |
| move Group Swaps Position With Its Neighbour | pass |
| group Totals Sum Each Currency Separately And Skip Excluded Accounts | pass |
| restore Group Recreates It With A New Id | pass |
| deleting A Group Leaves Its Member Accounts Untouched | pass |
| accounts Above The First Group Belong To No Group | pass |
| group Members Are Accounts After It Up To The Next Group | pass |
| orders Groups Before Accounts On A Tie And By Position | pass |
| add Save And Delete Group Round Trip | pass |
| move Group Is A No Op At The Edge | pass |

## Backup creation, restore, validation and rollback

`BackupEngineTest`

| Test | Result |
|---|---|
| rejects Path Traversal Entries | pass |
| rejects Non Backup Files | pass |
| failed Preparation Never Touches Live Data | pass |
| rejects Backup From Newer Schema | pass |
| failed Verification Rolls Back Everything | pass |
| rejects Tampered Database | pass |
| restore Replaces Data And Attachments | pass |
| rejected Staging Leaves No Files Behind | pass |
| backup Contains Consistent Database And Attachments | pass |

## Schema validation, foreign keys and starter-database import

`MigrationTest`

| Test | Result |
|---|---|
| foreign Keys Are Enforced | pass |
| migration2 To3 Creates Account Groups Table And Keeps Existing Data | pass |
| migration1 To2 Adds Icon Columns And Keeps Rows | pass |
| restoring Schema1 Backup Upgrades It | pass |
| exported Schema Matches Entities And All Migrations Validate | pass |
| imports Starter Database Without Losing Records | pass |

## Paymaster 9.5 backup import

`PaymasterImportTest`

| Test | Result |
|---|---|
| balances Match Paymaster Exactly | pass |
| older Schema Version56 Imports | pass |
| history Details Survive | pass |
| archive Paths Cannot Escape The Work Folder | pass |
| reads Encrypted Pbk Without Changing It | pass |
| transfers Use Paymaster Rate Conventions | pass |
| end To End Replaces Live Data Through Staged Restore | pass |
| every Record Is Accounted For | pass |
| rejects Other Files | pass |
| icon Choices Survive Import | pass |
| budgets Goals And Schedules | pass |
| accepts Bare Database File | pass |

## UI journeys through the real app (Hilt, Compose, Room)

`CriticalJourneysTest`

| Test | Result |
|---|---|
| invalid Amount Shows Error And Saves Nothing | pass |
| transfer Between Accounts Moves Money | pass |
| calculator Result Is Saved | pass |
| detail Screen Deletes Transaction | pass |
| first Run Add Account Then Expense Updates Dashboard | pass |

## First launch onboarding

`OnboardingTest`

| Test | Result |
|---|---|
| first Launch Shows Onboarding Once | pass |

## Arabic and right-to-left layout

`ArabicRtlTest`

| Test | Result |
|---|---|
| drawer And Titles Are Arabic And Right To Left | pass |

## Screenshot run, light theme, English

`ScreenshotsLightEn`

| Test | Result |
|---|---|
| render All Screens | pass |

## Screenshot run, dark theme, English

`ScreenshotsDarkEn`

| Test | Result |
|---|---|
| render All Screens | pass |

## Screenshot run, light theme, Arabic (RTL)

`ScreenshotsLightAr`

| Test | Result |
|---|---|
| render All Screens | pass |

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
| UI tests for critical journeys | CriticalJourneysTest: first account and expense, invalid amount, calculator result, transfer, details and delete |
| Navigation | CriticalJourneysTest uses the side drawer for every section change; ArabicRtlTest opens Settings from the drawer |
| Onboarding | OnboardingTest |
| RTL | ArabicRtlTest checks the window is right-to-left with Arabic labels; the Arabic screenshot run renders every screen |
| Sorting | RepositoryTest: sort orders |
| Calculator keypad | AmountCalculatorTest; CriticalJourneysTest: calculator result is saved |
| Icons (catalog, pickers, imported choices) | IconCatalogTest; PaymasterImportTest: icon choices survive import |
| Account groups (add/rename/delete, reorder, collapse, totals) | AccountGroupTest |
| Dashboard and transaction-list expand/collapse | covered indirectly by the screenshot runs rendering the dashboard and transactions screens in both expanded states; no dedicated unit test exercises the toggle itself yet (see "What is not covered") |

## Bugs the checks caught during development

- Amount parsing called `BigInteger.longValueExact()`, which only exists on Android 12 and newer, so entering any amount would have crashed on Android 8 to 11. Lint flagged it; it now uses `BigDecimal.longValueExact()`.
- Editing a transfer originally deleted and recreated its two ledger rows, which would have silently dropped attachments. Transfers are now updated in place, and a test checks the row ids survive an edit.
- Monthly budgets anchored on the 31st could leave a day uncovered at the end of February. Periods are now computed from the anchor date and a test walks every day of a year to prove they are contiguous.
- The first real-data run of the Paymaster importer showed it skipped zero-limit budgets without saying so and left out categories that had never been used. Both are now handled and covered by tests.
- `AccountRepository.save()` never assigned a real `sort_order` to a newly created account (it always defaulted to 0), so display order silently fell back to alphabetical tie-breaking. Harmless on its own, but it produced ambiguous results once account groups needed meaningful interleaved positions. New accounts now get the next `sort_order`, same as a new group.
- `BackupEngine.validateDatabase()` required every table of the *current* schema (account_groups included) on a database before Room's migrations had run, which would have broken restoring any backup made before the account-groups schema version. The required-tables check now only applies once a database already claims the current schema version; migrations add new tables before that check ever sees them. Caught by a forced full-suite run before this batch was pushed, not by the narrower test subsets run while building it.

## What is not covered

- No instrumented tests on a physical device or emulator: this build environment has no hardware virtualization. Robolectric covers the same code paths, but real-device behaviour (the system file picker, notification delivery, WorkManager timing in Doze, per-app language switching on Android 12 and older) has not been exercised.
- The minified release build was built but not launched.
- No real Paymaster 9.5 `.pbk` file was available, only the app's code and its older bundled database. The `.pbk` path is tested with files made the same way the app makes them.
- Two UI steps (opening a transaction right after the drawer closes, and choosing a row in a newly opened picker sheet) call the element's own click action instead of a synthetic tap, because Robolectric drops the first injected touch in those situations. Comments in the test explain it.
- Screenshots come from Robolectric's renderer. Dialogs are drawn centred by the capture code because Robolectric reports every window at the top-left corner, and the dim behind sheets is approximated.
- The dashboard's and transactions screen's expand/collapse toggles, and the account-group reorder buttons, have unit coverage for their underlying state (AccountGroupTest, the settings persistence for dashboard sections) but no dedicated Compose UI test clicking the chevrons themselves; the screenshot runs only prove the expanded state renders.
- Account-group reordering ended up as Move up/Down buttons rather than the long-press drag gesture in the prior "Flying Colors" attempt this was ported from — this app has no drag/swipe gestures anywhere else, and that kind of gesture/animation code proved fragile under this project's Robolectric screenshot harness. No drag gesture exists to test.
