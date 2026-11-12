package com.autofit.domain.model

import com.autofit.domain.common.AutoFitConstants

/** How physically active the user's day is outside training (docs/training-principles.md 0b). The enum name is what the AI receives. */
enum class DailyActivity(val label: String) {
    SEDENTARY("Mostly sitting (desk work, studying, driving)"),
    ON_FEET("On my feet most of the day (retail, teaching, nursing, hospitality)"),
    PHYSICAL("Physically demanding work (construction, warehouse, manual trades, delivery)")
}

/** Optional on purpose: "Prefer not to say" is a valid answer, and nothing local depends on it. */
enum class Gender(val label: String) {
    MALE("Male"),
    FEMALE("Female"),
    PREFER_NOT_TO_SAY("Prefer not to say")
}

sealed interface AgeCheck {
    data class Valid(val years: Int) : AgeCheck
    /** [message] is shown under the field. Blank gets the same message as out of range: the field is required. */
    data class Invalid(val message: String) : AgeCheck
}

const val AGE_RANGE_MESSAGE = "AutoFit is designed for ages ${AutoFitConstants.AGE_MIN} to ${AutoFitConstants.AGE_MAX}."

fun validateAge(text: String): AgeCheck {
    val years = text.trim().toIntOrNull() ?: return AgeCheck.Invalid(AGE_RANGE_MESSAGE)
    return if (years in AutoFitConstants.AGE_MIN..AutoFitConstants.AGE_MAX) AgeCheck.Valid(years) else AgeCheck.Invalid(AGE_RANGE_MESSAGE)
}

/** Profiles saved before profile-v2 have no age or daily activity: Today asks once. Gender is never asked afterwards. */
fun UserProfile.needsMoreInfo(): Boolean = age == null || dailyActivity == null

/** Gentle (never blocking) caption: new lifters tend to do better on fewer days. */
fun ExperienceLevel.suggestsFewerDays(daysPerWeek: Int): Boolean =
    (this == ExperienceLevel.NEW || this == ExperienceLevel.SOME) && daysPerWeek >= 5

const val FEWER_DAYS_HINT = "Most people new to training stick with 3-4 days a week."
