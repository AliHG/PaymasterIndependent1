# UI redesign: Paymaster-style look and navigation

This release reworks the whole interface so it looks and moves like Paymaster 9.5. The visual values (colours, sizes, row heights, menu order) were read from the resource files in the JADX export of Paymaster 9.5: `colors.xml`, `dimens.xml` and the layout XML. No Paymaster code, bitmap, icon or font was copied. Screens are written from scratch in Jetpack Compose, and the database schema did not change.

## Where the values come from

| Element | Paymaster resource | This app |
|---|---|---|
| Window background | `bg` drawable, a green to navy gradient, plus selectable themes (Blue, Turquoise, Violet, Plum, Flame, Lime, Motion, Denim, dark and radial bitmaps) | `PmBackground`: 18 gradients rebuilt from the colour stops. Bitmap themes are rebuilt as gradients and are not copies of the images. |
| Navigation | Side drawer: Home, Accounts, Transactions, Scheduled transactions, Budgets, Charts, Categories, Projects, Funds, Goals, Tags, ... Settings | Side drawer in the same order, limited to the sections this app has |
| Cards | White (`#ffffff`, dark `#282828`), 4dp corners, no elevation, 8dp side margin | `PmCard`, `PmDimens.cardRadius`, `cardInset` |
| Section headers | 43dp, 22dp white icon, white title on the background | `PmSectionHeader` |
| Rows | 42dp, divider `#d5dee4` (dark `#3e4b58`), list background `#ebf0f3` | `PmRow`, `PmDivider`, day headers |
| Text | `#134763` / `#3e708c` / `#898989` (dark `#509cc6`) | `PmColors.text`, `textSecondary`, `textMuted` |
| Accent and FAB | `#1ba19c`, round FAB | `PmFab` |
| Income / expense | `#479b7f` / `#64118f` (dark `#5dceab` / `#a659e4`) | `PmColors.income`, `expense` |
| Edit / delete colours | `#ffae00` / `#b10060` | `PmColors.edit`, `delete` |
| Transaction editor | 42dp toolbar, cards of 42dp rows, amount with a 64dp currency cell, calculator: operator row 51dp (÷ × − + and a double-width =) and a 3×4 digit grid at 23sp | `TransactionEditScreen`, `AmountKeypad`, `AmountCalculator` |
| Typography | Roboto, 17sp titles, 15sp details, 12sp captions | Platform Roboto with the same sizes |

## Screen-by-screen checklist

Every screen was rendered in light English, dark English and light Arabic (RTL) by the screenshot runs. Contact sheets: `docs/screenshots/light-en.jpg`, `dark-en.jpg`, `light-ar.jpg`.

| # | Screen | State | Notes |
|---|---|---|---|
| 00 | Onboarding | Done | New. Three pages on the background with Skip, Next, and a default-currency picker on the last page. Shown once on first launch. |
| 01 | Home, empty | Done | Welcome card with "Add your first account" |
| 02 | Home | Done | Paymaster main-screen order: Accounts card with totals, Transactions card, upcoming scheduled items, then this app's period summary, income/expense bars and expense donut |
| 03 | Side drawer | Done | Replaces the bottom bar and the "More" screen |
| 04 | Accounts | Done | Total row, account rows with type badge, 18sp name, balance and available credit |
| 05 | Account details | Done | Balance header, opening balance, 12-month balance chart, transactions by day |
| 06 | Account editor | Done | Row-style form in one card |
| 07 | Transactions | Done | Search field, type tabs, day cards with daily totals |
| 08 | Sort sheet | Done | New: newest, oldest, largest, smallest. Implemented in the SQL `ORDER BY`. |
| 09 | Filter sheet | Done | Account, category, project, date range |
| 10 | Transaction details | Done | New screen. Badge, amount, account, category, date, project, comment, attachments, Duplicate, Delete, Edit FAB |
| 11 | Transfer details | Done | Same screen for transfers (no Duplicate) |
| 12 | New transaction | Done | Expense / Income / Transfer tabs, amount with currency cell, calculator keypad |
| 13 | Edit transaction | Done | Same form; keypad opens when the amount is tapped |
| 14 | Category picker | Done | Grid of coloured badges in a bottom sheet |
| 15 | Account picker | Done | Bottom sheet list with badges |
| 16 | New transfer | Done | From/to accounts; a received-amount row appears for cross-currency transfers |
| 17 | Scheduled transactions | Done | Badge, recurrence, next date, menu (post now, skip, pause, edit) |
| 18 | Schedule editor | Done | Row-style form |
| 19 | Budgets | Done | Card per budget with progress and state colour |
| 20 | Budget details | Done | Current period, history, transactions in the period |
| 21 | Budget editor | Done | Row-style form with category chips |
| 22 | Charts | Done | Range chips on the background, summary, category donut, monthly trend, balance history |
| 23 | Categories | Done | Category rows with nested subcategories, add buttons |
| 24 | Category details | Done | New screen. Month total, subcategories, transactions, edit and delete |
| 25 | Projects | Done | Summary cards |
| 26 | Project details | Done | Report, expense donut, transactions |
| 27 | Project editor | Done | Row-style form |
| 28 | Goals | Done | Card per goal with progress |
| 29 | Goal details | Done | Progress, Add money / Withdraw, history |
| 30 | Goal editor | Done | Row-style form |
| 31 | Backup & data | Done | Create backup, restore, Paymaster import, CSV export. Behaviour unchanged. |
| 32 | Settings | Done | General, appearance with background picker, notifications, privacy, data, and the feature statement below |
| 33 | Dialogs | Done | 4dp corners, card colour, accent buttons, destructive action in the delete colour |
| 34 | Search | Done | Search field focused on the transactions list |
| — | Currency picker | Done | Searchable sheet with codes and localized names (account, budget, goal, project, settings, onboarding) |
| — | Date picker | Done | Material date picker restyled with 4dp corners and accent buttons |
| — | Empty states | Done | Inside a card, with an icon badge |
| — | Paymaster import report dialog | Restyled by theme | Content unchanged |

## Feature and entitlement model

Paymaster sells "Premium" for projects and for unlimited accounts, scheduled transactions, budgets, charts and goals. This app has no paid tier. Every feature is always available, with no limits, trials, purchase checks or billing library. Settings states this in a "Features" card. The app does not reproduce, imitate or bypass Paymaster's subscription screen or licence checks, and it does not claim to be Paymaster.

## Not reproduced

- Paymaster's own icon set (category, account and menu icons). This app has no icon field in its schema, and adding one is not a purely visual change. Categories show a coloured badge with the first letter (skipping the Arabic article "ال"), and accounts show a Material icon for their type.
- Paymaster's background bitmaps and the SB Sans font. Backgrounds are rebuilt as gradients and the text uses Roboto.
- Swipe-to-edit and swipe-to-delete on list rows. Edit and delete are on the details screen.
- Drawer sections with no equivalent here: Funds, Tags, Currency rates, Joint accounting, Contact, Help.
- Paymaster's subscription screen (see above).

## How the comparison was done

The emulator could not run in the build environment, so screens were rendered with Robolectric (`ScreenshotSuite`) and compared against the values in the Paymaster resources listed above. The only original Paymaster screenshots provided were of its subscription screen, which is intentionally not reproduced. There was no screenshot of the original main screen, editor or lists to compare pixel by pixel. Spacing and proportions follow the layout XML, not measured screenshots.

Run the screenshots with:

```
./gradlew :app:testDebugUnitTest --tests '*Screenshots*' -Pscreenshots=true
python3 tools/contact_sheet.py app/build/screenshots/light-en /tmp/light-en.png 7
```
