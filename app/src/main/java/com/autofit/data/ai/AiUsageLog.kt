package com.autofit.data.ai

import com.autofit.domain.model.AiUsage
import java.io.File

/**
 * DEBUG-only token log (NFR-02 evidence): one CSV line per AI call in `files/ai_usage.csv`.
 * It holds counts and labels only: no payload, no response text, no key. It is never created in release builds
 * (the Application passes null there), and it is never shown to users.
 */
class AiUsageLog(val file: File, private val nowMillis: () -> Long = System::currentTimeMillis) {

    @Synchronized
    fun record(callType: String, promptVersion: String, attempt: Int, usage: AiUsage?, outcome: String) {
        try {
            if (!file.exists() || file.length() == 0L) file.writeText(HEADER + "\n")
            file.appendText(line(nowMillis(), callType, promptVersion, attempt, usage, outcome) + "\n")
        } catch (e: Exception) {
            // Diagnostics must never break an AI call.
        }
    }

    companion object {
        // duration_ms is LAST so files written before it stay readable column-by-column; the header is only written
        // for a new (or empty) file, so an old file keeps its 9-column header and simply gains 10-column lines.
        const val HEADER = "timestamp,call_type,prompt_version,attempt,input_tokens,output_tokens,cache_read_tokens,cache_write_tokens,outcome,duration_ms"

        /** `usage == null` (e.g. a network failure) logs empty token and duration columns. */
        fun line(ts: Long, callType: String, promptVersion: String, attempt: Int, usage: AiUsage?, outcome: String): String =
            listOf(
                ts.toString(), callType, promptVersion, attempt.toString(),
                usage?.inputTokens?.toString().orEmpty(), usage?.outputTokens?.toString().orEmpty(),
                usage?.cacheReadTokens?.toString().orEmpty(), usage?.cacheCreationTokens?.toString().orEmpty(),
                outcome,
                usage?.durationMs?.toString().orEmpty()
            ).joinToString(",")

        /**
         * Rows keyed by the file's OWN header, so a file written before `duration_ms` existed still reads (its rows
         * simply have no `duration_ms` key). Extra trailing cells beyond an old header are ignored.
         */
        fun readRows(file: File): List<Map<String, String>> {
            val lines = file.readLines().filter { it.isNotBlank() }
            val header = lines.firstOrNull()?.split(",") ?: return emptyList()
            return lines.drop(1).map { line ->
                val cells = line.split(",")
                header.indices.associate { i -> header[i] to cells.getOrElse(i) { "" } }
            }
        }
    }
}
