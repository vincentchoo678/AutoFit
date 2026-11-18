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
import com.autofit.data.local.dao.ImportDao
import com.autofit.data.local.dao.MasterExerciseDao
import com.autofit.data.local.dao.RoutineFolderDao
import com.autofit.data.local.dao.ReadinessHistoryDao
import com.autofit.data.local.dao.SavedRoutineDao
import com.autofit.data.local.dao.UserProfileDao
import com.autofit.data.local.dao.WorkoutLogDao
import com.autofit.data.local.entity.BodyMeasurementEntity
import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.ExerciseSwapCacheEntity
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.ReadinessHistoryEntity
import com.autofit.data.local.entity.RoutineFolderEntity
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
        BodyMeasurementEntity::class,
        RoutineFolderEntity::class
    ],
    version = 15,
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
    abstract fun importDao(): ImportDao
    abstract fun routineFolderDao(): RoutineFolderDao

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

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Cardio. Library rows default to STRENGTH; the seed sync tags the new cardio rows on start-up.
                db.execSQL("ALTER TABLE `master_exercises` ADD COLUMN `trackingType` TEXT NOT NULL DEFAULT 'STRENGTH'")
                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `hasPool` INTEGER NOT NULL DEFAULT 0")
                // rirAchieved must become nullable (a cardio log has no RIR) and SQLite cannot drop NOT NULL with
                // ALTER, so the table is rebuilt. Ids are copied unchanged. Room runs migrations with foreign keys
                // off and checks them afterwards, so dropping the old table cannot cascade into other tables.
                db.execSQL(
                    "CREATE TABLE `exercise_performances_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`workoutLogId` INTEGER NOT NULL, " +
                        "`exerciseId` INTEGER NOT NULL, " +
                        "`setNumber` INTEGER NOT NULL, " +
                        "`weightKg` REAL NOT NULL, " +
                        "`reps` INTEGER NOT NULL, " +
                        "`rirAchieved` REAL, " +
                        "`timestampMillis` INTEGER NOT NULL, " +
                        "`targetRir` REAL, " +
                        "`durationSec` INTEGER, " +
                        "`distanceMeters` INTEGER, " +
                        "`effort` TEXT, " +
                        "FOREIGN KEY(`workoutLogId`) REFERENCES `workout_logs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`exerciseId`) REFERENCES `master_exercises`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )"
                )
                db.execSQL(
                    "INSERT INTO `exercise_performances_new` " +
                        "(`id`, `workoutLogId`, `exerciseId`, `setNumber`, `weightKg`, `reps`, `rirAchieved`, `timestampMillis`, `targetRir`) " +
                        "SELECT `id`, `workoutLogId`, `exerciseId`, `setNumber`, `weightKg`, `reps`, `rirAchieved`, `timestampMillis`, `targetRir` " +
                        "FROM `exercise_performances`"
                )
                db.execSQL("DROP TABLE `exercise_performances`")
                db.execSQL("ALTER TABLE `exercise_performances_new` RENAME TO `exercise_performances`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exercise_performances_workoutLogId` ON `exercise_performances` (`workoutLogId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_exercise_performances_exerciseId` ON `exercise_performances` (`exerciseId`)")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_exercise_performances_exerciseId_timestampMillis` " +
                        "ON `exercise_performances` (`exerciseId`, `timestampMillis`)"
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Strong import. Nullable, no default: every existing workout was recorded in AutoFit.
                db.execSQL("ALTER TABLE `workout_logs` ADD COLUMN `importSource` TEXT")
                db.execSQL("ALTER TABLE `workout_logs` ADD COLUMN `importBatchId` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_logs_importBatchId` ON `workout_logs` (`importBatchId`)")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // profile-v2: four experience levels. The old two map so the overload maths stays identical
                // (SOME and CONSISTENT use the same progression tiers as BEGINNER and INTERMEDIATE did).
                db.execSQL("UPDATE `user_profile` SET `experienceLevel` = 'SOME' WHERE `experienceLevel` = 'BEGINNER'")
                db.execSQL("UPDATE `user_profile` SET `experienceLevel` = 'CONSISTENT' WHERE `experienceLevel` = 'INTERMEDIATE'")
                // Existing users have none of these: nullable, no default. Today asks once.
                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `dailyActivity` TEXT")
                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `age` INTEGER")
                db.execSQL("ALTER TABLE `user_profile` ADD COLUMN `gender` TEXT")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // beginner-effort: where each stored RIR came from. Nullable, no default: every existing row is "unknown".
                db.execSQL("ALTER TABLE `exercise_performances` ADD COLUMN `rirSource` TEXT")
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // routine-folders. A new table and one nullable column: no routine, workout or set is touched.
                // Existing routines start in no folder (folderId NULL); there is deliberately no foreign key.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `routine_folders` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "`collapsed` INTEGER NOT NULL DEFAULT 0, " +
                        "`createdAtMillis` INTEGER NOT NULL)"
                )
                db.execSQL("ALTER TABLE `saved_routines` ADD COLUMN `folderId` INTEGER")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // check-in. One nullable column; existing readiness rows keep NULL (no check-in).
                db.execSQL("ALTER TABLE `readiness_history` ADD COLUMN `checkIn` TEXT")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // prescription-accuracy. Two nullable columns; existing sets keep NULL (nothing was recorded).
                db.execSQL("ALTER TABLE `exercise_performances` ADD COLUMN `prescribedWeightKg` REAL")
                db.execSQL("ALTER TABLE `exercise_performances` ADD COLUMN `prescribedReps` INTEGER")
            }
        }

        /**
         * Every registered migration, in order. The builder below uses exactly this list, and the instrumented
         * migration tests use it too, so a migration that exists but is not registered fails the full-chain test.
         */
        val MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15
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
