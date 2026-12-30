package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.viewmodel.DailyBlockCount

@Composable
fun CountdownArcGauge(
    progress: Float,
    accentStart: Color,
    accentEnd: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
    strokeWidth: Dp = 12.dp,
    centerContent: @Composable () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 150),
        label = "countdown_arc_progress"
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            if (animatedProgress > 0.001f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(accentStart, accentEnd, accentStart)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        centerContent()
    }
}

@Composable
fun WeeklyBlocksBarChart(
    counts: List<DailyBlockCount>,
    modifier: Modifier = Modifier
) {
    if (counts.isEmpty()) return
    val maxCount = (counts.maxOfOrNull { it.count } ?: 0).coerceAtLeast(4)
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val mutedTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
        ) {
            val itemCount = counts.size
            val slotWidth = size.width / itemCount
            val barWidth = (slotWidth * 0.44f).coerceIn(14.dp.toPx(), 28.dp.toPx())
            val maxBarHeight = size.height - 16.dp.toPx()
            val cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())

            counts.forEachIndexed { index, item ->
                val centerX = slotWidth * index + slotWidth / 2f
                val left = centerX - barWidth / 2f

                // Background capsule track
                drawRoundRect(
                    color = trackColor.copy(alpha = 0.55f),
                    topLeft = Offset(left, 8.dp.toPx()),
                    size = Size(barWidth, maxBarHeight),
                    cornerRadius = cornerRadius
                )

                val fraction = if (item.count == 0) 0.04f else (item.count.toFloat() / maxCount.toFloat())
                val barHeight = (maxBarHeight * fraction).coerceAtLeast(6.dp.toPx())
                val top = 8.dp.toPx() + (maxBarHeight - barHeight)

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (item.isToday) {
                            listOf(secondaryColor, primaryColor)
                        } else {
                            listOf(primaryColor.copy(alpha = 0.85f), primaryColor.copy(alpha = 0.45f))
                        }
                    ),
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = cornerRadius
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            counts.forEach { item ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = item.count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.isToday) primaryColor else mutedTextColor,
                        fontWeight = if (item.isToday) FontWeight.Bold else FontWeight.Normal
                    )
                    Text(
                        text = item.dayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (item.isToday) MaterialTheme.colorScheme.onSurface else mutedTextColor,
                        fontWeight = if (item.isToday) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
