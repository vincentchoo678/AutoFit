package com.autofit.domain.workout

import com.autofit.domain.model.CardioEffort
import com.autofit.domain.model.CardioResult
import org.junit.Assert.assertEquals
import org.junit.Test

class CardioInputTest {

    private fun valid(minutes: String, km: String = "", effort: CardioEffort? = CardioEffort.EASY) =
        (parseCardioInput(minutes, km, effort) as CardioInputResult.Valid).result

    @Test fun minutesBecomeSeconds_andDistanceIsOptional() {
        assertEquals(CardioResult(1200, null, CardioEffort.EASY), valid("20"))
    }

    @Test fun distanceInKm_becomesWholeMetres_commaOrDot() {
        assertEquals(3500, valid("20", "3.5").distanceMeters)
        assertEquals(3500, valid("20", "3,5").distanceMeters)
        assertEquals(null, valid("20", "0").distanceMeters) // zero distance is "none"
    }

    @Test fun badMinutes_isRejected() {
        listOf("", "0", "-5", "abc", "601", "2.5").forEach {
            assertEquals(it, CardioInputResult.Invalid(CardioField.MINUTES), parseCardioInput(it, "", CardioEffort.EASY))
        }
    }

    @Test fun badDistance_isRejected() {
        listOf("abc", "-1", "1001").forEach {
            assertEquals(it, CardioInputResult.Invalid(CardioField.DISTANCE), parseCardioInput("20", it, CardioEffort.EASY))
        }
    }

    @Test fun effortCanBeNull_forImportedStyleRows() {
        assertEquals(null, valid("20", effort = null).effort)
    }

    @Test fun distanceText_hasOneDecimal() {
        assertEquals("3.5", formatDistanceKm(3500))
        assertEquals("0.0", formatDistanceKm(0))
    }
}
