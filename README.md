# Paymaster Independent

An offline personal finance app for Android. Track accounts, income, expenses and transfers, plan with budgets, goals and projects, automate recurring transactions, and back everything up to a file you control. English and Arabic, with full right-to-left layout.

Package `com.alifinance.paymaster`, minimum Android 8.0 (API 26), target API 35.

It is an independent implementation: no billing, no subscriptions, no entitlement checks, no ads, no analytics, and no internet permission. Your data stays on the device unless you export it.

## Features

- Dashboard: total balance per currency, monthly or yearly income, expenses and net with previous/next navigation, income vs expense bars, tappable expense breakdown, account balances, upcoming scheduled items, recent transactions.
- Accounts: cash, bank, credit card, savings or custom types, any ISO currency, opening balance, credit limit, colour, archive, include/exclude from totals, per-account history and 12-month balance chart.
- Transactions: income, expense and transfers (including between currencies), categories and subcategories, note and description, date, project, attachments (images and PDF), repeat option, search across notes, categories and accounts, filters by type, account, category, project and date range.
- Scheduled transactions: daily, weekly, monthly or yearly, every N periods, start and end dates or a maximum count, automatic posting with catch-up or reminder only, pause, resume, skip and post now, notifications.
- Budgets: weekly, monthly, yearly or custom dates, any set of categories or all expenses, optional project scope, progress, remaining, overspend alerts at a chosen percentage, and history of previous periods.
- Goals: target amount and date, monthly amount needed, contributions and withdrawals, automatic and manual completion.
- Projects: link transactions or dedicate whole accounts to a project, income, expenses, balance, optional project budget, category breakdown.
- Reports: this month, last month, last 3 months, this or last year, or custom range; category breakdown that filters the monthly trend when tapped; net by year; account balance history; CSV export.
- Import from Paymaster 9.5: reads its `.pbk` backups or `paymaster.db`, converts accounts, categories, income, expenses, transfers, budgets, goals, projects and recurring rules, shows a per-item report and keeps every account balance exactly as Paymaster showed it.
- Backup and restore: one `.pmbackup` file with checksums, full validation before anything changes, confirmation, atomic swap and automatic rollback. Details in [docs/BACKUP_AND_MIGRATION.md](docs/BACKUP_AND_MIGRATION.md).
- Settings: default currency, date format, light/dark/system theme, language, notification switches, hide balances, block screenshots.

## Build

Requirements: JDK 17 or newer, Android SDK platform 35 and build tools 35.0.0. Android Studio Ladybug or newer opens it directly.

```
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # all unit, database, backup and UI tests (Robolectric)
./gradlew :app:lintDebug
./gradlew :app:assembleRelease        # minified; unsigned unless signing is configured
```

### Release signing

Nothing secret is committed. Signing is read from environment variables, or from an untracked `keystore.properties` in the project root:

```
storeFile=/absolute/path/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Environment variables take priority: `PM_KEYSTORE_PATH`, `PM_KEYSTORE_PASSWORD`, `PM_KEY_ALIAS`, `PM_KEY_PASSWORD`. Without them `assembleRelease` produces `app-release-unsigned.apk`.

## Install

Copy the APK to the phone and open it, allowing installs from that source when Android asks. Or with USB debugging:

```
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug build installs as `com.alifinance.paymaster.debug`, so it can sit next to a release build. If the earlier starter build of this app is installed, a release build with the same package replaces it and imports the old data on first launch (the Backup screen shows the import report). Android only allows that update when both builds are signed with the same key; otherwise uninstalling the starter build removes its data.

## Continuous integration

`.github/workflows/android-build.yml` runs on every push to `main`, every pull request, and on demand: JDK 17, Android SDK, lint, all tests, debug APK. The APK and the test and lint reports are uploaded as workflow artifacts.

`.github/workflows/release-apk.yml` is started by hand from the Actions tab. It runs the tests, then builds a release APK, signed if these repository secrets exist: `PM_KEYSTORE_BASE64` (the keystore as base64), `PM_KEYSTORE_PASSWORD`, `PM_KEY_ALIAS`, `PM_KEY_PASSWORD`.

## Project layout

```
app/src/main/java/com/alifinance/paymaster/
  core/common      money (integer minor units, BigDecimal parsing) and dates
  core/database    Room entities, DAOs, query models, AppDatabase
  core/ui          theme, shared components, Compose charts
  data             repositories, settings, attachments, CSV export, first-run setup and starter import
  domain           pure logic: recurrence, budget periods, goal and project math
  backup           backup engine (format, validation, swap, rollback) and SAF wrapper
  migration        Paymaster 9.5 backup reader, importer and import report
  work             WorkManager job for schedules and budget alerts, notifications
  feature/*        one package per screen group, each with its ViewModels
  navigation       routes and the bottom navigation
app/schemas/       exported Room schemas, used by migration tests
app/src/test/      unit, Robolectric and UI journey tests; test/resources holds Paymaster's table structure for import fixtures
docs/              reference analysis, schema, backup and migration, test report, limitations
tools/             string table and generator for values/ and values-ar/
```

Architecture: MVVM with repositories, Kotlin coroutines and Flow, Hilt, Room, WorkManager, Jetpack Navigation and Material 3 Compose. ViewModels hold screen state; repositories validate input and own every multi-row database transaction; domain objects are plain Kotlin with no Android dependencies.

### Translations

Strings live in `tools/strings_source.py` as English/Arabic pairs. Run `python3 tools/gen_strings.py app/src/main/res` to regenerate both `strings.xml` files; it also checks that placeholders match between languages.

## Documentation

- [Reference analysis](docs/REFERENCE_ANALYSIS.md)
- [Database schema](docs/DATABASE_SCHEMA.md)
- [Backup, restore and migration](docs/BACKUP_AND_MIGRATION.md)
- [Test report](docs/TEST_REPORT.md)
- [Known limitations](docs/KNOWN_LIMITATIONS.md)

## Interface

The interface follows Paymaster 9.5's look and navigation: a side drawer, a full-window gradient background, white 4dp cards under white section headers, and a transaction editor with a calculator keypad. Details, a screen-by-screen checklist and screenshots are in `docs/UI_REDESIGN.md` and `docs/screenshots/`. Every feature is included; there is no subscription or paid tier.
