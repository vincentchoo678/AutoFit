package com.autofit.screenshots

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import com.autofit.domain.exercise.CustomExerciseManager
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.presentation.routine.RoutineEditorScreen
import com.autofit.presentation.routine.RoutineEditorViewModel
import com.autofit.testing.FakeLibrary
import com.autofit.testing.FakeProfile
import com.autofit.testing.FakeRoutines
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Routine editor: the REAL RoutineEditorViewModel reviewing an unsaved two-day draft (fake repositories, no AI call). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = ScreenshotTest.PHONE)
class RoutineEditorScreenshotTest(night: Boolean) : ScreenshotTest(night) {

    private val masters = listOf(
        MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL, Equipment.BENCH)),
        MasterExercise(2, "Overhead Press", "Shoulders", "Barbell", true, setOf(Equipment.BARBELL)),
        MasterExercise(3, "Cable Fly", "Chest", "Cable", false, setOf(Equipment.CABLE_STATION)),
        MasterExercise(4, "Barbell Row", "Back", "Barbell", true, setOf(Equipment.BARBELL)),
        MasterExercise(5, "Lat Pulldown", "Back", "Cable", true, setOf(Equipment.CABLE_STATION)),
        MasterExercise(6, "Dumbbell Curl", "Arms", "Dumbbell", false, setOf(Equipment.DUMBBELLS))
    )

    private val draft = GeneratedRoutine(
        "Push Pull",
        listOf(
            RoutineDay(
                "Push A",
                listOf(
                    RoutineExercise("Barbell Bench Press", 4, 6, 10, 2f),
                    RoutineExercise("Overhead Press", 3, 8, 12, 2f),
                    RoutineExercise("Cable Fly", 3, 10, 15, 1.5f)
                )
            ),
            RoutineDay(
                "Pull A",
                listOf(
                    RoutineExercise("Barbell Row", 4, 6, 10, 2f),
                    RoutineExercise("Lat Pulldown", 3, 8, 12, 2f),
                    RoutineExercise("Dumbbell Curl", 3, 10, 15, 1.5f)
                )
            )
        )
    )

    @Test fun editor() {
        val library = FakeLibrary(masters)
        val routines = FakeRoutines()
        val vm = RoutineEditorViewModel(null, routines, library, FakeProfile(null), CustomExerciseManager(library, routines), draft)
        render { RoutineEditorScreen(vm, onClose = {}) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Barbell Bench Press", substring = true).fetchSemanticsNodes().isNotEmpty() }
        capture("routine_editor", compose.onRoot())
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "night={0}")
        fun params() = themes()
    }
}
