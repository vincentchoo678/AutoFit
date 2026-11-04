package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RestNotificationLogicTest {

    private val exercises = listOf(RestExercise("Barbell Bench Press", 3), RestExercise("Overhead Press", 2))

    // ---- text ----

    @Test fun title_isRestAndTheClock() {
        assertEquals("Rest: 1:23", restTitle(83))
        assertEquals("Rest: 0:00", restTitle(-5))
    }

    @Test fun nextText_sameExerciseNextSet() {
        val (name, set) = nextSetAfter(exercises, 0, 2)!!
        assertEquals("Next: Barbell Bench Press, set 3", restNextText(RestSnapshot(0, 120, name, set)))
    }

    @Test fun nextText_lastSetOfAnExercise_goesToTheNextExercisesFirstSet() {
        val (name, set) = nextSetAfter(exercises, 0, 3)!!
        assertEquals("Overhead Press" to 1, name to set)
        assertEquals("Next: Overhead Press, set 1", restNextText(RestSnapshot(0, 120, name, set)))
    }

    @Test fun nextText_lastSetOfTheWorkout_saysLastSetDone() {
        assertNull(nextSetAfter(exercises, 1, 2))
        assertEquals("Last set done", restNextText(RestSnapshot(0, 120, null, null)))
        assertEquals("Last set done", restOverText(RestSnapshot(0, 120, null, null)))
    }

    @Test fun overText_namesTheSet() {
        assertEquals("Set 3 of Barbell Bench Press", restOverText(RestSnapshot(0, 120, "Barbell Bench Press", 3)))
    }

    // ---- +15s / Skip ----

    private val snap = RestSnapshot(endsAtMillis = 100_000L, totalSeconds = 90, nextExercise = "X", nextSetNumber = 2)

    @Test fun plus15_movesTheEndAndTheTotal() {
        val s = snap.adjusted(AutoFitConstants.REST_NOTIFICATION_ADD_SEC)
        assertEquals(115_000L, s.endsAtMillis)
        assertEquals(105, s.totalSeconds)
    }

    @Test fun plus15_atTheCeiling_movesOnlyByWhatWasApplied() {
        val s = RestSnapshot(100_000L, 595, "X", 2).adjusted(15)
        assertEquals(AutoFitConstants.REST_MAX_SECONDS, s.totalSeconds)
        assertEquals(105_000L, s.endsAtMillis)
    }

    @Test fun holder_addAndSkip_actOnTheSharedTimer() {
        val holder = RestTimerHolder()
        holder.add(15) // nothing running: no effect
        assertNull(holder.snapshot.value)

        holder.set(snap)
        holder.add(15)
        assertEquals(115_000L, holder.snapshot.value!!.endsAtMillis)

        holder.clear() // Skip
        assertNull(holder.snapshot.value)
    }

    @Test fun holder_finishIgnoresAReplacedTimer() {
        val holder = RestTimerHolder()
        holder.set(snap)
        val replaced = snap.copy(endsAtMillis = 200_000L)
        holder.set(replaced)
        holder.finish(snap) // the old rest ending must not clear the new one
        assertEquals(replaced, holder.snapshot.value)
        holder.finish(replaced)
        assertNull(holder.snapshot.value)
    }

    // ---- should alert ----

    @Test fun alert_onlyInTheBackgroundWithSettingOnAndPermission() {
        assertTrue(shouldPostRestOverAlert(appInForeground = false, settingOn = true, notificationsAllowed = true))
        assertFalse(shouldPostRestOverAlert(appInForeground = true, settingOn = true, notificationsAllowed = true))
        assertFalse(shouldPostRestOverAlert(appInForeground = false, settingOn = false, notificationsAllowed = true))
        assertFalse(shouldPostRestOverAlert(appInForeground = false, settingOn = true, notificationsAllowed = false))
    }
}
