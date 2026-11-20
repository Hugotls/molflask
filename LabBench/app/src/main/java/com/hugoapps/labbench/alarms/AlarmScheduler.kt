package com.hugoapps.labbench.alarms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.hugoapps.labbench.MainActivity
import com.hugoapps.labbench.domain.timers.AlarmKind

class AlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun buildRequestExactAlarmIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            null
        }
    }

    fun schedule(
        instanceId: Long,
        atEpochMs: Long,
        kind: AlarmKind,
        stepIndex: Int
    ) {
        val pendingIntent = buildAlarmPendingIntent(instanceId, kind, stepIndex)
        if (canScheduleExactAlarms()) {
            val showIntent = PendingIntent.getActivity(
                context,
                showRequestCode(instanceId),
                Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(EXTRA_OPEN_TIMERS_TAB, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val clockInfo = AlarmManager.AlarmClockInfo(atEpochMs, showIntent)
            alarmManager.setAlarmClock(clockInfo, pendingIntent)
        } else {
            // Inexact fallback per SPEC §5.3 when SCHEDULE_EXACT_ALARM is denied
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atEpochMs, pendingIntent)
        }
    }

    fun cancelAll(instanceId: Long) {
        for (kind in AlarmKind.entries) {
            val pi = buildAlarmPendingIntent(instanceId, kind, stepIndex = 0)
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildAlarmPendingIntent(
        instanceId: Long,
        kind: AlarmKind,
        stepIndex: Int
    ): PendingIntent {
        val action = when (kind) {
            AlarmKind.PRE_ALERT -> TimerAlarmReceiver.ACTION_PRE_ALERT
            AlarmKind.STEP_END -> TimerAlarmReceiver.ACTION_STEP_END
        }
        val intent = Intent(context, TimerAlarmReceiver::class.java).apply {
            this.action = action
            putExtra(TimerAlarmReceiver.EXTRA_INSTANCE_ID, instanceId)
            putExtra(TimerAlarmReceiver.EXTRA_STEP_INDEX, stepIndex)
        }
        return PendingIntent.getBroadcast(
            context,
            alarmRequestCode(instanceId, kind),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun alarmRequestCode(instanceId: Long, kind: AlarmKind): Int {
        val base = (instanceId % 100_000L).toInt() * 10
        return base + if (kind == AlarmKind.PRE_ALERT) 1 else 2
    }

    private fun showRequestCode(instanceId: Long): Int =
        ((instanceId % 100_000L).toInt() * 10) + 3

    companion object {
        const val EXTRA_OPEN_TIMERS_TAB = "extra_open_timers_tab"
    }
}
