package com.hugoapps.labbench.alarms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hugoapps.labbench.MainActivity
import com.hugoapps.labbench.R
import com.hugoapps.labbench.domain.timers.NotificationKind
import com.hugoapps.labbench.domain.timers.RunState
import com.hugoapps.labbench.domain.timers.TimerSequence

class TimerNotificationManager(private val context: Context) {

    fun ensureChannels() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val runningChannel = NotificationChannel(
            CHANNEL_RUNNING,
            "Timer running",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Silent ongoing countdown for active lab timers"
            setShowBadge(false)
        }

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Timer finished",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority alerts when a lab timer step finishes or pre-alert triggers"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 350, 200, 350, 200, 500)
            setSound(alarmSound, audioAttrs)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }

        nm.createNotificationChannel(runningChannel)
        nm.createNotificationChannel(alertChannel)
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showRunningCountdown(
        instanceId: Long,
        sequence: TimerSequence,
        running: RunState.Running
    ) {
        if (!hasNotificationPermission()) return
        ensureChannels()
        val step = sequence.steps[running.stepIndex]
        val stepText = if (sequence.steps.size > 1) {
            "Step ${running.stepIndex + 1}/${sequence.steps.size}: ${step.label}"
        } else {
            step.label
        }

        val openIntent = buildOpenAppIntent(instanceId)
        val notification = NotificationCompat.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_nav_timers)
            .setContentTitle(sequence.name)
            .setContentText(stepText)
            .setWhen(running.endsAtEpochMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
            .build()

        postNotification(runningNotifId(instanceId), notification)
    }

    fun cancelRunningCountdown(instanceId: Long) {
        NotificationManagerCompat.from(context).cancel(runningNotifId(instanceId))
    }

    fun cancelAlert(instanceId: Long) {
        NotificationManagerCompat.from(context).cancel(alertNotifId(instanceId))
    }

    fun showAlert(
        instanceId: Long,
        sequence: TimerSequence,
        kind: NotificationKind,
        stepIndex: Int,
        stepLabel: String,
        lateByMs: Long,
        awaitingNextStepIndex: Int?
    ) {
        if (!hasNotificationPermission()) return
        ensureChannels()

        val title: String
        val body: String
        when (kind) {
            NotificationKind.PRE_ALERT -> {
                title = "${sequence.name} — Pre-alert"
                body = "Step '${stepLabel}' is finishing soon."
            }
            NotificationKind.STEP_COMPLETED_AWAITING_USER -> {
                val nextLabel = awaitingNextStepIndex?.let { sequence.steps.getOrNull(it)?.label }
                title = "${sequence.name} — Step done"
                body = if (nextLabel != null) {
                    "'$stepLabel' finished. Tap 'Start next step' for '$nextLabel'."
                } else {
                    "'$stepLabel' finished."
                }
            }
            NotificationKind.STEP_COMPLETED_AUTO_ADVANCED -> {
                val nextLabel = sequence.steps.getOrNull(stepIndex + 1)?.label
                title = "${sequence.name} — Next step started"
                body = if (nextLabel != null) {
                    "'$stepLabel' finished. Now running: '$nextLabel'."
                } else {
                    "'$stepLabel' finished."
                }
            }
            NotificationKind.SEQUENCE_FINISHED -> {
                title = "${sequence.name} — Complete"
                body = "Final step '$stepLabel' finished."
            }
            NotificationKind.MISSED_ALARM -> {
                val lateSeconds = (lateByMs / 1000L).coerceAtLeast(1L)
                val lateStr = if (lateSeconds >= 60L) {
                    "${lateSeconds / 60L}m ${lateSeconds % 60L}s"
                } else {
                    "${lateSeconds}s"
                }
                title = "${sequence.name} — Missed timer"
                body = "'$stepLabel' ended $lateStr ago while device was off/asleep."
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_nav_timers)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(buildOpenAppIntent(instanceId))

        if (awaitingNextStepIndex != null) {
            val nextIntent = Intent(context, TimerAlarmReceiver::class.java).apply {
                action = TimerAlarmReceiver.ACTION_START_NEXT_STEP
                putExtra(TimerAlarmReceiver.EXTRA_INSTANCE_ID, instanceId)
            }
            val nextPi = PendingIntent.getBroadcast(
                context,
                actionRequestCode(instanceId, 1),
                nextIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_play, "Start next step", nextPi)
        }

        val dismissIntent = Intent(context, TimerAlarmReceiver::class.java).apply {
            action = TimerAlarmReceiver.ACTION_DISMISS_ALERT
            putExtra(TimerAlarmReceiver.EXTRA_INSTANCE_ID, instanceId)
        }
        val dismissPi = PendingIntent.getBroadcast(
            context,
            actionRequestCode(instanceId, 2),
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(R.drawable.ic_close, "Dismiss", dismissPi)

        postNotification(alertNotifId(instanceId), builder.build())
    }

    private fun postNotification(notificationId: Int, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently on Android 13+; ignore safely.
        }
    }

    private fun buildOpenAppIntent(instanceId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(AlarmScheduler.EXTRA_OPEN_TIMERS_TAB, true)
        }
        return PendingIntent.getActivity(
            context,
            openRequestCode(instanceId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun runningNotifId(instanceId: Long): Int = 10_000 + (instanceId % 10_000L).toInt()
    private fun alertNotifId(instanceId: Long): Int = 20_000 + (instanceId % 10_000L).toInt()
    private fun openRequestCode(instanceId: Long): Int = 30_000 + (instanceId % 10_000L).toInt()
    private fun actionRequestCode(instanceId: Long, offset: Int): Int =
        40_000 + ((instanceId % 5_000L).toInt() * 4) + offset

    companion object {
        const val CHANNEL_RUNNING = "labbench_timer_running"
        const val CHANNEL_ALERTS = "labbench_timer_alerts"
    }
}
