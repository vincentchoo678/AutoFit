package com.autofit.presentation.library

import com.autofit.domain.model.Equipment
import com.autofit.domain.model.MasterExercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryFilterTest {

    private val bench = MasterExercise(1, "Barbell Bench Press", "Chest", "Barbell", true, setOf(Equipment.BARBELL, Equipment.BENCH))
    private val pushUp = MasterExercise(2, "Push-Up", "Chest", "Bodyweight", true, emptySet())
    private val invertedRow = MasterExercise(3, "Inverted Row (Table)", "Back", "Bodyweight", true, emptySet())
    private val ringRow = MasterExercise(4, "Ring Row", "Back", "Bodyweight", true, emptySet(), isCustom = true)
    private val all = listOf(bench, pushUp, invertedRow, ringRow)

    @Test fun noFilters_sortedByName() {
        assertEquals(
            listOf("Barbell Bench Press", "Inverted Row (Table)", "Push-Up", "Ring Row"),
            filterLibrary(all, "", null, false, emptySet()).map { it.name }
        )
    }

    @Test fun backWithAvailableToMe_forABodyweightOnlyProfile() {
        val result = filterLibrary(all, "", "Back", true, emptySet())
        assertEquals(listOf("Inverted Row (Table)", "Ring Row"), result.map { it.name }) // custom ones are listed locally
    }

    @Test fun availableOnly_hidesWhatNeedsEquipmentYouLack() {
        assertEquals(listOf("Push-Up"), filterLibrary(all, "", "Chest", true, emptySet()).map { it.name })
        assertEquals(2, filterLibrary(all, "", "Chest", true, setOf(Equipment.BARBELL, Equipment.BENCH)).size)
    }

    @Test fun searchIsCaseInsensitiveAndTrimmed() {
        assertEquals(listOf("Ring Row"), filterLibrary(all, "  RING ", null, false, emptySet()).map { it.name })
        assertEquals(emptyList<String>(), filterLibrary(all, "zzz", null, false, emptySet()).map { it.name })
    }

    @Test fun captionsAndLabels() {
        assertEquals("Chest, Barbell", exerciseSubtitle(bench))
        assertEquals("Compound", kindLabel(bench))
        assertEquals("Isolation", kindLabel(bench.copy(isCompound = false)))
        assertEquals("Not available with your current equipment", availabilityCaption(bench, emptySet()))
        assertNull(availabilityCaption(pushUp, emptySet()))
    }
}
