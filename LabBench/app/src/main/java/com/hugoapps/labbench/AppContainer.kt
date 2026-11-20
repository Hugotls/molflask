package com.hugoapps.labbench

import android.content.Context
import android.provider.Settings
import com.hugoapps.labbench.alarms.AlarmScheduler
import com.hugoapps.labbench.alarms.TimerCoordinator
import com.hugoapps.labbench.alarms.TimerNotificationManager
import com.hugoapps.labbench.data.LabBenchDatabase
import com.hugoapps.labbench.data.MixTemplateRepository
import com.hugoapps.labbench.data.SettingsRepository
import com.hugoapps.labbench.data.TimerRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database = LabBenchDatabase(appContext)
    val settingsRepository = SettingsRepository(appContext)
    val mixTemplateRepository = MixTemplateRepository(database)
    val timerRepository = TimerRepository(database)
    val alarmScheduler = AlarmScheduler(appContext)
    val notificationManager = TimerNotificationManager(appContext)
    val timerCoordinator = TimerCoordinator(
        repository = timerRepository,
        alarmScheduler = alarmScheduler,
        notificationManager = notificationManager,
        bootCountProvider = {
            runCatching {
                Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT)
            }.getOrNull()
        }
    )
}
