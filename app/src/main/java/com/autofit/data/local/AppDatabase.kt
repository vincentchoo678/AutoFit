package com.autofit.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.autofit.data.local.converter.AutoFitTypeConverters
import com.autofit.data.local.dao.BodyMeasurementDao
import com.autofit.data.local.dao.ExercisePerformanceDao
import com.autofit.data.local.dao.ExerciseSwapCacheDao
import com.autofit.data.local.dao.MasterExerciseDao
import com.autofit.data.local.dao.ReadinessHistoryDao
import com.autofit.data.local.dao.SavedRoutineDao
import com.autofit.data.local.dao.UserProfileDao
import com.autofit.data.local.dao.WorkoutLogDao
import com.autofit.data.local.entity.BodyMeasurementEntity
import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.ExerciseSwapCacheEntity
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.ReadinessHistoryEntity
import com.autofit.data.local.entity.SavedRoutineEntity
import com.autofit.data.local.entity.UserProfileEntity
import com.autofit.data.local.entity.WorkoutLogEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * exportSchema = true (and a configured schema location in build.gradle)
 * is intentional here — for an FYP report, having versioned JSON schema
 * files under app/schemas/ gives you a clean artifact to cite/screenshot
 * when documenting the data layer, and sets you up properly for Room
 * migrations if the schema changes later.
 */
@Database(
    entities = [
        WorkoutLogEntity::class,
        ExercisePerformanceEntity::class,
        ReadinessHistoryEntity::class,
        MasterExerciseEntity::class,
        ExerciseSwapCacheEntity::class,
        SavedRoutineEntity::class,
        UserProfileEntity::class,
        BodyMeasurementEntity::class
    ],
    version = 8,
    exportSchema = true
)
@TypeConverters(AutoFitTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun workoutLogDao(): WorkoutLogDao
    abstract fun exercisePerformanceDao(): ExercisePerformanceDao
    abstract fun readinessHistoryDao(): ReadinessHistoryDao
    abstract fun masterExerciseDao(): MasterExerciseDao
    abstract fun exerciseSwapCacheDao(): ExerciseSwapCacheDao
    abstract fun savedRoutineDao(): SavedRoutineDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun bodyMeasurementDao(): BodyMeasurementDao

    companion object {
        private const val DATABASE_NAME = "autofit.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saved_routines` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`routineName` TEXT NOT NULL, " +
                        "`routineJson` TEXT NOT NULL, " +
                        "`isActive` INTEGER NOT NULL, " +
                        "`createdAtMillis` INTEGER NOT NULL)"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `user_profile` (" +
                        "`id` INTEGER NOT NULL, " +
                        "`experienceLevel` TEXT NOT NULL, " +
                        "`primaryGoal` TEXT NOT NULL, " +
                        "`daysPerWeek` INTEGER NOT NULL, " +
                        "`equipmentAccess` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Existing rows get '' (bodyweight) here; MasterExerciseSeeder then tags them by name
                // at start-up. Columns are ADDED, never rebuilt, so exercise ids are preserved.
                db.execSQL("ALTER TABLE `master_exercises` ADD COLUMN `requiredEquipment` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `trainingLocation` TEXT NOT NULL DEFAULT 'GYM'")
                // Old rows store the retired preset format; clearing them sends the user through the
                // new setup screen once. Intentional.
                db.execSQL("DELETE FROM `user_profile`")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Nullable, no default: rows logged before v5 simply have no recorded target RIR.
                db.execSQL("ALTER TABLE `exercise_performances` ADD COLUMN `targetRir` REAL")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // New table only: nothing existing is touched, nothing is dropped.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `body_measurements` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`value` REAL NOT NULL, " +
                        "`measuredAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_body_measurements_type_measuredAt` " +
                        "ON `body_measurements` (`type`, `measuredAt`)"
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Origin of existing routines is unknowable (the old code saved generated and hand-built ones the same way).
                db.execSQL("ALTER TABLE `saved_routines` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'UNKNOWN'")
                // Nullable, no foreign key: deleting a routine never touches history.
                db.execSQL("ALTER TABLE `workout_logs` ADD COLUMN `routineId` INTEGER")
                // Legacy workouts belong to the routine that is active right now, so "Last done" stays correct
                // after the upgrade. (No active routine -> the subquery is NULL and they stay unassigned.)
                db.execSQL(
                    "UPDATE `workout_logs` SET `routineId` = " +
                        "(SELECT `id` FROM `saved_routines` WHERE `isActive` = 1 ORDER BY `createdAtMillis` DESC LIMIT 1) " +
                        "WHERE `routineId` IS NULL"
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Every existing exercise is a library exercise. Columns are ADDED, never rebuilt, so ids survive.
                db.execSQL("ALTER TABLE `master_exercises` ADD COLUMN `isCustom` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Every registered migration, in order. The builder below uses exactly this list, and the instrumented
         * migration tests use it too, so a migration that exists but is not registered fails the full-chain test.
         */
        val MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8
        )

        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * @param applicationScope A long-lived CoroutineScope (e.g. from your
         * Application class), used ONLY to run the one-time seed insert in
         * [AutoFitDatabaseCallback.onCreate]. Do not pass a screen/ViewModel
         * scope here — the DB can outlive it.
         */
        fun getInstance(context: Context, applicationScope: CoroutineScope): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context, applicationScope).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context, applicationScope: CoroutineScope): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(*MIGRATIONS)
                .addCallback(AutoFitDatabaseCallback(applicationScope))
                .build()
        }
    }

    /**
     * Pre-populates the Master Exercise List on first database creation. This is the
     * "pre-populated local list for AI hallucination validation" requirement from the spec.
     * Upgraded installs are kept in sync by the start-up call in AutoFitApplication.onCreate.
     */
    private class AutoFitDatabaseCallback(
        private val applicationScope: CoroutineScope
    ) : RoomDatabase.Callback() {

        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            INSTANCE?.let { database ->
                applicationScope.launch {
                    MasterExerciseSeeder.sync(database.masterExerciseDao())
                }
            }
        }
    }
}
