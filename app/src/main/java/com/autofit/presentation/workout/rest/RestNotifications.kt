package com.autofit.presentation.workout.rest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.autofit.MainActivity
import com.autofit.R
import com.autofit.domain.common.AutoFitConstants
import com.autofit.domain.workout.RestSnapshot
import com.autofit.domain.workout.restNextText
import com.autofit.domain.workout.restOverText
import com.autofit.domain.workout.restTitle

/** Channels and notification builders for the rest timer. Android-only; the wording comes from pure helpers. */
object RestNotifications {
    const val CHANNEL_TIMER = "rest_timer"
    const val CHANNEL_OVER = "rest_over"
    const val ID_TIMER = 4101
    const val ID_OVER = 4102

    const val ACTION_ADD = "com.autofit.action.REST_ADD"
    const val ACTION_SKIP = "com.autofit.action.REST_SKIP"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TIMER, "Rest timer", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows the running rest between sets. Silent."
                setSound(null, null)
                enableVibration(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_OVER, "Rest over", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts you when a rest ends while the app is in the background."
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 150, 400)
            }
        )
    }

    /** Tap = back to the running workout: single top, so no second activity or session is created. */
    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun serviceAction(context: Context, action: String): PendingIntent = PendingIntent.getService(
        context, action.hashCode(),
        Intent(context, RestTimerService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /**
     * Ongoing countdown. The system draws the countdown from [RestSnapshot.endsAtMillis] (chronometer), so nothing
     * has to update it every second.
     */
    fun ongoing(context: Context, snapshot: RestSnapshot, nowMillis: Long): Notification =
        NotificationCompat.Builder(context, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_stat_rest)
            .setContentTitle("Rest")
            .setTicker(restTitle(((snapshot.endsAtMillis - nowMillis) / 1000).coerceAtLeast(0)))
            .setContentText(restNextText(snapshot))
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(snapshot.endsAtMillis)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openApp(context))
            .addAction(0, "+${AutoFitConstants.REST_NOTIFICATION_ADD_SEC}s", serviceAction(context, ACTION_ADD))
            .addAction(0, "Skip", serviceAction(context, ACTION_SKIP))
            .build()

    /** High-priority "Rest over" (vibrates through its channel); cleared by opening the app or ticking the next set. */
    fun over(context: Context, snapshot: RestSnapshot): Notification =
        NotificationCompat.Builder(context, CHANNEL_OVER)
            .setSmallIcon(R.drawable.ic_stat_rest)
            .setContentTitle("Rest over")
            .setContentText(restOverText(snapshot))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
}
