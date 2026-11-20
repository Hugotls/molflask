package com.hugoapps.labbench.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hugoapps.labbench.LabBenchApplication

class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val instanceId = intent.getLongExtra(EXTRA_INSTANCE_ID, -1L)
        if (instanceId < 0L) return

        val app = context.applicationContext as? LabBenchApplication ?: return
        val coordinator = app.container.timerCoordinator

        when (intent.action) {
            ACTION_PRE_ALERT -> coordinator.onPreAlertFired(instanceId)
            ACTION_STEP_END -> coordinator.onStepEndedFired(instanceId)
            ACTION_START_NEXT_STEP -> coordinator.userAdvance(instanceId)
            ACTION_DISMISS_ALERT -> coordinator.dismissAlert(instanceId)
        }
    }

    companion object {
        const val ACTION_PRE_ALERT = "com.hugoapps.labbench.action.TIMER_PRE_ALERT"
        const val ACTION_STEP_END = "com.hugoapps.labbench.action.TIMER_STEP_END"
        const val ACTION_START_NEXT_STEP = "com.hugoapps.labbench.action.START_NEXT_STEP"
        const val ACTION_DISMISS_ALERT = "com.hugoapps.labbench.action.DISMISS_ALERT"

        const val EXTRA_INSTANCE_ID = "extra_instance_id"
        const val EXTRA_STEP_INDEX = "extra_step_index"
    }
}
