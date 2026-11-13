package com.autofit.data.evaluation

import com.autofit.domain.evaluation.EvalResult
import com.autofit.domain.evaluation.EvalRow
import com.autofit.domain.evaluation.EvaluationReportWriter
import com.autofit.domain.evaluation.summarizeEvaluation
import com.autofit.domain.evaluation.toMarkdown
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * DEBUG-only: writes `files/ai_eval_<yyyyMMdd_HHmm>.csv` (one row per generation) and `..._summary.md`.
 * Counts, labels and library exercise names only: no payload, no response text, no key, no user data.
 * The owner pulls them with `adb exec-out run-as com.autofit cat files/<name>`.
 */
class AiEvaluationWriter(
    private val dir: File,
    private val now: () -> LocalDateTime = LocalDateTime::now
) : EvaluationReportWriter {

    override fun write(result: EvalResult): String {
        val base = "ai_eval_" + now().format(STAMP)
        File(dir, "$base.csv").writeText(csv(result.rows))
        val summary = summarizeEvaluation(result.rows)
            .toMarkdown("AI routine evaluation $base", result.plannedGenerations, result.stoppedReason)
        File(dir, "${base}_summary.md").writeText(summary)
        return base
    }

    companion object {
        private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")

        const val HEADER = "profile_id,run,prompt_version,attempts,outcome,first_issue_types,rejected_name,name_rejection," +
            "a1_input_tokens,a1_output_tokens,a1_duration_ms,a2_input_tokens,a2_output_tokens,a2_duration_ms," +
            "total_duration_ms,day_count,items_per_day,weekly_sets_by_group,reminder_kinds"

        fun csv(rows: List<EvalRow>): String = buildString {
            appendLine(HEADER)
            rows.forEach { appendLine(line(it)) }
        }

        /** Lists inside one cell are joined with ';' so the file stays one row per generation. */
        fun line(r: EvalRow): String {
            val a1 = r.calls.getOrNull(0)
            val a2 = r.calls.getOrNull(1)
            return listOf(
                r.profileId, r.run.toString(), r.promptVersion, r.attempts.toString(), r.outcome,
                r.firstIssueTypes.joinToString(";"), r.rejectedName.orEmpty(), r.nameRejection?.name.orEmpty(),
                a1?.inputTokens?.toString().orEmpty(), a1?.outputTokens?.toString().orEmpty(), a1?.durationMs?.toString().orEmpty(),
                a2?.inputTokens?.toString().orEmpty(), a2?.outputTokens?.toString().orEmpty(), a2?.durationMs?.toString().orEmpty(),
                r.totalDurationMs.toString(), r.dayCount?.toString().orEmpty(),
                r.itemsPerDay.joinToString(";"),
                r.weeklySetsByGroup.entries.joinToString(";") { "${it.key}=${it.value}" },
                r.reminderKinds.joinToString(";") { it.name }
            ).joinToString(",") { cell(it) }
        }

        /** RFC 4180 quoting, only when needed (an AI-invented name could contain a comma or quote). */
        private fun cell(value: String): String =
            if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }
}
