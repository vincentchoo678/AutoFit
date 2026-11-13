package com.autofit.domain.overload

import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.OverloadActionType
import com.autofit.domain.model.PerformanceLog
import com.autofit.domain.model.PreviousSet
import com.autofit.domain.model.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Missing tests 3 and 4 from the independent review (M2, M3). */
class ReviewFixesOverloadTest {

    private val use = PrescribeOverloadUseCase()
    private val plates = LoadableSettings(20.0, listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25))

    private fun log(kg: Float, reps: Int, level: ExperienceLevel = ExperienceLevel.CONSISTENT) =
        PerformanceLog("Bench Press", kg, reps, lastRirAchieved = 2f, targetRir = 2f, experienceLevel = level)

    private fun sets(vararg pairs: Pair<Float, Int>) = pairs.mapIndexed { i, (kg, reps) -> PreviousSet(i + 1, kg, reps, 2f) }

    // ---- M2: Yellow "+1 rep" stays inside the rep range ----

    @Test fun yellow_rirMet_atTheTopOfTheRange_holdsRepsAndWeight() {
        val r = use(log(80f, 10), sets(80f to 10, 80f to 10), false, 6, 10, 2f, ReadinessLevel.YELLOW)!!
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(10, r.recommendedReps)
        assertEquals(80f, r.recommendedWeightKg)
        assertEquals("Moderate fatigue: weight and reps held at the top of the range.", r.rationale)
    }

    @Test fun yellow_rirMet_oneBelowTheTop_stillAddsOneRep() {
        val r = use(log(80f, 9), sets(80f to 9, 80f to 9), false, 6, 10, 2f, ReadinessLevel.YELLOW)!!
        assertEquals(OverloadActionType.INCREASE_REPS, r.actionType)
        assertEquals(10, r.recommendedReps)
        assertEquals(80f, r.recommendedWeightKg)
    }

    @Test fun yellow_atTheTop_withBarbellSnap_keepsTheLoadableWeight() {
        val r = use(log(80f, 10), sets(80f to 10), false, 6, 10, 2f, ReadinessLevel.YELLOW, plates)!!
        assertEquals(10, r.recommendedReps)
        assertEquals(80f, r.recommendedWeightKg)
    }

    @Test fun green_isNotAffectedByTheYellowCap() {
        val r = use(log(80f, 10), sets(80f to 10), false, 6, 10, 2f, ReadinessLevel.GREEN)!!
        assertEquals(OverloadActionType.INCREASE_LOAD, r.actionType)
        assertEquals(10, r.recommendedReps)
    }

    // ---- M3: the barbell snap starts from the beginner rule's own base (the top working weight) ----

    // Last ticked set was a lighter back-off set: 60, 60, 50 kg, every set at the top of an 8-12 range.
    private val backOff = sets(60f to 12, 60f to 12, 50f to 12)
    private fun beginnerLog() = log(50f, 12, ExperienceLevel.SOME)

    @Test fun beginner_barbell_lighterLastSet_isPrescribedAbove60() {
        val r = use(beginnerLog(), backOff, false, 8, 12, 2f, ReadinessLevel.GREEN, plates, simplified = true, hasRealSignal = false)!!
        assertEquals(OverloadActionType.INCREASE_LOAD, r.actionType)
        assertTrue("expected > 60 kg, got ${r.recommendedWeightKg}", r.recommendedWeightKg > 60f)
        assertEquals(8, r.recommendedReps)
    }

    @Test fun beginner_dumbbellTwin_goesTheSameDirection() {
        val barbell = use(beginnerLog(), backOff, false, 8, 12, 2f, ReadinessLevel.GREEN, plates, simplified = true, hasRealSignal = false)!!
        val dumbbell = use(beginnerLog(), backOff, false, 8, 12, 2f, ReadinessLevel.GREEN, null, simplified = true, hasRealSignal = false)!!
        assertTrue(dumbbell.recommendedWeightKg > 60f)
        assertEquals(dumbbell.actionType, barbell.actionType)
        assertEquals(dumbbell.recommendedReps, barbell.recommendedReps)
    }

    @Test fun beginner_barbell_hold_staysAtTheTopWeight_notTheBackOffSet() {
        // Yellow from a real signal: the beginner rule holds the top weight; the snap must not drag it down to 50.
        val r = use(beginnerLog(), backOff, false, 8, 12, 2f, ReadinessLevel.YELLOW, plates, simplified = true, hasRealSignal = true)!!
        assertEquals(OverloadActionType.MAINTAIN, r.actionType)
        assertEquals(60f, r.recommendedWeightKg)
    }
}
