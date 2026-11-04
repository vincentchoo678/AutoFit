package com.autofit.presentation.workout.rest

import com.autofit.domain.workout.RestSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the workout ViewModel needs from the rest-timer notification, without any Android types.
 * The ViewModel's own end time is the source of truth; this only mirrors it into a foreground service.
 */
interface RestNotifier {
    /** True when the system lets this app post notifications right now. */
    fun canNotify(): Boolean

    /** True when POST_NOTIFICATIONS exists on this Android version and has not been granted. */
    fun needsPermissionRequest(): Boolean

    /** Starts or updates the notification for [snapshot]. */
    fun publish(snapshot: RestSnapshot)

    /** Ends the notification (skip, finish, discard, leave). */
    fun clear()

    /** Removes a "Rest over" alert (next set ticked). */
    fun dismissAlert()

    /** True while a notification mirrors the running rest. */
    fun isActive(): Boolean

    /** True when the notification, not the in-app vibration, will announce the end of this rest (app in background). */
    fun willAlertInBackground(): Boolean

    /** Changes made from outside the screen: +15s / Skip on the notification, or the service finishing the rest. */
    val snapshots: Flow<RestSnapshot?>
}

/** Used when notifications are not wired (previews, tests). */
object NoRestNotifier : RestNotifier {
    private val empty: StateFlow<RestSnapshot?> = MutableStateFlow<RestSnapshot?>(null).asStateFlow()
    override fun canNotify() = false
    override fun needsPermissionRequest() = false
    override fun publish(snapshot: RestSnapshot) = Unit
    override fun clear() = Unit
    override fun dismissAlert() = Unit
    override fun isActive() = false
    override fun willAlertInBackground() = false
    override val snapshots: Flow<RestSnapshot?> = empty
}
