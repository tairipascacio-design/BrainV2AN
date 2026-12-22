package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.BrainArtifact
import com.example.ui.components.AvionicsPanel
import com.example.ui.components.MetricCell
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
fun WarcoreFoundryScreen(
    artifact: BrainArtifact?,
    logs: List<String>,
    busy: Boolean,
    onRunTrain: (String) -> Unit
) {
    var versionTag by rememberSaveable { mutableStateOf("v1.0.0") }

    val regimeCols = listOf("TREND_UP", "TREND_DOWN", "RANGE_CALM", "RANGE_WIDE", "VOLATILE_EXPANSION", "LIQUIDITY_CHAOS")
    val shortCols = listOf("T+", "T-", "RC", "RW", "VX", "CH")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("04-WarcoreFoundry", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(
                "Entrenamiento Bayesiano + BPE local + percentil ATR de caos",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        // Train trigger
        item {
            AvionicsPanel(title = "Calibrador trainBrainArtifact(version)", accentColor = TacticalEmerald) {
                OutlinedTextField(
                    value = versionTag,
                    onValueChange = { versionTag = it },
                    label = { Text("Versión del artefacto", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("train_version_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onRunTrain(versionTag) },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = TacticalEmerald, contentColor = ObsidianVoid),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("foundry_train_button")
                ) {
                    Text("ENTRENAR CEREBRO (${versionTag.ifBlank { "v1.0.0" }})", fontFamily = MonoFont, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Artifact summary + ATR Chaos percentile
        if (artifact != null) {
            item {
                AvionicsPanel(
                    title = "Artefacto ${artifact.version}",
                    trailing = {
                        StatusDotPill(
                            label = if (artifact.calibratedFromEmpiricalFills) "EMPÍRICO" else "PRIOR BASE",
                            color = if (artifact.calibratedFromEmpiricalFills) TacticalEmerald else AmberAlert
                        )
                    }
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCell("ATR Chaos", "%.1f%%".format(artifact.atrChaosPercentile * 100.0), Modifier.weight(1f),
                            valueColor = if (artifact.atrChaosPercentile > 0.80) CrimsonVector else RadarCyan)
                        MetricCell("Fills Usados", "${artifact.realTradesUsed}", Modifier.weight(1f))
                        MetricCell("Mem. +", "${artifact.positiveMemoryCount}", Modifier.weight(1f), TacticalEmerald)
                        MetricCell("Vocab BPE", "${artifact.bpeSummary.vocabSize}", Modifier.weight(1f), RadarCyan)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { artifact.atrChaosPercentile.toFloat().coerceIn(0f, 1f) },
                        color = if (artifact.atrChaosPercentile > 0.80) CrimsonVector else RadarCyan,
                        trackColor = PanelBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Umbral de alerta caos contextual: 88% · Watermark: ${artifact.watermark}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }

            // strategyWeights heatmap matrix
            item {
                AvionicsPanel(title = "Matriz strategyWeights Calibrada") {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("MOTOR", style = MaterialTheme.typography.labelSmall, color = TextMuted, modifier = Modifier.weight(1.9f))
                        shortCols.forEach { col ->
                            Text(
                                col,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(0.7f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val grouped = artifact.strategyWeights.groupBy { it.strategyId }
                    grouped.entries.forEach { (strategyId, cells) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                strategyId.replace("_", " ").take(14),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                modifier = Modifier.weight(1.9f),
                                maxLines = 1
                            )
                            regimeCols.forEach { reg ->
                                val w = cells.find { it.regime == reg }?.calibratedWeight ?: 1.0
                                val bg = when {
                                    w >= 1.25 -> TacticalEmerald.copy(alpha = 0.34f)
                                    w >= 1.00 -> RadarCyan.copy(alpha = 0.24f)
                                    w >= 0.80 -> AmberAlert.copy(alpha = 0.22f)
                                    else -> CrimsonVector.copy(alpha = 0.26f)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(0.7f)
                                        .padding(horizontal = 1.dp)
                                        .background(bg, MaterialTheme.shapes.small)
                                        .padding(vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "%.2f".format(w),
                                        fontFamily = MonoFont,
                                        fontSize = 9.sp,
                                        color = TextPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Leyenda: T+ Tendencia Alcista · T- Tendencia Bajista · RC Rango Calmo · RW Rango Amplio · VX Expansión · CH Caos",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        } else {
            item {
                AvionicsPanel(title = "Sin Artefacto Entrenado") {
                    Text(
                        "Pulsa ENTRENAR CEREBRO para calibrar los pesos Bayesianos por régimen, medir el percentil ATR de caos " +
                            "y compilar el vocabulario BPE del corpus puro de trading.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                }
            }
        }

        // Foundry log console
        item {
            AvionicsPanel(title = "Consola de Fundición (${logs.size})") {
                logs.take(12).forEachIndexed { idx, line ->
                    if (idx > 0) HorizontalDivider(color = PanelBorder.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 3.dp))
                    Text(line, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        }
    }
}
