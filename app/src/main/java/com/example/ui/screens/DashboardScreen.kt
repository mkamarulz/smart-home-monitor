package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ChartSeriesFilter
import com.example.model.DeviceType
import com.example.model.SmartHomeUiState
import com.example.ui.components.BrokerStatusBanner
import com.example.ui.components.SensorChartCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TemperatureAlertBanner
import com.example.ui.components.formatClockTime
import com.example.ui.components.formatRelativeAge
import com.example.ui.theme.SmartHomeTheme
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: SmartHomeUiState,
    isWideLayout: Boolean,
    onReconnect: () -> Unit,
    onToggleDemo: (Boolean) -> Unit,
    onChartFilterSelected: (ChartSeriesFilter) -> Unit,
    onOpenControls: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = SmartHomeTheme.extendedColors
    val reading = uiState.latestReading

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Smart Home Monitor",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Topic · ${uiState.config.sensorTopic}",
                    style = MaterialTheme.typography.labelSmall,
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
                currentTempC = reading?.temperatureC,
                limitC = uiState.config.tempAlertLimitC,
                modifier = Modifier.testTag("temp_alert_banner"),
            )
        }

        if (reading == null && !uiState.config.demoMode) {
            item {
                DemoPromptCard(onStartDemo = { onToggleDemo(true) })
            }
        }

        item {
            if (isWideLayout) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    HeroSensorCard(
                        title = "Temperature",
                        valueText = reading?.let { String.format(Locale.US, "%.1f", it.temperatureC) } ?: "--",
                        unit = "°C",
                        icon = Icons.Rounded.Thermostat,
                        iconContentDescription = stringResource(R.string.cd_temperature_icon),
                        accentColor = if (uiState.isTempAlertActive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            extended.tempAccent
                        },
                        progress = reading?.let { ((it.temperatureC - 10.0) / 35.0).toFloat().coerceIn(0f, 1f) } ?: 0f,
                        subtitle = String.format(Locale.US, "Alert above %.1f °C", uiState.config.tempAlertLimitC),
                        isStale = uiState.isReadingStale,
                        isAlert = uiState.isTempAlertActive,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("temperature_card"),
                    )
                    HeroSensorCard(
                        title = "Humidity",
                        valueText = reading?.let { String.format(Locale.US, "%.0f", it.humidityPct) } ?: "--",
                        unit = "%",
                        icon = Icons.Rounded.WaterDrop,
                        iconContentDescription = stringResource(R.string.cd_humidity_icon),
                        accentColor = extended.humidityAccent,
                        progress = reading?.let { (it.humidityPct / 100.0).toFloat().coerceIn(0f, 1f) } ?: 0f,
                        subtitle = when {
                            reading == null -> "Relative humidity"
                            reading.humidityPct < 35 -> "Dry indoor air"
                            reading.humidityPct > 70 -> "Humid indoor air"
                            else -> "Comfortable range"
                        },
                        isStale = uiState.isReadingStale,
                        isAlert = false,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("humidity_card"),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HeroSensorCard(
                        title = "Temperature",
                        valueText = reading?.let { String.format(Locale.US, "%.1f", it.temperatureC) } ?: "--",
                        unit = "°C",
                        icon = Icons.Rounded.Thermostat,
                        iconContentDescription = stringResource(R.string.cd_temperature_icon),
                        accentColor = if (uiState.isTempAlertActive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            extended.tempAccent
                        },
                        progress = reading?.let { ((it.temperatureC - 10.0) / 35.0).toFloat().coerceIn(0f, 1f) } ?: 0f,
                        subtitle = String.format(Locale.US, "Alert above %.1f °C", uiState.config.tempAlertLimitC),
                        isStale = uiState.isReadingStale,
                        isAlert = uiState.isTempAlertActive,
                        modifier = Modifier.testTag("temperature_card"),
                    )
                    HeroSensorCard(
                        title = "Humidity",
                        valueText = reading?.let { String.format(Locale.US, "%.0f", it.humidityPct) } ?: "--",
                        unit = "%",
                        icon = Icons.Rounded.WaterDrop,
                        iconContentDescription = stringResource(R.string.cd_humidity_icon),
                        accentColor = extended.humidityAccent,
                        progress = reading?.let { (it.humidityPct / 100.0).toFloat().coerceIn(0f, 1f) } ?: 0f,
                        subtitle = when {
                            reading == null -> "Relative humidity"
                            reading.humidityPct < 35 -> "Dry indoor air"
                            reading.humidityPct > 70 -> "Humid indoor air"
                            else -> "Comfortable range"
                        },
                        isStale = uiState.isReadingStale,
                        isAlert = false,
                        modifier = Modifier.testTag("humidity_card"),
                    )
                }
            }
        }

        item {
            LastReadingRow(
                timestampMillis = reading?.timestampMillis,
                secondsAgo = uiState.secondsSinceLastReading,
                isStale = uiState.isReadingStale,
                invalidCount = uiState.invalidMessageCount,
            )
        }

        item {
            SensorChartCard(
                readings = uiState.readings,
                filter = uiState.chartFilter,
                tempAlertLimitC = uiState.config.tempAlertLimitC,
                onFilterSelected = onChartFilterSelected,
            )
        }

        item {
            QuickControlSummaryCard(
                uiState = uiState,
                onOpenControls = onOpenControls,
            )
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun HeroSensorCard(
    title: String,
    valueText: String,
    unit: String,
    icon: ImageVector,
    iconContentDescription: String,
    accentColor: Color,
    progress: Float,
    subtitle: String,
    isStale: Boolean,
    isAlert: Boolean,
    modifier: Modifier = Modifier,
) {
    val extended = SmartHomeTheme.extendedColors
    val displayAccent by animateColorAsState(
        targetValue = if (isStale) MaterialTheme.colorScheme.onSurfaceVariant else accentColor,
        label = "sensorAccent",
    )
    val borderColor = when {
        isAlert -> MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        isStale -> extended.warning.copy(alpha = 0.55f)
        else -> extended.cardBorder
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(if (isAlert) 1.5.dp else 1.dp, borderColor),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = displayAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = iconContentDescription,
                            tint = displayAccent,
                            modifier = Modifier.padding(6.dp),
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (isStale) {
                        StatusPill(
                            label = stringResource(R.string.status_stale),
                            accentColor = extended.warning,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.displayLarge,
                        color = if (isStale) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.headlineMedium,
                        color = displayAccent,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isStale) "No update for > 30s" else subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isStale) extended.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            ArcGauge(
                progress = progress,
                accentColor = displayAccent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(74.dp),
            )
        }
    }
}

