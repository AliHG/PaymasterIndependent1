# Known limitations

Things that are deliberately out of scope, incomplete, or not yet verified.

## Not verified on a device

The app was built and tested on a Linux machine without hardware virtualization, so it has not been launched on a phone or emulator. All logic, database work, backup/restore, seven UI tests and screenshots of every screen (light, dark, Arabic) are produced under Robolectric, and the debug and release APKs build cleanly. Before relying on it, install the APK and walk through: add accounts, add a few transactions, make a backup to Drive, restore it, switch to Arabic, and leave a scheduled transaction due overnight to see the notification.

## Features

- Paymaster 9.5 import replaces all data in this app; it does not merge into existing records.
- From Paymaster, these are not imported and are listed in the import report: tag budgets, daily, bi-weekly and quarterly budgets, funds, accounts and categories of other family members, and data that is app state rather than records (SMS parsing rules, widgets, filters, rate tracking). Tags become `#tag` text in the description.
- Imported goal totals rely on an unverified sign convention for Paymaster's goal history; compare one goal with the original app after importing.
- Cross-currency transfers that Paymaster saved without a rate get an estimated received amount. Account balances are still exact, because opening balances absorb the difference.
- No exchange rates. The app is offline, so totals are shown per currency and never converted. Cross-currency transfers ask for both amounts.
- Budgets, project totals and report charts count only transactions in their own currency. A EUR expense does not count toward an EGP budget.
- No CSV import. CSV export works for all transactions and for any report range.
- Attachments accept images and PDFs up to 20 MB each and open in whatever viewer the device has. There is no in-app preview.
- Budgets do not roll unspent amounts into the next period.
- Backups are not encrypted. They are only as private as the place the user saves them.
- Scheduled transactions are checked at app start and about every six hours by WorkManager. Android may delay background work under battery saver, so an occurrence can post a few hours late. It is never skipped, because missed dates are caught up on the next run.
- The app's own launcher icon and notification icon are simple vector placeholders built for this project.

## Technical

- Single Gradle module with packages for core, data, domain and features. The suggested multi-module layout would add build configuration without real benefit at this size; splitting later is mechanical because features only depend on core and data packages.
- Room schema version 1 is the first schema, so `MIGRATIONS` is empty. The test harness for future migrations is in place.
- Room schema JSON is added to debug-build assets so `MigrationTestHelper` can read it under Robolectric. It never ships in release builds.
- The debug APK is about 19 MB because the full Material icon set is unshrunk in debug. The minified release APK is about 2.5 MB.
- Robolectric drops the first injected touch right after the drawer closes and in a newly opened sheet, so two UI test steps call the element's click action directly.

## Interface

See `docs/UI_REDESIGN.md` for what was reproduced from Paymaster 9.5 and what was not. In short: no Paymaster icons, bitmaps or fonts (letters and Material icons, gradients and Roboto instead), no swipe actions on list rows, and no drawer entries for sections this app does not have.

- Existing installs that update to this version see the onboarding pages once, because the setting that records it is new.
- The app name still contains "Paymaster". It is an independent app; if it is ever published, the name should be checked against the Paymaster trademark.

## GitHub

The project is pushed to GitHub with CI. Signing keys are not in the repository; the release workflow builds an unsigned APK unless signing secrets are added to the repository settings.
