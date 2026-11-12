package com.autofit.domain.importing

import com.autofit.domain.model.Equipment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrongNamesTest {

    private val names = seedLibrary().map { it.name }

    private fun match(strong: String) = matchStrongName(strong, names)

    private fun matched(strong: String): String = (match(strong) as NameMatch.Matched).libraryName

    @Test fun canonicalKey_ignoresCaseSpacesAndHyphens() {
        assertEquals("pull up", canonicalKey("  Pull-Up "))
        assertEquals("pull up", canonicalKey("PULL   UP"))
    }

    // ------------------------------------------------------------------ 1. exact

    @Test fun exact_caseInsensitive_trimmed_collapsedSpaces() {
        assertEquals(NameMatch.Matched("Barbell Row", MatchRule.EXACT), match("  barbell   ROW "))
        assertEquals(NameMatch.Matched("Pull-Up", MatchRule.EXACT), match("Pull Up")) // hyphen = space
        assertEquals(NameMatch.Matched("Push-Up", MatchRule.EXACT), match("push up"))
        assertEquals(NameMatch.Matched("Plank", MatchRule.EXACT), match("Plank"))
    }

    // ------------------------------------------------------------------ 2. bracket

    @Test fun bracket_movementEquipment_becomesEquipmentMovement() {
        assertEquals(NameMatch.Matched("Dumbbell Bench Press", MatchRule.BRACKET), match("Bench Press (Dumbbell)"))
        assertEquals(NameMatch.Matched("Cable Lateral Raise", MatchRule.BRACKET), match("Lateral Raise (Cable)"))
        assertEquals(NameMatch.Matched("Barbell Squat", MatchRule.BRACKET), match("Squat (Barbell)"))
        assertEquals(NameMatch.Matched("Barbell Bench Press", MatchRule.BRACKET), match("Bench Press (Barbell)"))
        assertEquals(NameMatch.Matched("Kettlebell Goblet Squat", MatchRule.BRACKET), match("Goblet Squat (Kettlebell)"))
    }

    @Test fun bracket_machineAndBarbellMayDropTheEquipment() {
        assertEquals(NameMatch.Matched("Leg Extension", MatchRule.BRACKET), match("Leg Extension (Machine)"))
        assertEquals(NameMatch.Matched("Overhead Press", MatchRule.BRACKET), match("Overhead Press (Barbell)"))
        assertEquals(NameMatch.Matched("Deadlift", MatchRule.BRACKET), match("Deadlift (Barbell)"))
        assertEquals(NameMatch.Matched("Plank", MatchRule.BRACKET), match("Plank (Bodyweight)"))
    }

    @Test fun bracket_dumbbellAndCableNeverDropTheEquipment() {
        // "Lateral Raise" is the dumbbell exercise: a CABLE one must not silently become it. (Cable has its own row.)
        val lib = listOf("Lateral Raise")
        assertTrue(matchStrongName("Lateral Raise (Cable)", lib, emptyMap()) is NameMatch.Unmatched)
        assertTrue(matchStrongName("Lateral Raise (Dumbbell)", lib, emptyMap()) is NameMatch.Unmatched)
    }

    // ------------------------------------------------------------------ 3. aliases

    @Test fun alias_catchesWhatTheRulesMiss() {
        assertEquals(NameMatch.Matched("Incline Dumbbell Press", MatchRule.ALIAS), match("Incline Bench Press (Dumbbell)"))
        assertEquals(NameMatch.Matched("Dumbbell Curl", MatchRule.ALIAS), match("Bicep Curl (Dumbbell)"))
        assertEquals(NameMatch.Matched("Treadmill Run", MatchRule.ALIAS), match("Running (Treadmill)"))
        assertEquals("Walking", matched("Walking")) // exact; the alias row is a safety net
    }

    @Test fun importFixAliases_matchTheirTargets_andAmbiguousNamesStayInReview() {
        mapOf(
            "Calf Press on Seated Leg Press" to "Leg Press Calf Raise",
            "Incline Row (Dumbbell)" to "Chest-Supported Dumbbell Row",
            "Incline Curl (Dumbbell)" to "Incline Dumbbell Curl",
            "Triceps Pushdown (Cable - Straight Bar)" to "Triceps Pushdown",
            "Flat Leg Raise" to "Lying Leg Raise",
            "Close Grip Pull Down" to "Close-Grip Lat Pulldown",
            "Seated Overhead Press (Dumbbell)" to "Dumbbell Shoulder Press",
            "Strict Military Press (Barbell)" to "Overhead Press",
            "Seated Calf Raise (Plate Loaded)" to "Seated Calf Raise",
            "Lat Pulldown - Wide Grip (Cable)" to "Lat Pulldown"
        ).forEach { (strong, target) ->
            assertEquals(strong, NameMatch.Matched(target, MatchRule.ALIAS), match(strong))
        }
        assertFalse(match("Triceps Extension") is NameMatch.Matched)
        assertFalse(match("Chest Dip") is NameMatch.Matched)
    }

    @Test fun everyAliasTarget_existsInTheLibrary_andIsNotAmbiguous() {
        val byKey = names.associateBy { canonicalKey(it) }
        StrongAliases.table.forEach { (strong, target) ->
            assertTrue("alias '$strong' -> '$target' is not in the library", canonicalKey(target) in byKey)
            assertEquals("alias key must be canonical: $strong", canonicalKey(strong), strong)
        }
    }

    @Test fun noAlias_mapsAnAssistedName() {
        assertTrue(StrongAliases.table.keys.none { "assisted" in it })
    }

    // ------------------------------------------------------------------ assisted + unmatched

    @Test fun assisted_isNeverMerged_intoTheUnassistedExercise() {
        val m = match("Pull Up (Assisted)")
        assertTrue(m is NameMatch.Unmatched)
        assertTrue((m as NameMatch.Unmatched).assisted)
        assertEquals("Back", m.inferred.muscleGroup)
        // The unassisted names still match normally.
        assertEquals("Pull-Up", matched("Pull Up"))
    }

    @Test fun assisted_canStillMatchExactlyAnAssistedLibraryName() {
        assertEquals(NameMatch.Matched("Assisted Pull-Up Machine", MatchRule.EXACT), match("Assisted Pull Up Machine"))
    }

    @Test fun unmatched_goesToReview_neverGuessed() {
        val m = match("Farmer's Walk (Dumbbell)")
        assertTrue(m is NameMatch.Unmatched)
        assertFalse((m as NameMatch.Unmatched).assisted)
    }

    @Test fun inference_equipmentFromTheBracket() {
        assertEquals(setOf(Equipment.DUMBBELLS), inferEquipment("Z Press (Dumbbell)"))
        assertEquals(setOf(Equipment.BARBELL), inferEquipment("Z Press (Barbell)"))
        assertEquals(setOf(Equipment.CABLE_STATION), inferEquipment("Z Press (Cable)"))
        assertEquals(setOf(Equipment.MACHINES), inferEquipment("Z Press (Machine)"))
        assertEquals(setOf(Equipment.MACHINES), inferEquipment("Z Press (Smith Machine)"))
        assertEquals(emptySet<Equipment>(), inferEquipment("Z Press (Bodyweight)"))
        assertEquals(emptySet<Equipment>(), inferEquipment("Z Press"))
    }

    @Test fun inference_muscleGroupFromKeywords() {
        fun group(n: String) = inferNewExercise(n, false).muscleGroup
        assertEquals("Chest", group("Chest Dip"))
        assertEquals("Back", group("Face Away Row (Cable)")) // row -> Back
        assertEquals("Back", group("Meadows Row (Barbell)"))
        assertEquals("Shoulders", group("Z Press Overhead Press (Barbell)"))
        assertEquals("Arms", group("Spider Curl (Dumbbell)"))
        assertEquals("Arms", group("Triceps Rope Pushdown"))
        assertEquals("Legs", group("Sissy Squat"))
        assertEquals("Legs", group("Nordic Hamstring Curl")) // hamstring beats curl
        assertEquals("Legs", group("Standing Calf Raise (Smith Machine)"))
        assertEquals("Core", group("Ab Crunch (Machine)"))
        assertEquals("Core", group("Hanging Knee Raise"))
        assertEquals("Core", group("Russian Twist (Weighted)"))
    }

    @Test fun inference_cardio_byNameOrByTimeOnlyRows() {
        assertTrue(inferNewExercise("Trail Running", false).isCardio)
        assertEquals("Cardio", inferNewExercise("Trail Running", false).muscleGroup)
        assertTrue(inferNewExercise("Sled Drag", allCardioShaped = true).isCardio)
        assertFalse(inferNewExercise("Sled Drag", allCardioShaped = false).isCardio)
    }

    // ------------------------------------------------------------------ the common Strong names

    /** The Strong names an average user has that the library covers, and what each one becomes. */
    @Test fun commonStrongNames_autoMatch() {
        val expected = mapOf(
            "Bench Press (Barbell)" to "Barbell Bench Press",
            "Bench Press (Dumbbell)" to "Dumbbell Bench Press",
            "Incline Bench Press (Dumbbell)" to "Incline Dumbbell Press",
            "Incline Bench Press (Barbell)" to "Incline Barbell Bench Press",
            "Overhead Press (Barbell)" to "Overhead Press",
            "Overhead Press (Dumbbell)" to "Dumbbell Shoulder Press",
            "Squat (Barbell)" to "Barbell Squat",
            "Front Squat (Barbell)" to "Front Squat",
            "Deadlift (Barbell)" to "Deadlift",
            "Romanian Deadlift (Barbell)" to "Romanian Deadlift",
            "Romanian Deadlift (Dumbbell)" to "Dumbbell Romanian Deadlift",
            "Bent Over Row (Barbell)" to "Barbell Row",
            "Lat Pulldown (Cable)" to "Lat Pulldown",
            "Seated Row (Cable)" to "Seated Cable Row",
            "Pull Up" to "Pull-Up",
            "Chin Up" to "Chin-Up",
            "Push Up" to "Push-Up",
            "Leg Press (Machine)" to "Leg Press",
            "Leg Extension (Machine)" to "Leg Extension",
            "Seated Leg Curl (Machine)" to "Leg Curl",
            "Hip Thrust (Barbell)" to "Barbell Hip Thrust",
            "Lateral Raise (Dumbbell)" to "Lateral Raise",
            "Lateral Raise (Cable)" to "Cable Lateral Raise",
            "Face Pull (Cable)" to "Face Pull",
            "Bicep Curl (Dumbbell)" to "Dumbbell Curl",
            "Bicep Curl (Barbell)" to "Barbell Curl",
            "Hammer Curl (Dumbbell)" to "Hammer Curl",
            "Triceps Pushdown (Cable)" to "Triceps Pushdown",
            "Chest Fly (Dumbbell)" to "Dumbbell Fly",
            "Standing Calf Raise (Machine)" to "Standing Calf Raise",
            "Hanging Leg Raise" to "Hanging Leg Raise",
            "Shrug (Dumbbell)" to "Dumbbell Shrug",
            "Running (Treadmill)" to "Treadmill Run",
            "Walking" to "Walking"
        )
        expected.forEach { (strong, lib) -> assertEquals("for $strong", lib, matched(strong)) }
    }
}
