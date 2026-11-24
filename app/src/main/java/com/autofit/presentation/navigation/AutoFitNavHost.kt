package com.autofit.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import com.autofit.domain.workout.StartDecision
import com.autofit.domain.workout.UnfinishedWorkout
import com.autofit.domain.workout.startDecision
import com.autofit.presentation.common.format.plural
import com.autofit.presentation.common.ui.TextAction
import com.autofit.presentation.theme.AutoFitTheme
import com.autofit.presentation.workout.resumePlannedExercises
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.autofit.AutoFitApplication
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.UserProfile
import com.autofit.presentation.history.ExerciseProgressScreen
import com.autofit.presentation.history.ExerciseProgressViewModel
import com.autofit.presentation.history.HistoryScreen
import com.autofit.presentation.history.HistoryViewModel
import com.autofit.presentation.history.WorkoutDetailScreen
import com.autofit.presentation.history.WorkoutDetailViewModel
import com.autofit.domain.measurements.MeasurementType
import com.autofit.presentation.settings.SettingsScreen
import com.autofit.presentation.settings.SettingsViewModel
import com.autofit.presentation.library.ExerciseDetailScreen
import com.autofit.presentation.library.ExerciseDetailViewModel
import com.autofit.presentation.library.LibraryScreen
import com.autofit.presentation.library.LibraryViewModel
import com.autofit.presentation.measurements.MeasurementDetailScreen
import com.autofit.presentation.measurements.MeasurementDetailViewModel
import com.autofit.presentation.measurements.MeasurementsScreen
import com.autofit.presentation.measurements.MeasurementsViewModel
import com.autofit.presentation.profile.HowAiScreen
import com.autofit.presentation.profile.ProfileHubScreen
import com.autofit.presentation.profile.ProfileHubViewModel
import com.autofit.presentation.profile.ProfileSetupScreen
import com.autofit.presentation.today.TodayScreen
import com.autofit.presentation.today.TodayViewModel
import com.autofit.presentation.profile.ProfileViewModel
import com.autofit.presentation.readiness.ReadinessScreen
import com.autofit.presentation.readiness.ReadinessViewModel
import com.autofit.presentation.routine.GenerateScreen
import com.autofit.presentation.routine.RoutineEditorScreen
import com.autofit.presentation.routine.RoutineEditorViewModel
import com.autofit.presentation.routine.RoutineSelectionScreen
import com.autofit.presentation.routine.RoutineViewModel
import com.autofit.presentation.workout.EditWorkoutScreen
import com.autofit.presentation.workout.EditWorkoutViewModel
import com.autofit.presentation.workout.PlannedExercise
import com.autofit.presentation.workout.VibratorRestAlert
import com.autofit.presentation.workout.WorkoutScreen
import com.autofit.presentation.workout.WorkoutSummaryScreen
import com.autofit.presentation.workout.WorkoutSummaryViewModel
import com.autofit.presentation.workout.WorkoutViewModel
import com.autofit.domain.auth.AuthState
import com.autofit.domain.auth.StartDestination
import com.autofit.domain.auth.decideStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private object AutoFitRoutes {
    const val GATE = "gate"
    const val TODAY = "today"
    const val HISTORY = "history"
    const val PROFILE_HUB = "profile_hub"
    const val HOW_AI = "how_ai"
    const val ACCOUNT = "account"
    const val MEASUREMENTS = "measurements"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val IMPORT = "import_history"
    const val ARG_LIBRARY_EXERCISE_ID = "libraryExerciseId"
    const val LIBRARY_DETAIL_PATTERN = "library_exercise/{$ARG_LIBRARY_EXERCISE_ID}"
    fun libraryExercise(id: Long) = "library_exercise/$id"
    const val MEASUREMENT_DETAIL = "measurement_detail"
    const val ARG_MEASUREMENT_TYPE = "measurementType"
    const val MEASUREMENT_DETAIL_PATTERN = "$MEASUREMENT_DETAIL/{$ARG_MEASUREMENT_TYPE}"
    fun measurementDetail(type: String) = "$MEASUREMENT_DETAIL/$type"

    const val WORKOUT_DETAIL = "workout_detail"
    const val ARG_DETAIL_ID = "detailWorkoutId"
    const val WORKOUT_DETAIL_PATTERN = "$WORKOUT_DETAIL/{$ARG_DETAIL_ID}"
    fun workoutDetail(id: Long) = "$WORKOUT_DETAIL/$id"

    // Edit workout: a finished workout re-opened in the Workout screen. No bottom bar (like a live workout).
    const val WORKOUT_EDIT = "workout_edit"
    const val ARG_EDIT_ID = "editWorkoutId"
    const val WORKOUT_EDIT_PATTERN = "$WORKOUT_EDIT/{$ARG_EDIT_ID}"
    fun workoutEdit(id: Long) = "$WORKOUT_EDIT/$id"
    /** Set on the detail screen's back-stack entry by a saved edit, so it can say "Workout updated". */
    const val KEY_WORKOUT_UPDATED = "workout_updated"

    const val EXERCISE_PROGRESS = "exercise_progress"
    const val ARG_EXERCISE_ID = "exerciseId"
    const val EXERCISE_PROGRESS_PATTERN = "$EXERCISE_PROGRESS/{$ARG_EXERCISE_ID}"
    fun exerciseProgress(id: Long) = "$EXERCISE_PROGRESS/$id"
    const val PROFILE = "profile"
    const val READINESS = "readiness"
    const val ROUTINE_SELECTION = "routine_selection"
    const val GENERATE = "generate"
    const val WORKOUT = "workout"

    const val ARG_EDITOR_MODE = "mode"
    const val EDITOR_MODE_NEW = "new"
    const val EDITOR_MODE_EDIT = "edit"
    /** A NEW routine that starts from the unsaved draft built by "From my history". */
    const val EDITOR_MODE_HISTORY = "history"
    /** "Build from your history": pick workout names (local, no AI). */
    const val HISTORY_ROUTINE_PICK = "history_routine_pick"
    const val ARG_EDITOR_ROUTINE_ID = "editorRoutineId"
    const val ROUTINE_EDITOR_PATTERN = "routine_editor/{$ARG_EDITOR_MODE}/{$ARG_EDITOR_ROUTINE_ID}"
    /** [routineId] is -1 for a new routine. */
    fun routineEditor(mode: String, routineId: Long = -1L) = "routine_editor/$mode/$routineId"

    const val ARG_WORKOUT_ID = "workoutId"
    const val WORKOUT_SUMMARY_PATTERN = "workout_summary/{$ARG_WORKOUT_ID}"
    fun workoutSummary(workoutId: Long) = "workout_summary/$workoutId"

    const val ARG_AUTO_REGENERATE = "autoRegenerate"
    /** Optional arg, so plain navigate(ROUTINE_SELECTION) still matches with autoRegenerate = false. */
    const val ROUTINE_SELECTION_PATTERN = "$ROUTINE_SELECTION?$ARG_AUTO_REGENERATE={$ARG_AUTO_REGENERATE}"
    fun routineSelection(autoRegenerate: Boolean) = "$ROUTINE_SELECTION?$ARG_AUTO_REGENERATE=$autoRegenerate"

    const val ARG_AUTO_START = "autoStart"
    const val ARG_ACTIVATE = "activate"
    const val GENERATE_PATTERN = "$GENERATE?$ARG_AUTO_START={$ARG_AUTO_START}&$ARG_ACTIVATE={$ARG_ACTIVATE}"
    fun generate(autoStart: Boolean, activate: Boolean) = "$GENERATE?$ARG_AUTO_START=$autoStart&$ARG_ACTIVATE=$activate"
    const val KEY_AUTO_START_CONSUMED = "autoStartConsumed"

    /** savedStateHandle key marking autoRegenerate as consumed (survives recomposition and process death). */
    const val KEY_AUTO_REGENERATE_CONSUMED = "autoRegenerateConsumed"
}

