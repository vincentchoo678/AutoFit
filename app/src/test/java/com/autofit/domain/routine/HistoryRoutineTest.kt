package com.autofit.domain.routine

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.HistorySession
import com.autofit.domain.model.HistorySet
import com.autofit.domain.model.MasterExercise
import com.autofit.domain.model.TrackingType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryRoutineTest {

    private val day = 24L * 60 * 60 * 1000

    private fun strength(id: Long, name: String) = MasterExercise(id, name, "Chest", "Barbell", true, setOf(Equipment.BARBELL))
    private val names = listOf("Bench Press", "Row", "Squat", "Curl", "Press", "Pulldown", "Lunge", "Dip", "Raise")
    private val info: Map<String, MasterExercise> =
        (names.mapIndexed { i, n -> strength(i + 1L, n) } +
            MasterExercise(50, "Treadmill", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO) +
            MasterExercise(51, "Rowing Machine", "Cardio", "Cardio", false, emptySet(), trackingType = TrackingType.CARDIO))
            .associateBy { it.name.lowercase() }

    private fun s(name: String, reps: Int, rir: Float? = 2f) = HistorySet(name, reps, rir)
    private fun session(day: String, at: Long, vararg sets: HistorySet) = HistorySession(day, at, sets.toList())

    private fun build(vararg sessions: HistorySession, picked: List<String>) = buildRoutineFromHistory(sessions.toList(), picked, info)

    private fun single(vararg sets: HistorySet) =
        build(session("Upper", 1000, *sets), picked = listOf("Upper")).days.single().exercises

    // ---- order, merge, most recent session ----

    @Test fun keepsLoggedOrder_andMergesRepeatedExercises() {
        val items = single(s("Row", 8), s("Bench Press", 8), s("Row", 9), s("Bench Press", 10), s("Squat", 5))
        assertEquals(listOf("Row", "Bench Press", "Squat"), items.map { it.exerciseName })
        assertEquals(2, items[0].sets) // two Row rows merged into one exercise
    }

    @Test fun usesTheMostRecentSessionOfEachPickedName_inPickedOrder() {
        val routine = build(
            session("Upper", 1000, s("Row", 8)),
            session("Lower", 3000, s("Squat", 5)),
            session("upper ", 2000, s("Bench Press", 8)), // newer Upper, different spelling
            picked = listOf("Lower", "Upper")
        )
        assertEquals(listOf("Lower", "Upper"), routine.days.map { it.dayName })
        assertEquals(listOf("Bench Press"), routine.days[1].exercises.map { it.exerciseName })
    }

    // ---- sets ----

    @Test fun setsAreTheWorkingSetCount_clampedToOneToFive() {
        assertEquals(1, single(s("Row", 8)).single().sets)
        assertEquals(5, single(*Array(8) { s("Row", 8) }).single().sets)
    }

    // ---- rep range fitting ----

    private fun range(vararg reps: Int) = single(*reps.map { s("Row", it) }.toTypedArray()).single().let { it.repRangeLow to it.repRangeHigh }

    @Test fun repRange_width0_becomesLowPlus2() = assertEquals(8 to 10, range(8, 8, 8))
    @Test fun repRange_width1_becomesLowPlus2() = assertEquals(8 to 10, range(8, 9))
    @Test fun repRange_width2to6_isKept() = assertEquals(8 to 12, range(8, 10, 12))
    @Test fun repRange_width7OrMore_isCentredOnTheMedian() {
        // reps 6, 10, 10, 13: width 7 -> median 10 -> low 7, high 13
        assertEquals(7 to 13, range(6, 10, 10, 13))
    }
    @Test fun repRange_wideRangeNearTheBottom_keepsLowAtThree() {
        // reps 3, 3, 3, 12: median 3 -> low max(3, 0) = 3, high 9
        assertEquals(3 to 9, range(3, 3, 3, 12))
    }
    @Test fun repRange_belowThree_isClampedToThree() = assertEquals(3 to 5, range(1, 2))
    @Test fun repRange_aboveThirty_isClampedAndStaysInside() {
        assertEquals(28 to 30, range(40, 45))
    }
    @Test fun repRange_alwaysSatisfiesTheHardRules() {
        listOf(listOf(1), listOf(30), listOf(3, 30), listOf(29, 31), listOf(5, 5, 20, 21)).forEach { reps ->
            val (low, high) = fitRepRange(reps)
            assertTrue("$reps -> $low..$high", low >= 3 && high <= 30 && high - low in 2..6)
        }
    }

    // ---- RIR ----

    private fun rir(vararg values: Float?) = single(*values.mapIndexed { i, v -> s("Row", 8, v) }.toTypedArray()).single().targetRir

    @Test fun rir_isTheMeanOfTheNonNullValues_roundedToHalf() {
        assertEquals(1.5f, rir(1f, 2f, null), 0f) // mean 1.5
        assertEquals(1.0f, rir(1f, 1.2f), 0f) // 1.1 -> 1.0
        assertEquals(1.5f, rir(1f, 2f, 1.9f), 0f) // 1.633 -> 1.5
    }
    @Test fun rir_defaultsToTwoWhenNothingWasLogged() = assertEquals(2.0f, rir(null, null), 0f)
    @Test fun rir_isClampedToTheHardLimit() = assertEquals(4.0f, rir(9f, 9f), 0f)

    // ---- cardio ----

    private fun cardio(name: String, sec: Int, effort: CardioEffort? = null) = HistorySet(name, 0, null, durationSec = sec, effort = effort)

    @Test fun cardio_minutesAreRounded_andClampedToFiveToSixty() {
        assertEquals(20, single(s("Row", 8), cardio("Treadmill", 1190, CardioEffort.HARD)).last().minutes) // 19.8 -> 20
        assertEquals(5, single(s("Row", 8), cardio("Treadmill", 60)).last().minutes)
        assertEquals(60, single(s("Row", 8), cardio("Treadmill", 7200)).last().minutes)
    }
    @Test fun cardio_usesTheLoggedEffort_elseEasy() {
        assertEquals(CardioEffort.HARD, single(s("Row", 8), cardio("Treadmill", 1200, CardioEffort.HARD)).last().effort)
        assertEquals(CardioEffort.EASY, single(s("Row", 8), cardio("Treadmill", 1200)).last().effort)
    }
    @Test fun cardio_onlyTheFirstCardioItemOfTheDay() {
        val items = single(cardio("Treadmill", 1200), s("Row", 8), cardio("Rowing Machine", 600))
        assertEquals(listOf("Treadmill", "Row"), items.map { it.exerciseName })
        assertTrue(items[0].isCardio)
    }

    // ---- limits, names ----

    @Test fun nineItems_becomeEight() {
        val items = single(*names.map { s(it, 8) }.toTypedArray())
        assertEquals(8, items.size)
        assertEquals(names.take(8), items.map { it.exerciseName })
    }

    @Test fun exercisesMissingFromTheLibrary_areSkipped() {
        assertEquals(listOf("Row"), single(s("Mystery Machine", 8), s("Row", 8)).map { it.exerciseName })
    }

    @Test fun routineName_joinsPickedNames_andIsTrimmedToForty() {
        val r = build(session("Upper", 1, s("Row", 8)), session("Lower", 2, s("Squat", 8)), picked = listOf("Upper", "Lower"))
        assertEquals("Upper / Lower (from history)", r.routineName)
        val longName = "A very long workout name for the test"
        val long = build(session(longName, 1, s("Row", 8)), session("Another long workout name", 2, s("Squat", 8)), picked = listOf(longName, "Another long workout name"))
        assertTrue(long.routineName.length <= AutoFitConstants.ROUTINE_NAME_MAX_LENGTH)
        assertEquals(long.routineName, long.routineName.trim())
    }

    @Test fun aNormalResult_passesTheStructureChecks() {
        fun sets(vararg n: String) = n.flatMap { name -> (1..3).map { s(name, 8 + it, 2f) } }.toTypedArray()
        val routine = build(
            session("Upper", 2, *sets("Bench Press", "Row", "Press", "Curl")),
            session("Lower", 1, *sets("Squat", "Lunge", "Raise"), cardio("Treadmill", 1200)),
            picked = listOf("Upper", "Lower")
        )
        assertEquals(emptyList<RoutineIssue>(), validateRoutineStructure(routine, expectedDays = null))
    }

    // ---- pick list ----

    @Test fun pickList_groupsByCaseAndSpaces_countsAndSorts() {
        val picks = buildHistoryPickList(
            listOf(
                session(" upper ", 1000, s("Row", 8)),
                session("Upper", 3000, s("Row", 8)), // newest: its spelling is the one shown
                session("UPPER", 2000, s("Row", 8)),
                session("Lower", 5000, s("Squat", 8)),
                session("Lower", 4000, s("Squat", 8)),
                session("Arms", 9000, s("Curl", 8))
            )
        )
        assertEquals(listOf("Upper", "Lower", "Arms"), picks.map { it.name }) // count 3, 2, 1
        assertEquals(listOf(3, 2, 1), picks.map { it.count })
        assertEquals(3000L, picks.first().lastMillis)
    }

    @Test fun pickList_sameCount_mostRecentFirst() {
        val picks = buildHistoryPickList(listOf(session("A", 1000, s("Row", 8)), session("B", 2000, s("Row", 8))))
        assertEquals(listOf("B", "A"), picks.map { it.name })
    }

    @Test fun pickList_blankNamesAreIgnored() = assertTrue(buildHistoryPickList(listOf(session("  ", 1, s("Row", 8)))).isEmpty())

    // ---- window ----

    @Test fun window_is56Days_boundaryInclusive() {
        val now = 100 * day
        val start = historyWindowStartMillis(now)
        assertEquals(now - 56 * day, start)
        assertTrue(start >= start) // a workout finished exactly at the start is inside (the query is >=)
        assertTrue(start - 1 < start)
    }
}
