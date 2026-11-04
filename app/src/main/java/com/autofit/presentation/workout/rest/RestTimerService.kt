package com.autofit.presentation.workout.rest

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import com.autofit.AutoFitApplication
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.workout.RestSnapshot
import com.autofit.domain.workout.shouldPostRestOverAlert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service that exists only while a rest timer runs. It MIRRORS the app-owned [com.autofit.domain.workout.RestTimerHolder]
 * (the ViewModel publishes its end time there): it shows the countdown, applies +15s / Skip to the holder, and at the
 * end time posts the "Rest over" alert (when the app is in the background) and stops. It works even if the
 * screen/ViewModel is gone, because the end time lives in the holder, not in the UI.
 */
class RestTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mirror: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as AutoFitApplication
        val holder = app.restTimerHolder

        // Notification buttons act on the shared timer; the screen's ViewModel adopts the change.
        when (intent?.action) {
            RestNotifications.ACTION_ADD -> holder.add(AutoFitConstants.REST_NOTIFICATION_ADD_SEC)
            RestNotifications.ACTION_SKIP -> holder.clear()
        }

        val snapshot = holder.snapshot.value
        if (snapshot == null) {
            // startForegroundService() requires startForeground() shortly after; do it, then leave.
            startForegroundCompat(RestNotifications.ongoing(this, RestSnapshot(System.currentTimeMillis(), 0, null, null), System.currentTimeMillis()))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundCompat(RestNotifications.ongoing(this, snapshot, System.currentTimeMillis()))

        if (mirror == null) {
            mirror = scope.launch {
                holder.snapshot.collectLatest { current ->
                    if (current == null) {
                        finishService()
                        return@collectLatest
                    }
                    NotificationManagerCompat.from(this@RestTimerService)
                        .notifyIfAllowed(RestNotifications.ID_TIMER, RestNotifications.ongoing(this@RestTimerService, current, System.currentTimeMillis()))
                    // collectLatest cancels this wait when +15s / Skip / the screen changes the snapshot.
                    delay((current.endsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L))
                    onRestEnded(app, current)
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun onRestEnded(app: AutoFitApplication, ended: RestSnapshot) {
        val settingOn = app.settingsRepository.current().restNotifications
        val allowed = NotificationManagerCompat.from(this).areNotificationsEnabled()
        if (shouldPostRestOverAlert(app.appForeground.inForeground.value, settingOn, allowed)) {
            NotificationManagerCompat.from(this)
                .notifyIfAllowed(RestNotifications.ID_OVER, RestNotifications.over(this, ended))
        }
        app.restTimerHolder.finish(ended)
        finishService()
    }

    private fun finishService() {
        mirror = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        NotificationManagerCompat.from(this).cancel(RestNotifications.ID_TIMER)
        stopSelf()
    }

    private fun startForegroundCompat(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // specialUse: no timeout, and no runtime prerequisite (see the manifest and the report).
            startForeground(RestNotifications.ID_TIMER, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(RestNotifications.ID_TIMER, notification)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

/** notify() throws SecurityException without POST_NOTIFICATIONS on API 33+; a denied permission just means no post. */
private fun NotificationManagerCompat.notifyIfAllowed(id: Int, notification: android.app.Notification) {
    try {
        notify(id, notification)
    } catch (e: SecurityException) {
        // Permission denied: everything keeps working in-app.
    }
}
