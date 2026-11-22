package com.autofit.domain.readiness

import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.model.CheckIn
import com.autofit.domain.model.EffortTap
import com.autofit.domain.model.ReadinessAssessment
import com.autofit.domain.model.ReadinessInput
import com.autofit.domain.model.ReadinessLevel
import com.autofit.domain.model.RhrReadinessSnapshot
import com.autofit.domain.repository.ReadinessRepository
import com.autofit.domain.repository.RhrDataSource
import com.autofit.domain.repository.WorkoutRepository
import com.autofit.domain.workout.classifyRhrDeviation
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Today's automatic readiness. [rirDelta] and the RHR fields are null when that signal is absent.
 * [consecutiveReds] = trailing Red SESSIONS in saved history + 1 if this assessment is Red.
 */
data class Assessment(
    val level: ReadinessLevel,
    val rhrDeviationPct: Float?,
    val baselineBpm: Int?,
    val todayBpm: Int?,
    val rirDelta: Float?,
    val lastSessionDate: LocalDate?,
    val lastSessionName: String?,
    val consecutiveReds: Int,
    val isDeload: Boolean,
    val reasons: List<String>,
    /** The most common beginner tap of the last session (null when none). Simplified mode words the signal with it. */
    val lastEffort: EffortTap? = null,
    /** True only for a Demo-mode assessment (debug builds). The long-break rule is skipped then, so the demo shows readiness alone. */
    val isDemo: Boolean = false,
    /** Today's check-in answer (null = skipped). Counts as real data. */
    val checkIn: CheckIn? = null
) {
    /** False only when neither signal existed (so the Yellow is a default, not evidence). */
    val hasData: Boolean get() = rhrDeviationPct != null || rirDelta != null || checkIn != null

    /** Red that no Red heart-rate reading backs up: it rests on the check-in and/or effort only. Demo assessments never count. */
    val redFromSelfReportOnly: Boolean get() =
        level == ReadinessLevel.RED && !isDemo &&
            (rhrDeviationPct == null || classifyRhrDeviation(rhrDeviationPct) != ReadinessLevel.RED)

    /** The raw inputs as stored in readiness_history. Delta is kept as actual = delta, target = 0. */
    fun toReadinessInput(): ReadinessInput = ReadinessInput(
        sevenDayRhrBaseline = baselineBpm?.let { listOf(it) } ?: emptyList(),
        todayRhr = todayBpm,
        targetRir = 0f,
        actualRir = rirDelta ?: 0f,
        checkIn = checkIn
    )

    fun toReadinessAssessment(): ReadinessAssessment = ReadinessAssessment(
        level = level,
        rhrDeviationPercent = rhrDeviationPct,
        rirDelta = rirDelta ?: 0f,
        usedFallback = rhrDeviationPct == null,
        reasoning = reasons.joinToString(" "),
        checkIn = checkIn
    )
}

/**
 * Gathers the signals itself (no manual input) and fuses them with the existing pure
 * [EvaluateReadinessUseCase]. Assessing NEVER saves: saving happens once per finished workout
 * (see FinishWorkoutUseCase), which keeps the red streak counting red SESSIONS, not app openings.
 * 100% local; nothing here touches the AI.
 */
