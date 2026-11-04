package com.autofit.data.healthconnect

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * DEBUG TEST TOOLING (not domain logic): writes resting-heart-rate records so readiness can be tried on
 * an emulator with no wearable. Only reachable from UI gated by BuildConfig.DEBUG, and the write
 * permission is declared only in app/src/debug/AndroidManifest.xml, so a release build cannot write.
 */

data class SeedReading(val time: Instant, val bpm: Long)

sealed interface SeedResult {
    val message: String

    data class Success(override val message: String) : SeedResult
    data class Failure(override val message: String) : SeedResult
}

const val SEED_BASELINE_BPM = 60L
private const val BASELINE_DAYS = 7L
private val SEED_TIME_OF_DAY: LocalTime = LocalTime.of(9, 0)

/** Records older than this many days are left alone; the seeder clears this window before writing. */
private const val CLEAR_WINDOW_DAYS = 8L

/**
 * Timestamps are fitted to the read path in [HealthConnectManager.getRhrSnapshot], which is NOT changed:
 * baseline = records in [startOfToday - 7d, startOfToday), today = records in [startOfToday, now].
 * So: one 09:00-local reading for each of the previous 7 days, plus today's reading at 09:00 clamped
 * into [startOfToday, now] (a future 09:00 would fall outside the "today" window).
 */
fun buildSeedPlan(today: LocalDate, now: Instant, zone: ZoneId, todayBpm: Long): List<SeedReading> {
    val baseline = (BASELINE_DAYS downTo 1L).map { daysAgo ->
        SeedReading(today.minusDays(daysAgo).atTime(SEED_TIME_OF_DAY).atZone(zone).toInstant(), SEED_BASELINE_BPM)
    }
    val startOfToday = today.atStartOfDay(zone).toInstant()
    val nineToday = today.atTime(SEED_TIME_OF_DAY).atZone(zone).toInstant()
    val todayTime = if (nineToday.isAfter(now)) maxOf(startOfToday, now.minus(1, ChronoUnit.MINUTES)) else nineToday
    return baseline + SeedReading(todayTime, todayBpm)
}

class DebugRhrSeeder(private val context: Context) {

    private val client: HealthConnectClient?
        get() = if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(context)
        } else {
            null
        }

    suspend fun hasWritePermission(): Boolean {
        val c = client ?: return false
        return try {
            c.permissionController.getGrantedPermissions().contains(WRITE_PERMISSION)
        } catch (e: Exception) {
            false
        }
    }

    /** Clears this app's recent RHR records, then writes the 7-day baseline (60 bpm) plus today's reading. */
    suspend fun seed(todayBpm: Long): SeedResult {
        val c = client ?: return SeedResult.Failure("Health Connect isn't available on this device.")
        return try {
            val zone = ZoneId.systemDefault()
            val now = Instant.now()
            val plan = buildSeedPlan(LocalDate.now(zone), now, zone, todayBpm)
            deleteRecent(c, zone, now)
            c.insertRecords(
                plan.map { reading ->
                    RestingHeartRateRecord(
                        time = reading.time,
                        zoneOffset = zone.rules.getOffset(reading.time),
                        beatsPerMinute = reading.bpm,
                        metadata = Metadata.manualEntry()
                    )
                }
            )
            SeedResult.Success("Seeded ${plan.size} reading${if (plan.size == 1) "" else "s"}")
        } catch (e: SecurityException) {
            SeedResult.Failure("Write permission not granted.")
        } catch (e: Exception) {
            SeedResult.Failure("Couldn't write test data: ${e.javaClass.simpleName}")
        }
    }

    suspend fun clear(): SeedResult {
        val c = client ?: return SeedResult.Failure("Health Connect isn't available on this device.")
        return try {
            deleteRecent(c, ZoneId.systemDefault(), Instant.now())
            SeedResult.Success("Cleared test data")
        } catch (e: SecurityException) {
            SeedResult.Failure("Write permission not granted.")
        } catch (e: Exception) {
            SeedResult.Failure("Couldn't clear test data: ${e.javaClass.simpleName}")
        }
    }

    /** Health Connect only deletes records this app wrote, so other apps' data is never touched. */
    private suspend fun deleteRecent(c: HealthConnectClient, zone: ZoneId, now: Instant) {
        val start = LocalDate.now(zone).atStartOfDay(zone).toInstant().minus(CLEAR_WINDOW_DAYS, ChronoUnit.DAYS)
        c.deleteRecords(RestingHeartRateRecord::class, TimeRangeFilter.between(start, now))
    }

    companion object {
        val WRITE_PERMISSION: String = HealthPermission.getWritePermission(RestingHeartRateRecord::class)
    }
}