/** Separates "Room hasn't answered yet" from "no profile saved", so the gate never flashes the wrong screen. */
private sealed interface ProfileLoadState {
    data object Loading : ProfileLoadState
    data object Missing : ProfileLoadState
    data class Loaded(val profile: UserProfile) : ProfileLoadState
}

/** Carries the resolved workout payload from Routine Selection to Workout Execution — see the class doc comment below for why this isn't passed as a nav argument. */
private data class PendingWorkout(
    val routineId: Long?,
    val routineDayName: String,
    val plannedExercises: List<PlannedExercise>,
    val experienceLevel: ExperienceLevel,
    /** Quick workout: open the Add exercises picker straight away. */
    val openPickerOnStart: Boolean = false,
    /** Non-null = rebuild this interrupted workout instead of starting a new one. */
    val resumeWorkoutId: Long? = null
)

/**
 * Requires the `androidx.navigation:navigation-compose` dependency.
 *
 * WHY [PendingWorkout] IS `remember`ED HERE INSTEAD OF PASSED AS A NAV ARG:
 * Compose Navigation route arguments are meant for primitives (String/Int/
 * Bool) or Parcelable/Serializable types with custom NavType setup. The
 * Workout screen needs a `List<PlannedExercise>` containing fully-resolved
 * `MasterExercise` objects — serializing that through nav args means
 * writing custom NavType/JSON (de)serialization for not much benefit at
 * FYP scope. Instead, the resolved payload is lifted to `remember`ed state
 * at this NavHost's level (the nearest common ancestor of both routes),
 * set by RoutineSelectionScreen's callback, and read by the Workout route.
 * This is a standard, well-understood pattern for passing complex objects
 * between Compose destinations without a nav-graph-scoped ViewModel (which
 * would need Hilt to do cleanly).
 */
