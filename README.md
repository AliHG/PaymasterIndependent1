# Paymaster Independent

A new, independent Android personal-finance app starter.

- Application ID: `com.alifinance.paymaster`
- No Google Play Billing or RuStore dependencies.
- Local SQLite storage.
- Starter modules: Accounts, Transactions, Budgets, Goals, Projects.
- Export database backup using Android's document picker.

## Build
Open this folder in Android Studio, allow Gradle sync, then Build > Build APK(s).

Requirements:
- Android Studio with Android SDK 35 (or update compileSdk if using a newer installed SDK)
- JDK 17
- Android Gradle Plugin 8.7.3

## Important
This is a new implementation, not a repackaged Paymaster APK. It does not include Paymaster's decompiled source, proprietary assets, billing implementation, or existing database. The export is used only as a feature/architecture reference. Data migration from an existing Paymaster backup is not implemented yet.
