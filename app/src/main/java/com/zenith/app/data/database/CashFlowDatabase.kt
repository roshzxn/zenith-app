package com.zenith.app.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.zenith.app.data.dao.*
import com.zenith.app.data.models.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch


private fun hasColumn(db: SupportSQLiteDatabase, tableName: String, columnName: String): Boolean {
    return db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
        val nameIdx = cursor.getColumnIndex("name")
        if (nameIdx < 0) return false
        while (cursor.moveToNext()) {
            if (cursor.getString(nameIdx).equals(columnName, ignoreCase = true)) {
                return true
            }
        }
        false
    }
}

private fun addColumnIfMissing(db: SupportSQLiteDatabase, tableName: String, columnName: String, sql: String) {
    if (!hasColumn(db, tableName, columnName)) {
        db.execSQL(sql)
    }
}

val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        addColumnIfMissing(
            db,
            "family_budgets",
            "customPeriodName",
            "ALTER TABLE `family_budgets` ADD COLUMN `customPeriodName` TEXT NOT NULL DEFAULT ''"
        )
        db.execSQL("DROP TABLE IF EXISTS `ledger_transactions`")
        db.execSQL("DROP TABLE IF EXISTS `family_vaults`")
        db.execSQL("DROP TABLE IF EXISTS `family_vault_members`")
    }
}

val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val indexStatements = listOf(
            "CREATE INDEX IF NOT EXISTS `index_transactions_upiTransactionId` ON `transactions` (`upiTransactionId`)",
            "CREATE INDEX IF NOT EXISTS `index_budgets_serverId` ON `budgets` (`serverId`)",
            "CREATE INDEX IF NOT EXISTS `index_savings_goals_serverId` ON `savings_goals` (`serverId`)",
            "CREATE INDEX IF NOT EXISTS `index_auto_pay_reminders_serverId` ON `auto_pay_reminders` (`serverId`)"
        )
        for (sql in indexStatements) {
            db.execSQL(sql)
        }
    }
}

