package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.BRAIN_WATERMARK
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CockpitPanel
import com.example.ui.theme.CrimsonVector
import com.example.ui.theme.MonoFont
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WatermarkGhost

/**
 * Flat stealth watermark tug777 — strictly NO box, NO border, NO background pill.
 */
@Composable
fun Tug777FlatWatermark(modifier: Modifier = Modifier) {
    Text(
        text = BRAIN_WATERMARK,
        modifier = modifier,
        color = WatermarkGhost,
        fontFamily = MonoFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 3.2.sp,
        maxLines = 1
    )
}

@Composable
fun AvionicsPanel(
    modifier: Modifier = Modifier,
    accentColor: Color = RadarCyan,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CockpitPanel.copy(alpha = 0.88f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, PanelBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (title != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(3.dp, 13.dp)
                                .background(accentColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = title.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (trailing != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        trailing()
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextPrimary,
    sublabel: String? = null
) {
    Column(modifier = modifier) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontFamily = MonoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (sublabel != null) {
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusDotPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(color.copy(alpha = 0.12f), MaterialTheme.shapes.small)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            fontFamily = MonoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
fun SparklineChart(
    values: List<Double>,
    modifier: Modifier = Modifier,
    lineColor: Color = RadarCyan,
    fillAlpha: Float = 0.16f
) {
    Canvas(modifier = modifier) {
        if (values.size < 2) {
            drawLine(
                color = PanelBorder,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1.5f
            )
            return@Canvas
        }
        val minV = values.minOrNull() ?: 0.0
        val maxV = values.maxOrNull() ?: 1.0
        val range = (maxV - minV).coerceAtLeast(1e-9)
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        values.forEachIndexed { idx, v ->
            val x = idx * stepX
            val norm = ((v - minV) / range).toFloat()
            val y = size.height - (norm * (size.height * 0.84f) + size.height * 0.08f)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(fillPath, color = lineColor.copy(alpha = fillAlpha))
        drawPath(
            linePath,
            color = lineColor,
            style = Stroke(width = 2.4f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun ImbalanceBar(
    value: Double, // -1 .. +1
    modifier: Modifier = Modifier
) {
    val clamped = value.coerceIn(-1.0, 1.0).toFloat()
    val barColor = if (clamped >= 0f) TacticalEmerald else CrimsonVector
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("ASK PRESSURE", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(
                "%+.2f".format(value),
                fontFamily = MonoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = barColor
            )
            Text("BID PRESSURE", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
        Spacer(modifier = Modifier.height(5.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        ) {
            val mid = size.width / 2f
            drawRect(color = PanelBorder.copy(alpha = 0.7f))
            val len = (mid * kotlin.math.abs(clamped))
            if (clamped >= 0f) {
                drawRect(
                    color = TacticalEmerald,
                    topLeft = Offset(mid, 0f),
                    size = androidx.compose.ui.geometry.Size(len, size.height)
                )
            } else {
                drawRect(
                    color = CrimsonVector,
                    topLeft = Offset(mid - len, 0f),
                    size = androidx.compose.ui.geometry.Size(len, size.height)
                )
            }
            drawLine(
                color = AmberAlert,
                start = Offset(mid, 0f),
                end = Offset(mid, size.height),
                strokeWidth = 2f
            )
        }
    }
}
