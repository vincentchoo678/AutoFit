package com.autofit.domain.workout

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Pure logic behind the rest-timer notification. The ViewModel's end time stays the source of truth: it PUBLISHES a
// snapshot here, and the notification service only mirrors it (and applies +15s / Skip, which the ViewModel adopts).

/** What the notification needs to know about the running rest. */
data class RestSnapshot(
    val endsAtMillis: Long,
    val totalSeconds: Int,
    /** The set to do after this rest; both null = the workout's last set was just done. */
    val nextExercise: String?,
    val nextSetNumber: Int?
)

/** The one timer state the app shares between the workout screen and the notification service. */
class RestTimerHolder {
    private val state = MutableStateFlow<RestSnapshot?>(null)
    val snapshot: StateFlow<RestSnapshot?> = state.asStateFlow()

    fun set(snapshot: RestSnapshot) {
        state.value = snapshot
    }

    fun clear() {
        state.value = null
    }

    /** "+15s" from the notification: same maths as the in-app buttons. */
    fun add(deltaSeconds: Int) {
        state.value = state.value?.adjusted(deltaSeconds)
    }

    /** The service ends a rest it mirrored; ignored if the timer was replaced meanwhile. */
    fun finish(expected: RestSnapshot) {
        state.compareAndSet(expected, null)
    }
}

/** Total clamped like the in-app timer; the end time moves by the amount actually applied. */
fun RestSnapshot.adjusted(deltaSeconds: Int): RestSnapshot {
    val newTotal = adjustRestSeconds(totalSeconds, deltaSeconds)
    return copy(totalSeconds = newTotal, endsAtMillis = endsAtMillis + (newTotal - totalSeconds) * 1000L)
}

/** One exercise of the session as far as "what is next" is concerned. */
data class RestExercise(val name: String, val setCount: Int)

/** The set after [setNumber] of exercise [exerciseIndex]: the same exercise's next set, else the next exercise's first. */
fun nextSetAfter(exercises: List<RestExercise>, exerciseIndex: Int, setNumber: Int): Pair<String, Int>? {
    val current = exercises.getOrNull(exerciseIndex) ?: return null
    if (setNumber < current.setCount) return current.name to setNumber + 1
    val next = exercises.getOrNull(exerciseIndex + 1) ?: return null
    return next.name to 1
}

/** "Rest: 1:23". */
fun restTitle(remainingSeconds: Long): String = "Rest: ${formatClock(remainingSeconds)}"

/** "Next: Barbell Bench Press, set 3", or "Last set done" after the workout's final set. */
fun restNextText(snapshot: RestSnapshot): String =
    if (snapshot.nextExercise != null && snapshot.nextSetNumber != null) {
        "Next: ${snapshot.nextExercise}, set ${snapshot.nextSetNumber}"
    } else {
        "Last set done"
    }

/** "Rest over" alert body: "Set 3 of Barbell Bench Press". */
fun restOverText(snapshot: RestSnapshot): String =
    if (snapshot.nextExercise != null && snapshot.nextSetNumber != null) {
        "Set ${snapshot.nextSetNumber} of ${snapshot.nextExercise}"
    } else {
        "Last set done"
    }

/**
 * Post the "Rest over" alert only when nobody is looking at the app, the user wants notifications and the system
 * allows them. In the foreground the in-app vibration is enough (no duplicate).
 */
fun shouldPostRestOverAlert(appInForeground: Boolean, settingOn: Boolean, notificationsAllowed: Boolean): Boolean =
    !appInForeground && settingOn && notificationsAllowed
