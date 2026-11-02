package com.autofit.domain.model

/**
 * Raw RHR data as sourced from Health Connect (or any future wearable
 * integration). Deliberately dumb — no averaging, no deviation math, no
 * readiness logic. That all stays in [com.autofit.domain.readiness.EvaluateReadinessUseCase],
 * which already treats an empty [sevenDayBaseline] / null [todayRhr] as
 * the trigger for fallback RIR-only autoregulation. This class's only job
 * is to be honest about what data actually exists.
 */
data class RhrReadinessSnapshot(
    val todayRhr: Int?,
    /** Up to 7 daily-average RHR values from the 7 days prior to today. Empty if unavailable. */
    val sevenDayBaseline: List<Int>
) {
    fun toReadinessInput(targetRir: Float, actualRir: Float): ReadinessInput = ReadinessInput(
        sevenDayRhrBaseline = sevenDayBaseline,
        todayRhr = todayRhr,
        targetRir = targetRir,
        actualRir = actualRir
    )
}

/**
 * Health Connect's overall integration state, for driving UI (e.g. a
 * banner prompting install/permission grant) without the UI layer needing
 * to know anything about the Health Connect SDK directly.
 */
sealed class HealthConnectAvailability {
    /** SDK present and all required permissions granted — RHR data can be read. */
    object Available : HealthConnectAvailability()

    /** Health Connect app is not installed on this device. */
    object NotInstalled : HealthConnectAvailability()

    /** Health Connect is installed but needs a provider update before it can be used. */
    object UpdateRequired : HealthConnectAvailability()

    /** SDK is present but the user hasn't granted READ_RESTING_HEART_RATE yet. */
    object PermissionsNotGranted : HealthConnectAvailability()
}
