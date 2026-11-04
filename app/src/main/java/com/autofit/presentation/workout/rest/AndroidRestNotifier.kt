package com.autofit.presentation.workout.rest

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.autofit.domain.workout.RestSnapshot
import com.autofit.domain.workout.RestTimerHolder
import kotlinx.coroutines.flow.Flow

/** Mirrors the ViewModel's rest into the shared [RestTimerHolder] and keeps [RestTimerService] running meanwhile. */
class AndroidRestNotifier(
    context: Context,
    private val holder: RestTimerHolder,
    private val foreground: AppForeground
) : RestNotifier {

    private val appContext = context.applicationContext

    override val snapshots: Flow<RestSnapshot?> = holder.snapshot

    override fun canNotify(): Boolean = NotificationManagerCompat.from(appContext).areNotificationsEnabled()

    override fun needsPermissionRequest(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    override fun publish(snapshot: RestSnapshot) {
        holder.set(snapshot)
        // A new rest replaces any old "Rest over" alert.
        dismissAlert()
        try {
            ContextCompat.startForegroundService(appContext, Intent(appContext, RestTimerService::class.java))
        } catch (e: Exception) {
            // The system refused (e.g. started from the background): the in-app timer keeps working on its own.
            holder.clear()
        }
    }

    override fun clear() {
        holder.clear() // the service sees null, removes its notification and stops
        dismissAlert()
    }

    override fun dismissAlert() {
        NotificationManagerCompat.from(appContext).cancel(RestNotifications.ID_OVER)
    }

    override fun isActive(): Boolean = holder.snapshot.value != null

    override fun willAlertInBackground(): Boolean = isActive() && !foreground.inForeground.value && canNotify()
}
