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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.BrainMemoryCounts
import com.example.core.FundingBar
import com.example.core.HistoricalBar
import com.example.core.RealTradeRecord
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
fun MarketArchiveScreen(
    counts: BrainMemoryCounts,
    recentBars: List<HistoricalBar>,
    recentFunding: List<FundingBar>,
    realTrades: List<RealTradeRecord>,
    busy: Boolean,
    onRunIngestion: () -> Unit,
    onLookupPublicFills: (String) -> Unit,
    onImportExternalFills: (String) -> Unit
) {
    var publicAddr by rememberSaveable { mutableStateOf("") }
    var externalJson by rememberSaveable { mutableStateOf("") }

    val btcCloses = recentBars
        .filter { it.coin == "BTC" && it.interval == "1h" }
        .sortedBy { it.timestamp }
        .map { it.close }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("03-MarketArchive", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(
                "Archivo real Hyperliquid /info (candleSnapshot, fundingHistory, userFills solo lectura)",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        // Counts + runIngestion
        item {
            AvionicsPanel(title = "Conteos Reales (Series & Fills)") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCell("Velas", "${counts.historyBars}", Modifier.weight(1f), RadarCyan)
                    MetricCell("Funding", "${counts.fundingBars}", Modifier.weight(1f), AmberAlert)
                    MetricCell("LiveVec", "${counts.liveVectors}", Modifier.weight(1f), TacticalEmerald)
                    MetricCell("RealFills", "${counts.realTrades}", Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRunIngestion,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = ObsidianVoid),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("archive_run_ingestion_button")
                ) {
                    Text("INGESTAR HISTÓRICO HYPERLIQUID", fontFamily = MonoFont, fontWeight = FontWeight.Bold)
                }
            }
        }

        // BTC 1h Real History Sparkline
        item {
            AvionicsPanel(title = "BTC 1h · Velas Reales (${btcCloses.size})") {
                if (btcCloses.isEmpty()) {
                    Text(
                        "Sin velas históricas aún. Pulsa INGESTAR HISTÓRICO HYPERLIQUID para descargar datos reales públicos.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                } else {
                    SparklineChart(
                        values = btcCloses,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp),
                        lineColor = TacticalEmerald
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Min $%,.1f".format(btcCloses.minOrNull() ?: 0.0), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text("Último $%,.1f".format(btcCloses.last()), style = MaterialTheme.typography.labelMedium, color = TacticalEmerald)
                        Text("Max $%,.1f".format(btcCloses.maxOrNull() ?: 0.0), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                }
            }
        }

        // Public address userFills lookup (read-only)
        item {
            AvionicsPanel(title = "userFills por Dirección Pública (Cero llaves privadas)", accentColor = AmberAlert) {
                OutlinedTextField(
                    value = publicAddr,
                    onValueChange = { publicAddr = it },
                    label = { Text("Dirección pública 0x... (solo lectura /info)", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("public_address_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onLookupPublicFills(publicAddr) },
                    enabled = !busy && publicAddr.isNotBlank(),
                    modifier = Modifier.testTag("lookup_fills_button")
                ) {
                    Text("CONSULTAR userFills REALES", fontFamily = MonoFont, fontSize = 11.sp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = PanelBorder)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = externalJson,
                    onValueChange = { externalJson = it },
                    label = { Text("Importar fills externos (JSON array u objeto)", style = MaterialTheme.typography.labelSmall) },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("external_fills_json_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        onImportExternalFills(externalJson)
                        externalJson = ""
                    },
                    enabled = externalJson.isNotBlank(),
                    modifier = Modifier.testTag("import_external_fills_button")
                ) {
                    Text("IMPORTAR FILLS EXTERNOS", fontFamily = MonoFont, fontSize = 11.sp)
                }
            }
        }

        // Funding History snippet
        if (recentFunding.isNotEmpty()) {
            item {
                AvionicsPanel(title = "Funding History Reciente (${recentFunding.size})") {
                    recentFunding.take(6).forEachIndexed { idx, f ->
                        if (idx > 0) HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 5.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(f.coin, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            Text(
                                "%+.6f".format(f.fundingRate),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (f.fundingRate >= 0) AmberAlert else TacticalEmerald
                            )
                            Text("prem %+.5f".format(f.premium), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                }
            }
        }

        // Stored real trades list
        item {
            AvionicsPanel(title = "Registro Emparejado real_trades (${realTrades.size})") {
                if (realTrades.isEmpty()) {
                    Text(
                        "0 fills reales almacenados. Consulta una dirección pública 0x... o importa fills externos " +
                            "para activar la calibración empírica Bayesiana.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                } else {
                    realTrades.take(10).forEachIndexed { idx, t ->
                        if (idx > 0) HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${t.coin} ${t.side} · ${t.strategyId}", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                Text("${t.matchedRegime} · ${t.source}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                            StatusDotPill(
                                label = "%+.2f".format(t.closedPnl),
                                color = if (t.closedPnl >= 0) TacticalEmerald else CrimsonVector
                            )
                        }
                    }
                }
            }
        }
    }
}
