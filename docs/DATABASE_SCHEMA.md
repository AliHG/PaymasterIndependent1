# Database schema

Generated from Room's exported schema `app/schemas/.../1.json` (schema version 1). SQLite via Room, foreign keys enforced.

## Conventions

Money is stored as INTEGER minor units of the owning record's ISO 4217 currency: 1,250.50 EGP is `125050`, 1,500 JPY is `1500`, 1.250 KWD is `1250`. The number of minor digits comes from `java.util.Currency`. Conversion to and from text goes through `BigDecimal`; no floating point touches money.

Dates are INTEGER epoch days (days since 1970-01-01), timestamps are INTEGER epoch milliseconds. Enums are stored as their TEXT names.

Write paths that touch several rows (transfers, budgets with categories, schedule posting, goal contributions) run inside one database transaction.

## `accounts`

One row per account. The balance is never stored; it is opening_balance_minor plus the signed sum of the account's ledger rows.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `name` | TEXT | no |  |
| `type` | TEXT | no |  |
| `custom_type` | TEXT | yes |  |
| `currency_code` | TEXT | no |  |
| `opening_balance_minor` | INTEGER | no |  |
| `credit_limit_minor` | INTEGER | yes |  |
| `color` | INTEGER | no |  |
| `include_in_total` | INTEGER | no |  |
| `archived` | INTEGER | no |  |
| `project_id` | INTEGER | yes | → projects.id (ON DELETE SET NULL) |
| `sort_order` | INTEGER | no |  |
| `created_at` | INTEGER | no |  |

Indexes: (project_id), (archived).

## `categories`

Income and expense categories. Names are unique per kind.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `name` | TEXT | no |  |
| `kind` | TEXT | no |  |
| `color` | INTEGER | no |  |
| `archived` | INTEGER | no |  |

Indexes: unique (kind, name).

## `subcategories`

Second level under a category. Deleting a category deletes its subcategories.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `category_id` | INTEGER | no | → categories.id (ON DELETE CASCADE) |
| `name` | TEXT | no |  |
| `archived` | INTEGER | no |  |

Indexes: unique (category_id, name).

## `transactions`

The ledger. amount_minor is always positive and the sign comes from type: INCOME and TRANSFER_IN add, EXPENSE and TRANSFER_OUT subtract.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `type` | TEXT | no |  |
| `account_id` | INTEGER | no | → accounts.id (ON DELETE CASCADE) |
| `amount_minor` | INTEGER | no |  |
| `category_id` | INTEGER | yes | → categories.id (ON DELETE SET NULL) |
| `subcategory_id` | INTEGER | yes | → subcategories.id (ON DELETE SET NULL) |
| `date` | INTEGER | no |  |
| `note` | TEXT | no |  |
| `description` | TEXT | no |  |
| `transfer_id` | INTEGER | yes | → transfers.id (ON DELETE CASCADE) |
| `schedule_id` | INTEGER | yes | → scheduled_transactions.id (ON DELETE SET NULL) |
| `created_at` | INTEGER | no |  |
| `updated_at` | INTEGER | no |  |

Indexes: (account_id, date), (category_id), (subcategory_id), (transfer_id), (schedule_id), (date, type).

## `transfers`

Header for a transfer. Each transfer owns exactly two ledger rows (TRANSFER_OUT on the source, TRANSFER_IN on the destination). Different amounts on each side support transfers between currencies.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `from_account_id` | INTEGER | no | → accounts.id (ON DELETE CASCADE) |
| `to_account_id` | INTEGER | no | → accounts.id (ON DELETE CASCADE) |
| `from_amount_minor` | INTEGER | no |  |
| `to_amount_minor` | INTEGER | no |  |
| `date` | INTEGER | no |  |
| `note` | TEXT | no |  |
| `created_at` | INTEGER | no |  |

Indexes: (from_account_id), (to_account_id), (date).

## `project_transactions`

Links a transaction to a project. A transaction belongs to at most one project (unique transaction_id). A transaction also counts toward a project when its account has project_id set.

| Column | Type | Null | Notes |
|---|---|---|---|
| `project_id` | INTEGER | no | primary key; → projects.id (ON DELETE CASCADE) |
| `transaction_id` | INTEGER | no | primary key; → transactions.id (ON DELETE CASCADE) |

Indexes: unique (transaction_id).

## `attachments`

Metadata for files copied into the app's private attachments folder.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `transaction_id` | INTEGER | no | → transactions.id (ON DELETE CASCADE) |
| `display_name` | TEXT | no |  |
| `mime_type` | TEXT | no |  |
| `size_bytes` | INTEGER | no |  |
| `stored_name` | TEXT | no |  |
| `created_at` | INTEGER | no |  |

Indexes: (transaction_id).

