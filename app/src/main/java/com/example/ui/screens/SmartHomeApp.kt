package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ToggleOn
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AppTab
import com.example.ui.SmartHomeViewModel

@Composable
fun SmartHomeApp(viewModel: SmartHomeViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    if (uiState.activeTab != AppTab.DASHBOARD) {
        BackHandler {
            viewModel.selectTab(AppTab.DASHBOARD)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        if (useRail) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab = tab, selected = selected) },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }

                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        AppTabContent(
                            uiState = uiState,
                            isWideLayout = true,
                            viewModel = viewModel,
                            modifier = Modifier.widthIn(max = 880.dp),
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = uiState.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab = tab, selected = selected) },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    AppTabContent(
                        uiState = uiState,
                        isWideLayout = false,
                        viewModel = viewModel,
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .windowInsetsPadding(WindowInsets(0, 0, 0, 0)),
                    )
                }
            }
        }
    }
}

@Composable
private fun AppTabContent(
    uiState: com.example.model.SmartHomeUiState,
    isWideLayout: Boolean,
    viewModel: SmartHomeViewModel,
    modifier: Modifier = Modifier,
) {
    Crossfade(
        targetState = uiState.activeTab,
        label = "tabCrossfade",
        modifier = modifier.fillMaxSize(),
    ) { tab ->
        when (tab) {
            AppTab.DASHBOARD -> DashboardScreen(
                uiState = uiState,
                isWideLayout = isWideLayout,
                onReconnect = viewModel::reconnect,
                onToggleDemo = viewModel::toggleDemoMode,
                onChartFilterSelected = viewModel::setChartFilter,
                onOpenControls = { viewModel.selectTab(AppTab.CONTROLS) },
            )

            AppTab.CONTROLS -> ControlsScreen(
                uiState = uiState,
                onToggleDevice = viewModel::toggleDevice,
                onReconnect = viewModel::reconnect,
                onToggleDemo = viewModel::toggleDemoMode,
                onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) },
                onClearLog = viewModel::clearActivityLog,
            )

            AppTab.SETTINGS -> SettingsScreen(
                uiState = uiState,
                onSaveAndConnect = viewModel::saveSettingsAndConnect,
                onClearFeedback = viewModel::clearSettingsFeedback,
            )
        }
    }
}

@Composable
private fun TabIcon(tab: AppTab, selected: Boolean) {
    val icon = when (tab) {
        AppTab.DASHBOARD -> if (selected) Icons.Rounded.Dashboard else Icons.Outlined.Dashboard
        AppTab.CONTROLS -> if (selected) Icons.Rounded.ToggleOn else Icons.Outlined.ToggleOn
        AppTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
    }
    Icon(imageVector = icon, contentDescription = tabLabel(tab))
}

@Composable
private fun tabLabel(tab: AppTab): String = when (tab) {
    AppTab.DASHBOARD -> stringResource(R.string.nav_dashboard)
    AppTab.CONTROLS -> stringResource(R.string.nav_controls)
    AppTab.SETTINGS -> stringResource(R.string.nav_settings)
}
