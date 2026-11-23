package com.autofit.domain.readiness

import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadBasis
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.overload.LoadableSettings
import com.autofit.domain.overload.PrescribeOverloadUseCase
import com.autofit.domain.overload.weightStepFor
import com.autofit.domain.repository.MasterExerciseRepository
import com.autofit.domain.repository.ProfileRepository
import com.autofit.domain.repository.RoutineRepository
import com.autofit.domain.settings.SettingsRepository
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.history.HistoryRepository
import com.autofit.domain.dashboard.nextRoutineDay
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.isSimplifiedMode
import com.autofit.domain.routine.lastCompletedDayName
import kotlinx.coroutines.flow.first

/** One exercise as the preview needs it (what the Workout screen would also feed the prescription). */
class PreviewExercise(
    val name: String,
    val log: PerformanceLog,
    val previousSets: List<PreviousSet>,
    val isBodyweight: Boolean,
    val repRangeLow: Int,
    val repRangeHigh: Int,
    val targetRir: Float,
    val loadable: LoadableSettings?,
    /** From weightStepFor, so the Demo preview rounds exactly like the Workout screen. */
    val stepKg: Float = com.autofit.domain.common.AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG,
    /** Same calibration the Workout screen reads for this exercise, so the preview matches the real workout. */
    val calibration: com.autofit.domain.overload.Calibration = com.autofit.domain.overload.Calibration.NORMAL
)

/** What one scenario prescribes. [weightKg] is null for rep-based (bodyweight) exercises. */
data class PreviewCell(val level: ReadinessLevel, val weightKg: Float?, val reps: Int, val isDeload: Boolean)

data class PreviewRow(val exerciseName: String, val cells: Map<DemoScenario, PreviewCell>)

/**
 * Pure: for each scenario, run the REAL readiness evaluation on its sample signals, then the REAL overload
 * prescription (same streak rule as the Workout screen: saved streak + 1 when today is Red). No AI, no new maths.
 * The scenarios shown are Green, Yellow, Red and Deload (Off has no signals).
 */
fun buildScenarioPreview(
    exercises: List<PreviewExercise>,
    simplified: Boolean,
    evaluate: EvaluateReadinessUseCase = EvaluateReadinessUseCase(),
    prescribe: PrescribeOverloadUseCase = PrescribeOverloadUseCase()
): List<PreviewRow> {
    val scenarios = DemoScenario.entries.filter { it != DemoScenario.OFF }
    val assessed = scenarios.associateWith { scenario ->
        val s = requireNotNull(demoSignalsFor(scenario))
        val level = evaluate(ReadinessInput(s.baseline, s.todayRhr, targetRir = 0f, actualRir = s.rirDelta)).level
        level to (s.savedRedStreak + if (level == ReadinessLevel.RED) 1 else 0)
    }
    return exercises.map { ex ->
        val cells = scenarios.mapNotNull { scenario ->
            val (level, reds) = assessed.getValue(scenario)
            val rec = prescribe(
                ex.log.copy(consecutiveRedFlags = reds), ex.previousSets, ex.isBodyweight,
                ex.repRangeLow, ex.repRangeHigh, ex.targetRir, level, ex.loadable,
                simplified = simplified, hasRealSignal = true, stepKg = ex.stepKg, calibration = ex.calibration
            ) ?: return@mapNotNull null
            val weight = if (rec.basis == OverloadBasis.REPS) null else rec.recommendedWeightKg
            scenario to PreviewCell(level, weight, rec.recommendedReps, reds >= com.autofit.domain.common.AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD)
        }.toMap()
        PreviewRow(ex.name, cells)
    }
}

/** Result for the Settings card: rows, or a one-line hint when there is nothing to show. */
sealed interface ScenarioPreviewResult {
    data class Rows(val dayName: String, val rows: List<PreviewRow>) : ScenarioPreviewResult
    data class Hint(val text: String) : ScenarioPreviewResult
}

/**
 * Loads the active routine's "Up next" day and its first three strength exercises that have history, then builds the
 * preview. Reads only; no AI, nothing is saved.
 */
class LoadScenarioPreviewUseCase(
    private val routineRepository: RoutineRepository,
    private val historyRepository: HistoryRepository,
    private val workoutRepository: WorkoutRepository,
    private val masterExerciseRepository: MasterExerciseRepository,
    private val profileRepository: ProfileRepository,
    private val settingsRepository: SettingsRepository
) {
    suspend operator fun invoke(): ScenarioPreviewResult {
        val saved = routineRepository.observeActiveRoutine().first()
            ?: return ScenarioPreviewResult.Hint("No active routine yet. Generate or build one to see the preview.")
        val workouts = historyRepository.observeCompletedWorkouts().first()
        val day = nextRoutineDay(saved.routine.days, lastCompletedDayName(workouts, saved.id))
            ?: return ScenarioPreviewResult.Hint("The active routine has no days.")
        val profile = profileRepository.observeProfile().first()
        val settings = settingsRepository.current()
        val level = profile?.experienceLevel ?: ExperienceLevel.CONSISTENT
        val simplified = profile != null && isSimplifiedMode(level, settings.showRirAdvanced)

        val exercises = mutableListOf<PreviewExercise>()
        for (item in day.exercises.filterNot { it.isCardio }) {
            if (exercises.size == PREVIEW_EXERCISES) break
            val master = masterExerciseRepository.findByName(item.exerciseName) ?: continue
            // Same inputs as WorkoutViewModel.buildStateFor, so the numbers match the real workout.
            val log = workoutRepository.buildPerformanceLogForExercise(master.id, master.name, item.targetRir, level) ?: continue
            exercises += PreviewExercise(
                name = master.name,
                log = log,
                // post-deload: the same reference session the Workout screen uses (a deload session is skipped).
                previousSets = workoutRepository.getReferenceSessionSets(master.id, NO_WORKOUT),
                isBodyweight = master.equipmentType.equals("Bodyweight", ignoreCase = true),
                repRangeLow = item.repRangeLow,
                repRangeHigh = item.repRangeHigh,
                targetRir = item.targetRir,
                loadable = if (Equipment.BARBELL in master.requiredEquipment) LoadableSettings(settings.barWeightKg, settings.availablePlatesKg) else null,
                stepKg = weightStepFor(master, settings),
                calibration = com.autofit.domain.overload.calibrationFor(workoutRepository.getRecentSessionOutcomes(master.id, NO_WORKOUT))
            )
        }
        if (exercises.isEmpty()) return ScenarioPreviewResult.Hint("No logged history for \"${day.dayName}\" yet. Finish a workout first.")
        return ScenarioPreviewResult.Rows(day.dayName, buildScenarioPreview(exercises, simplified))
    }

    private companion object {
        const val PREVIEW_EXERCISES = 3
        const val NO_WORKOUT = -1L
    }
}
