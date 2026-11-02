package com.autofit.domain.overload

import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculateProgressiveOverloadUseCaseTest {

    private val useCase = CalculateProgressiveOverloadUseCase()

    // ---------- GREEN: progression scaling ----------

    @Test
    fun `green beginner at exactly target RIR gets base 5 percent`() {
        val log = PerformanceLog(
            exerciseName = "Barbell Squat",
            lastWeightKg = 100f,
            lastReps = 8,
            lastRirAchieved = 2f,
            targetRir = 2f, // no surplus
            experienceLevel = ExperienceLevel.BEGINNER
        )

        val result = useCase(log, ReadinessLevel.GREEN)

        assertEquals(OverloadActionType.INCREASE_LOAD, result.actionType)
        assertEquals(5.0f, result.percentChange, 0.01f)
        assertEquals(105f, result.recommendedWeightKg, 0.01f) // 105 rounds cleanly to 1.25 increment
    }

    @Test
    fun `green intermediate at exactly target RIR gets base 2point5 percent`() {
        val log = PerformanceLog(
            exerciseName = "Bench Press",
            lastWeightKg = 80f,
            lastReps = 8,
            lastRirAchieved = 2f,
            targetRir = 2f,
            experienceLevel = ExperienceLevel.INTERMEDIATE
        )

        val result = useCase(log, ReadinessLevel.GREEN)

        assertEquals(2.5f, result.percentChange, 0.01f)
    }

    @Test
    fun `green intermediate with RIR surplus scales up but respects the surplus cap`() {
        val log = PerformanceLog(
            exerciseName = "Bench Press",
            lastWeightKg = 80f,
            lastReps = 8,
            lastRirAchieved = 6f, // surplus of 4, but RIR_SURPLUS_CAP limits it to 3
            targetRir = 2f,
            experienceLevel = ExperienceLevel.INTERMEDIATE
        )

        val result = useCase(log, ReadinessLevel.GREEN)

        assertTrue(result.percentChange <= 5.0f)
        // base 2.5 + (capped surplus 3 * bonus 0.5) = 4.0
        assertEquals(4.0f, result.percentChange, 0.01f)
    }

    @Test
    fun `green beginner with RIR surplus is clamped to the 5 percent ceiling`() {
        // Beginner base is already 5.0%, so ANY surplus bonus must be clamped,
        // not allowed to push the recommendation past the safety ceiling.
        val log = PerformanceLog(
            exerciseName = "Bench Press",
            lastWeightKg = 80f,
            lastReps = 8,
            lastRirAchieved = 6f,
            targetRir = 2f,
            experienceLevel = ExperienceLevel.BEGINNER
        )

        val result = useCase(log, ReadinessLevel.GREEN)

        assertEquals(5.0f, result.percentChange, 0.01f)
    }

    @Test
    fun `green weight recommendation rounds to nearest plate increment`() {
        val log = PerformanceLog(
            exerciseName = "Deadlift",
            lastWeightKg = 101f,
            lastReps = 5,
            lastRirAchieved = 2f,
            targetRir = 2f,
            experienceLevel = ExperienceLevel.INTERMEDIATE
        )

        val result = useCase(log, ReadinessLevel.GREEN)

        // 101 * 1.025 = 103.525 -> nearest 1.25kg increment = 103.75
        assertEquals(103.75f, result.recommendedWeightKg, 0.01f)
    }

    // ---------- YELLOW: maintain vs volume nudge ----------

    @Test
    fun `yellow with target RIR met increases reps not weight`() {
        val log = PerformanceLog(
            exerciseName = "Overhead Press",
            lastWeightKg = 40f,
            lastReps = 6,
            lastRirAchieved = 2f,
            targetRir = 2f,
            experienceLevel = ExperienceLevel.BEGINNER
        )

        val result = useCase(log, ReadinessLevel.YELLOW)

        assertEquals(OverloadActionType.INCREASE_REPS, result.actionType)
        assertEquals(40f, result.recommendedWeightKg, 0.01f)
        assertEquals(7, result.recommendedReps)
        assertEquals(0f, result.percentChange, 0.01f)
    }

    @Test
    fun `yellow with target RIR missed maintains flat`() {
        val log = PerformanceLog(
            exerciseName = "Overhead Press",
            lastWeightKg = 40f,
            lastReps = 6,
            lastRirAchieved = 1f,
            targetRir = 2f,
            experienceLevel = ExperienceLevel.BEGINNER
        )

        val result = useCase(log, ReadinessLevel.YELLOW)

        assertEquals(OverloadActionType.MAINTAIN, result.actionType)
        assertEquals(40f, result.recommendedWeightKg, 0.01f)
        assertEquals(6, result.recommendedReps)
    }

    // ---------- RED: single reduction vs full deload escalation ----------

    @Test
    fun `red with fewer than 2 consecutive flags applies single reduction`() {
        val log = PerformanceLog(
            exerciseName = "Barbell Row",
            lastWeightKg = 60f,
            lastReps = 8,
            lastRirAchieved = 0f,
            targetRir = 2f,
            experienceLevel = ExperienceLevel.INTERMEDIATE,
            consecutiveRedFlags = 1
        )

        val result = useCase(log, ReadinessLevel.RED)

        assertEquals(OverloadActionType.REDUCE_LOAD, result.actionType)
        assertEquals(-15f, result.percentChange, 0.01f)
        assertEquals(8, result.recommendedReps) // volume untouched on single reduction
    }

    @Test
    fun `red with 2 or more consecutive flags triggers full deload`() {
        val log = PerformanceLog(
            exerciseName = "Barbell Row",
            lastWeightKg = 60f,
            lastReps = 10,
            lastRirAchieved = 0f,
            targetRir = 2f,
            experienceLevel = ExperienceLevel.INTERMEDIATE,
            consecutiveRedFlags = 2
        )

        val result = useCase(log, ReadinessLevel.RED)

        assertEquals(OverloadActionType.DELOAD, result.actionType)
        assertEquals(-20f, result.percentChange, 0.01f)
        assertEquals(7, result.recommendedReps) // 10 * 0.7 rounded
        assertTrue(result.recommendedWeightKg < log.lastWeightKg)
    }

    @Test
    fun `red deload reduces both load and volume simultaneously`() {
        val log = PerformanceLog(
            exerciseName = "Leg Press",
            lastWeightKg = 200f,
            lastReps = 12,
            lastRirAchieved = 0f,
            targetRir = 2f,
            experienceLevel = ExperienceLevel.BEGINNER,
            consecutiveRedFlags = 3
        )

        val result = useCase(log, ReadinessLevel.RED)

        assertEquals(OverloadActionType.DELOAD, result.actionType)
        assertTrue(result.recommendedWeightKg < 200f)
        assertTrue(result.recommendedReps < 12)
    }
}
