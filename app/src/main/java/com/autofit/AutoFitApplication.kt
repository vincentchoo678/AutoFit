package com.autofit

import android.app.Application
import com.autofit.data.ai.ClaudeAiClient
import com.autofit.data.ai.ExerciseSwapEngine
import com.autofit.data.ai.RoutinePayloadBuilder
import com.autofit.data.healthconnect.HealthConnectManager
import com.autofit.data.local.AppDatabase
import com.autofit.data.repository.CloudAiRepositoryImpl
import com.autofit.data.repository.MasterExerciseRepositoryImpl
import com.autofit.data.repository.ReadinessRepositoryImpl
import com.autofit.data.repository.RoutineRepositoryImpl
import com.autofit.data.repository.WorkoutRepositoryImpl
import com.autofit.domain.repository.CloudAiRepository
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.validation.ValidateExerciseNameUseCase
import com.autofit.domain.validation.ValidateGeneratedRoutineUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Register this in AndroidManifest.xml:
 *   <application android:name=".AutoFitApplication" ... >
 *
 * Wiring here is deliberately manual (no Hilt/Koin) to keep the FYP build
 * simple and the dependency graph easy to explain in your report. If the
 * app grows past a handful of repositories/use cases, migrating this to
 * Hilt is a clean, well-documented next step — flag it as a "future work"
 * item rather than a gap, since manual DI at this scale is a legitimate
 * choice, not a shortcut.
 */
class AutoFitApplication : Application() {

    /**
     * Long-lived scope tied to the application's process lifetime.
     * Used ONLY for AppDatabase's one-time Master Exercise List seed
     * insert (see AutoFitDatabaseCallback.onCreate). Do not reuse this
     * scope for repository calls or UI-triggered work — those should use
     * viewModelScope or a scope tied to a narrower lifecycle.
     */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(this, applicationScope)
    }

    val rhrDataSource: RhrDataSource by lazy {
        HealthConnectManager(applicationContext)
    }

    val readinessRepository: ReadinessRepository by lazy {
        ReadinessRepositoryImpl(
            readinessHistoryDao = database.readinessHistoryDao()
        )
    }

    val workoutRepository: WorkoutRepository by lazy {
        WorkoutRepositoryImpl(
            workoutLogDao = database.workoutLogDao(),
            exercisePerformanceDao = database.exercisePerformanceDao(),
            masterExerciseDao = database.masterExerciseDao(),
            readinessRepository = readinessRepository
        )
    }

    val masterExerciseRepository: MasterExerciseRepository by lazy {
        MasterExerciseRepositoryImpl(
            masterExerciseDao = database.masterExerciseDao()
        )
    }

    val routineRepository: RoutineRepository by lazy {
        RoutineRepositoryImpl(savedRoutineDao = database.savedRoutineDao())
    }

    // --- Cloud AI layer ---
    // ClaudeAiClient reads BuildConfig.CLAUDE_API_KEY internally (see its
    // own doc comment for the required build.gradle / local.properties setup).
    private val aiClient by lazy { ClaudeAiClient() }

    private val routinePayloadBuilder by lazy {
        RoutinePayloadBuilder(
            workoutRepository = workoutRepository,
            masterExerciseRepository = masterExerciseRepository
        )
    }

    private val validateExerciseName by lazy {
        ValidateExerciseNameUseCase(masterExerciseRepository = masterExerciseRepository)
    }

    private val validateGeneratedRoutine by lazy {
        ValidateGeneratedRoutineUseCase(validateExerciseName = validateExerciseName)
    }

    private val exerciseSwapEngine by lazy {
        ExerciseSwapEngine(
            swapCacheDao = database.exerciseSwapCacheDao(),
            masterExerciseRepository = masterExerciseRepository,
            aiClient = aiClient
        )
    }

    val cloudAiRepository: CloudAiRepository by lazy {
        CloudAiRepositoryImpl(
            aiClient = aiClient,
            payloadBuilder = routinePayloadBuilder,
            validateGeneratedRoutine = validateGeneratedRoutine,
            exerciseSwapEngine = exerciseSwapEngine
        )
    }

    override fun onCreate() {
        super.onCreate()
    }
}
