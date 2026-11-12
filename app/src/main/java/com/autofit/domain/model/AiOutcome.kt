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
    data class Success<T>(val data: T) : AiOutcome<T>()
    /** [rejectedName]: first exercise name that failed routine validation, for the UI to show. Null otherwise. */
    data class Failure(
        val reason: AiFailureReason,
        val message: String,
        val rejectedName: String? = null
    ) : AiOutcome<Nothing>()
}
