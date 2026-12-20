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
        SyncConflictEntity::class,
        CollectionReceiptEntity::class,
        DailyPunchLogEntity::class,
        ApprovalHistoryEntity::class,
        IndependentLocationPinEntity::class,
        UserLiveLocationEntity::class,
        ExpenseEntryEntity::class,
        OrderEntity::class
    ],
    version = 12,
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
    abstract fun collectionReceiptDao(): CollectionReceiptDao
    abstract fun dailyPunchLogDao(): DailyPunchLogDao
    abstract fun approvalHistoryDao(): ApprovalHistoryDao
    abstract fun independentLocationPinDao(): IndependentLocationPinDao
    abstract fun userLiveLocationDao(): UserLiveLocationDao
    abstract fun expenseEntryDao(): ExpenseEntryDao
    abstract fun orderDao(): OrderDao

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

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS collection_receipts (
                        id TEXT NOT NULL PRIMARY KEY,
                        companyId TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        outstandingItemId TEXT NOT NULL,
                        dealerName TEXT NOT NULL,
                        mobileNumber TEXT NOT NULL,
                        previousOutstanding REAL NOT NULL,
                        collectedAmount REAL NOT NULL,
                        remainingOutstanding REAL NOT NULL,
                        paymentMode TEXT NOT NULL,
                        referenceNo TEXT NOT NULL,
                        receiptPhotoPath TEXT NOT NULL,
                        remarks TEXT NOT NULL,
                        collectedDateTime TEXT NOT NULL,
                        collectedByName TEXT NOT NULL,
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
                    CREATE TABLE IF NOT EXISTS daily_punch_logs (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        officerName TEXT NOT NULL,
                        designation TEXT NOT NULL,
                        workDateKey TEXT NOT NULL,
                        dateLabel TEXT NOT NULL,
                        routePlaces TEXT NOT NULL,
                        openingKm INTEGER NOT NULL,
                        openingPhotoPath TEXT NOT NULL,
                        openingLat REAL NOT NULL,
                        openingLng REAL NOT NULL,
                        openingTimeMillis INTEGER NOT NULL,
                        closingKm INTEGER NOT NULL,
                        closingPhotoPath TEXT NOT NULL,
                        closingLat REAL NOT NULL,
                        closingLng REAL NOT NULL,
                        closingTimeMillis INTEGER NOT NULL,
                        totalKm INTEGER NOT NULL,
                        travelExpenseAmount REAL NOT NULL,
                        otherExpenseAmount REAL NOT NULL,
                        billPhotoPath TEXT NOT NULL,
                        status TEXT NOT NULL,
                        isLocked INTEGER NOT NULL,
                        reviewedByName TEXT NOT NULL,
                        reviewedByRole TEXT NOT NULL,
                        reviewedAtMillis INTEGER NOT NULL,
                        reviewRemark TEXT NOT NULL,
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
                    CREATE TABLE IF NOT EXISTS approval_history_logs (
                        id TEXT NOT NULL PRIMARY KEY,
                        targetRecordId TEXT NOT NULL,
                        entityType TEXT NOT NULL,
                        officerName TEXT NOT NULL,
                        workDateKey TEXT NOT NULL,
                        action TEXT NOT NULL,
                        actorUserId TEXT NOT NULL,
                        actorName TEXT NOT NULL,
                        actorRole TEXT NOT NULL,
                        remarks TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS independent_location_pins (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        shopName TEXT NOT NULL,
                        proprietorName TEXT NOT NULL,
                        mobileNumber TEXT NOT NULL,
                        village TEXT NOT NULL,
                        taluka TEXT NOT NULL,
                        district TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        latitude REAL NOT NULL,
                        longitude REAL NOT NULL,
                        accuracyMeters REAL NOT NULL,
                        capturedByName TEXT NOT NULL,
                        capturedByDesignation TEXT NOT NULL,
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
                    CREATE TABLE IF NOT EXISTS user_live_locations (
                        userId TEXT NOT NULL PRIMARY KEY,
                        fullName TEXT NOT NULL,
                        designation TEXT NOT NULL,
                        latitude REAL NOT NULL,
                        longitude REAL NOT NULL,
                        accuracyMeters REAL NOT NULL,
                        addressHint TEXT NOT NULL,
                        updatedAtMillis INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "daily_punch_logs", "expenseType", "TEXT NOT NULL DEFAULT 'Fuel'")
                addColumnIfMissing(db, "daily_punch_logs", "missedUnlockRequested", "INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS expense_entries (
                        id TEXT NOT NULL PRIMARY KEY,
                        dailyPunchLogId TEXT NOT NULL,
                        companyId TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        officerName TEXT NOT NULL,
                        designation TEXT NOT NULL,
                        workDateKey TEXT NOT NULL,
                        dateLabel TEXT NOT NULL,
                        expenseCategory TEXT NOT NULL,
                        totalKm INTEGER NOT NULL,
                        travelAmount REAL NOT NULL,
                        otherAmount REAL NOT NULL,
                        totalAmount REAL NOT NULL,
                        billPhotoPath TEXT NOT NULL,
                        status TEXT NOT NULL,
                        policyNote TEXT NOT NULL,
                        reviewedByName TEXT NOT NULL,
                        reviewedByRole TEXT NOT NULL,
                        reviewedAtMillis INTEGER NOT NULL,
                        reviewRemark TEXT NOT NULL,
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
                    CREATE TABLE IF NOT EXISTS order_records (
                        id TEXT NOT NULL PRIMARY KEY,
                        orderNo TEXT NOT NULL,
                        companyId TEXT NOT NULL,
                        userId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        officerName TEXT NOT NULL,
                        officerDesignation TEXT NOT NULL,
                        dealerId TEXT NOT NULL,
                        dealerName TEXT NOT NULL,
                        dealerMobile TEXT NOT NULL,
                        dealerVillage TEXT NOT NULL,
                        itemsJson TEXT NOT NULL,
                        itemsSummary TEXT NOT NULL,
                        subtotalAmount REAL NOT NULL,
                        gstAmount REAL NOT NULL,
                        totalAmount REAL NOT NULL,
                        orderNotes TEXT NOT NULL,
                        status TEXT NOT NULL,
                        approvedByName TEXT NOT NULL,
                        approvedAtMillis INTEGER NOT NULL,
                        approvalRemark TEXT NOT NULL,
                        packingBoxes INTEGER NOT NULL,
                        packingWeightKg REAL NOT NULL,
                        packingNotes TEXT NOT NULL,
                        packedByName TEXT NOT NULL,
                        packedAtMillis INTEGER NOT NULL,
                        lrDocketNo TEXT NOT NULL,
                        transporterName TEXT NOT NULL,
                        vehicleNo TEXT NOT NULL,
                        dispatchNotes TEXT NOT NULL,
                        dispatchedByName TEXT NOT NULL,
                        dispatchedAtMillis INTEGER NOT NULL,
                        deliveredToName TEXT NOT NULL,
                        deliveryNotes TEXT NOT NULL,
                        deliveredByName TEXT NOT NULL,
                        deliveredAtMillis INTEGER NOT NULL,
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
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "independent_location_pins", "licenseGstNo", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "independent_location_pins", "extraMobileNumbers", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "independent_location_pins", "responsibleName", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "independent_location_pins", "responsibleMobile", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "independent_location_pins", "employeeName", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "independent_location_pins", "employeeMobile", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "independent_location_pins", "isSubBranch", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "independent_location_pins", "mainDealerName", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "independent_location_pins", "country", "TEXT NOT NULL DEFAULT 'India'")
                addColumnIfMissing(db, "independent_location_pins", "state", "TEXT NOT NULL DEFAULT 'Maharashtra'")
                addColumnIfMissing(db, "independent_location_pins", "pinCode", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "independent_location_pins", "photoPath", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "price_list_items", "srNo", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "price_list_items", "productGrade", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "price_list_items", "basicRate", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "price_list_items", "effectivePeriod", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "price_list_items", "sortOrder", "INTEGER NOT NULL DEFAULT 0")

                addColumnIfMissing(db, "expense_entries", "paymentStatus", "TEXT NOT NULL DEFAULT 'UNPAID'")
                addColumnIfMissing(db, "expense_entries", "paidAtMillis", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "expense_entries", "paidByName", "TEXT NOT NULL DEFAULT ''")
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
                    .addMigrations(
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
