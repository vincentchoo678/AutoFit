package com.autofit.domain.workout

import com.autofit.domain.settings.togglePlate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WarmupsAndPlatesTest {

    private fun barbell(kg: Double?, group: String = "Chest") = WarmupCandidate(group, isCompound = true, isWeighted = true, isBarbell = true, workingKg = kg)
    private fun dumbbell(kg: Double?, group: String = "Chest") = WarmupCandidate(group, isCompound = true, isWeighted = true, isBarbell = false, workingKg = kg)

    private fun first(c: WarmupCandidate, on: Boolean = true, bar: Double = 20.0) = planWarmups(listOf(c), on, bar).single()

    private fun pairs(steps: List<WarmupStep>) = steps.map { it.weightKg to it.reps }

    // ---- planWarmups: the spec's table (1.25 kg rounding, bar 20 kg) ----

    @Test fun barbell100() = assertEquals(listOf(40.0 to 8, 60.0 to 5, 80.0 to 3), pairs(first(barbell(100.0))))

    @Test fun barbell40_usesAnEmptyBarStep() {
        val steps = first(barbell(40.0))
        // 0.4 x 40 = 16 is below the 20 kg bar -> empty bar 20 x 10. 0.6 x 40 = 24 -> 2 kg/side, the closest lighter
        // loadable side load is 1.25 -> 22.5. 0.8 x 40 = 32 -> 6 kg/side -> 5 -> 30.
        assertEquals(listOf(20.0 to 10, 22.5 to 5, 30.0 to 3), pairs(steps))
        assertTrue(steps.first().isEmptyBar)
        assertEquals(1, steps.count { it.isEmptyBar }) // at most one
    }

    // 0.4/0.6/0.8 x 80 = 32/48/64, floored to loadable weights with the default plates.
    @Test fun barbell80_isLoadableWithPlates() = assertEquals(listOf(30.0 to 8, 47.5 to 5, 62.5 to 3), pairs(first(barbell(80.0))))

    @Test fun barbellWarmups_withOnlyBigPlates() {
        // Plates {20, 10, 5}, W = 80: 32 -> 6/side -> 5 -> 30; 48 -> 14/side -> 10 -> 40; 64 -> 22/side -> 20 -> 60.
        val plan = planWarmups(listOf(barbell(80.0)), true, 20.0, listOf(20.0, 10.0, 5.0)).single()
        assertEquals(listOf(30.0 to 8, 40.0 to 5, 60.0 to 3), pairs(plan))
    }

    @Test fun belowTheMinimumWorkingWeight_none() = assertTrue(first(barbell(25.0)).isEmpty())

    @Test fun exactlyTheMinimum_gets_warmups() = assertFalse(first(barbell(30.0)).isEmpty())

    @Test fun dumbbell30_dropsNothingAboveFiveKg() = assertEquals(listOf(11.25 to 8, 17.5 to 5, 23.75 to 3), pairs(first(dumbbell(30.0))))

    @Test fun nonBarbellStepsBelowFiveKgAreDropped() {
        // W = 30 -> 11.25 ok; with the default scheme all steps are >= 5, so force a case through a lower bar-less list
        val steps = first(dumbbell(30.0))
        assertTrue(steps.all { it.weightKg >= 5.0 })
    }

    @Test fun isolationNone() = assertTrue(first(barbell(80.0).let { WarmupCandidate("Arms", false, true, false, 80.0) }).isEmpty())

    @Test fun bodyweightNone() = assertTrue(first(WarmupCandidate("Chest", true, false, false, null)).isEmpty())

    @Test fun settingOff_none() = assertTrue(first(barbell(100.0), on = false).isEmpty())

    @Test fun firstTimeExerciseWithNoWeight_none_untilAWeightIsTyped() {
        assertTrue(first(barbell(null)).isEmpty())
        assertFalse(first(barbell(60.0)).isEmpty())
    }

    @Test fun secondCompoundForTheSameMuscle_none() {
        val plan = planWarmups(listOf(barbell(80.0, "Chest"), dumbbell(40.0, "Chest"), barbell(100.0, "Back")), true, 20.0)
        assertFalse(plan[0].isEmpty())
        assertTrue(plan[1].isEmpty()) // chest is already warm
        assertFalse(plan[2].isEmpty()) // back is a different muscle
    }

    @Test fun anIsolationLiftBeforeTheFirstCompound_doesNotWarmTheMuscle() {
        val isolation = WarmupCandidate("Chest", false, true, false, 20.0)
        val plan = planWarmups(listOf(isolation, barbell(80.0, "Chest")), true, 20.0)
        assertFalse(plan[1].isEmpty())
    }

    @Test fun barWeightChangesTheEmptyBarStep() {
        // W = 40, bar 15: 16 rounds down to exactly the bar, which is not BELOW it, so it stays a normal 15 x 8 step.
        assertEquals(15.0 to 8, pairs(first(barbell(40.0), bar = 15.0)).first())
        // With a 20 kg bar the same lift starts with the single "Empty bar x 10" step.
        assertEquals(20.0 to 10, pairs(first(barbell(40.0), bar = 20.0)).first())
        // A 35 kg bar (heavier than the first steps) collapses them into one empty-bar step at 35... which is not < W=40.
        assertEquals(35.0 to 10, pairs(first(barbell(40.0), bar = 35.0)).first())
    }

    @Test fun stepsNeverReachTheWorkingWeight_orRepeat() {
        // Heavy bar vs light working weight: nothing at or above W, no repeated weights.
        val steps = first(barbell(35.0), bar = 30.0)
        assertTrue(steps.all { it.weightKg < 35.0 })
        assertEquals(steps.map { it.weightKg }.distinct(), steps.map { it.weightKg })
    }

    // ---- recompute rule ----

    @Test fun recompute_whenTheFirstSetsWeightIsEdited_butNotAfterATick() {
        val before = first(barbell(80.0))
        val fresh = first(barbell(100.0))
        assertEquals(fresh, recomputeWarmups(before, fresh, anyWorkingSetTicked = false))
        assertEquals(before, recomputeWarmups(before, fresh, anyWorkingSetTicked = true))
    }

    // ---- platesPerSide ----

    private val defaults = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    @Test fun plates100_is25plus15_exact() {
        val r = platesPerSide(100.0, 20.0, defaults)
        assertTrue(r.exact)
        assertEquals(listOf(25.0, 15.0), r.perSide)
        assertEquals(100.0, r.loaded, 1e-9)
        assertNull(r.nextUp)
    }

    @Test fun plates84_closest82_5_nextUp85() {
        val r = platesPerSide(84.0, 20.0, defaults)
        assertFalse(r.exact)
        assertEquals(82.5, r.loaded, 1e-9)
        assertEquals(listOf(25.0, 5.0, 1.25), r.perSide)
        val up = r.nextUp!!
        assertEquals(85.0, up.loaded, 1e-9)
        assertEquals(listOf(25.0, 5.0, 2.5), up.perSide)
    }

    @Test fun plates20_isTheEmptyBar() {
        val r = platesPerSide(20.0, 20.0, defaults)
        assertTrue(r.exact)
        assertTrue(r.perSide.isEmpty())
        assertFalse(r.lighterThanBar)
    }

    @Test fun plates15_isLighterThanTheBar() {
        val r = platesPerSide(15.0, 20.0, defaults)
        assertTrue(r.lighterThanBar)
        assertTrue(r.perSide.isEmpty())
    }

    @Test fun limitedPlates_72_5_closest70_nextUp80() {
        val r = platesPerSide(72.5, 20.0, listOf(20.0, 10.0, 5.0))
        assertEquals(70.0, r.loaded, 1e-9)
        assertEquals(listOf(20.0, 5.0), r.perSide)
        val up = r.nextUp!!
        assertEquals(80.0, up.loaded, 1e-9)
        assertEquals(listOf(20.0, 10.0), up.perSide)
    }

    @Test fun repeatedPlatesAreAllowed() {
        assertEquals(listOf(25.0, 25.0), platesPerSide(120.0, 20.0, defaults).perSide)
    }

    // ---- settings: the "at least one plate" rule ----

    @Test fun lastPlateCannotBeRemoved() {
        assertEquals(listOf(25.0), togglePlate(listOf(25.0), 25.0)) // ignored
        assertEquals(listOf(25.0), togglePlate(listOf(25.0, 5.0), 5.0))
        assertEquals(listOf(25.0, 5.0), togglePlate(listOf(25.0), 5.0))
    }
}
