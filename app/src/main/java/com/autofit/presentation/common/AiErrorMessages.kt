package com.autofit.presentation.common

import com.autofit.domain.model.AiFailureReason

/** User-facing wording lives here (presentation), never in domain. Raw exception text never reaches the UI. */
fun AiFailureReason.userMessage(): String = when (this) {
    AiFailureReason.NETWORK -> "You're offline or the AI can't be reached. Check your connection and try again."
    AiFailureReason.TIMEOUT -> "The AI took too long to answer. Try again."
    AiFailureReason.RATE_LIMITED -> "The AI service is busy right now. Wait a minute and try again."
    AiFailureReason.AUTH -> "Please sign in again."
    AiFailureReason.NOT_A_TESTER -> "AutoFit is in a closed beta. Email hello@autofitmy.com to join."
    AiFailureReason.MONTHLY_LIMIT -> "You've used this month's AI routines. Your workouts still adapt as normal."
    AiFailureReason.SERVER -> "The AI service is having problems. Try again later."
    AiFailureReason.INVALID_RESPONSE -> "The AI's answer couldn't be read. Try again."
    AiFailureReason.HALLUCINATED_EXERCISE ->
        "The AI suggested an exercise that isn't in your library, so it was rejected for safety."
    AiFailureReason.INVALID_ROUTINE_STRUCTURE ->
        "The AI's routine didn't meet AutoFit's training rules, so it wasn't saved. Try again."
    AiFailureReason.UNKNOWN -> "Something went wrong with the AI request. Try again."
}

/**
 * Routine-generation wording: identical to [userMessage] except the hallucination case, which explains
 * that the whole routine was discarded (fail-closed) rather than partly used.
 */
fun AiFailureReason.routineGenerationMessage(): String = when (this) {
    AiFailureReason.HALLUCINATED_EXERCISE ->
        "One exercise wasn't found in your local exercise library, so the whole routine was discarded rather than sent through partly."
    else -> userMessage()
}
