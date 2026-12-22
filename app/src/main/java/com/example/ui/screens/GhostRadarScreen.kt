package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.BrainDecision
import com.example.core.BrainDecisionAction
import com.example.core.ContextualDirective
import com.example.core.MarketStateVector
import com.example.core.MultiTimeframeRegime
import com.example.core.StreamStatus
import com.example.ui.components.AvionicsPanel
import com.example.ui.components.ImbalanceBar
import com.example.ui.components.LivingBrainCanvas
import com.example.ui.components.MetricCell
import com.example.ui.components.SparklineChart
import com.example.ui.components.StatusDotPill
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CrimsonVector
import com.example.ui.theme.MonoFont
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val COINS = listOf("BTC", "ETH", "SOL", "ARB")

@Composable
fun GhostRadarScreen(
    activeCoin: String,
    streamStatus: StreamStatus,
    streamMessage: String,
    vector: MarketStateVector?,
    regime: MultiTimeframeRegime,
    recentPrices: List<Double>,
    tickCount: Long,
    flushedCount: Long,
    auditRunning: Boolean,
    signalPreview: Pair<ContextualDirective, BrainDecision>?,
    onSelectCoin: (String) -> Unit,
    onReconnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    val statusColor = when (streamStatus) {
        StreamStatus.LIVE -> TacticalEmerald
        StreamStatus.CONNECTING, StreamStatus.RECONNECTING -> AmberAlert
        StreamStatus.ERROR -> CrimsonVector
        StreamStatus.OFFLINE -> TextMuted
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header strip: Coin selector + live WS status
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "01-GhostRadar",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        streamMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }
                StatusDotPill(label = streamStatus.label, color = statusColor)
                IconButton(
                    onClick = onReconnect,
                    modifier = Modifier.testTag("radar_reconnect_button")
                ) {
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = "Reconectar WebSocket",
                        tint = RadarCyan
                    )
                }
            }
        }

        // Coin selector chips (48dp touch targets)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(COINS) { coin ->
                    FilterChip(
                        selected = activeCoin == coin,
                        onClick = { onSelectCoin(coin) },
                        label = {
                            Text(
                                "$coin-PERP",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        modifier = Modifier.testTag("coin_chip_$coin"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RadarCyan.copy(alpha = 0.20f),
                            selectedLabelColor = RadarCyan,
                            labelColor = TextSecondary
                        )
                    )
                }
            }
        }

        // LivingBrainCanvas hero panel
        item {
            AvionicsPanel(
                title = "Núcleo Neural · ${regime.label}",
                accentColor = when (regime) {
                    MultiTimeframeRegime.TREND_UP -> TacticalEmerald
                    MultiTimeframeRegime.TREND_DOWN, MultiTimeframeRegime.LIQUIDITY_CHAOS -> CrimsonVector
                    MultiTimeframeRegime.VOLATILE_EXPANSION -> AmberAlert
                    else -> RadarCyan
                },
                trailing = {
                    Text(
                        "TICKS $tickCount · DB $flushedCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LivingBrainCanvas(
                        regime = regime,
                        l2Imbalance = vector?.l2Imbalance ?: 0.0,
                        auditActive = auditRunning,
                        modifier = Modifier.fillMaxSize()
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (vector != null) {
                                "$%,.2f".format(vector.midPrice)
                            } else {
                                "---"
                            },
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = "$activeCoin MID · ${regime.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RadarCyan
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                SparklineChart(
                    values = recentPrices,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    lineColor = RadarCyan
                )
            }
        }

        // MarketStateVector live telemetry
        item {
            AvionicsPanel(title = "MarketStateVector (Hyperliquid WS real)") {
                if (vector == null) {
                    Text(
                        "Esperando paquetes reales de l2Book / trades / activeAssetCtx desde wss://api.hyperliquid.xyz/ws. " +
                            "Si el dispositivo está sin red, verifica conexión y presiona reconectar.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCell("Spread", "%.2f bps".format(vector.spreadBps), Modifier.weight(1f),
                            valueColor = if (vector.spreadBps > 12.0) AmberAlert else RadarCyan)
                        MetricCell("RSI 14", "%.1f".format(vector.rsi14), Modifier.weight(1f),
                            valueColor = when {
                                vector.rsi14 > 70 -> CrimsonVector
                                vector.rsi14 < 30 -> TacticalEmerald
                                else -> TextPrimary
                            })
                        MetricCell("ATR %", "%.3f%%".format(vector.atrPct), Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCell("Fuerza Dir.", "%+.2f".format(vector.directionalStrength), Modifier.weight(1f),
                            valueColor = if (vector.directionalStrength >= 0) TacticalEmerald else CrimsonVector)
                        MetricCell("CVD", "%+.2f".format(vector.cvd), Modifier.weight(1f))
                        MetricCell("Funding", "%+.5f".format(vector.fundingRate), Modifier.weight(1f),
                            valueColor = if (kotlin.math.abs(vector.fundingRate) > 0.00035) AmberAlert else TextPrimary)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCell("Open Interest", "%,.0f".format(vector.openInterest), Modifier.weight(1f))
                        MetricCell("Volumen 24h", "$%,.0f".format(vector.recentVolume), Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    ImbalanceBar(value = vector.l2Imbalance)
                }
            }
        }

        // Double-Hemisphere signal preview
        item {
            val preview = signalPreview
            AvionicsPanel(
                title = "Doble Hemisferio (Lectura en Vivo)",
                accentColor = if (preview?.second?.action == BrainDecisionAction.HOLD || preview == null) {
                    AmberAlert
                } else {
                    TacticalEmerald
                }
            ) {
                if (preview == null) {
                    Text(
                        "Sin vector activo aún. Al llegar ticks reales se evalúan ambos hemisferios en modo solo lectura.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                } else {
                    val (dir, dec) = preview
                    Text(
                        "CONTEXTUAL: ${dir.rationale}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RadarCyan
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Noticias: ${dir.activeNewsNote}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val actionColor = when (dec.action) {
                        BrainDecisionAction.OPEN_LONG, BrainDecisionAction.SCALE_IN -> TacticalEmerald
                        BrainDecisionAction.OPEN_SHORT, BrainDecisionAction.CLOSE -> CrimsonVector
                        BrainDecisionAction.REDUCE -> AmberAlert
                        BrainDecisionAction.HOLD -> TextSecondary
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusDotPill(label = dec.action.label, color = actionColor)
                        Text(
                            "${dec.strategyId} · conf ${(dec.confidence * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        dec.reasoning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onDisconnect,
                        border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(brush = androidx.compose.ui.graphics.SolidColor(PanelBorder)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                        modifier = Modifier.testTag("radar_disconnect_button")
                    ) {
                        Text("PAUSAR WS", fontFamily = MonoFont, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = onReconnect,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PanelElevated,
                            contentColor = RadarCyan
                        ),
                        modifier = Modifier.testTag("radar_live_button")
                    ) {
                        Text("CONECTAR WS", fontFamily = MonoFont, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
