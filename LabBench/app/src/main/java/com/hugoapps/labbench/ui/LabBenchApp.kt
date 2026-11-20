package com.hugoapps.labbench.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hugoapps.labbench.AppContainer
import com.hugoapps.labbench.R
import com.hugoapps.labbench.ui.mastermix.MasterMixScreen
import com.hugoapps.labbench.ui.mastermix.MasterMixViewModel
import com.hugoapps.labbench.ui.settings.SCIENTIFIC_DISCLAIMER_TEXT
import com.hugoapps.labbench.ui.settings.SettingsScreen
import com.hugoapps.labbench.ui.solutions.SolutionsScreen
import com.hugoapps.labbench.ui.solutions.SolutionsViewModel
import com.hugoapps.labbench.ui.theme.LabBenchTheme
import com.hugoapps.labbench.ui.timers.TimersScreen
import com.hugoapps.labbench.ui.timers.TimersViewModel

enum class LabTab(val label: String, val iconRes: Int) {
    SOLUTIONS("Solutions", R.drawable.ic_nav_solutions),
    MASTER_MIX("Master Mix", R.drawable.ic_nav_mastermix),
    TIMERS("Timers", R.drawable.ic_nav_timers)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabBenchApp(
    container: AppContainer,
    solutionsViewModel: SolutionsViewModel,
    masterMixViewModel: MasterMixViewModel,
    timersViewModel: TimersViewModel,
    openTimersTabSignal: Int
) {
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val activeTimers by container.timerCoordinator.activeTimers.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(LabTab.SOLUTIONS) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(openTimersTabSignal) {
        if (openTimersTabSignal > 0) {
            showSettings = false
            currentTab = LabTab.TIMERS
        }
    }

    LabBenchTheme(themeMode = settings.themeMode) {
        if (showSettings) {
            BackHandler { showSettings = false }
            SettingsScreen(
                settingsRepository = container.settingsRepository,
                timerCoordinator = container.timerCoordinator,
                onBack = { showSettings = false }
            )
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                text = "LabBench · ${currentTab.label}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        windowInsets = TopAppBarDefaults.windowInsets.union(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                        ),
                        actions = {
                            IconButton(onClick = { showSettings = true }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_settings),
                                    contentDescription = "Settings"
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    NavigationBar(
                        windowInsets = NavigationBarDefaults.windowInsets.union(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                        )
                    ) {
                        LabTab.entries.forEach { tab ->
                            val activeCount = activeTimers.size
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                icon = {
                                    if (tab == LabTab.TIMERS && activeCount > 0) {
                                        BadgedBox(badge = { Badge { Text(activeCount.toString()) } }) {
                                            Icon(
                                                painter = painterResource(tab.iconRes),
                                                contentDescription = tab.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            painter = painterResource(tab.iconRes),
                                            contentDescription = tab.label
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                val contentMod = Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                when (currentTab) {
                    LabTab.SOLUTIONS -> SolutionsScreen(
                        viewModel = solutionsViewModel,
                        modifier = contentMod
                    )
                    LabTab.MASTER_MIX -> MasterMixScreen(
                        viewModel = masterMixViewModel,
                        modifier = contentMod
                    )
                    LabTab.TIMERS -> TimersScreen(
                        viewModel = timersViewModel,
                        alarmScheduler = container.alarmScheduler,
                        modifier = contentMod
                    )
                }
            }
        }

        // First-launch disclaimer dialog per SPEC §8
        if (!settings.disclaimerAccepted) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Welcome to LabBench") },
                text = {
                    Text(
                        text = SCIENTIFIC_DISCLAIMER_TEXT,
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                },
                confirmButton = {
                    Button(onClick = { container.settingsRepository.acceptDisclaimer() }) {
                        Text("I Understand")
                    }
                }
            )
        }
    }
}
