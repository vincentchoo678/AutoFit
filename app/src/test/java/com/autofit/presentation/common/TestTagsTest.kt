package com.autofit.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TestTagsTest {
    @Test
    fun indexedTagsUseDocumentedStrings() {
        assertEquals("workout_ex_1", TestTags.workoutEx(1))
        assertEquals("workout_ex_2_reason", TestTags.workoutExReason(2))
        assertEquals("workout_ex_2_callout", TestTags.workoutExCallout(2))
        assertEquals("workout_ex_1_set_3", TestTags.setRow(1, 3))
        assertEquals("workout_ex_1_set_3_kg", TestTags.setWeight(1, 3))
        assertEquals("workout_ex_1_set_3_reps", TestTags.setReps(1, 3))
        assertEquals("workout_ex_1_set_3_rir", TestTags.setRir(1, 3))
        assertEquals("workout_ex_1_set_3_done", TestTags.setDone(1, 3))
        assertEquals("workout_ex_1_effort_easy", TestTags.effort(1, "easy"))
        assertEquals("profile_level_some", TestTags.profileLevel("some"))
        assertEquals("demo_red", TestTags.demo("red"))
        assertEquals("keypad_7", TestTags.keypad("7"))
    }

    @Test
    fun constantsAreUniqueAndLowerSnakeCase() {
        val all = TestTags.allConstants()
        assertTrue(all.isNotEmpty())
        assertEquals("duplicate tag constant", all.size, all.toSet().size)
        all.forEach { assertTrue("bad tag: $it", it.matches(Regex("[a-z0-9]+(_[a-z0-9]+)*"))) }
    }
}
