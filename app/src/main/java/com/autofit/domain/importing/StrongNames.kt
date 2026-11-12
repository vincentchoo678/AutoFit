package com.autofit.domain.importing

import com.autofit.domain.exercise.MUSCLE_GROUPS
import com.autofit.domain.model.Equipment

// Matching Strong exercise names to AutoFit exercises. Never fuzzy-guesses: an unmatched name goes to the review step.

/** Lowercase, hyphens as spaces, repeated spaces collapsed, trimmed. "Pull-Up " and "pull  up" share one key. */
fun canonicalKey(name: String): String =
    name.trim().lowercase().replace('-', ' ').replace(Regex("\\s+"), " ")

enum class MatchRule { EXACT, BRACKET, ALIAS }

/** What a new custom exercise would look like for an unmatched name (editable on the review screen). */
data class InferredExercise(
    val muscleGroup: String,
    val equipment: Set<Equipment>,
    val isCardio: Boolean,
    val isCompound: Boolean
)

sealed interface NameMatch {
    data class Matched(val libraryName: String, val rule: MatchRule) : NameMatch

    /** [assisted]: never merged into the unassisted exercise, so it defaults to "Create as custom". */
    data class Unmatched(val inferred: InferredExercise, val assisted: Boolean) : NameMatch
}

private val Bracket = Regex("""^(.*?)\s*\(([^()]*)\)$""")
private val AnyBracket = Regex("""\(([^()]*)\)""")

/** Equipment words for which dropping the equipment still names the same exercise (Squat (Barbell) -> Squat). */
private val BareAllowed = setOf("barbell", "machine", "bodyweight")

/**
 * Order: 1 exact; 2 "<Movement> (<Equipment>)" -> "<Equipment> <Movement>" (and the bare movement for barbell,
 * machine and bodyweight); 3 the alias table. "Assisted" names only ever match exactly.
 */
fun matchStrongName(
    strongName: String,
    libraryNames: Collection<String>,
    aliases: Map<String, String> = StrongAliases.table
): NameMatch {
    val key = canonicalKey(strongName)
    val byKey = libraryNames.associateBy { canonicalKey(it) }
    val assisted = "assisted" in key

    byKey[key]?.let { return NameMatch.Matched(it, MatchRule.EXACT) }
    if (!assisted) {
        Bracket.matchEntire(key)?.let { m ->
            val movement = m.groupValues[1].trim()
            val equipment = m.groupValues[2].trim()
            if (movement.isNotEmpty()) {
                byKey[canonicalKey("$equipment $movement")]?.let { return NameMatch.Matched(it, MatchRule.BRACKET) }
                if (equipment in BareAllowed) byKey[canonicalKey(movement)]?.let { return NameMatch.Matched(it, MatchRule.BRACKET) }
            }
        }
        aliases[key]?.let { target -> byKey[canonicalKey(target)]?.let { return NameMatch.Matched(it, MatchRule.ALIAS) } }
    }
    return NameMatch.Unmatched(inferNewExercise(strongName, allCardioShaped = false), assisted)
}

// ---------------------------------------------------------------------------------------------- inference

/**
 * Word STARTS, never the middle of a word ("crunch" contains "run"). "walk" is left out on purpose: "Farmer's Walk" is a
 * strength carry; walking cardio is caught by the rows (time or distance only) and by the alias table.
 */
private val CardioWord = Regex("""(^|[ (])(run|jog|cycl|bike|swim|ellipt|stair|jump rope|hik|treadmill|ski erg|rowing)""")

private val MuscleRules: List<Pair<String, List<String>>> = listOf(
    "Core" to listOf("crunch", "leg raise", "knee raise", "twist", "plank", "sit up", "ab wheel", "woodchop", "hollow"),
    "Legs" to listOf("squat", "lunge", "leg ", "calf", "deadlift", "hip thrust", "glute", "step up", "hamstring", "good morning"),
    "Shoulders" to listOf("overhead press", "shoulder", "lateral raise", "front raise", "rear delt", "arnold", "upright row", "face pull", "shrug", "push press"),
    "Arms" to listOf("curl", "tricep", "bicep", "pushdown", "skull", "forearm", "wrist"),
    "Back" to listOf("row", "pulldown", "pull up", "chin up", "lat ", "pullover", "pull apart", "back extension"),
    "Chest" to listOf("bench", "chest", "fly", "dip", "push up", "pec", "press", "crossover")
)

/** Equipment from the bracket (Dumbbell, Barbell, Cable, Machine, Smith Machine, Kettlebell, Band, Bodyweight/none). */
fun inferEquipment(strongName: String): Set<Equipment> {
    // The last "(...)" anywhere: a name like "Walk (Dumbbell) <emoji>" still shows its equipment.
    val bracket = AnyBracket.findAll(canonicalKey(strongName)).lastOrNull()?.groupValues?.get(1)?.trim().orEmpty()
    return when {
        "smith" in bracket || "machine" in bracket -> setOf(Equipment.MACHINES)
        "dumbbell" in bracket -> setOf(Equipment.DUMBBELLS)
        "barbell" in bracket -> setOf(Equipment.BARBELL)
        "cable" in bracket -> setOf(Equipment.CABLE_STATION)
        "kettlebell" in bracket -> setOf(Equipment.KETTLEBELL)
        "band" in bracket -> setOf(Equipment.RESISTANCE_BANDS)
        else -> emptySet() // Bodyweight, or no bracket
    }
}

/** Cardio is decided first (by name, or because every row is time/distance only), then the muscle keyword table. */
fun inferNewExercise(strongName: String, allCardioShaped: Boolean): InferredExercise {
    val key = canonicalKey(strongName)
    val movement = Bracket.matchEntire(key)?.groupValues?.get(1)?.trim() ?: key
    val cardio = allCardioShaped || CardioWord.containsMatchIn(key)
    if (cardio) return InferredExercise("Cardio", emptySet(), isCardio = true, isCompound = false)

    val padded = "$movement " // so "lat " and "leg " match whole words at the end
    val group = MuscleRules.firstOrNull { (_, words) -> words.any { it in padded } }?.first ?: MUSCLE_GROUPS.first()
    val compound = listOf("press", "squat", "row", "deadlift", "pull up", "chin up", "lunge", "dip", "thrust").any { it in padded }
    return InferredExercise(group, inferEquipment(strongName), isCardio = false, isCompound = compound)
}
