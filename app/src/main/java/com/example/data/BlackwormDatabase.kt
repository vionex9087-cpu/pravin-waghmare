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
        AppNotificationEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class BlackwormDatabase : RoomDatabase() {
    abstract fun targetSheetDao(): TargetSheetDao
    abstract fun userFormDao(): UserFormDao
    abstract fun dealerFormDao(): DealerFormDao
    abstract fun travelingSheetDao(): TravelingSheetDao
    abstract fun appNotificationDao(): AppNotificationDao

    companion object {
        @Volatile
        private var INSTANCE: BlackwormDatabase? = null

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_forms ADD COLUMN passwordHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE user_forms ADD COLUMN allowedModuleIds TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE user_forms ADD COLUMN isOwnerAdmin INTEGER NOT NULL DEFAULT 0")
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
                db.execSQL("ALTER TABLE dealer_forms ADD COLUMN userId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE dealer_forms ADD COLUMN depositAmount TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE dealer_forms ADD COLUMN depositMode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE dealer_forms ADD COLUMN depositRefNo TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE dealer_forms ADD COLUMN depositNotes TEXT NOT NULL DEFAULT ''")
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
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