@Composable
fun AutoFitNavHost(
    navController: NavHostController = rememberNavController(),
    modifier: Modifier = Modifier
) {
    val application = LocalContext.current.applicationContext as AutoFitApplication
    var pendingWorkout by remember { mutableStateOf<PendingWorkout?>(null) }
    // The unsaved routine built by "From my history", handed from the pick screen to the editor. If it is gone (process
    // death) the editor simply opens blank.
    var historyDraft by remember { mutableStateOf<com.autofit.domain.model.GeneratedRoutine?>(null) }

    val profileFlow = remember {
        application.profileRepository.observeProfile().map { profile ->
            if (profile == null) ProfileLoadState.Missing else ProfileLoadState.Loaded(profile)
        }
    }
    val profileState by profileFlow.collectAsStateWithLifecycle(initialValue = ProfileLoadState.Loading)

    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val selectedTab = tabForRoute(currentRoute)

    // Each tab keeps its own back stack. Back on a tab root returns to Today (the base of the stack),
    // and back on Today exits the app.
    fun navigateToTab(tab: MainTab) {
        navController.navigate(tabRoute(tab)) {
            popUpTo(AutoFitRoutes.TODAY) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Tapping the tab you are already on returns to that tab's root (detail screens belong to their tab, so a plain
    // navigateToTab would keep them). If the root is not on the stack (e.g. exercise progress opened from Today's PBs),
    // fall back to the normal tab switch.
    // [selected] is a parameter on purpose: a `::onTabTapped` reference to a local function that read `selectedTab` was
    // memoized by Compose and kept seeing the first value (found on the emulator), so the caller passes it in a lambda.
    fun onTabTapped(tab: MainTab, selected: MainTab) {
        if (tab == selected && navController.popBackStack(tabPopRoute(tab), inclusive = false)) return
        navigateToTab(tab)
    }

    // Same tab switch as navigateToTab, but carrying autoRegenerate. restoreState is false on purpose: a restored
    // Routine stack could bring back an old entry without the argument, so generation would never start.
    fun navigateToRoutineTabAndRegenerate() {
        navController.navigate(AutoFitRoutes.routineSelection(autoRegenerate = true)) {
            popUpTo(AutoFitRoutes.TODAY) { saveState = true }
            launchSingleTop = true
            restoreState = false
        }
    }

    // Only one unfinished workout can exist: starting another one first asks what to do with it.
    val scope = rememberCoroutineScope()
    var startConflict by remember { mutableStateOf<Pair<UnfinishedWorkout, PendingWorkout>?>(null) }

    fun openWorkout(p: PendingWorkout) {
        pendingWorkout = p
        navController.navigate(AutoFitRoutes.WORKOUT)
    }

    fun requestStart(p: PendingWorkout) {
        scope.launch {
            val unfinished = application.workoutRepository.getUnfinishedWorkout()
            // Resuming is the one start that is allowed while a workout is unfinished.
            if (startDecision(unfinished, isResume = p.resumeWorkoutId != null) == StartDecision.START_NOW) openWorkout(p)
            else if (unfinished != null) startConflict = unfinished to p
        }
    }

    startConflict?.let { (unfinished, wanted) ->
        AlertDialog(
            onDismissRequest = { startConflict = null },
            containerColor = AutoFitTheme.colors.Surface,
            title = { Text("You have a workout in progress") },
            text = { Text("${unfinished.dayName}, ${plural(unfinished.setCount, "set", "sets")} logged.") },
            confirmButton = {
                TextAction("Resume", onClick = {
                    startConflict = null
                    scope.launch {
                        val planned = resumePlannedExercises(unfinished, application.routineRepository, application.masterExerciseRepository)
                        openWorkout(
                            PendingWorkout(unfinished.routineId, unfinished.dayName, planned, wanted.experienceLevel, resumeWorkoutId = unfinished.id)
                        )
                    }
                })
            },
            dismissButton = {
                Row {
                    TextAction("Cancel", onClick = { startConflict = null })
                    TextAction("Discard and start new", color = AutoFitTheme.colors.Fatigued, onClick = {
                        startConflict = null
                        scope.launch {
                            application.workoutRepository.discardWorkout(unfinished.id)
                            openWorkout(wanted)
                        }
                    })
                }
            }
        )
    }

    Column(modifier) {
    NavHost(
        navController = navController,
        startDestination = AutoFitRoutes.GATE,
        modifier = Modifier.weight(1f)
    ) {
        composable(AutoFitRoutes.TODAY) {
            val viewModel: TodayViewModel = viewModel(
                factory = TodayViewModel.Factory(
                    assessReadiness = application.assessReadiness,
                    rhrDataSource = application.rhrDataSource,
                    historyRepository = application.historyRepository,
                    routineRepository = application.routineRepository,
                    profileRepository = application.profileRepository,
                    measurementRepository = application.measurementRepository,
                    masterExerciseRepository = application.masterExerciseRepository,
                    workoutRepository = application.workoutRepository,
                    resolveUnfinished = application.resolveUnfinishedWorkout,
                    saveUnfinished = application.saveUnfinishedWorkout,
                    checkInStore = application.checkInStore,
                    readinessRepository = application.readinessRepository,
                    plateauSnoozeStore = application.plateauSnoozeStore,
                    settingsRepository = application.settingsRepository
                )
            )
            val experience = (profileState as? ProfileLoadState.Loaded)?.profile?.experienceLevel
            TodayScreen(
                viewModel = viewModel,
                onOpenReadiness = { navController.navigate(AutoFitRoutes.READINESS) },
                onStartWorkout = { p ->
                    // Same hand-over as the Routine screen: stage the payload, then open the workout.
                    requestStart(
                        PendingWorkout(
                            p.routineId, p.dayName, p.exercises, experience ?: ExperienceLevel.SOME,
                            resumeWorkoutId = p.resumeWorkoutId
                        )
                    )
                },
                onStartEmptyWorkout = {
                    requestStart(PendingWorkout(null, "Quick workout", emptyList(), experience ?: ExperienceLevel.SOME, openPickerOnStart = true))
                },
                onChooseAnotherDay = { navigateToTab(MainTab.ROUTINE) },
                onOpenMeasurements = { navController.navigate(AutoFitRoutes.MEASUREMENTS) },
                onOpenExercise = { navController.navigate(AutoFitRoutes.exerciseProgress(it)) }
            )
        }

        composable(AutoFitRoutes.PROFILE_HUB) {
            val viewModel: ProfileHubViewModel = viewModel(
                factory = ProfileHubViewModel.Factory(application.profileRepository, application.rhrDataSource)
            )
            val accountVm: com.autofit.presentation.auth.AccountViewModel = viewModel(
                factory = com.autofit.presentation.auth.AccountViewModel.Factory(application.authRepository, application.localDataEraser)
            )
            val accountState by accountVm.state.collectAsStateWithLifecycle()
            ProfileHubScreen(
                viewModel = viewModel,
                onEditProfile = { navController.navigate(AutoFitRoutes.PROFILE) },
                onOpenHealthConnect = { navController.navigate(AutoFitRoutes.READINESS) },
                onOpenMeasurements = { navController.navigate(AutoFitRoutes.MEASUREMENTS) },
                onOpenHowAi = { navController.navigate(AutoFitRoutes.HOW_AI) },
                onOpenLibrary = { navController.navigate(AutoFitRoutes.LIBRARY) },
                onOpenSettings = { navController.navigate(AutoFitRoutes.SETTINGS) },
                onOpenImport = { navController.navigate(AutoFitRoutes.IMPORT) },
                user = accountState.user,
                onOpenAccount = { navController.navigate(AutoFitRoutes.ACCOUNT) },
                onSignOut = accountVm::askSignOut,
                accountDialogs = { com.autofit.presentation.auth.AccountDialogs(accountVm, application.googleSignInLauncher::getIdToken) }
            )
        }

        composable(AutoFitRoutes.ACCOUNT) {
            val accountVm: com.autofit.presentation.auth.AccountViewModel = viewModel(
                factory = com.autofit.presentation.auth.AccountViewModel.Factory(application.authRepository, application.localDataEraser)
            )
            com.autofit.presentation.auth.AccountScreen(
                accountVm, application.googleSignInLauncher::getIdToken, onBack = { navController.popBackStack() }
            )
        }

        composable(AutoFitRoutes.HISTORY) {
            val viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory(application.historyRepository))
            HistoryScreen(
                viewModel = viewModel,
                onOpenWorkout = { navController.navigate(AutoFitRoutes.workoutDetail(it)) },
                onGoToRoutine = { navigateToTab(MainTab.ROUTINE) },
                onEditWorkout = { navController.navigate(AutoFitRoutes.workoutEdit(it)) }
            )
        }

        composable(
            route = AutoFitRoutes.WORKOUT_DETAIL_PATTERN,
            arguments = listOf(navArgument(AutoFitRoutes.ARG_DETAIL_ID) { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong(AutoFitRoutes.ARG_DETAIL_ID) ?: -1L
            val viewModel: WorkoutDetailViewModel = viewModel(
                factory = WorkoutDetailViewModel.Factory(id, application.historyRepository)
            )
            // A saved edit sets this flag on this entry; the screen shows "Workout updated" once and clears it.
            val updated by entry.savedStateHandle.getStateFlow(AutoFitRoutes.KEY_WORKOUT_UPDATED, false).collectAsStateWithLifecycle()
            WorkoutDetailScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenExercise = { navController.navigate(AutoFitRoutes.exerciseProgress(it)) },
                onEdit = { navController.navigate(AutoFitRoutes.workoutEdit(id)) },
                showUpdated = updated,
                onUpdatedShown = { entry.savedStateHandle[AutoFitRoutes.KEY_WORKOUT_UPDATED] = false }
            )
        }

        composable(
            route = AutoFitRoutes.WORKOUT_EDIT_PATTERN,
            arguments = listOf(navArgument(AutoFitRoutes.ARG_EDIT_ID) { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong(AutoFitRoutes.ARG_EDIT_ID) ?: -1L
            val viewModel: EditWorkoutViewModel = viewModel(
                factory = EditWorkoutViewModel.Factory(
                    workoutId = id,
                    workoutRepository = application.workoutRepository,
                    historyRepository = application.historyRepository,
                    masterExerciseRepository = application.masterExerciseRepository,
                    profileRepository = application.profileRepository,
                    settingsRepository = application.settingsRepository,
                    customExercises = application.customExerciseManager
                )
            )
            EditWorkoutScreen(
                viewModel = viewModel,
                onSaved = {
                    navController.previousBackStackEntry?.savedStateHandle?.set(AutoFitRoutes.KEY_WORKOUT_UPDATED, true)
                    navController.popBackStack()
                },
                onLeave = { navController.popBackStack() }
            )
        }

        composable(
            route = AutoFitRoutes.EXERCISE_PROGRESS_PATTERN,
            arguments = listOf(navArgument(AutoFitRoutes.ARG_EXERCISE_ID) { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong(AutoFitRoutes.ARG_EXERCISE_ID) ?: -1L
            val viewModel: ExerciseProgressViewModel = viewModel(
                factory = ExerciseProgressViewModel.Factory(id, application.historyRepository, application.masterExerciseRepository)
            )
            ExerciseProgressScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenWorkout = { navController.navigate(AutoFitRoutes.workoutDetail(it)) }
            )
        }

        composable(AutoFitRoutes.IMPORT) {
            val viewModel: com.autofit.presentation.importing.ImportViewModel = viewModel(
                factory = com.autofit.presentation.importing.ImportViewModel.Factory(
                    application.importRepository, application.masterExerciseRepository, application.customExerciseManager
                )
            )
            com.autofit.presentation.importing.ImportScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }

        composable(AutoFitRoutes.SETTINGS) {
            val viewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.Factory(
                    application.settingsRepository,
                    // Debug builds only: both are null in release, so the Demo mode section never shows.
                    demoController = application.demoScenarioStore,
                    loadPreview = application.demoScenarioStore?.let { application.loadScenarioPreview },
                    // Debug builds only (null in release): Settings > Debug > Run AI evaluation.
                    evaluation = application.aiEvaluation,
                    evaluationWriter = application.aiEvaluationWriter
                )
            )
            // Debug builds only (the switch is null in release): fake test-user switches for tests, Maestro and demos.
            val fakeSwitch = application.fakeAuthSwitch
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                debugAccount = fakeSwitch?.let { sw ->
                    {
                        val on by sw.enabled.collectAsStateWithLifecycle()
                        val verified by sw.emailVerified.collectAsStateWithLifecycle()
                        com.autofit.presentation.settings.DebugAccountSection(on, verified, sw::setEnabled, sw::setEmailVerified)
                    }
                }
            )
        }

        composable(AutoFitRoutes.LIBRARY) {
            val viewModel: LibraryViewModel = viewModel(
                factory = LibraryViewModel.Factory(
                    application.masterExerciseRepository, application.profileRepository, application.customExerciseManager
                )
            )
            LibraryScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenExercise = { navController.navigate(AutoFitRoutes.libraryExercise(it)) }
            )
        }

        composable(
            route = AutoFitRoutes.LIBRARY_DETAIL_PATTERN,
            arguments = listOf(navArgument(AutoFitRoutes.ARG_LIBRARY_EXERCISE_ID) { type = NavType.LongType })
        ) { entry ->
            val id = entry.arguments?.getLong(AutoFitRoutes.ARG_LIBRARY_EXERCISE_ID) ?: -1L
            val viewModel: ExerciseDetailViewModel = viewModel(
                factory = ExerciseDetailViewModel.Factory(
                    id, application.masterExerciseRepository, application.profileRepository,
                    application.historyRepository, application.customExerciseManager
                )
            )
            ExerciseDetailScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenProgress = { navController.navigate(AutoFitRoutes.exerciseProgress(it)) }
            )
        }

        composable(AutoFitRoutes.MEASUREMENTS) {
            val viewModel: MeasurementsViewModel = viewModel(
                factory = MeasurementsViewModel.Factory(application.measurementRepository)
            )
            MeasurementsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenDetail = { navController.navigate(AutoFitRoutes.measurementDetail(it.name)) }
            )
        }

        composable(
            route = AutoFitRoutes.MEASUREMENT_DETAIL_PATTERN,
            arguments = listOf(navArgument(AutoFitRoutes.ARG_MEASUREMENT_TYPE) { type = NavType.StringType })
        ) { entry ->
            val type = MeasurementType.entries.firstOrNull {
                it.name == entry.arguments?.getString(AutoFitRoutes.ARG_MEASUREMENT_TYPE)
            } ?: MeasurementType.WEIGHT
            val viewModel: MeasurementDetailViewModel = viewModel(
                factory = MeasurementDetailViewModel.Factory(type, application.measurementRepository)
            )
            MeasurementDetailScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }

        composable(AutoFitRoutes.HOW_AI) {
            HowAiScreen(onBack = { navController.popBackStack() })
        }

        // Lightweight gate: decides first-run setup vs. the normal home screen, then removes itself.
        composable(AutoFitRoutes.GATE) {
            val state = profileState
            if (state is ProfileLoadState.Loading) {
                CenteredSpinner()
            } else {
                LaunchedEffect(state is ProfileLoadState.Missing) {
                    // google-signin: the same start decision the tests pin (domain/auth/AuthGate.kt). Sign in and Verify your
                    // email never reach this point: AuthGateHost shows them before this NavHost exists.
                    val auth = application.authRepository.currentUser()?.let { AuthState.SignedIn(it) } ?: AuthState.SignedOut
                    val firstRun = state is ProfileLoadState.Missing
                    val target = when (decideStart(auth, hasProfile = !firstRun)) {
                        StartDestination.PROFILE -> AutoFitRoutes.PROFILE
                        StartDestination.TODAY -> AutoFitRoutes.TODAY
                        // Never expected here; keep the first-run rule anyway so profile setup can never be skipped.
                        StartDestination.SIGN_IN, StartDestination.VERIFY_EMAIL -> if (firstRun) AutoFitRoutes.PROFILE else AutoFitRoutes.TODAY
                    }
                    navController.navigate(target) {
                        // Clearing the gate means system back from first-run setup exits the app.
                        popUpTo(AutoFitRoutes.GATE) { inclusive = true }
                    }
                }
            }
        }

        composable(AutoFitRoutes.PROFILE) {
            val viewModel: ProfileViewModel = viewModel(
                factory = ProfileViewModel.Factory(
                    profileRepository = application.profileRepository,
                    routineRepository = application.routineRepository
                )
            )

            ProfileSetupScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onSaved = { wasEditing, regenerateRoutine ->
                    if (wasEditing) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(AutoFitRoutes.TODAY) {
                            popUpTo(AutoFitRoutes.PROFILE) { inclusive = true }
                        }
                    }
                    if (regenerateRoutine) {
                        navigateToRoutineTabAndRegenerate()
                    }
                }
            )
        }

        composable(AutoFitRoutes.READINESS) {
            val viewModel: ReadinessViewModel = viewModel(
                factory = ReadinessViewModel.Factory(
                    rhrDataSource = application.rhrDataSource,
                    assessReadiness = application.assessReadiness,
                    readinessRepository = application.readinessRepository,
                    checkInStore = application.checkInStore
                )
            )

            ReadinessScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onChooseWorkout = { navigateToTab(MainTab.ROUTINE) }
            )
        }

        composable(
            route = AutoFitRoutes.ROUTINE_SELECTION_PATTERN,
            arguments = listOf(
                navArgument(AutoFitRoutes.ARG_AUTO_REGENERATE) {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            // Every route past the gate implies a saved profile; the spinner covers only a transient state.
            val profile = (profileState as? ProfileLoadState.Loaded)?.profile
            if (profile == null) {
                CenteredSpinner()
                return@composable
            }

            val viewModel: RoutineViewModel = viewModel(
                factory = RoutineViewModel.Factory(
                    cloudAiRepository = application.cloudAiRepository,
                    masterExerciseRepository = application.masterExerciseRepository,
                    routineRepository = application.routineRepository,
                    historyRepository = application.historyRepository,
                    settingsRepository = application.settingsRepository
                )
            )

            // Consumed once: the flag lives in savedStateHandle so returning from the workout,
            // recomposing, or process death never fires a second (billed) AI request.
            val autoRegenerate = backStackEntry.arguments?.getBoolean(AutoFitRoutes.ARG_AUTO_REGENERATE) == true
            LaunchedEffect(backStackEntry) {
                val handle = backStackEntry.savedStateHandle
                if (autoRegenerate && handle.get<Boolean>(AutoFitRoutes.KEY_AUTO_REGENERATE_CONSUMED) != true) {
                    handle[AutoFitRoutes.KEY_AUTO_REGENERATE_CONSUMED] = true
                    // Read straight from Room: the observed profileState may not have re-emitted the
                    // just-saved profile yet, and generating for the old one would defeat the prompt.
                    // The Generate screen starts it (fresh profile read happens there), so the user sees progress.
                    navController.navigate(AutoFitRoutes.generate(autoStart = true, activate = true))
                }
            }

            RoutineSelectionScreen(
                viewModel = viewModel,
                userProfile = profile,
                onBack = { navController.popBackStack() },
                onBuildOwn = { navController.navigate(AutoFitRoutes.routineEditor(AutoFitRoutes.EDITOR_MODE_NEW)) },
                onFromHistory = { navController.navigate(AutoFitRoutes.HISTORY_ROUTINE_PICK) },
                onEditRoutine = { id -> navController.navigate(AutoFitRoutes.routineEditor(AutoFitRoutes.EDITOR_MODE_EDIT, id)) },
                onGenerate = { activate -> navController.navigate(AutoFitRoutes.generate(autoStart = false, activate = activate)) },
                onStartEmptyWorkout = {
                    requestStart(PendingWorkout(null, "Quick workout", emptyList(), profile.experienceLevel, openPickerOnStart = true))
                },
                onStartWorkout = { routineId, dayName, plannedExercises ->
                    requestStart(
                        PendingWorkout(
                            routineId = routineId,
                            routineDayName = dayName,
                            plannedExercises = plannedExercises,
                            experienceLevel = profile.experienceLevel
                        )
                    )
                }
            )
        }

        composable(
            route = AutoFitRoutes.GENERATE_PATTERN,
            arguments = listOf(
                navArgument(AutoFitRoutes.ARG_AUTO_START) {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument(AutoFitRoutes.ARG_ACTIVATE) {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val profile = (profileState as? ProfileLoadState.Loaded)?.profile
            // Generation runs in the SAME RoutineViewModel as Routine home (scoped to its back-stack entry),
            // so there is exactly one generation code path.
            val selectionEntry = remember(backStackEntry) {
                runCatching { navController.getBackStackEntry(AutoFitRoutes.ROUTINE_SELECTION_PATTERN) }.getOrNull()
            }
            if (profile == null || selectionEntry == null) {
                CenteredSpinner()
                return@composable
            }
            val viewModel: RoutineViewModel = viewModel(
                viewModelStoreOwner = selectionEntry,
                factory = RoutineViewModel.Factory(
                    cloudAiRepository = application.cloudAiRepository,
                    masterExerciseRepository = application.masterExerciseRepository,
                    routineRepository = application.routineRepository,
                    historyRepository = application.historyRepository,
                    settingsRepository = application.settingsRepository
                )
            )
            val activate = backStackEntry.arguments?.getBoolean(AutoFitRoutes.ARG_ACTIVATE) == true

            // Consumed once (survives rotation and process death), so a rotation never fires a second billed request.
            val autoStart = backStackEntry.arguments?.getBoolean(AutoFitRoutes.ARG_AUTO_START) == true
            LaunchedEffect(backStackEntry) {
                val handle = backStackEntry.savedStateHandle
                if (autoStart && handle.get<Boolean>(AutoFitRoutes.KEY_AUTO_START_CONSUMED) != true) {
                    handle[AutoFitRoutes.KEY_AUTO_START_CONSUMED] = true
                    // Read straight from Room: a just-saved profile may not have re-emitted yet.
                    val freshProfile = application.profileRepository.observeProfile().first() ?: profile
                    viewModel.generateRoutine(freshProfile, activate)
                }
            }

            GenerateScreen(
                viewModel = viewModel,
                profile = profile,
                activate = activate,
                onGenerated = { navController.popBackStack() },
                onBack = { navController.popBackStack() },
                onEditProfile = { navController.navigate(AutoFitRoutes.PROFILE) },
                onOpenRoutine = { navController.popBackStack() }
            )
        }

        composable(AutoFitRoutes.HISTORY_ROUTINE_PICK) {
            val viewModel: com.autofit.presentation.routine.HistoryRoutineViewModel = viewModel(
                factory = com.autofit.presentation.routine.HistoryRoutineViewModel.Factory(
                    application.workoutRepository, application.masterExerciseRepository
                )
            )
            com.autofit.presentation.routine.HistoryRoutinePickScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onDraft = { draft ->
                    historyDraft = draft
                    navController.navigate(AutoFitRoutes.routineEditor(AutoFitRoutes.EDITOR_MODE_HISTORY))
                }
            )
        }

        composable(
            route = AutoFitRoutes.ROUTINE_EDITOR_PATTERN,
            arguments = listOf(
                navArgument(AutoFitRoutes.ARG_EDITOR_MODE) { type = NavType.StringType },
                navArgument(AutoFitRoutes.ARG_EDITOR_ROUTINE_ID) { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val editExisting = backStackEntry.arguments?.getString(AutoFitRoutes.ARG_EDITOR_MODE) == AutoFitRoutes.EDITOR_MODE_EDIT
            val editorRoutineId = backStackEntry.arguments?.getLong(AutoFitRoutes.ARG_EDITOR_ROUTINE_ID)?.takeIf { editExisting && it >= 0 }
            val fromHistory = backStackEntry.arguments?.getString(AutoFitRoutes.ARG_EDITOR_MODE) == AutoFitRoutes.EDITOR_MODE_HISTORY
            val viewModel: RoutineEditorViewModel = viewModel(
                factory = RoutineEditorViewModel.Factory(
                    routineId = editorRoutineId,
                    routineRepository = application.routineRepository,
                    masterExerciseRepository = application.masterExerciseRepository,
                    profileRepository = application.profileRepository,
                    customExercises = application.customExerciseManager,
                    initialDraft = if (fromHistory) historyDraft else null
                )
            )
            // Back to Routine selection, which observes the saved routine and updates by itself. A history draft was
            // opened through the pick screen, so closing (saved or discarded) goes straight back to the Routine tab.
            RoutineEditorScreen(
                viewModel = viewModel,
                onClose = {
                    if (fromHistory) {
                        historyDraft = null
                        navController.popBackStack(AutoFitRoutes.ROUTINE_SELECTION_PATTERN, inclusive = false)
                    } else {
                        navController.popBackStack()
                    }
                },
                onCreated = { id, name, madeActive ->
                    // Tell the Routine tab (previous entry's ViewModel) to ask "Make <name> your active routine?".
                    val selection = runCatching { navController.getBackStackEntry(AutoFitRoutes.ROUTINE_SELECTION_PATTERN) }.getOrNull()
                    if (selection != null) {
                        val vm: RoutineViewModel = androidx.lifecycle.ViewModelProvider(
                            selection,
                            RoutineViewModel.Factory(
                                application.cloudAiRepository, application.masterExerciseRepository,
                                application.routineRepository, application.historyRepository, application.settingsRepository
                            )
                        )[RoutineViewModel::class.java]
                        vm.onRoutineCreated(id, name, madeActive)
                    }
                }
            )
        }

        composable(AutoFitRoutes.WORKOUT) {
            val workout = pendingWorkout

            if (workout == null) {
                // Defensive: reached this route with no staged payload (e.g.
                // process death restored the back stack without our
                // `remember`ed state). Bounce back rather than crash on a
                // null plannedExercises list.
                LaunchedEffect(Unit) {
                    navController.popBackStack(AutoFitRoutes.TODAY, inclusive = false)
                }
            } else {
                val viewModel: WorkoutViewModel = viewModel(
                    factory = WorkoutViewModel.Factory(
                        routineDayName = workout.routineDayName,
                        routineId = workout.routineId,
                        resumeWorkoutId = workout.resumeWorkoutId,
                        plannedExercises = workout.plannedExercises,
                        experienceLevel = workout.experienceLevel,
                        workoutRepository = application.workoutRepository,
                        assessReadiness = application.assessReadiness,
                        finishWorkout = application.finishWorkout,
                        suggestSwap = application.suggestExerciseSwap,
                        masterExerciseRepository = application.masterExerciseRepository,
                        profileRepository = application.profileRepository,
                        customExercises = application.customExerciseManager,
                        settingsRepository = application.settingsRepository,
                        restAlert = VibratorRestAlert(application),
                        restNotifier = application.restNotifier,
                        sessionStore = application.sessionFlexStore,
                        checkInStore = application.checkInStore,
                        historyRepository = application.historyRepository,
                        plateauSnoozeStore = application.plateauSnoozeStore
                    )
                )

                WorkoutScreen(
                    viewModel = viewModel,
                    openPickerOnStart = workout.openPickerOnStart,
                    onWorkoutComplete = { workoutId ->
                        // pendingWorkout is NOT cleared here (or on summary entry): this route would hit
                        // its null branch and bounce to Readiness mid-transition. Done clears it.
                        navController.navigate(AutoFitRoutes.workoutSummary(workoutId)) {
                            popUpTo(AutoFitRoutes.WORKOUT) { inclusive = true }
                        }
                    },
                    // Discard/leave: pops exactly once (the screen fires this from a one-shot effect).
                    // pendingWorkout is deliberately NOT cleared: clearing it would make this exiting
                    // destination hit its null branch and pop all the way to Readiness. The next
                    // "Start workout" overwrites it anyway.
                    onLeave = { navController.popBackStack() }
                )
            }
        }

        composable(
            route = AutoFitRoutes.WORKOUT_SUMMARY_PATTERN,
            arguments = listOf(navArgument(AutoFitRoutes.ARG_WORKOUT_ID) { type = NavType.LongType })
        ) { backStackEntry ->
            val workoutId = backStackEntry.arguments?.getLong(AutoFitRoutes.ARG_WORKOUT_ID) ?: -1L

            val viewModel: WorkoutSummaryViewModel = viewModel(
                factory = WorkoutSummaryViewModel.Factory(
                    workoutId, application.workoutRepository, application.historyRepository,
                    application.sessionFlexStore, application.routineRepository, application.masterExerciseRepository
                )
            )
            WorkoutSummaryScreen(
                viewModel = viewModel,
                onDone = {
                    // Cleared only now, NOT when the summary appears: the Workout destination is still
                    // composed during the enter transition, would see null and pop the summary away.
                    pendingWorkout = null
                    // Back to the Today tab root; the workout and summary leave the stack.
                    navController.popBackStack(AutoFitRoutes.TODAY, inclusive = false)
                }
            )
        }
    }

    if (showsBottomBar(currentRoute)) {
        AutoFitBottomBar(selected = selectedTab, onSelect = { tab -> onTabTapped(tab, selectedTab) })
    }
    }
}

/** Bar visible on the four tab roots plus Workout detail, Exercise progress, How AutoFit uses AI and Account. */
private fun showsBottomBar(route: String?): Boolean = when (route?.substringBefore('?')?.substringBefore('/')) {
    AutoFitRoutes.TODAY, AutoFitRoutes.ROUTINE_SELECTION, AutoFitRoutes.HISTORY, AutoFitRoutes.PROFILE_HUB,
    AutoFitRoutes.HOW_AI, AutoFitRoutes.ACCOUNT, AutoFitRoutes.WORKOUT_DETAIL, AutoFitRoutes.EXERCISE_PROGRESS -> true
    else -> false
}

private fun tabRoute(tab: MainTab): String = when (tab) {
    MainTab.TODAY -> AutoFitRoutes.TODAY
    MainTab.ROUTINE -> AutoFitRoutes.ROUTINE_SELECTION
    MainTab.HISTORY -> AutoFitRoutes.HISTORY
    MainTab.PROFILE -> AutoFitRoutes.PROFILE_HUB
}

/** The destination route as registered in the NavHost (the Routine tab root has an optional argument). */
private fun tabPopRoute(tab: MainTab): String =
    if (tab == MainTab.ROUTINE) AutoFitRoutes.ROUTINE_SELECTION_PATTERN else tabRoute(tab)

/** Which tab a destination belongs to (detail screens belong to the tab they were opened from). */
private fun tabForRoute(route: String?): MainTab = when (route?.substringBefore('?')?.substringBefore('/')) {
    AutoFitRoutes.ROUTINE_SELECTION -> MainTab.ROUTINE
    AutoFitRoutes.HISTORY, AutoFitRoutes.WORKOUT_DETAIL, AutoFitRoutes.EXERCISE_PROGRESS -> MainTab.HISTORY
    AutoFitRoutes.PROFILE_HUB, AutoFitRoutes.HOW_AI, AutoFitRoutes.ACCOUNT -> MainTab.PROFILE
    else -> MainTab.TODAY
}

@Composable
private fun CenteredSpinner() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
