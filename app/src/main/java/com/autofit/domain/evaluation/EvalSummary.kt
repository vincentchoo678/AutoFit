package com.autofit.domain.evaluation

import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.routine.ReminderKind
import java.util.Locale
import kotlin.math.ceil

/** Median / p95 / max in ms; all null when there is no measurement. Percentiles use the nearest-rank method. */
data class LatencyStats(val medianMs: Long?, val p95Ms: Long?, val maxMs: Long?)

data class TokenStats(val mean: Double?, val max: Int?)

/** Rates are 0.0-1.0 of all generations; null when there were no generations. No prices (cost comes from the Console). */
data class EvalSummary(
    val generations: Int,
    val firstTryPassRate: Double?,
    val finalPassRate: Double?,
    val repairRate: Double?,
    val hallucinationRate: Double?,
    val outOfListRate: Double?,
    /** Final failures other than a name rejection, by reason name. */
    val otherFailures: Map<String, Int>,
    val generationLatency: LatencyStats,
    val callLatency: LatencyStats,
    val inputTokens: TokenStats,
    val outputTokens: TokenStats,
    val remindersPerRoutineMean: Double?,
    val topReminderKinds: List<Pair<ReminderKind, Int>>,
    val perProfile: List<String>
)

/** Nearest-rank percentile of [values] (p in 1..100); null for an empty list. */
fun percentile(values: List<Long>, p: Int): Long? {
    if (values.isEmpty()) return null
    val sorted = values.sorted()
    val rank = ceil(p / 100.0 * sorted.size).toInt().coerceIn(1, sorted.size)
    return sorted[rank - 1]
}

private fun latency(values: List<Long>) = LatencyStats(percentile(values, 50), percentile(values, 95), values.maxOrNull())

private fun tokens(values: List<Int>) = TokenStats(values.takeIf { it.isNotEmpty() }?.average(), values.maxOrNull())

fun summarizeEvaluation(rows: List<EvalRow>): EvalSummary {
    val n = rows.size
    fun rate(count: Int): Double? = if (n == 0) null else count.toDouble() / n
    val calls = rows.flatMap { it.calls }
    val accepted = rows.filter { it.ok }
    val reminderCounts = accepted.flatMap { it.reminderKinds }.groupingBy { it }.eachCount()

    return EvalSummary(
        generations = n,
        firstTryPassRate = rate(rows.count { it.ok && it.attempts == 1 }),
        finalPassRate = rate(accepted.size),
        repairRate = rate(rows.count { it.attempts >= 2 }),
        hallucinationRate = rate(rows.count { it.nameRejection == NameRejection.NOT_IN_MASTER_LIST }),
        outOfListRate = rate(rows.count { it.nameRejection == NameRejection.OUTSIDE_ALLOWED_LIST }),
        otherFailures = rows
            .filter { !it.ok && it.outcome != AiFailureReason.HALLUCINATED_EXERCISE.name }
            .groupingBy { it.outcome }.eachCount()
            .toSortedMap(),
        generationLatency = latency(rows.map { it.totalDurationMs }),
        callLatency = latency(calls.mapNotNull { it.durationMs }),
        inputTokens = tokens(calls.mapNotNull { it.inputTokens }),
        outputTokens = tokens(calls.mapNotNull { it.outputTokens }),
        remindersPerRoutineMean = accepted.takeIf { it.isNotEmpty() }?.map { it.reminderKinds.size }?.average(),
        topReminderKinds = reminderCounts.entries
            .sortedWith(compareByDescending<Map.Entry<ReminderKind, Int>> { it.value }.thenBy { it.key.ordinal })
            .take(TOP_REMINDER_KINDS)
            .map { it.key to it.value },
        perProfile = rows.groupBy { it.profileId }.toSortedMap().map { (id, list) -> profileLine(id, list) }
    )
}

private const val TOP_REMINDER_KINDS = 3

private fun profileLine(id: String, rows: List<EvalRow>): String {
    val ok = rows.count { it.ok }
    val firstTry = rows.count { it.ok && it.attempts == 1 }
    val failures = rows.filter { !it.ok }.groupingBy { it.outcome }.eachCount()
        .entries.joinToString { "${it.key} x${it.value}" }
    val median = percentile(rows.map { it.totalDurationMs }, 50)
    return buildString {
        append("$id: $ok/${rows.size} OK ($firstTry first try)")
        if (failures.isNotEmpty()) append(", failed: $failures")
        if (median != null) append(", median ${seconds(median)}")
    }
}

private fun pct(rate: Double?) = rate?.let { String.format(Locale.ROOT, "%.1f %%", it * 100) } ?: "n/a"

private fun seconds(ms: Long?) = ms?.let { String.format(Locale.ROOT, "%.1f s", it / 1000.0) } ?: "n/a"

private fun num(value: Double?) = value?.let { String.format(Locale.ROOT, "%.1f", it) } ?: "n/a"

/** The `_summary.md` text: tables the report's evaluation chapter can take over as they are. */
fun EvalSummary.toMarkdown(title: String, plannedGenerations: Int, stoppedReason: String?): String = buildString {
    appendLine("# $title")
    appendLine()
    appendLine("Generations: $generations of $plannedGenerations" + (stoppedReason?.let { " (stopped early: $it)" } ?: ""))
    appendLine()
    appendLine("| Measure | Value |")
    appendLine("|---|---|")
    appendLine("| First-try pass rate | ${pct(firstTryPassRate)} |")
    appendLine("| Final pass rate (after at most one repair) | ${pct(finalPassRate)} |")
    appendLine("| Repair rate | ${pct(repairRate)} |")
    appendLine("| Hallucination rate (name not in master list) | ${pct(hallucinationRate)} |")
    appendLine("| Out-of-list rate (real exercise, not allowed for the profile) | ${pct(outOfListRate)} |")
    appendLine("| Other failures | ${otherFailures.entries.joinToString { "${it.key}: ${it.value}" }.ifEmpty { "none" }} |")
    appendLine("| Latency per generation (median / p95 / max) | ${seconds(generationLatency.medianMs)} / ${seconds(generationLatency.p95Ms)} / ${seconds(generationLatency.maxMs)} |")
    appendLine("| Latency per call (median / p95 / max) | ${seconds(callLatency.medianMs)} / ${seconds(callLatency.p95Ms)} / ${seconds(callLatency.maxMs)} |")
    appendLine("| Input tokens per call (mean / max) | ${num(inputTokens.mean)} / ${inputTokens.max ?: "n/a"} |")
    appendLine("| Output tokens per call (mean / max) | ${num(outputTokens.mean)} / ${outputTokens.max ?: "n/a"} |")
    appendLine("| Gentle reminders per accepted routine (mean) | ${num(remindersPerRoutineMean)} |")
    appendLine("| Most common reminder kinds | ${topReminderKinds.joinToString { "${it.first} (${it.second})" }.ifEmpty { "none" }} |")
    appendLine()
    appendLine("Percentiles use the nearest-rank method. Rates are shares of all generations.")
    appendLine()
    appendLine("## Per profile")
    appendLine()
    perProfile.forEach { appendLine("- $it") }
}
