package com.autofit.domain.model

import java.time.LocalDate

/**
 * A [ReadinessAssessment] as persisted for a specific calendar day, plus
 * the consecutive-RED streak that was in effect at that evaluation.
 *
 * Note: java.time.LocalDate is pure JVM and works fine in domain-module
 * unit tests without any Android dependency. If your app's minSdk is below
 * 26, enable core library desugaring in the ANDROID app module's
 * build.gradle so this type resolves correctly on-device — the domain
 * module itself needs no such config.
 */
data class DailyReadinessRecord(
    val date: LocalDate,
    val assessment: ReadinessAssessment,
    val consecutiveRedFlags: Int
)
