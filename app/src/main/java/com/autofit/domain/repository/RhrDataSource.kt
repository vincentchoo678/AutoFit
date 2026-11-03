package com.autofit.domain.repository

import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.RhrReadinessSnapshot

/**
 * Abstraction over "wherever RHR data comes from" — currently Health
 * Connect, but the domain/ViewModel layer never needs to know that. This
 * is what makes readiness evaluation unit-testable without touching the
 * Android SDK: tests can implement this interface with canned data instead
 * of mocking HealthConnectClient.
 *
 * Every method here is expected to be crash-proof: unavailable SDK,
 * ungranted permissions, or a query failure should all resolve to "no
 * data", never an exception, since domain fallback logic depends on that
 * contract.
 */
interface RhrDataSource {

    suspend fun getAvailability(): HealthConnectAvailability

    suspend fun hasRequiredPermissions(): Boolean

    /**
     * Always returns a snapshot, even when data is unavailable — in that
     * case [RhrReadinessSnapshot.todayRhr] is null and
     * [RhrReadinessSnapshot.sevenDayBaseline] is empty, which is exactly
     * what [com.autofit.domain.readiness.EvaluateReadinessUseCase] expects
     * to trigger its RIR-only fallback path.
     */
    suspend fun getRhrSnapshot(): RhrReadinessSnapshot
}
