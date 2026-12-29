package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ChartSeriesFilter
import com.example.model.SensorReading
import com.example.ui.theme.SmartHomeTheme
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

@Composable
fun SensorChartCard(
    readings: List<SensorReading>,
    filter: ChartSeriesFilter,
    tempAlertLimitC: Float,
    onFilterSelected: (ChartSeriesFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = SmartHomeTheme.extendedColors
    val tempColor = extended.tempAccent
    val humidityColor = extended.humidityAccent
    val alertColor = MaterialTheme.colorScheme.error
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface

    Surface(
        color = surfaceColor,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, extended.cardBorder),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("sensor_chart_card"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Last 30 Readings",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${readings.size}/30 samples buffered",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChartSeriesFilter.entries.forEach { option ->
                        FilterChip(
                            selected = filter == option,
                            onClick = { onFilterSelected(option) },
                            label = {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier.testTag("chart_filter_${option.name.lowercase()}"),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (readings.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ShowChart,
                            contentDescription = stringResource(R.string.cd_chart_empty),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(38.dp),
                        )
                        Text(
                            text = "No readings yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Publish JSON like {\"t\":29.4,\"h\":71} or start Demo Mode.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                val showTemp = filter == ChartSeriesFilter.BOTH || filter == ChartSeriesFilter.TEMP
                val showHumidity = filter == ChartSeriesFilter.BOTH || filter == ChartSeriesFilter.HUMIDITY

                val tempValues = readings.map { it.temperatureC }
                val rawMinT = min(tempValues.minOrNull() ?: 20.0, tempAlertLimitC.toDouble() - 5.0)
                val rawMaxT = max(tempValues.maxOrNull() ?: 35.0, tempAlertLimitC.toDouble() + 2.0)
                val minT = if (filter == ChartSeriesFilter.TEMP) {
                    (tempValues.minOrNull() ?: 20.0) - 2.0
                } else {
                    rawMinT - 1.0
                }
                val maxT = if (filter == ChartSeriesFilter.TEMP) {
                    max((tempValues.maxOrNull() ?: 30.0) + 2.0, tempAlertLimitC.toDouble() + 1.0)
                } else {
                    rawMaxT + 1.0
                }

                val humValues = readings.map { it.humidityPct }
                val minH = max(0.0, (humValues.minOrNull() ?: 30.0) - 5.0)
                val maxH = min(100.0, (humValues.maxOrNull() ?: 80.0) + 5.0)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val topPad = 12.dp.toPx()
                        val bottomPad = 14.dp.toPx()
                        val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)

                        // Horizontal guide lines
                        for (i in 0..3) {
                            val y = topPad + plotH * (i / 3f)
                            drawLine(
                                color = gridColor.copy(alpha = 0.65f),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }

                        fun mapX(index: Int): Float {
                            return if (readings.size == 1) w / 2f
                            else (index.toFloat() / (readings.size - 1).toFloat()) * w
                        }

                        fun mapY(value: Double, minVal: Double, maxVal: Double): Float {
                            val span = (maxVal - minVal).coerceAtLeast(1.0)
                            val ratio = ((value - minVal) / span).coerceIn(0.0, 1.0).toFloat()
                            return topPad + plotH * (1f - ratio)
                        }

                        // Temperature alert threshold dashed line
                        if (showTemp && tempAlertLimitC.toDouble() in minT..maxT) {
                            val threshY = mapY(tempAlertLimitC.toDouble(), minT, maxT)
                            drawLine(
                                color = alertColor.copy(alpha = 0.7f),
                                start = Offset(0f, threshY),
                                end = Offset(w, threshY),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                            )
                        }

                        // Humidity curve
                        if (showHumidity) {
                            drawSeries(
                                values = humValues,
                                color = humidityColor,
                                mapX = ::mapX,
                                mapY = { mapY(it, minH, maxH) },
                                baselineY = topPad + plotH,
                                fillArea = filter != ChartSeriesFilter.BOTH,
                            )
                        }

                        // Temperature curve
                        if (showTemp) {
                            drawSeries(
                                values = tempValues,
                                color = tempColor,
                                mapX = ::mapX,
                                mapY = { mapY(it, minT, maxT) },
                                baselineY = topPad + plotH,
                                fillArea = true,
                            )
                        }

                        // Latest dots
                        val lastIndex = readings.lastIndex
                        if (showHumidity) {
                            val c = Offset(mapX(lastIndex), mapY(humValues.last(), minH, maxH))
                            drawCircle(color = surfaceColor, radius = 5.5.dp.toPx(), center = c)
                            drawCircle(color = humidityColor, radius = 3.8.dp.toPx(), center = c)
                        }
                        if (showTemp) {
                            val c = Offset(mapX(lastIndex), mapY(tempValues.last(), minT, maxT))
                            drawCircle(color = surfaceColor, radius = 5.5.dp.toPx(), center = c)
                            drawCircle(color = tempColor, radius = 3.8.dp.toPx(), center = c)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Legend & summary statistics
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (showTemp) {
                        SeriesStat(
                            label = "Temp",
                            value = String.format(
                                Locale.US,
                                "%.1f–%.1f °C",
                                tempValues.minOrNull() ?: 0.0,
                                tempValues.maxOrNull() ?: 0.0,
                            ),
                            color = tempColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (showHumidity) {
                        SeriesStat(
                            label = "Humidity",
                            value = String.format(
                                Locale.US,
                                "%.0f–%.0f%%",
                                humValues.minOrNull() ?: 0.0,
                                humValues.maxOrNull() ?: 0.0,
                            ),
                            color = humidityColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (showTemp) {
                        Text(
                            text = String.format(Locale.US, "Limit %.0f°", tempAlertLimitC),
                            style = MaterialTheme.typography.labelSmall,
                            color = alertColor,
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSeries(
    values: List<Double>,
    color: Color,
    mapX: (Int) -> Float,
    mapY: (Double) -> Float,
    baselineY: Float,
    fillArea: Boolean,
) {
    if (values.isEmpty()) return
    val linePath = Path()
    val fillPath = Path()
    val firstX = mapX(0)
    val firstY = mapY(values[0])
    linePath.moveTo(firstX, firstY)
    fillPath.moveTo(firstX, baselineY)
    fillPath.lineTo(firstX, firstY)

    var prevX = firstX
    var prevY = firstY
    for (i in 1 until values.size) {
        val x = mapX(i)
        val y = mapY(values[i])
        val midX = (prevX + x) / 2f
        linePath.cubicTo(midX, prevY, midX, y, x, y)
        fillPath.cubicTo(midX, prevY, midX, y, x, y)
        prevX = x
        prevY = y
    }

    if (fillArea && values.size > 1) {
        fillPath.lineTo(prevX, baselineY)
        fillPath.close()
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0.01f)),
                startY = 0f,
                endY = baselineY,
            ),
        )
    }

    drawPath(
        path = linePath,
        color = color,
        style = Stroke(
            width = 2.6.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}

@Composable
private fun SeriesStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier,
    ) {
        Surface(
            color = color,
            shape = RoundedCornerShape(50),
            modifier = Modifier.size(8.dp),
        ) {}
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
