package com.autofit.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.autofit.data.local.converter.AutoFitTypeConverters
import com.autofit.data.local.dao.ExercisePerformanceDao
import com.autofit.data.local.dao.ExerciseSwapCacheDao
import com.autofit.data.local.dao.MasterExerciseDao
import com.autofit.data.local.dao.ReadinessHistoryDao
import com.autofit.data.local.dao.SavedRoutineDao
import com.autofit.data.local.dao.WorkoutLogDao
import com.autofit.data.local.entity.ExercisePerformanceEntity
import com.autofit.data.local.entity.ExerciseSwapCacheEntity
import com.autofit.data.local.entity.MasterExerciseEntity
import com.autofit.data.local.entity.MasterExerciseSeedData
import com.autofit.data.local.entity.ReadinessHistoryEntity
import com.autofit.data.local.entity.SavedRoutineEntity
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
        SavedRoutineEntity::class
    ],
    version = 2,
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
                .addMigrations(MIGRATION_1_2)
                .addCallback(AutoFitDatabaseCallback(applicationScope))
                .build()
        }
    }

    /**
     * Pre-populates the Master Exercise List exactly once, on first database
     * creation (not on every app launch). This is the "pre-populated local
     * list for AI hallucination validation" requirement from the spec.
     */
    private class AutoFitDatabaseCallback(
        private val applicationScope: CoroutineScope
    ) : RoomDatabase.Callback() {

        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            INSTANCE?.let { database ->
                applicationScope.launch {
                    database.masterExerciseDao().insertAll(MasterExerciseSeedData.seedExercises)
                }
            }
        }
    }
}
