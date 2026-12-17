# Room, Hilt and WorkManager ship their own consumer rules.
# Keep enum names because they are persisted as TEXT in the database and in backups.
-keepclassmembers enum com.alifinance.paymaster.** { *; }
