package com.autofit.presentation.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.autofit.AutoFitApplication
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.UserProfile
import com.autofit.presentation.readiness.ReadinessScreen
import com.autofit.presentation.readiness.ReadinessViewModel
import com.autofit.presentation.routine.RoutineSelectionScreen
import com.autofit.presentation.routine.RoutineViewModel
import com.autofit.presentation.workout.PlannedExercise
import com.autofit.presentation.workout.WorkoutScreen
import com.autofit.presentation.workout.WorkoutViewModel

private object AutoFitRoutes {
    const val READINESS = "readiness"
    const val ROUTINE_SELECTION = "routine_selection"
    const val WORKOUT = "workout"
}

/**
 * FYP-scope placeholder: there's no onboarding/profile-editing screen yet,
 * so this hardcoded profile stands in for "the logged-in user's settings."
 * Swap this for a real profile source (DataStore, a Room ProfileEntity,
 * whatever you land on) when you build that screen — every consumer here
 * takes UserProfile as a parameter already, so nothing else needs to change.
 */
private val PLACEHOLDER_USER_PROFILE = UserProfile(
    experienceLevel = ExperienceLevel.BEGINNER,
    primaryGoal = TrainingGoal.HYPERTROPHY,
    daysPerWeek = 4,
    equipmentAccess = listOf("Barbell", "Dumbbell", "Cable", "Machine", "Bodyweight")
)

/** Carries the resolved workout payload from Routine Selection to Workout Execution — see the class doc comment below for why this isn't passed as a nav argument. */
private data class PendingWorkout(
    val routineDayName: String,
    val plannedExercises: List<PlannedExercise>,
    val experienceLevel: ExperienceLevel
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

    NavHost(
        navController = navController,
        startDestination = AutoFitRoutes.READINESS,
        modifier = modifier
    ) {
        composable(AutoFitRoutes.READINESS) {
            val viewModel: ReadinessViewModel = viewModel(
                factory = ReadinessViewModel.Factory(
                    rhrDataSource = application.rhrDataSource,
                    readinessRepository = application.readinessRepository
                )
            )

            Column {
                ReadinessScreen(viewModel = viewModel, modifier = Modifier.weight(1f))
                Button(
                    onClick = { navController.navigate(AutoFitRoutes.ROUTINE_SELECTION) },
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) {
                    Text("Choose Today's Workout")
                }
            }
        }

        composable(AutoFitRoutes.ROUTINE_SELECTION) {
            val viewModel: RoutineViewModel = viewModel(
                factory = RoutineViewModel.Factory(
                    cloudAiRepository = application.cloudAiRepository,
                    masterExerciseRepository = application.masterExerciseRepository,
                    routineRepository = application.routineRepository
                )
            )

            RoutineSelectionScreen(
                viewModel = viewModel,
                userProfile = PLACEHOLDER_USER_PROFILE,
                onStartWorkout = { dayName, plannedExercises ->
                    pendingWorkout = PendingWorkout(
                        routineDayName = dayName,
                        plannedExercises = plannedExercises,
                        experienceLevel = PLACEHOLDER_USER_PROFILE.experienceLevel
                    )
                    navController.navigate(AutoFitRoutes.WORKOUT)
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
                    navController.popBackStack(AutoFitRoutes.READINESS, inclusive = false)
                }
            } else {
                val viewModel: WorkoutViewModel = viewModel(
                    factory = WorkoutViewModel.Factory(
                        routineDayName = workout.routineDayName,
                        plannedExercises = workout.plannedExercises,
                        experienceLevel = workout.experienceLevel,
                        workoutRepository = application.workoutRepository,
                        readinessRepository = application.readinessRepository,
                        cloudAiRepository = application.cloudAiRepository
                    )
                )

                WorkoutScreen(
                    viewModel = viewModel,
                    onWorkoutComplete = {
                        pendingWorkout = null
                        navController.popBackStack(AutoFitRoutes.READINESS, inclusive = false)
                    }
                )
            }
        }
    }
}