@Composable
private fun ArcGauge(
    progress: Float,
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 8.dp.toPx()
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val topLeft = Offset(inset, inset)
        val startAngle = 140f
        val sweepTotal = 260f

        drawArc(
            color = trackColor,
            startAngle = startAngle,
            sweepAngle = sweepTotal,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
        if (progress > 0f) {
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(accentColor.copy(alpha = 0.65f), accentColor),
                ),
                startAngle = startAngle,
                sweepAngle = sweepTotal * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun LastReadingRow(
    timestampMillis: Long?,
    secondsAgo: Long?,
    isStale: Boolean,
    invalidCount: Int,
) {
    val extended = SmartHomeTheme.extendedColors
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("last_reading_row"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = if (isStale) extended.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (timestampMillis != null) {
                    "Last reading: ${formatRelativeAge(secondsAgo)} · ${formatClockTime(timestampMillis)}"
                } else {
                    "Waiting for first sensor reading…"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isStale) extended.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (invalidCount > 0) {
                StatusPill(
                    label = "$invalidCount invalid",
                    accentColor = extended.warning,
                    leadingDot = false,
                )
            }
        }
    }
}

@Composable
private fun DemoPromptCard(onStartDemo: () -> Unit) {
    val extended = SmartHomeTheme.extendedColors
    Surface(
        color = extended.demo.copy(alpha = 0.08f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, extended.demo.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Science,
                contentDescription = null,
                tint = extended.demo,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "No hardware publishing yet?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Preview with simulated sensor & switches.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onStartDemo,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extended.demo,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("start_demo_button"),
            ) {
                Text("Demo")
            }
        }
    }
}

@Composable
private fun QuickControlSummaryCard(
    uiState: SmartHomeUiState,
    onOpenControls: () -> Unit,
) {
    val extended = SmartHomeTheme.extendedColors
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Devices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Appliance States",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onOpenControls,
                    modifier = Modifier.testTag("open_controls_button"),
                ) {
                    Text("Control")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                DeviceType.entries.forEach { device ->
                    val state = uiState.devices.getValue(device)
                    val label = when {
                        state.isPendingConfirmation -> "Pending"
                        state.confirmedState == null -> stringResource(R.string.status_waiting)
                        state.confirmedState -> "ON"
                        else -> "OFF"
                    }
                    val color = when {
                        state.isPendingConfirmation -> extended.warning
                        state.confirmedState == true -> extended.connected
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        ) {
                            Text(
                                text = device.displayName.substringBefore(" "),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = color,
                            )
                        }
                    }
                }
            }
        }
    }
}
