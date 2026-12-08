package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TargetSheetEntity::class,
        UserFormEntity::class,
        DealerFormEntity::class,
        TravelingSheetEntity::class,
        AppNotificationEntity::class,
        PriceListItemEntity::class,
        OutstandingItemEntity::class,
        SyncConflictEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class BlackwormDatabase : RoomDatabase() {
    abstract fun targetSheetDao(): TargetSheetDao
    abstract fun userFormDao(): UserFormDao
    abstract fun dealerFormDao(): DealerFormDao
    abstract fun travelingSheetDao(): TravelingSheetDao
    abstract fun appNotificationDao(): AppNotificationDao
    abstract fun priceListDao(): PriceListDao
    abstract fun outstandingDao(): OutstandingDao
    abstract fun syncConflictDao(): SyncConflictDao

    companion object {
        @Volatile
        private var INSTANCE: BlackwormDatabase? = null

        private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            db.query("PRAGMA table_info(`$table`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIndex >= 0 && cursor.getString(nameIndex).equals(column, ignoreCase = true)) {
                        return true
                    }
                }
            }
            return false
        }

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            table: String,
            column: String,
            definition: String
        ) {
            if (!hasColumn(db, table, column)) {
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "user_forms", "passwordHash", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "user_forms", "allowedModuleIds", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "user_forms", "isOwnerAdmin", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS app_notifications (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        message TEXT NOT NULL,
                        moduleName TEXT NOT NULL,
                        actorName TEXT NOT NULL,
                        actorRole TEXT NOT NULL,
                        actorIsAdmin INTEGER NOT NULL,
                        recipientScope TEXT NOT NULL,
                        targetUserId TEXT NOT NULL,
                        targetOfficerName TEXT NOT NULL,
                        isRead INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "dealer_forms", "userId", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "dealer_forms", "depositAmount", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "dealer_forms", "depositMode", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "dealer_forms", "depositRefNo", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "dealer_forms", "depositNotes", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val tables = listOf("user_forms", "dealer_forms", "target_sheets", "traveling_sheets")
                tables.forEach { table ->
                    addColumnIfMissing(db, table, "syncStatus", "TEXT NOT NULL DEFAULT 'PENDING_SYNC'")
                    addColumnIfMissing(db, table, "syncError", "TEXT NOT NULL DEFAULT ''")
                    addColumnIfMissing(db, table, "ownerUid", "TEXT NOT NULL DEFAULT ''")
                    addColumnIfMissing(db, table, "updatedByName", "TEXT NOT NULL DEFAULT ''")
                    addColumnIfMissing(db, table, "isDeleted", "INTEGER NOT NULL DEFAULT 0")
                    addColumnIfMissing(db, table, "syncedAtMillis", "INTEGER NOT NULL DEFAULT 0")
                }

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS price_list_items (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        productName TEXT NOT NULL,
                        packSize TEXT NOT NULL,
                        mrp REAL NOT NULL,
                        dealerRate REAL NOT NULL,
                        gstPercent REAL NOT NULL,
                        category TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        updatedByName TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        syncError TEXT NOT NULL,
                        isDeleted INTEGER NOT NULL,
                        syncedAtMillis INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS outstanding_items (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        dealerName TEXT NOT NULL,
                        mobileNumber TEXT NOT NULL,
                        outstandingAmount REAL NOT NULL,
                        needsReview INTEGER NOT NULL,
                        reviewNote TEXT NOT NULL,
                        updatedByName TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        syncError TEXT NOT NULL,
                        isDeleted INTEGER NOT NULL,
                        syncedAtMillis INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_conflicts (
                        id TEXT NOT NULL PRIMARY KEY,
                        ownerUid TEXT NOT NULL,
                        entityType TEXT NOT NULL,
                        recordId TEXT NOT NULL,
                        recordTitle TEXT NOT NULL,
                        localUserName TEXT NOT NULL,
                        localUpdatedAtMillis INTEGER NOT NULL,
                        remoteUpdatedAtMillis INTEGER NOT NULL,
                        localSummary TEXT NOT NULL,
                        remoteSummary TEXT NOT NULL,
                        localPayloadJson TEXT NOT NULL,
                        remotePayloadJson TEXT NOT NULL,
                        status TEXT NOT NULL,
                        resolvedByName TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): BlackwormDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BlackwormDatabase::class.java,
                    "blackworm_field_sales.db"
                )
                    .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
