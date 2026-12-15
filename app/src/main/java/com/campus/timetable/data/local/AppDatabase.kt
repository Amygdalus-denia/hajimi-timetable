package com.campus.timetable.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.campus.timetable.data.local.dao.TimetableDao
import com.campus.timetable.data.local.entity.AppSettingsEntity
import com.campus.timetable.data.local.entity.AttendanceRecordEntity
import com.campus.timetable.data.local.entity.BackupSnapshotEntity
import com.campus.timetable.data.local.entity.CourseEntity
import com.campus.timetable.data.local.entity.CourseScheduleEntity
import com.campus.timetable.data.local.entity.OperationHistoryEntity
import com.campus.timetable.data.local.entity.TaskEntity
import com.campus.timetable.data.local.entity.TimetableEntity

@Database(
    entities = [
        TimetableEntity::class,
        CourseEntity::class,
        CourseScheduleEntity::class,
        AttendanceRecordEntity::class,
        TaskEntity::class,
        AppSettingsEntity::class,
        OperationHistoryEntity::class,
        BackupSnapshotEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun timetableDao(): TimetableDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "campus_timetable.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build().also { INSTANCE = it }
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE app_settings ADD COLUMN globalUiAlpha REAL NOT NULL DEFAULT 0.78")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE app_settings ADD COLUMN showRetakeWarning INTEGER NOT NULL DEFAULT 1")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN retakeWarningMinLevel TEXT NOT NULL DEFAULT 'LOW'")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN retakeWarningAlpha REAL NOT NULL DEFAULT 0.78")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN showRiskWarning INTEGER NOT NULL DEFAULT 1")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN riskWarningMinLevel TEXT NOT NULL DEFAULT 'SAFE'")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN riskWarningAlpha REAL NOT NULL DEFAULT 0.78")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN backgroundImageScale REAL NOT NULL DEFAULT 1.0")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN backgroundImageCropPosition TEXT NOT NULL DEFAULT 'CENTER'")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE app_settings ADD COLUMN bottomBarAlpha REAL NOT NULL DEFAULT 0.82")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN weekHeaderAlpha REAL NOT NULL DEFAULT 0.82")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN popupMenuAlpha REAL NOT NULL DEFAULT 0.92")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE app_settings ADD COLUMN taskCardAlpha REAL NOT NULL DEFAULT 0.9")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN taskCardColorHex TEXT NOT NULL DEFAULT '#EAF2FF'")
                database.execSQL("ALTER TABLE app_settings ADD COLUMN scheduleTaskCardAlpha REAL NOT NULL DEFAULT 0.82")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE app_settings ADD COLUMN scheduleTextColorMode TEXT NOT NULL DEFAULT 'BLACK'")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE app_settings SET weekHeaderAlpha = 0.48 WHERE weekHeaderAlpha = 0.82")
                db.execSQL("UPDATE app_settings SET bottomBarAlpha = 0.56 WHERE bottomBarAlpha = 0.82")
            }
        }
    }
}
