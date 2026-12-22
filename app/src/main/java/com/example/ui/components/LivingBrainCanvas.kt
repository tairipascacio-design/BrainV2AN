package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.core.MultiTimeframeRegime
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CrimsonVector
import com.example.ui.theme.PlasmaBlue
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.TacticalEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Native Compose Canvas equivalent of LivingBrainCanvas.
 * Reacts live to MultiTimeframeRegime, L2 imbalance, and shadow audit heartbeat.
 */
@Composable
fun LivingBrainCanvas(
    regime: MultiTimeframeRegime,
    l2Imbalance: Double,
    auditActive: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "brain_pulse")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (auditActive) 2200 else 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep"
    )

    val regimeColor = when (regime) {
        MultiTimeframeRegime.TREND_UP -> TacticalEmerald
        MultiTimeframeRegime.TREND_DOWN -> CrimsonVector
        MultiTimeframeRegime.VOLATILE_EXPANSION -> AmberAlert
        MultiTimeframeRegime.LIQUIDITY_CHAOS -> CrimsonVector
        MultiTimeframeRegime.RANGE_WIDE -> PlasmaBlue
        MultiTimeframeRegime.RANGE_CALM -> RadarCyan
        MultiTimeframeRegime.WARMUP -> RadarCyan.copy(alpha = 0.65f)
    }

    val leftHemisphereColor = RadarCyan
    val rightHemisphereColor = regimeColor

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = minOf(size.width, size.height) * 0.42f

        // Core radial glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(regimeColor.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.45f
            ),
            radius = r * 1.45f,
            center = Offset(cx, cy)
        )

        // Concentric avionics reticle rings
        drawCircle(
            color = regimeColor.copy(alpha = 0.20f),
            radius = r * 1.05f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5f)
        )
        drawCircle(
            color = leftHemisphereColor.copy(alpha = 0.16f),
            radius = r * 0.72f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.2f)
        )

        // Rotating radar sweep arc
        drawArc(
            color = regimeColor.copy(alpha = if (auditActive) 0.75f else 0.45f),
            startAngle = sweep,
            sweepAngle = 52f,
            useCenter = false,
            style = Stroke(width = 2.6f),
            topLeft = Offset(cx - r * 1.05f, cy - r * 1.05f),
            size = androidx.compose.ui.geometry.Size(r * 2.1f, r * 2.1f)
        )

        // Crosshair axes
        drawLine(
            color = Color.White.copy(alpha = 0.08f),
            start = Offset(cx - r * 1.18f, cy),
            end = Offset(cx + r * 1.18f, cy),
            strokeWidth = 1f
        )
        drawLine(
            color = Color.White.copy(alpha = 0.08f),
            start = Offset(cx, cy - r * 1.15f),
            end = Offset(cx, cy + r * 1.15f),
            strokeWidth = 1f
        )

        // Dual hemisphere nodes (Left = Contextual, Right = Operative)
        val leftNodes = mutableListOf<Offset>()
        val rightNodes = mutableListOf<Offset>()
        val skew = (l2Imbalance.coerceIn(-1.0, 1.0) * 0.12).toFloat()

        for (i in 0 until 7) {
            val angleBase = (PI * 0.58) + (i * (PI * 0.84 / 6.0))
            val breathe = 1f + 0.07f * sin(phase + i * 0.85f)
            val lx = cx + cos(angleBase).toFloat() * r * 0.68f * breathe - (r * 0.10f)
            val ly = cy + sin(angleBase).toFloat() * r * 0.80f * breathe
            leftNodes.add(Offset(lx, ly))

            val rx = cx - cos(angleBase).toFloat() * r * 0.68f * breathe + (r * 0.10f) + (skew * r)
            val ry = cy + sin(angleBase).toFloat() * r * 0.80f * breathe
            rightNodes.add(Offset(rx, ry))
        }

        // Intra-hemisphere & corpus-callosum synapses
        for (i in 0 until leftNodes.size) {
            val l = leftNodes[i]
            val rt = rightNodes[i]
            // Cross-hemisphere bridge
            val pulseAlpha = 0.18f + 0.28f * ((sin(phase * 1.3f + i * 0.9f) + 1f) * 0.5f)
            drawLine(
                color = regimeColor.copy(alpha = pulseAlpha),
                start = l,
                end = rt,
                strokeWidth = 1.4f
            )
            if (i < leftNodes.size - 1) {
                drawLine(
                    color = leftHemisphereColor.copy(alpha = 0.40f),
                    start = l,
                    end = leftNodes[i + 1],
                    strokeWidth = 1.6f
                )
                drawLine(
                    color = rightHemisphereColor.copy(alpha = 0.40f),
                    start = rt,
                    end = rightNodes[i + 1],
                    strokeWidth = 1.6f
                )
            }
        }

        // Node cores
        leftNodes.forEachIndexed { idx, p ->
            val nr = 4.2f + 1.8f * sin(phase + idx)
            drawCircle(color = leftHemisphereColor, radius = nr, center = p)
        }
        rightNodes.forEachIndexed { idx, p ->
            val nr = 4.2f + 1.8f * cos(phase + idx)
            drawCircle(color = rightHemisphereColor, radius = nr, center = p)
        }

        // Central nucleus heartbeat
        val coreR = r * (0.14f + 0.03f * sin(phase * 2f))
        drawCircle(color = regimeColor.copy(alpha = 0.30f), radius = coreR * 1.7f, center = Offset(cx, cy))
        drawCircle(color = regimeColor, radius = coreR * 0.65f, center = Offset(cx, cy))
    }
}
