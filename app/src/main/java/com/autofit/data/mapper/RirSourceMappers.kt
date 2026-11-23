package com.autofit.data.mapper

import com.autofit.domain.model.RirSource

// Exhaustive `when` (not enum.name) so renaming a domain enum can't silently change stored text.
fun RirSource.toDb(): String = when (this) {
    RirSource.LOGGED -> "LOGGED"
    RirSource.EFFORT_TAP -> "EFFORT_TAP"
    RirSource.IMPORTED_RPE -> "IMPORTED_RPE"
    RirSource.PLANNED -> "PLANNED"
}

/** Null or unknown text = source unknown (null), never a guess. */
fun rirSourceFromDb(text: String?): RirSource? = when (text) {
    "LOGGED" -> RirSource.LOGGED
    "EFFORT_TAP" -> RirSource.EFFORT_TAP
    "IMPORTED_RPE" -> RirSource.IMPORTED_RPE
    "PLANNED" -> RirSource.PLANNED
    else -> null
}
