package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import com.example.core.BrainDecisionAction
import com.example.core.ShadowAuditReport
import com.example.ui.components.AvionicsPanel
import com.example.ui.components.MetricCell
import com.example.ui.components.SparklineChart
import com.example.ui.components.StatusDotPill
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CrimsonVector
import com.example.ui.theme.MonoFont
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun RedTeamAuditScreen(
    report: ShadowAuditReport,
    onStartAudit: () -> Unit,
    onStopAudit: () -> Unit,
    onSealAudit: () -> Unit
) {
    val metrics = report.metrics
    val verdictLabel = when {
        metrics == null -> if (report.running) "CORRIENDO" else "PENDIENTE"
        metrics.passed -> "APROBADO"
        else -> "RECHAZADO"
    }
    val verdictColor = when {
        metrics == null -> if (report.running) RadarCyan else AmberAlert
        metrics.passed -> TacticalEmerald
        else -> CrimsonVector
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("05-RedTeamAudit", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        "ShadowAuditRunner exclusivo sobre stream real · CERO órdenes /exchange",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                StatusDotPill(verdictLabel, verdictColor)
            }
        }

        // Start / Stop / Seal controls
        item {
            AvionicsPanel(title = "Control Operativo Shadow Run", accentColor = verdictColor) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onStartAudit,
                        enabled = !report.running,
                        colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("audit_start_button")
                    ) {
                        Text("INICIAR", fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = onStopAudit,
                        enabled = report.running,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("audit_stop_button")
                    ) {
                        Text("DETENER", fontFamily = MonoFont, fontSize = 11.sp)
                    }
                    Button(
                        onClick = onSealAudit,
                        colors = ButtonDefaults.buttonColors(containerColor = TacticalEmerald, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("audit_seal_button")
                    ) {
                        Text("SELLAR", fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Versión: ${report.artifactVersion} · Activo: ${report.coin} · Mínimo 20 ticks reales para sellar APROBADO.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        // Live equity curve & metrics
        item {
            AvionicsPanel(title = "Curva de Equity Shadow ($%,.2f)".format(report.currentEquity)) {
                SparklineChart(
                    values = report.equityCurve,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp),
                    lineColor = if (report.currentEquity >= report.startingEquity) TacticalEmerald else CrimsonVector
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCell("Ticks", "${report.ticksProcessed}", Modifier.weight(1f), RadarCyan)
                    MetricCell("Max DD", "%.2f%%".format(report.maxDrawdownPct), Modifier.weight(1f),
                        valueColor = if (report.maxDrawdownPct > 5.0) CrimsonVector else TacticalEmerald)
                    MetricCell("PF", "%.2f".format(report.profitFactor), Modifier.weight(1f))
                    MetricCell("Cierres", "${report.tradesClosed}", Modifier.weight(1f))
                }
            }
        }

        // Live paper position with dynamic avg entry & liquidation price
        item {
            val pos = report.position
            AvionicsPanel(title = "Posición Interna Simulada (${pos.side})") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCell("Avg Entry", if (pos.avgEntryPrice > 0) "$%,.2f".format(pos.avgEntryPrice) else "---", Modifier.weight(1f))
                    MetricCell("Liq. Aislada", if (pos.liquidationPrice > 0) "$%,.2f".format(pos.liquidationPrice) else "---", Modifier.weight(1f), AmberAlert)
                    MetricCell("uPnL", "%+.2f".format(pos.unrealizedPnl), Modifier.weight(1f),
                        valueColor = if (pos.unrealizedPnl >= 0) TacticalEmerald else CrimsonVector)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Scale-ins: ${pos.scaleInCount} · Motor: ${pos.activeStrategyId.ifBlank { "NINGUNO" }} · rPnL: %+.2f".format(pos.realizedPnl),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        // Sealed verdict box
        if (metrics != null) {
            item {
                AvionicsPanel(
                    title = "Veredicto Sellado: ${if (metrics.passed) "APROBADO" else "RECHAZADO"}",
                    accentColor = if (metrics.passed) TacticalEmerald else CrimsonVector
                ) {
                    metrics.verdictReasons.forEach { reason ->
                        Text("• $reason", style = MaterialTheme.typography.bodyMedium, color = if (metrics.passed) TacticalEmerald else AmberAlert)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        if (metrics.passed) {
                            "Descarga de .tugbrain.json DESBLOQUEADA en 06-FleetDistro."
                        } else {
                            "Descarga BLOQUEADA hasta corregir métricas y re-auditar."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary
                    )
                }
            }
        }

        // Recent decisions tape
        item {
            AvionicsPanel(title = "Bitácora de Decisiones Shadow (${report.recentDecisions.size})") {
                if (report.recentDecisions.isEmpty()) {
                    Text(
                        "Sin decisiones ejecutadas todavía. Inicia el ShadowAuditRunner con el stream WS en vivo.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                } else {
                    report.recentDecisions.take(12).forEachIndexed { idx, dec ->
                        if (idx > 0) HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 6.dp))
                        val acColor = when (dec.action) {
                            BrainDecisionAction.OPEN_LONG, BrainDecisionAction.SCALE_IN -> TacticalEmerald
                            BrainDecisionAction.OPEN_SHORT, BrainDecisionAction.CLOSE -> CrimsonVector
                            BrainDecisionAction.REDUCE -> AmberAlert
                            BrainDecisionAction.HOLD -> TextMuted
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusDotPill(dec.action.label, acColor)
                            Text(
                                "${dec.strategyId} · $%,.2f".format(dec.suggestedPrice),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(dec.reasoning, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
            }
        }
    }
}
