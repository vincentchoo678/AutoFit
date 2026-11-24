package com.autofit.presentation.profile

import com.autofit.domain.auth.AuthUser
import com.autofit.domain.model.Equipment
import com.autofit.domain.model.ExperienceLevel
import com.autofit.domain.model.TrainingGoal
import com.autofit.domain.model.TrainingLocation
import com.autofit.domain.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Test

/** profile-today-polish spec §3, rows 1-7 and 10. */
class ProfileHubFormatTest {

    @Test fun row1_twoWords() = assertEquals("TU", initials("Test user", "test.user@autofit.debug"))
    @Test fun row2_oneWord() = assertEquals("V", initials("vincent", null))
    @Test fun row3_noName_usesTheEmail() = assertEquals("S", initials(null, "sam@example.com"))
    @Test fun row4_extraSpaces_firstTwoWords() = assertEquals("AM", initials("  Ana  Maria  Lopez ", null))
    @Test fun row5_nothing_isAQuestionMark() {
        assertEquals("?", initials("", ""))
        assertEquals("?", initials(null, null))
        assertEquals("?", initials("   ", "  "))
    }

    @Test fun identityTitle_nameElseEmail() {
        assertEquals("Test user", identityTitle(" Test user ", "a@b.c"))
        assertEquals("a@b.c", identityTitle("  ", "a@b.c"))
        assertEquals("a@b.c", identityTitle(null, "a@b.c"))
    }

    @Test fun row6_consistentThreeDaysGym() {
        val p = UserProfile(ExperienceLevel.CONSISTENT, TrainingGoal.STRENGTH, 3, TrainingLocation.GYM, emptySet())
        assertEquals("Consistent · 3 days · Full gym", trainingSummary(p))
    }

    @Test fun row7_newOneDay_singularDay() {
        val p = UserProfile(ExperienceLevel.NEW, TrainingGoal.GENERAL_FITNESS, 1, TrainingLocation.HOME, setOf(Equipment.DUMBBELLS))
        assertEquals("New to training · 1 day · ${equipmentText(p)}", trainingSummary(p))
    }

    @Test fun row10_providerLine() {
        assertEquals("Signed in with Google", providerLine(AuthUser("u", "N", "n@gmail.com", isPasswordAccount = false)))
        assertEquals("Signed in with email", providerLine(AuthUser("u", null, "n@x.com", isPasswordAccount = true)))
    }
}