class AssessReadinessUseCase(
    private val rhrDataSource: RhrDataSource,
    private val workoutRepository: WorkoutRepository,
    private val readinessRepository: ReadinessRepository,
    private val evaluate: EvaluateReadinessUseCase = EvaluateReadinessUseCase(),
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val zone: ZoneId = ZoneId.systemDefault(),
    /** Demo mode (debug only). Default: never overrides, so behaviour is exactly the real one. */
    private val override: ReadinessSignalOverride = ReadinessSignalOverride.None,
    /** Today's one-tap check-in. Default: none, so behaviour is exactly as before. */
    private val checkInStore: CheckInStore = NoCheckInStore
) {

    /** True while a Demo scenario is active: no check-in sheet and the check-in is ignored then. */
    fun isDemoActive(): Boolean = override.current() != null

    /** [useRhr] = false forces RIR-only (the user's "skip Health Connect" choice). */
    suspend operator fun invoke(useRhr: Boolean = true): Assessment {
        override.current()?.let { return assessDemo(it) }
        // RHR: getRhrSnapshot() already reads only when granted and never throws; the catch is belt and braces.
        val snapshot = if (useRhr) {
            try {
                rhrDataSource.getRhrSnapshot()
            } catch (e: CancellationException) {
                throw e // never swallow coroutine cancellation
            } catch (e: Exception) {
                RhrReadinessSnapshot(null, emptyList())
            }
        } else {
            RhrReadinessSnapshot(null, emptyList())
        }
        val hasRhr = snapshot.todayRhr != null && snapshot.sevenDayBaseline.isNotEmpty()

        // RIR: the last completed session, but only if it is recent enough to say something about today.
        val lastSession = try {
            workoutRepository.getLastCompletedSessionSummary()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val ageDays = lastSession?.let { (nowMillis() - it.completedAtMillis) / DAY_MILLIS }
        val recent = lastSession?.takeIf { ageDays != null && ageDays <= AutoFitConstants.RIR_SIGNAL_MAX_AGE_DAYS }
        val rirDelta = recent?.effort?.delta
        val lastDate = recent?.let { Instant.ofEpochMilli(it.completedAtMillis).atZone(zone).toLocalDate() }

        // Existing fusion (worst signal wins). A missing signal is neutralised instead of re-implementing the rule:
        //  - RHR only: RIR delta 0 scores GREEN, so the RHR classification decides.
        //  - RIR only: empty baseline triggers the evaluator's own RIR-only path.
        // The check-in joins the same fusion through ReadinessInput (null = no signal).
        val checkIn = try {
            checkInStore.today(LocalDate.now(zone))
        } catch (e: Exception) {
            null // a broken prefs read must never block readiness
        }
        val fused: ReadinessAssessment? = when {
            hasRhr && rirDelta != null -> evaluate(input(snapshot, rirDelta, checkIn))
            hasRhr -> evaluate(input(snapshot, 0f, checkIn))
            rirDelta != null -> evaluate(ReadinessInput(emptyList(), null, 0f, rirDelta, checkIn))
            checkIn != null -> evaluate(ReadinessInput(emptyList(), null, 0f, 0f, checkIn))
            else -> null
        }
        // No evidence never means Green (CLAUDE.md rule 6).
        val level = fused?.level ?: ReadinessLevel.YELLOW

        val savedStreak = try {
            readinessRepository.getConsecutiveRedFlagsStreak()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            0
        }
        val consecutiveReds = savedStreak + if (level == ReadinessLevel.RED) 1 else 0

        val baseline = snapshot.sevenDayBaseline.takeIf { hasRhr }?.average()?.roundToInt()
        val deviation = if (hasRhr) fused?.rhrDeviationPercent else null

        return Assessment(
            level = level,
            rhrDeviationPct = deviation,
            baselineBpm = baseline,
            todayBpm = snapshot.todayRhr.takeIf { hasRhr },
            rirDelta = rirDelta,
            lastSessionDate = lastDate,
            lastSessionName = recent?.routineDayName,
            consecutiveReds = consecutiveReds,
            isDeload = consecutiveReds >= AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD,
            reasons = reasonsFor(deviation, baseline, rirDelta, checkIn),
            lastEffort = recent?.mostlyEffort,
            checkIn = checkIn
        )
    }

    /** Demo: the sample signals go through the SAME evaluator and streak rule as real ones. */
    private fun assessDemo(demo: DemoSignals): Assessment {
        val fused = evaluate(ReadinessInput(demo.baseline, demo.todayRhr, targetRir = 0f, actualRir = demo.rirDelta))
        val consecutiveReds = demo.savedRedStreak + if (fused.level == ReadinessLevel.RED) 1 else 0
        val baseline = demo.baseline.average().roundToInt()
        return Assessment(
            level = fused.level,
            rhrDeviationPct = fused.rhrDeviationPercent,
            baselineBpm = baseline,
            todayBpm = demo.todayRhr,
            rirDelta = demo.rirDelta,
            lastSessionDate = null,
            lastSessionName = null,
            consecutiveReds = consecutiveReds,
            isDeload = consecutiveReds >= AutoFitConstants.CONSECUTIVE_RED_FLAGS_FOR_DELOAD,
            reasons = reasonsFor(fused.rhrDeviationPercent, baseline, demo.rirDelta).map { "$it (demo values)" },
            isDemo = true
        )
    }

    private fun input(snapshot: RhrReadinessSnapshot, rirDelta: Float, checkIn: CheckIn?) =
        ReadinessInput(snapshot.sevenDayBaseline, snapshot.todayRhr, targetRir = 0f, actualRir = rirDelta, checkIn = checkIn)

    private fun reasonsFor(deviation: Float?, baseline: Int?, rirDelta: Float?, checkIn: CheckIn? = null): List<String> {
        if (deviation == null && rirDelta == null && checkIn == null) return listOf("Not enough data yet")
        return buildList {
            if (checkIn != null) add("You said: ${checkInWording(checkIn)}")
            if (deviation != null) add("Resting HR ${String.format(java.util.Locale.US, "%+.1f", deviation)}% vs your 7-day average ($baseline bpm).")
            if (rirDelta != null) add("Last session RIR ${String.format(java.util.Locale.US, "%+.1f", rirDelta)} vs target.")
        }
    }

    private companion object {
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
    }
}

/** Lower-case words used in "You said: ..." (no RIR, fine for simplified mode). */
fun checkInWording(checkIn: CheckIn): String = when (checkIn) {
    CheckIn.FRESH -> "fresh"
    CheckIn.TIRED -> "a bit tired"
    CheckIn.RUN_DOWN -> "run down"
}
