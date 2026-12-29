package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ActivityLogEntry
import com.example.model.DeviceControlState
import com.example.model.DeviceType
import com.example.model.LogSeverity
import com.example.model.SmartHomeUiState
import com.example.ui.components.BrokerStatusBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.TemperatureAlertBanner
import com.example.ui.components.formatClockTime
import com.example.ui.theme.SmartHomeTheme

@Composable
fun ControlsScreen(
    uiState: SmartHomeUiState,
    onToggleDevice: (DeviceType, Boolean) -> Unit,
    onReconnect: () -> Unit,
    onToggleDemo: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onClearLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = SmartHomeTheme.extendedColors

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("controls_screen"),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Device Controls",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Switches update only after MQTT state confirmation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            BrokerStatusBanner(
                connectionState = uiState.connectionState,
                detail = uiState.connectionDetail,
                demoMode = uiState.config.demoMode,
                endpointLabel = uiState.config.endpointDisplay,
                onReconnect = onReconnect,
                onToggleDemo = onToggleDemo,
            )
        }

        item {
            TemperatureAlertBanner(
                visible = uiState.isTempAlertActive,
                currentTempC = uiState.latestReading?.temperatureC,
                limitC = uiState.config.tempAlertLimitC,
            )
        }

        if (!uiState.switchesEnabled) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("disconnected_controls_notice"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = extended.warning,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Switches are disabled while disconnected from broker.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onOpenSettings) {
                            Text("Settings")
                        }
                    }
                }
            }
        }

        items(DeviceType.entries, key = { it.id }) { deviceType ->
            val state = uiState.devices.getValue(deviceType)
            DeviceControlCard(
                device = deviceType,
                state = state,
                rootTopic = uiState.config.sanitizedRootTopic,
                enabled = uiState.switchesEnabled && !state.isPendingConfirmation,
                brokerConnected = uiState.switchesEnabled,
                onToggle = { targetOn -> onToggleDevice(deviceType, targetOn) },
            )
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "MQTT Activity",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (uiState.activityLog.isNotEmpty()) {
                    IconButton(
                        onClick = onClearLog,
                        modifier = Modifier.testTag("clear_log_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear MQTT activity log",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        if (uiState.activityLog.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Connection updates, commands, confirmations, and ignored invalid messages will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(uiState.activityLog.take(10), key = { it.id }) { entry ->
                ActivityLogRow(entry = entry)
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun DeviceControlCard(
    device: DeviceType,
    state: DeviceControlState,
    rootTopic: String,
    enabled: Boolean,
    brokerConnected: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val extended = SmartHomeTheme.extendedColors
    val accent = when (device) {
        DeviceType.LIGHT -> extended.lightDevice
        DeviceType.FAN -> extended.fanDevice
        DeviceType.SOCKET -> extended.socketDevice
    }
    val icon = when (device) {
        DeviceType.LIGHT -> Icons.Rounded.Lightbulb
        DeviceType.FAN -> Icons.Rounded.Air
        DeviceType.SOCKET -> Icons.Rounded.Power
    }
    val iconCd = when (device) {
        DeviceType.LIGHT -> stringResource(R.string.cd_light_icon)
        DeviceType.FAN -> stringResource(R.string.cd_fan_icon)
        DeviceType.SOCKET -> stringResource(R.string.cd_socket_icon)
    }

    val isConfirmedOn = state.confirmedState == true
    val badgeLabel = when {
        state.isPendingConfirmation -> "Confirming…"
        state.isWaitingForInitialState -> stringResource(R.string.status_waiting)
        isConfirmedOn -> "ON"
        else -> "OFF"
    }
    val badgeColor = when {
        state.isPendingConfirmation -> extended.warning
        state.isWaitingForInitialState -> MaterialTheme.colorScheme.onSurfaceVariant
        isConfirmedOn -> accent
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val borderColor by animateColorAsState(
        targetValue = when {
            state.isPendingConfirmation -> extended.warning.copy(alpha = 0.6f)
            isConfirmedOn && brokerConnected -> accent.copy(alpha = 0.55f)
            else -> extended.cardBorder
        },
        label = "deviceBorder",
    )

    // Subtle fan spin when confirmed ON
    val fanRotation = if (device == DeviceType.FAN && isConfirmedOn && brokerConnected) {
        val transition = rememberInfiniteTransition(label = "fanSpin")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "fanAngle",
        ).value
    } else {
        0f
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(if (isConfirmedOn && brokerConnected) 1.5.dp else 1.dp, borderColor),
        tonalElevation = if (isConfirmedOn && brokerConnected) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_card_${device.id}"),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    color = if (isConfirmedOn && brokerConnected) {
                        accent.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(52.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = iconCd,
                        tint = if (isConfirmedOn && brokerConnected) {
                            accent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .padding(13.dp)
                            .rotate(fanRotation),
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = device.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        StatusPill(
                            label = badgeLabel,
                            accentColor = badgeColor,
                            modifier = Modifier.testTag("device_status_${device.id}"),
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = device.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = device.stateTopic(rootTopic),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                if (state.isPendingConfirmation) {
                    CircularProgressIndicator(
                        color = extended.warning,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(20.dp),
                    )
                }

                Switch(
                    checked = isConfirmedOn,
                    onCheckedChange = { checked -> onToggle(checked) },
                    enabled = enabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accent,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    modifier = Modifier.testTag("device_switch_${device.id}"),
                )
            }

            if (state.lastError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = state.lastError,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            } else if (state.pendingTarget != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val targetLabel = if (state.pendingTarget) "ON" else "OFF"
                Text(
                    text = "Sent $targetLabel to ${device.setTopic(rootTopic)} · waiting for confirmation",
                    style = MaterialTheme.typography.labelSmall,
                    color = extended.warning,
                )
            }
        }
    }
}

@Composable
private fun ActivityLogRow(entry: ActivityLogEntry) {
    val extended = SmartHomeTheme.extendedColors
    val dotColor = when (entry.severity) {
        LogSeverity.SUCCESS -> extended.connected
        LogSeverity.WARNING -> extended.warning
        LogSeverity.ERROR -> MaterialTheme.colorScheme.error
        LogSeverity.INFO -> MaterialTheme.colorScheme.primary
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Surface(
                color = dotColor,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .padding(top = 5.dp)
                    .size(8.dp),
            ) {}
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "${formatClockTime(entry.timestampMillis)} · ${entry.topic}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
