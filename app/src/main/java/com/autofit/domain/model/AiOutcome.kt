package com.autofit.domain.model

/**
 * Why a Cloud AI operation failed. HALLUCINATED_EXERCISE is its own
 * category (not just INVALID_RESPONSE) because the UI/caller should treat
 * it differently — e.g. "regenerate" is a sensible retry for a
 * hallucination, whereas NETWORK failures might prompt a connectivity
 * check instead.
 */
enum class AiFailureReason {
    NETWORK,
    TIMEOUT,
    RATE_LIMITED,
    AUTH,
    /** Signed in, but not on the closed-beta tester list (proxy 403 not_a_tester). */
    NOT_A_TESTER,
    /** This month's AI budget is used up (proxy 429 monthly_limit). Upstream rate limits stay [RATE_LIMITED]. */
    MONTHLY_LIMIT,
    SERVER,
    INVALID_RESPONSE,
    HALLUCINATED_EXERCISE,
    /** Well-formed JSON, but it broke a hard training rule (day count, sets, rep range, cardio ...). */
    INVALID_ROUTINE_STRUCTURE,
    UNKNOWN
}

/**
 * Result wrapper for any Cloud AI operation. Used across both domain
 * (repository interfaces) and data (AiClient implementation) layers — it's
 * a plain generic type with no Android/network dependencies, so sharing it
 * doesn't violate layering direction (data depends on domain, not the
 * reverse).
 */
sealed class AiOutcome<out T> {
    /** Tokens the API reported for the call, if known. Diagnostics only: never shown to users (NFR-02). */
    abstract val usage: AiUsage?

    data class Success<T>(val data: T, override val usage: AiUsage? = null) : AiOutcome<T>()
    /** [rejectedName]: first exercise name that failed routine validation, for the UI to show. Null otherwise. */
    data class Failure(
        val reason: AiFailureReason,
        val message: String,
        val rejectedName: String? = null,
        override val usage: AiUsage? = null
    ) : AiOutcome<Nothing>()
}

/**
 * Token counts from the API's `usage` object. Counts only: no payload content.
 * [durationMs]: wall-clock time of the HTTP call (request sent to body read). Null when no HTTP response came back.
 */
data class AiUsage(
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val cacheReadTokens: Int = 0,
    val cacheCreationTokens: Int = 0,
    val durationMs: Long? = null
)
