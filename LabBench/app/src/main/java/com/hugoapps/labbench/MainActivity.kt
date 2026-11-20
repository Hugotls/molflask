package com.hugoapps.labbench

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.hugoapps.labbench.alarms.AlarmScheduler
import com.hugoapps.labbench.ui.LabBenchApp
import com.hugoapps.labbench.ui.mastermix.MasterMixViewModel
import com.hugoapps.labbench.ui.solutions.SolutionsViewModel
import com.hugoapps.labbench.ui.timers.TimersViewModel

class MainActivity : ComponentActivity() {

    private var openTimersTabSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null &&
            intent?.getBooleanExtra(AlarmScheduler.EXTRA_OPEN_TIMERS_TAB, false) == true
        ) {
            openTimersTabSignal += 1
        }

        val container = (application as LabBenchApplication).container
        val factory = LabBenchViewModelFactory(container)
        val solutionsVm = ViewModelProvider(this, factory)[SolutionsViewModel::class.java]
        val masterMixVm = ViewModelProvider(this, factory)[MasterMixViewModel::class.java]
        val timersVm = ViewModelProvider(this, factory)[TimersViewModel::class.java]

        setContent {
            LabBenchApp(
                container = container,
                solutionsViewModel = solutionsVm,
                masterMixViewModel = masterMixVm,
                timersViewModel = timersVm,
                openTimersTabSignal = openTimersTabSignal
            )
        }
    }

    override fun onResume() {
        super.onResume()
        (application as LabBenchApplication).container.timerCoordinator.onAppResumed()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(AlarmScheduler.EXTRA_OPEN_TIMERS_TAB, false)) {
            openTimersTabSignal += 1
        }
    }
}

private class LabBenchViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(SolutionsViewModel::class.java) ->
                SolutionsViewModel(container.settingsRepository) as T
            modelClass.isAssignableFrom(MasterMixViewModel::class.java) ->
                MasterMixViewModel(container.mixTemplateRepository, container.settingsRepository) as T
            modelClass.isAssignableFrom(TimersViewModel::class.java) ->
                TimersViewModel(container.timerRepository, container.timerCoordinator) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
