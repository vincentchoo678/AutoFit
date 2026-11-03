package com.autofit.data.healthconnect

import android.content.Context
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.autofit.domain.model.HealthConnectAvailability
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.repository.RhrDataSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * Concrete [RhrDataSource] backed by Health Connect.
 *
 * Requires in the app manifest:
 *   <uses-permission android:name="android.permission.health.READ_RESTING_HEART_RATE" />
 *
 * Requires in build.gradle:
 *   implementation("androidx.health.connect:connect-client:<latest>")
 *
 * Every public method here catches its own exceptions and degrades to
 * "no data" rather than propagating — Health Connect availability and
 * permission state can change at any time (app uninstalled mid-session,
 * permission revoked in system settings, provider hiccup), and per the
 * spec this must never crash the readiness flow.
 */
class HealthConnectManager(private val context: Context) : RhrDataSource {

    /**
     * Null if the SDK isn't available on this device — checked once per
     * access rather than cached permanently, since availability can change
     * (e.g. user installs Health Connect while the app is running).
     */
    private val healthConnectClient: HealthConnectClient?
        get() = if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }

    override suspend fun getAvailability(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_UNAVAILABLE ->
                HealthConnectAvailability.NotInstalled

            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                HealthConnectAvailability.UpdateRequired

            else ->
                if (hasRequiredPermissions()) {
                    HealthConnectAvailability.Available
                } else {
                    HealthConnectAvailability.PermissionsNotGranted
                }
        }
    }

    override suspend fun hasRequiredPermissions(): Boolean {
        val client = healthConnectClient ?: return false
        return try {
            client.permissionController.getGrantedPermissions().containsAll(REQUIRED_PERMISSIONS)
        } catch (e: Exception) {
            // Permission check itself can fail (provider disconnected mid-call, etc).
            // Treat as "not granted" rather than crashing.
            false
        }
    }

    override suspend fun getRhrSnapshot(): RhrReadinessSnapshot {
        val client = healthConnectClient
        if (client == null || !hasRequiredPermissions()) {
            return EMPTY_SNAPSHOT
        }

        return try {
            val zone = ZoneId.systemDefault()
            val now = Instant.now()
            val startOfToday = LocalDate.now(zone).atStartOfDay(zone).toInstant()
            val baselineWindowStart = startOfToday.minus(7, ChronoUnit.DAYS)

            // Two separate windows so "today" can never leak into its own baseline average.
            val baselineRecords = readRestingHeartRate(client, baselineWindowStart, startOfToday)
            val todayRecords = readRestingHeartRate(client, startOfToday, now)

            val dailyBaselineAverages = baselineRecords
                .groupBy { it.time.atZone(zone).toLocalDate() }
                .values
                .mapNotNull { dayRecords ->
                    dayRecords.map { it.beatsPerMinute }
                        .takeIf { it.isNotEmpty() }
                        ?.average()
                        ?.roundToInt()
                }

            val todayRhr = todayRecords
                .maxByOrNull { it.time }
                ?.beatsPerMinute
                ?.toInt()

            RhrReadinessSnapshot(
                todayRhr = todayRhr,
                sevenDayBaseline = dailyBaselineAverages
            )
        } catch (e: Exception) {
            // Query failure of any kind (revoked permission mid-read, provider
            // crash, etc.) -> graceful fallback, never propagate.
            EMPTY_SNAPSHOT
        }
    }

    private suspend fun readRestingHeartRate(
        client: HealthConnectClient,
        start: Instant,
        end: Instant
    ): List<RestingHeartRateRecord> {
        val request = ReadRecordsRequest(
            recordType = RestingHeartRateRecord::class,
            timeRangeFilter = TimeRangeFilter.between(start, end)
        )
        return client.readRecords(request).records
    }

    companion object {
        /** The single permission this app needs from Health Connect, per spec section 1. */
        val REQUIRED_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(RestingHeartRateRecord::class)
        )

        private val EMPTY_SNAPSHOT = RhrReadinessSnapshot(todayRhr = null, sevenDayBaseline = emptyList())

        /**
         * Hand this to `rememberLauncherForActivityResult` in the Composable
         * that requests permissions, e.g.:
         *
         *   val permissionLauncher = rememberLauncherForActivityResult(
         *       contract = HealthConnectManager.createPermissionRequestContract()
         *   ) { granted -> /* re-check hasRequiredPermissions() */ }
         *
         *   permissionLauncher.launch(HealthConnectManager.REQUIRED_PERMISSIONS)
         */
        fun createPermissionRequestContract(): ActivityResultContract<Set<String>, Set<String>> =
            PermissionController.createRequestPermissionResultContract()

        /** Play Store package for Health Connect, useful for building an install-prompt Intent when [HealthConnectAvailability.NotInstalled]. */
        const val HEALTH_CONNECT_PACKAGE_NAME = "com.google.android.apps.healthdata"
    }
}