val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        addColumnIfMissing(db, "families", "familyLabel", "ALTER TABLE `families` ADD COLUMN `familyLabel` TEXT NOT NULL DEFAULT ''")
        addColumnIfMissing(db, "family_members", "memberLabel", "ALTER TABLE `family_members` ADD COLUMN `memberLabel` TEXT NOT NULL DEFAULT ''")
        addColumnIfMissing(db, "family_transactions", "customLabel", "ALTER TABLE `family_transactions` ADD COLUMN `customLabel` TEXT NOT NULL DEFAULT ''")
        addColumnIfMissing(db, "transactions", "customLabel", "ALTER TABLE `transactions` ADD COLUMN `customLabel` TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `families` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `avatarEmoji` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `ownerId` TEXT NOT NULL,
                `monthlyBudgetLimit` REAL NOT NULL,
                `syncStatus` TEXT NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_families_ownerId` ON `families` (`ownerId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_families_isDeleted` ON `families` (`isDeleted`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `family_members` (
                `id` TEXT NOT NULL,
                `familyId` TEXT NOT NULL,
                `userId` TEXT NOT NULL,
                `displayName` TEXT NOT NULL,
                `avatarEmoji` TEXT NOT NULL,
                `avatarColor` TEXT NOT NULL,
                `role` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `joinedAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_members_familyId_status` ON `family_members` (`familyId`, `status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_members_userId` ON `family_members` (`userId`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `family_categories` (
                `id` TEXT NOT NULL,
                `familyId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `iconName` TEXT NOT NULL,
                `colorHex` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `isDefault` INTEGER NOT NULL,
                `createdBy` TEXT,
                `isDeleted` INTEGER NOT NULL,
                `syncStatus` TEXT NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_categories_familyId_isDeleted` ON `family_categories` (`familyId`, `isDeleted`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_family_categories_familyId_name_type` ON `family_categories` (`familyId`, `name`, `type`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `family_transactions` (
                `id` TEXT NOT NULL,
                `familyId` TEXT NOT NULL,
                `createdBy` TEXT NOT NULL,
                `paidBy` TEXT,
                `createdByName` TEXT NOT NULL,
                `paidByName` TEXT NOT NULL,
                `transactionType` TEXT NOT NULL,
                `amount` REAL NOT NULL,
                `categoryId` TEXT,
                `categoryName` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `paymentMethod` TEXT NOT NULL,
                `upiId` TEXT,
                `upiTransactionId` TEXT,
                `transactionDateMillis` INTEGER NOT NULL,
                `clientTxId` TEXT NOT NULL,
                `syncVersion` INTEGER NOT NULL,
                `syncStatus` TEXT NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_transactions_familyId_isDeleted_transactionDateMillis` ON `family_transactions` (`familyId`, `isDeleted`, `transactionDateMillis`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_transactions_familyId_paidBy` ON `family_transactions` (`familyId`, `paidBy`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_transactions_familyId_createdBy` ON `family_transactions` (`familyId`, `createdBy`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_family_transactions_clientTxId` ON `family_transactions` (`clientTxId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_transactions_syncStatus` ON `family_transactions` (`syncStatus`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `family_budgets` (
                `id` TEXT NOT NULL,
                `familyId` TEXT NOT NULL,
                `categoryId` TEXT,
                `categoryName` TEXT NOT NULL,
                `monthlyLimit` REAL NOT NULL,
                `monthYear` TEXT NOT NULL,
                `periodType` TEXT NOT NULL,
                `updatedBy` TEXT,
                `syncStatus` TEXT NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_budgets_familyId_isDeleted` ON `family_budgets` (`familyId`, `isDeleted`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_budgets_syncStatus` ON `family_budgets` (`syncStatus`)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `family_messages` (
                `id` TEXT NOT NULL,
                `familyId` TEXT NOT NULL,
                `senderUserId` TEXT NOT NULL,
                `senderName` TEXT NOT NULL,
                `senderAvatar` TEXT NOT NULL,
                `messageType` TEXT NOT NULL,
                `body` TEXT NOT NULL,
                `relatedTransactionId` TEXT,
                `replyToMessageId` TEXT,
                `clientMsgId` TEXT NOT NULL,
                `syncStatus` TEXT NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                `createdAtMillis` INTEGER NOT NULL,
                `updatedAtMillis` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_messages_familyId_isDeleted_createdAtMillis` ON `family_messages` (`familyId`, `isDeleted`, `createdAtMillis`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_family_messages_clientMsgId` ON `family_messages` (`clientMsgId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_messages_syncStatus` ON `family_messages` (`syncStatus`)")
    }
}

val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val obsoleteTables = listOf(
            "ledger_transactions",
            "family_vaults",
            "family_vault_members",
            "family_members",
            "families"
        )
        for (table in obsoleteTables) {
            db.execSQL("DROP TABLE IF EXISTS `$table`")
        }
        db.execSQL(
            "DELETE FROM `categories` WHERE `id` NOT IN (SELECT MIN(`id`) FROM `categories` GROUP BY LOWER(TRIM(`name`)))"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_name` ON `categories` (`name`)"
        )
    }
}

val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        if (hasColumn(db, "ledger_transactions", "id")) {
            addColumnIfMissing(db, "ledger_transactions", "reactions", "ALTER TABLE `ledger_transactions` ADD COLUMN `reactions` TEXT NOT NULL DEFAULT '{}'")
            addColumnIfMissing(db, "ledger_transactions", "receiptUrl", "ALTER TABLE `ledger_transactions` ADD COLUMN `receiptUrl` TEXT")
        }
        if (hasColumn(db, "family_vaults", "id")) {
            addColumnIfMissing(db, "family_vaults", "monthlyBudgetLimit", "ALTER TABLE `family_vaults` ADD COLUMN `monthlyBudgetLimit` REAL NOT NULL DEFAULT 50000.0")
        }
        if (hasColumn(db, "family_vault_members", "id")) {
            addColumnIfMissing(db, "family_vault_members", "avatarColor", "ALTER TABLE `family_vault_members` ADD COLUMN `avatarColor` TEXT NOT NULL DEFAULT '#10B981'")
            addColumnIfMissing(db, "family_vault_members", "status", "ALTER TABLE `family_vault_members` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'ACTIVE'")
        }
    }
}

val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `auto_pay_reminders` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `title` TEXT NOT NULL,
                `amount` REAL NOT NULL,
                `category` TEXT NOT NULL,
                `paymentMethod` TEXT NOT NULL,
                `frequency` TEXT NOT NULL,
                `dueDayOfMonth` INTEGER NOT NULL,
                `nextDueDateMillis` INTEGER NOT NULL,
                `isAutoDebit` INTEGER NOT NULL,
                `reminderDaysBefore` INTEGER NOT NULL,
                `financeScope` TEXT NOT NULL,
                `familyId` TEXT,
                `isPaused` INTEGER NOT NULL,
                `lastPaidDateMillis` INTEGER,
                `notes` TEXT NOT NULL,
                `serverId` TEXT,
                `syncStatus` TEXT NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `isDeleted` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_auto_pay_reminders_nextDueDateMillis_isDeleted` ON `auto_pay_reminders` (`nextDueDateMillis`, `isDeleted`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_auto_pay_reminders_financeScope_isDeleted` ON `auto_pay_reminders` (`financeScope`, `isDeleted`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_auto_pay_reminders_familyId_isDeleted` ON `auto_pay_reminders` (`familyId`, `isDeleted`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_auto_pay_reminders_syncStatus` ON `auto_pay_reminders` (`syncStatus`)")
    }
}

val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            db.execSQL("ALTER TABLE `family_vault_members` ADD COLUMN `totalIncome` REAL NOT NULL DEFAULT 0.0")
        } catch (e: Exception) {
            // Ignore if column already exists
        }
    }
}

val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val indexStatements = listOf(
            "CREATE INDEX IF NOT EXISTS `index_families_inviteCode` ON `families` (`inviteCode`)",
            "CREATE INDEX IF NOT EXISTS `index_family_members_familyId_userId` ON `family_members` (`familyId`, `userId`)",
            "CREATE INDEX IF NOT EXISTS `index_transactions_dateMillis` ON `transactions` (`dateMillis`)",
            "CREATE INDEX IF NOT EXISTS `index_transactions_financeScope_isDeleted` ON `transactions` (`financeScope`, `isDeleted`)",
            "CREATE INDEX IF NOT EXISTS `index_transactions_familyId_isDeleted` ON `transactions` (`familyId`, `isDeleted`)",
            "CREATE INDEX IF NOT EXISTS `index_transactions_syncStatus` ON `transactions` (`syncStatus`)",
            "CREATE INDEX IF NOT EXISTS `index_transactions_serverId` ON `transactions` (`serverId`)",
            "CREATE INDEX IF NOT EXISTS `index_transactions_category` ON `transactions` (`category`)",
            "CREATE INDEX IF NOT EXISTS `index_transactions_type` ON `transactions` (`type`)",
            "CREATE INDEX IF NOT EXISTS `index_budgets_monthYear_isDeleted` ON `budgets` (`monthYear`, `isDeleted`)",
            "CREATE INDEX IF NOT EXISTS `index_budgets_financeScope_isDeleted` ON `budgets` (`financeScope`, `isDeleted`)",
            "CREATE INDEX IF NOT EXISTS `index_budgets_familyId_isDeleted` ON `budgets` (`familyId`, `isDeleted`)",
            "CREATE INDEX IF NOT EXISTS `index_budgets_syncStatus` ON `budgets` (`syncStatus`)",
            "CREATE INDEX IF NOT EXISTS `index_savings_goals_targetDateMillis` ON `savings_goals` (`targetDateMillis`)",
            "CREATE INDEX IF NOT EXISTS `index_savings_goals_financeScope_isDeleted` ON `savings_goals` (`financeScope`, `isDeleted`)",
            "CREATE INDEX IF NOT EXISTS `index_savings_goals_familyId_isDeleted` ON `savings_goals` (`familyId`, `isDeleted`)",
            "CREATE INDEX IF NOT EXISTS `index_savings_goals_syncStatus` ON `savings_goals` (`syncStatus`)",
            "CREATE INDEX IF NOT EXISTS `index_receipts_transactionId` ON `receipts` (`transactionId`)",
            "CREATE INDEX IF NOT EXISTS `index_receipt_items_transactionId` ON `receipt_items` (`transactionId`)",
            "CREATE INDEX IF NOT EXISTS `index_receipt_items_receiptId` ON `receipt_items` (`receiptId`)",
            "CREATE INDEX IF NOT EXISTS `index_ledger_transactions_familyId_dateMillis` ON `ledger_transactions` (`familyId`, `dateMillis`)",
            "CREATE INDEX IF NOT EXISTS `index_ledger_transactions_syncStatus_isDeleted` ON `ledger_transactions` (`syncStatus`, `isDeleted`)",
            "CREATE INDEX IF NOT EXISTS `index_family_vaults_inviteCode` ON `family_vaults` (`inviteCode`)",
            "CREATE INDEX IF NOT EXISTS `index_family_vault_members_familyId_userId` ON `family_vault_members` (`familyId`, `userId`)"
        )
        for (sql in indexStatements) {
            try {
                db.execSQL(sql)
            } catch (e: Exception) {
                // Ignore index errors if already defined
            }
        }
    }
}

val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            db.execSQL("ALTER TABLE `ledger_transactions` ADD COLUMN `syncVersion` INTEGER NOT NULL DEFAULT 1")
        } catch (e: Exception) {
            // Ignore if column already exists
        }
        try {
            db.execSQL("ALTER TABLE `family_vault_members` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
        } catch (e: Exception) {
            // Ignore if column already exists
        }
        try {
            db.execSQL("ALTER TABLE `family_vaults` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
        } catch (e: Exception) {
            // Ignore if column already exists
        }
    }
}

val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            db.execSQL("ALTER TABLE `families` ADD COLUMN `inviteCode` TEXT NOT NULL DEFAULT ''")
        } catch (e: Exception) {
            // Ignore if column already exists
        }
    }
}

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        try {
            db.execSQL("ALTER TABLE `families` ADD COLUMN `inviteCode` TEXT NOT NULL DEFAULT ''")
        } catch (e: Exception) {
            // Ignore if column already exists
        }
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ledger_transactions` (`transactionId` TEXT NOT NULL, `familyId` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `amount` REAL NOT NULL, `category` TEXT NOT NULL, `categoryIcon` TEXT NOT NULL, `type` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `paidByMemberId` TEXT NOT NULL, `paidByName` TEXT NOT NULL, `dateMillis` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `createdBy` TEXT NOT NULL, `lastModifiedBy` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED', `syncVersion` INTEGER NOT NULL DEFAULT 1, PRIMARY KEY(`transactionId`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `family_vaults` (`familyId` TEXT NOT NULL, `familyName` TEXT NOT NULL, `inviteCode` TEXT NOT NULL, `createdBy` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED', PRIMARY KEY(`familyId`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `family_vault_members` (`memberId` TEXT NOT NULL, `familyId` TEXT NOT NULL, `userId` TEXT NOT NULL, `name` TEXT NOT NULL, `role` TEXT NOT NULL, `totalPaid` REAL NOT NULL DEFAULT 0.0, `transactionCount` INTEGER NOT NULL DEFAULT 0, `joinedAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED', PRIMARY KEY(`memberId`))"
        )
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `transactions` ADD COLUMN `upiId` TEXT")
        db.execSQL("ALTER TABLE `transactions` ADD COLUMN `upiTransactionId` TEXT")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `receipts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `transactionId` INTEGER NOT NULL, `merchantName` TEXT NOT NULL, `receiptNumber` TEXT, `receiptDate` TEXT NOT NULL, `receiptTime` TEXT, `subtotal` REAL NOT NULL, `discount` REAL NOT NULL, `tax` REAL NOT NULL, `total` REAL NOT NULL, `currency` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `imageUri` TEXT, `rawText` TEXT, `createdAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `receipt_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `receiptId` INTEGER NOT NULL, `transactionId` INTEGER NOT NULL, `name` TEXT NOT NULL, `quantity` REAL NOT NULL, `unitPrice` REAL NOT NULL, `totalPrice` REAL NOT NULL)"
        )
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `user_profiles` (`id` TEXT NOT NULL, `fullName` TEXT NOT NULL, `email` TEXT NOT NULL, `avatarUrl` TEXT, `serverId` TEXT, `syncStatus` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val tables = listOf("transactions", "categories", "budgets", "savings_goals", "families", "family_members")
        for (table in tables) {
            db.execSQL("ALTER TABLE `$table` ADD COLUMN `serverId` TEXT")
            db.execSQL("ALTER TABLE `$table` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'PENDING_CREATE'")
            db.execSQL("ALTER TABLE `$table` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `$table` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
        }
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Add families table
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `families` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `createdByUserId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
        // Add family_members table
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `family_members` (`id` TEXT NOT NULL, `familyId` TEXT NOT NULL, `userId` TEXT NOT NULL, `name` TEXT NOT NULL, `role` TEXT NOT NULL, `joinedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
        
        // Alter transactions
        db.execSQL("ALTER TABLE `transactions` ADD COLUMN `financeScope` TEXT NOT NULL DEFAULT 'PERSONAL'")
        db.execSQL("ALTER TABLE `transactions` ADD COLUMN `familyId` TEXT")
        db.execSQL("ALTER TABLE `transactions` ADD COLUMN `createdByUserId` TEXT")
        
        // Alter budgets
        db.execSQL("ALTER TABLE `budgets` ADD COLUMN `financeScope` TEXT NOT NULL DEFAULT 'PERSONAL'")
        db.execSQL("ALTER TABLE `budgets` ADD COLUMN `familyId` TEXT")
        
        // Alter savings_goals
        db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `financeScope` TEXT NOT NULL DEFAULT 'PERSONAL'")
        db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `familyId` TEXT")
    }
}

@Database(
    entities = [
        TransactionEntity::class,
        CategoryEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        AutoPayReminderEntity::class,
        ScannedItemEntity::class,
        UserProfileEntity::class,
        ReceiptEntity::class,
        ReceiptItemEntity::class,
        FamilyEntity::class,
        FamilyMemberEntity::class,
        FamilyCategoryEntity::class,
        FamilyTransactionEntity::class,
        FamilyBudgetEntity::class,
        FamilyMessageEntity::class
    ],
    version = 20,
    exportSchema = true
)
abstract class CashFlowDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun budgetDao(): BudgetDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun autoPayReminderDao(): AutoPayReminderDao
    abstract fun scannedItemDao(): ScannedItemDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun receiptDao(): ReceiptDao
    abstract fun familyDao(): FamilyDao

    companion object {
        @Volatile
        private var INSTANCE: CashFlowDatabase? = null

        fun getDatabase(context: Context): CashFlowDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CashFlowDatabase::class.java,
                    "cashflow_database"
                )
                    .addMigrations(
                        MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
                        MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11,
                        MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15,
                        MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19,
                        MIGRATION_19_20
                    )
                    .fallbackToDestructiveMigration(false)
                    .addCallback(DatabaseCallback(context.applicationContext))
                    .build()
                INSTANCE = instance
                instance
            }
        }

        suspend fun seedDefaultData(database: CashFlowDatabase) {
            // Default Categories
            val categories = listOf(
                CategoryEntity(name = "Food & Dining", iconName = "Restaurant", colorHex = "#EF4444", type = TransactionType.EXPENSE, isDefault = true),
                CategoryEntity(name = "Shopping", iconName = "ShoppingBag", colorHex = "#EC4899", type = TransactionType.EXPENSE, isDefault = true),
                CategoryEntity(name = "Housing & Rent", iconName = "Home", colorHex = "#8B5CF6", type = TransactionType.EXPENSE, isDefault = true),
                CategoryEntity(name = "Transportation", iconName = "DirectionsCar", colorHex = "#3B82F6", type = TransactionType.EXPENSE, isDefault = true),
                CategoryEntity(name = "Bills & Utilities", iconName = "Receipt", colorHex = "#06B6D4", type = TransactionType.EXPENSE, isDefault = true),
                CategoryEntity(name = "Entertainment", iconName = "Movie", colorHex = "#F59E0B", type = TransactionType.EXPENSE, isDefault = true),
                CategoryEntity(name = "Healthcare", iconName = "MedicalServices", colorHex = "#10B981", type = TransactionType.EXPENSE, isDefault = true),
                CategoryEntity(name = "Salary & Income", iconName = "Payments", colorHex = "#059669", type = TransactionType.INCOME, isDefault = true),
                CategoryEntity(name = "Freelance / Business", iconName = "Work", colorHex = "#D97706", type = TransactionType.INCOME, isDefault = true),
                CategoryEntity(name = "Investments", iconName = "TrendingUp", colorHex = "#6366F1", type = TransactionType.INCOME, isDefault = true)
            )
            database.categoryDao().insertCategories(categories)
        }

        private class DatabaseCallback(
            private val context: Context
        ) : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                INSTANCE?.let { database ->
                    CoroutineScope(Dispatchers.IO).launch {
                        seedDefaultData(database)
                    }
                }
            }
        }
    }
}