## `scheduled_transactions`

Recurring income, expense or transfer rules. Occurrence n is computed from start_date, so a rule on the 31st never drifts.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `kind` | TEXT | no |  |
| `account_id` | INTEGER | no | → accounts.id (ON DELETE CASCADE) |
| `to_account_id` | INTEGER | yes | → accounts.id (ON DELETE CASCADE) |
| `amount_minor` | INTEGER | no |  |
| `to_amount_minor` | INTEGER | yes |  |
| `category_id` | INTEGER | yes | → categories.id (ON DELETE SET NULL) |
| `subcategory_id` | INTEGER | yes | → subcategories.id (ON DELETE SET NULL) |
| `project_id` | INTEGER | yes | → projects.id (ON DELETE SET NULL) |
| `note` | TEXT | no |  |
| `frequency` | TEXT | no |  |
| `interval` | INTEGER | no |  |
| `start_date` | INTEGER | no |  |
| `end_date` | INTEGER | yes |  |
| `next_date` | INTEGER | yes |  |
| `max_occurrences` | INTEGER | yes |  |
| `occurrences_done` | INTEGER | no |  |
| `auto_post` | INTEGER | no |  |
| `notify` | INTEGER | no |  |
| `paused` | INTEGER | no |  |
| `created_at` | INTEGER | no |  |

Indexes: (account_id), (to_account_id), (category_id), (subcategory_id), (project_id), (paused, next_date).

## `budgets`

Spending limits. WEEKLY, MONTHLY and YEARLY budgets repeat from start_date; CUSTOM budgets cover start_date to end_date once.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `name` | TEXT | no |  |
| `amount_minor` | INTEGER | no |  |
| `currency_code` | TEXT | no |  |
| `period` | TEXT | no |  |
| `start_date` | INTEGER | no |  |
| `end_date` | INTEGER | yes |  |
| `alert_percent` | INTEGER | no |  |
| `project_id` | INTEGER | yes | → projects.id (ON DELETE CASCADE) |
| `created_at` | INTEGER | no |  |

Indexes: (project_id).

## `budget_categories`

Categories a budget tracks. No rows means the budget tracks every expense category.

| Column | Type | Null | Notes |
|---|---|---|---|
| `budget_id` | INTEGER | no | primary key; → budgets.id (ON DELETE CASCADE) |
| `category_id` | INTEGER | no | primary key; → categories.id (ON DELETE CASCADE) |

Indexes: (category_id).

## `goals`

Savings targets. The saved amount is the sum of goal_contributions.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `name` | TEXT | no |  |
| `target_minor` | INTEGER | no |  |
| `currency_code` | TEXT | no |  |
| `target_date` | INTEGER | yes |  |
| `account_id` | INTEGER | yes | → accounts.id (ON DELETE SET NULL) |
| `note` | TEXT | no |  |
| `color` | INTEGER | no |  |
| `completed_at` | INTEGER | yes |  |
| `created_at` | INTEGER | no |  |

Indexes: (account_id).

## `goal_contributions`

Positive rows add to a goal, negative rows are withdrawals.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `goal_id` | INTEGER | no | → goals.id (ON DELETE CASCADE) |
| `amount_minor` | INTEGER | no |  |
| `date` | INTEGER | no |  |
| `note` | TEXT | no |  |
| `created_at` | INTEGER | no |  |

Indexes: (goal_id, date).

## `projects`

Groups income and expenses. budget_minor is an optional expense ceiling.

| Column | Type | Null | Notes |
|---|---|---|---|
| `id` | INTEGER | no | primary key (auto) |
| `name` | TEXT | no |  |
| `description` | TEXT | no |  |
| `currency_code` | TEXT | no |  |
| `budget_minor` | INTEGER | yes |  |
| `start_date` | INTEGER | yes |  |
| `end_date` | INTEGER | yes |  |
| `color` | INTEGER | no |  |
| `archived` | INTEGER | no |  |
| `created_at` | INTEGER | no |  |

Indexes: (archived).

## `app_settings`

Key/value settings (currency, date format, theme, language, notification and privacy switches).

| Column | Type | Null | Notes |
|---|---|---|---|
| `key` | TEXT | no | primary key |
| `value` | TEXT | no |  |

## Migrations

`AppDatabase.MIGRATIONS` holds every schema migration. Version 1 is the first schema, so the list is empty today. Destructive fallback is never enabled: an unknown upgrade path fails instead of wiping data. `MigrationTest` validates the exported schema and every migration with Room's `MigrationTestHelper`, and any future version must add its migration and a test there.

The database written by the original starter build (`finance.db`, REAL amounts) is imported once on first launch by `LegacyStarterImporter`; see BACKUP_AND_MIGRATION.md.
