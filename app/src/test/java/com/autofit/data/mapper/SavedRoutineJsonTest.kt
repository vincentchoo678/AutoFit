package com.autofit.data.mapper

import com.autofit.data.ai.dto.AiRoutineExerciseDto
import com.autofit.data.local.entity.SavedRoutineEntity
import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.GeneratedRoutine
import com.autofit.domain.model.RoutineDay
import com.autofit.domain.model.RoutineExercise
import com.autofit.domain.model.TrackingType
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SavedRoutineJsonTest {

    private val json = Json { ignoreUnknownKeys = true }

    // The exact shape every routine saved before cardio has (no kind / minutes / effort).
    private val oldJson =
        """{"routineName":"Old","days":[{"dayName":"Push","exercises":[""" +
            """{"exerciseName":"Barbell Bench Press","sets":4,"repRangeLow":6,"repRangeHigh":10,"targetRir":2.0}]}]}"""

    @Test fun oldRoutineJson_stillLoadsAsStrength() {
        val entity = SavedRoutineEntity(1, "Old", oldJson, isActive = true, createdAtMillis = 0)
        val saved = entity.toSavedRoutine(json)
        assertNotNull("an old routine must not silently disappear", saved)
        val e = saved!!.routine.days.single().exercises.single()
        assertEquals(TrackingType.STRENGTH, e.kind)
        assertEquals(4, e.sets)
        assertEquals(6, e.repRangeLow)
    }

    @Test fun cardioItems_roundTrip() {
        val routine = GeneratedRoutine(
            "Mixed",
            listOf(
                RoutineDay(
                    "Day 1",
                    listOf(
                        RoutineExercise("Barbell Bench Press", 3, 6, 10, 2f),
                        RoutineExercise("Stationary Bike", 1, 0, 0, 0f, TrackingType.CARDIO, 25, CardioEffort.MODERATE)
                    )
                )
            )
        )
        val text = json.encodeToString(SavedRoutineJson.serializer(), routine.toSavedJson())
        val back = json.decodeFromString(SavedRoutineJson.serializer(), text).toDomain()
        assertEquals(routine, back)
    }

    @Test fun aStrengthItemWritesNoKindNeeded_butStillReadsBack() {
        val routine = GeneratedRoutine("R", listOf(RoutineDay("D", listOf(RoutineExercise("Push-Up", 3, 8, 12, 1f)))))
        val back = json.decodeFromString(
            SavedRoutineJson.serializer(), json.encodeToString(SavedRoutineJson.serializer(), routine.toSavedJson())
        ).toDomain()
        assertEquals(routine, back)
    }

    @Test fun unknownKindAndEffortText_fallBackSafely() {
        val text = """{"routineName":"R","days":[{"dayName":"D","exercises":[""" +
            """{"exerciseName":"X","sets":1,"repRangeLow":0,"repRangeHigh":0,"targetRir":0.0,"kind":"JETPACK","minutes":20,"effort":"???"}]}]}"""
        val e = json.decodeFromString(SavedRoutineJson.serializer(), text).toDomain().days.single().exercises.single()
        assertEquals(TrackingType.STRENGTH, e.kind)
        assertEquals(CardioEffort.EASY, e.effort)
    }

    @Test fun aDamagedStrengthItem_failsToLoad_insteadOfBecomingZero() {
        val damaged = """{"routineName":"R","days":[{"dayName":"D","exercises":[{"exerciseName":"X","sets":3}]}]}"""
        val entity = SavedRoutineEntity(1, "R", damaged, isActive = false, createdAtMillis = 0)
        assertNull(entity.toSavedRoutine(json))
    }

    @Test fun theAiSchemaStaysStrict_aMissingFieldIsStillInvalid() {
        // CLAUDE.md 3.4: AI output must parse into the DTOs exactly; cardio defaults live only in the saved-routine JSON.
        assertThrows(SerializationException::class.java) {
            json.decodeFromString(AiRoutineExerciseDto.serializer(), """{"exerciseName":"X","sets":3}""")
        }
    }
}
