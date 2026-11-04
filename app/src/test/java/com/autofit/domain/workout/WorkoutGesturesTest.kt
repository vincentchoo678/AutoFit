package com.autofit.domain.workout

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.PreviousSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class WorkoutGesturesTest {

    // ---- moveItem
    @Test fun moveForward() = assertEquals(listOf("b", "c", "a", "d"), moveItem(listOf("a", "b", "c", "d"), 0, 2))
    @Test fun moveBackward() = assertEquals(listOf("c", "a", "b", "d"), moveItem(listOf("a", "b", "c", "d"), 2, 0))
    @Test fun moveSameIndexUnchanged() {
        val l = listOf(1, 2, 3)
        assertSame(l, moveItem(l, 1, 1))
    }
    @Test fun moveOutOfRangeUnchanged() {
        val l = listOf(1, 2, 3)
        assertSame(l, moveItem(l, -1, 1))
        assertSame(l, moveItem(l, 0, 3))
        assertSame(l, moveItem(l, 5, 0))
    }
    @Test fun moveDoesNotMutateInput() {
        val l = listOf(1, 2, 3)
        moveItem(l, 0, 2)
        assertEquals(listOf(1, 2, 3), l)
    }

    // ---- dragTargetIndex
    @Test fun smallOffsetStaysPut() = assertEquals(2, dragTargetIndex(2, 20f, 100f, 5))
    @Test fun halfSlotRoundsUp() = assertEquals(3, dragTargetIndex(2, 50f, 100f, 5))
    @Test fun justUnderHalfStays() = assertEquals(2, dragTargetIndex(2, 49f, 100f, 5))
    @Test fun negativeOffsetMovesUp() = assertEquals(1, dragTargetIndex(2, -60f, 100f, 5))
    @Test fun clampsAtBothEnds() {
        assertEquals(4, dragTargetIndex(2, 900f, 100f, 5))
        assertEquals(0, dragTargetIndex(2, -900f, 100f, 5))
    }
    @Test fun zeroItemHeightReturnsFrom() {
        assertEquals(2, dragTargetIndex(2, 500f, 0f, 5))
        assertEquals(2, dragTargetIndex(2, 500f, -1f, 5))
    }

    // ---- remapTimerExerciseIndex
    @Test fun timerFollowsMovedItem() = assertEquals(3, remapTimerExerciseIndex(1, 1, 3))
    @Test fun itemsBetweenShiftDownWhenMovedForward() {
        assertEquals(1, remapTimerExerciseIndex(2, 1, 3))
        assertEquals(2, remapTimerExerciseIndex(3, 1, 3))
    }
    @Test fun itemsBetweenShiftUpWhenMovedBackward() {
        assertEquals(2, remapTimerExerciseIndex(1, 3, 1))
        assertEquals(3, remapTimerExerciseIndex(2, 3, 1))
    }
    @Test fun unaffectedIndicesUnchanged() {
        assertEquals(0, remapTimerExerciseIndex(0, 1, 3))
        assertEquals(4, remapTimerExerciseIndex(4, 1, 3))
        assertEquals(2, remapTimerExerciseIndex(2, 2, 2))
    }

    // ---- remapTimerSetNumber
    @Test fun deletedSetCancelsTimer() = assertNull(remapTimerSetNumber(2, 2))
    @Test fun laterSetShiftsDown() = assertEquals(2, remapTimerSetNumber(3, 2))
    @Test fun earlierSetUnchanged() = assertEquals(1, remapTimerSetNumber(1, 2))

    // ---- formatPrevious
    @Test fun previousNull() = assertEquals("-", formatPrevious(null))
    @Test fun previousBodyweightOneRep() = assertEquals("1 rep", formatPrevious(PreviousSet(1, 0f, 1, 2f)))
    @Test fun previousBodyweightManyReps() = assertEquals("8 reps", formatPrevious(PreviousSet(1, 0f, 8, 2f)))
    @Test fun previousWeighted() = assertEquals("40 kg x 8", formatPrevious(PreviousSet(1, 40f, 8, 2f)))
    @Test fun previousKeepsDecimal() = assertEquals("42.5 kg x 6", formatPrevious(PreviousSet(1, 42.5f, 6, 2f)))

    // ---- adjustSetRestSeconds
    // Rest dialog steps are 5 s and the range is 0:00-10:00 (0 = "No rest").
    @Test fun noRestPlusTurnsOnAtOneStep() =
        assertEquals(AutoFitConstants.REST_ADJUST_STEP_SEC, adjustSetRestSeconds(0, AutoFitConstants.REST_ADJUST_STEP_SEC))
    @Test fun noRestMinusStaysZero() = assertEquals(0, adjustSetRestSeconds(0, -5))
    @Test fun minusDownToZeroMeansNoRest() = assertEquals(0, adjustSetRestSeconds(5, -5))
    @Test fun plusClampsToMax() = assertEquals(AutoFitConstants.REST_MAX_SECONDS, adjustSetRestSeconds(595, 15))
    @Test fun normalAdjust() = assertEquals(105, adjustSetRestSeconds(90, 15))
}
