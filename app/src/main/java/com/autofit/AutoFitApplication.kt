package com.autofit

import android.app.Application
import com.autofit.data.ai.ClaudeAiClient
import com.autofit.data.ai.ClaudeSwapAiService
import com.autofit.data.ai.RoutinePayloadBuilder
import com.autofit.data.healthconnect.HealthConnectManager
import com.autofit.data.local.AppDatabase
import com.autofit.data.local.MasterExerciseSeeder
import com.autofit.data.repository.CloudAiRepositoryImpl
import com.autofit.data.repository.MasterExerciseRepositoryImpl
import com.autofit.data.repository.ProfileRepositoryImpl
import com.autofit.data.repository.ReadinessRepositoryImpl
import com.autofit.data.repository.RoutineRepositoryImpl
import com.autofit.data.repository.SwapCacheRepositoryImpl
import com.autofit.domain.swap.SuggestExerciseSwapUseCase
import com.autofit.data.repository.WorkoutRepositoryImpl
import com.autofit.domain.repository.CloudAiRepository
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.validation.ValidateExerciseNameUseCase
import com.autofit.domain.validation.ValidateGeneratedRoutineUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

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
     * Used ONLY for Master Exercise List seeding/sync (AutoFitDatabaseCallback.onCreate
     * and the start-up MasterExerciseSeeder.sync in onCreate below). Do not reuse this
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

    /** Debug test tooling only; lazy, so it costs nothing unless the debug card is used. */
    val debugRhrSeeder: com.autofit.data.healthconnect.DebugRhrSeeder by lazy {
        com.autofit.data.healthconnect.DebugRhrSeeder(applicationContext)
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

    /** Demo mode scenario store: debug builds only (null in release, so the Settings section and banner never exist). */
    val demoScenarioStore: com.autofit.data.settings.DemoScenarioStore? by lazy {
        if (BuildConfig.DEBUG) {
            com.autofit.data.settings.DemoScenarioStore(
                getSharedPreferences(com.autofit.data.settings.DemoScenarioStore.FILE_NAME, MODE_PRIVATE)
            )
        } else {
            null
        }
    }

    // ---- Account (google-signin spec). Firebase holds only the account; local training data is never uploaded.

    /** Debug builds only (null in release): the fake signed-in user for tests, Maestro and demo mode (addendum A4). */
    val fakeAuthSwitch: com.autofit.data.auth.FakeAuthSwitch? by lazy {
        if (BuildConfig.DEBUG) com.autofit.data.auth.SharedPreferencesFakeAuthSwitch(this) else null
    }

    val authRepository: com.autofit.domain.auth.AuthRepository by lazy {
        val firebase = com.autofit.data.auth.FirebaseAuthRepository(clearGoogleCredentialState = { googleSignInLauncher.clearState(this) })
        fakeAuthSwitch?.let { com.autofit.data.auth.DebugSwitchingAuthRepository(firebase, it) } ?: firebase
    }

    val googleSignInLauncher: com.autofit.data.auth.GoogleSignInLauncher by lazy { com.autofit.data.auth.GoogleSignInLauncher() }

    val localDataEraser: com.autofit.domain.auth.LocalDataEraser by lazy { com.autofit.data.auth.AndroidLocalDataEraser(this) }

    /** Settings > Demo mode preview table (debug UI only; reads, never saves). */
    val loadScenarioPreview: com.autofit.domain.readiness.LoadScenarioPreviewUseCase by lazy {
        com.autofit.domain.readiness.LoadScenarioPreviewUseCase(
            routineRepository, historyRepository, workoutRepository, masterExerciseRepository, profileRepository, settingsRepository
        )
    }

    /** Release gets ReadinessSignalOverride.None: real signals only. */
    private val readinessOverride: com.autofit.domain.readiness.ReadinessSignalOverride by lazy {
        com.autofit.data.settings.demoOverrideFor(BuildConfig.DEBUG) { demoScenarioStore }
    }

    /** Automatic readiness: gathers RHR + last-session RIR itself and never saves (see FinishWorkoutUseCase). */
    val assessReadiness: com.autofit.domain.readiness.AssessReadinessUseCase by lazy {
        com.autofit.domain.readiness.AssessReadinessUseCase(
            rhrDataSource, workoutRepository, readinessRepository, override = readinessOverride,
            checkInStore = checkInStore
        )
    }

    /** Today's check-in answer (date + value); copied into readiness_history when a workout finishes. */
    val checkInStore: com.autofit.domain.readiness.CheckInStore by lazy {
        com.autofit.data.settings.SharedPreferencesCheckInStore(
            getSharedPreferences(com.autofit.data.settings.SharedPreferencesCheckInStore.FILE_NAME, MODE_PRIVATE)
        )
    }

    val resolveUnfinishedWorkout: com.autofit.domain.workout.ResolveUnfinishedWorkoutUseCase by lazy {
        com.autofit.domain.workout.ResolveUnfinishedWorkoutUseCase(workoutRepository)
    }

    val saveUnfinishedWorkout: com.autofit.domain.workout.SaveUnfinishedWorkoutUseCase by lazy {
        com.autofit.domain.workout.SaveUnfinishedWorkoutUseCase(workoutRepository, readinessRepository, assessReadiness, readinessOverride)
    }

    val finishWorkout: com.autofit.domain.workout.FinishWorkoutUseCase by lazy {
        com.autofit.domain.workout.FinishWorkoutUseCase(workoutRepository, readinessRepository, readinessOverride)
    }

    val customExerciseManager: com.autofit.domain.exercise.CustomExerciseManager by lazy {
        com.autofit.domain.exercise.CustomExerciseManager(masterExerciseRepository, routineRepository)
    }

    val settingsRepository: com.autofit.domain.settings.SettingsRepository by lazy {
        com.autofit.data.settings.SharedPreferencesSettingsRepository(
            getSharedPreferences(com.autofit.data.settings.SharedPreferencesSettingsRepository.FILE_NAME, MODE_PRIVATE)
        )
    }

    val importRepository: com.autofit.domain.importing.ImportRepository by lazy {
        com.autofit.data.repository.ImportRepositoryImpl(
            database.importDao(),
            getSharedPreferences(com.autofit.data.repository.ImportRepositoryImpl.FILE_NAME, MODE_PRIVATE)
        )
    }

    val sessionFlexStore: com.autofit.domain.workout.SessionFlexStore by lazy {
        com.autofit.data.settings.SharedPreferencesSessionFlexStore(
            getSharedPreferences(com.autofit.data.settings.SharedPreferencesSessionFlexStore.FILE_NAME, MODE_PRIVATE)
        )
    }

    val plateauSnoozeStore: com.autofit.domain.workout.PlateauSnoozeStore by lazy {
        com.autofit.data.settings.SharedPreferencesPlateauSnoozeStore(
            getSharedPreferences(com.autofit.data.settings.SharedPreferencesPlateauSnoozeStore.FILE_NAME, MODE_PRIVATE)
        )
    }

    // --- Rest-timer notification: one shared timer state, a foreground tracker, and the notifier the ViewModel uses ---
    val restTimerHolder = com.autofit.domain.workout.RestTimerHolder()

    val appForeground = com.autofit.presentation.workout.rest.AppForeground()

    val restNotifier: com.autofit.presentation.workout.rest.RestNotifier by lazy {
        com.autofit.presentation.workout.rest.AndroidRestNotifier(this, restTimerHolder, appForeground)
    }

    val historyRepository: com.autofit.domain.history.HistoryRepository by lazy {
        com.autofit.data.repository.HistoryRepositoryImpl(database.workoutLogDao(), database.masterExerciseDao())
    }

    val measurementRepository: com.autofit.domain.measurements.MeasurementRepository by lazy {
        com.autofit.data.repository.MeasurementRepositoryImpl(database.bodyMeasurementDao())
    }

    val masterExerciseRepository: MasterExerciseRepository by lazy {
        MasterExerciseRepositoryImpl(
            masterExerciseDao = database.masterExerciseDao(),
            exercisePerformanceDao = database.exercisePerformanceDao()
        )
    }

    val routineRepository: RoutineRepository by lazy {
        RoutineRepositoryImpl(savedRoutineDao = database.savedRoutineDao(), routineFolderDao = database.routineFolderDao())
    }

    val profileRepository: ProfileRepository by lazy {
        ProfileRepositoryImpl(userProfileDao = database.userProfileDao())
    }

    // --- Cloud AI layer ---
    // api-proxy spec §2: the proxy with the user's Firebase ID token, unless a debug build opts into the direct key
    // (USE_DIRECT_KEY=true in local.properties). No token (signed out, debug fake user) means no call.
    private val aiClient by lazy {
        ClaudeAiClient(
            transport = com.autofit.data.ai.selectAiTransport(
                isDebug = BuildConfig.DEBUG,
                useDirectKey = BuildConfig.USE_DIRECT_KEY,
                apiKey = BuildConfig.CLAUDE_API_KEY,
                baseUrl = BuildConfig.AI_BASE_URL,
                idToken = { forceRefresh ->
                    (authRepository.idToken(forceRefresh) as? com.autofit.domain.auth.AuthResult.Success)?.value
                }
            )
        )
    }

    /** NFR-02 token log: debug builds only (null in release, so nothing is ever written there). */
    val aiUsageLog: com.autofit.data.ai.AiUsageLog? by lazy {
        if (BuildConfig.DEBUG) com.autofit.data.ai.AiUsageLog(java.io.File(filesDir, "ai_usage.csv")) else null
    }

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

    // Swap: local candidate selection + cache-first + guardrail live in the use case; the AI only chooses.
    val suggestExerciseSwap: SuggestExerciseSwapUseCase by lazy {
        SuggestExerciseSwapUseCase(
            cache = SwapCacheRepositoryImpl(database.exerciseSwapCacheDao(), masterExerciseRepository),
            ai = ClaudeSwapAiService(aiClient, aiUsageLog)
        )
    }

    private val cloudAiRepositoryImpl: CloudAiRepositoryImpl by lazy {
        CloudAiRepositoryImpl(
            aiClient = aiClient,
            payloadBuilder = routinePayloadBuilder,
            validateGeneratedRoutine = validateGeneratedRoutine,
            usageLog = aiUsageLog
        )
    }

    val cloudAiRepository: CloudAiRepository get() = cloudAiRepositoryImpl

    /**
     * Debug-only AI evaluation (Settings > Debug). Null in release, so the button never exists there. It uses the same
     * pipeline instance as normal generation but never saves anything; it only reads the exercise library.
     */
    val aiEvaluation: com.autofit.domain.evaluation.RunAiEvaluationUseCase? by lazy {
        if (BuildConfig.DEBUG) {
            com.autofit.domain.evaluation.RunAiEvaluationUseCase(cloudAiRepositoryImpl, masterExerciseRepository)
        } else {
            null
        }
    }

    val aiEvaluationWriter: com.autofit.domain.evaluation.EvaluationReportWriter? by lazy {
        if (BuildConfig.DEBUG) com.autofit.data.evaluation.AiEvaluationWriter(filesDir) else null
    }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) enableStrictModeLogging()
        com.autofit.presentation.workout.rest.RestNotifications.createChannels(this)
        registerActivityLifecycleCallbacks(appForeground)
        // Coming back to the app clears a "Rest over" alert.
        applicationScope.launch {
            appForeground.inForeground.collect { if (it) restNotifier.dismissAlert() }
        }
        // Runs every start (not just first install) so upgraded installs receive new library
        // exercises and requiredEquipment tags. Idempotent and id-preserving; see MasterExerciseSeeder.
        applicationScope.launch {
            MasterExerciseSeeder.sync(database.masterExerciseDao())
        }
    }

    /**
     * DEBUG ONLY (final-audit 2.1): surfaces main-thread disk/network work and leaked closeables/SQLite objects/
     * activities in logcat (tag "StrictMode"). penaltyLog only, never penaltyDeath: it is evidence, not a crash switch.
     */
    private fun enableStrictModeLogging() {
        android.os.StrictMode.setThreadPolicy(
            android.os.StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build()
        )
        android.os.StrictMode.setVmPolicy(
            android.os.StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedSqlLiteObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build()
        )
    }
}
