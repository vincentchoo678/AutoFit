package com.autofit.data.mapper

import com.autofit.domain.model.Equipment

// Stored as comma-separated tokens. Explicit `when` both ways (never valueOf) so renaming an enum
// entry can't silently change stored text, and an unknown token is skipped instead of crashing.

fun Equipment.toDbToken(): String = when (this) {
    Equipment.DUMBBELLS -> "DUMBBELLS"
    Equipment.BARBELL -> "BARBELL"
    Equipment.BENCH -> "BENCH"
    Equipment.PULL_UP_BAR -> "PULL_UP_BAR"
    Equipment.RESISTANCE_BANDS -> "RESISTANCE_BANDS"
    Equipment.KETTLEBELL -> "KETTLEBELL"
    Equipment.CABLE_STATION -> "CABLE_STATION"
    Equipment.MACHINES -> "MACHINES"
    Equipment.TREADMILL -> "TREADMILL"
    Equipment.STATIONARY_BIKE -> "STATIONARY_BIKE"
    Equipment.ROWER -> "ROWER"
    Equipment.ELLIPTICAL -> "ELLIPTICAL"
    Equipment.STAIR_CLIMBER -> "STAIR_CLIMBER"
    Equipment.JUMP_ROPE -> "JUMP_ROPE"
    Equipment.POOL -> "POOL"
}

fun equipmentFromDbToken(token: String): Equipment? = when (token.trim()) {
    "DUMBBELLS" -> Equipment.DUMBBELLS
    "BARBELL" -> Equipment.BARBELL
    "BENCH" -> Equipment.BENCH
    "PULL_UP_BAR" -> Equipment.PULL_UP_BAR
    "RESISTANCE_BANDS" -> Equipment.RESISTANCE_BANDS
    "KETTLEBELL" -> Equipment.KETTLEBELL
    "CABLE_STATION" -> Equipment.CABLE_STATION
    "MACHINES" -> Equipment.MACHINES
    "TREADMILL" -> Equipment.TREADMILL
    "STATIONARY_BIKE" -> Equipment.STATIONARY_BIKE
    "ROWER" -> Equipment.ROWER
    "ELLIPTICAL" -> Equipment.ELLIPTICAL
    "STAIR_CLIMBER" -> Equipment.STAIR_CLIMBER
    "JUMP_ROPE" -> Equipment.JUMP_ROPE
    "POOL" -> Equipment.POOL
    else -> null
}

/** Ordered by enum declaration so the same set always produces the same string. */
fun Set<Equipment>.toDbString(): String = sortedBy { it.ordinal }.joinToString(",") { it.toDbToken() }

/** Empty string = no equipment (bodyweight). Unknown tokens are ignored. */
fun parseEquipmentSet(raw: String): Set<Equipment> =
    raw.split(",").mapNotNull { equipmentFromDbToken(it) }.toSet()
