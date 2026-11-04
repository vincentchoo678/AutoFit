package com.autofit.presentation.workout.rest

import android.app.Activity
import android.app.Application
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether any activity of the app is started (visible). Counted by hand with activity callbacks because the
 * process-lifecycle library would be a new dependency.
 */
class AppForeground : Application.ActivityLifecycleCallbacks {
    private var started = 0
    private val state = MutableStateFlow(false)
    val inForeground: StateFlow<Boolean> = state.asStateFlow()

    override fun onActivityStarted(activity: Activity) {
        started++
        state.value = true
    }

    override fun onActivityStopped(activity: Activity) {
        started = (started - 1).coerceAtLeast(0)
        // Rotation stops and restarts the activity; the delay-free flip is fine because nothing posts in that gap.
        state.value = started > 0
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
