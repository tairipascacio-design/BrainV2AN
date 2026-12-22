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
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.core.BpeModelSummary
import com.example.core.BrainMemoryCounts
import com.example.core.NewsImpactEvent
import com.example.core.StrategySpec
import com.example.core.TradingCorpusEntry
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
fun CortexVaultScreen(
    counts: BrainMemoryCounts,
    bpeSummary: BpeModelSummary,
    bpeTestTokens: List<String>,
    strategies: List<StrategySpec>,
    newsEvents: List<NewsImpactEvent>,
    corpusEntries: List<TradingCorpusEntry>,
    openAiOutput: String,
    busy: Boolean,
    onRunIngestion: () -> Unit,
    onTestBpeEncode: (String) -> Unit,
    onRunOpenAiInference: () -> Unit,
    onSubmitFeedback: (String) -> Unit
) {
    var bpeInput by rememberSaveable {
        mutableStateOf("Grilla adaptativa rango ampliado ATR con barrida L2 y protección de liquidación")
    }
    var feedbackJson by rememberSaveable {
        mutableStateOf("""{"coin":"BTC","side":"B","price":95000,"size":0.02,"closedPnl":18.5,"strategyId":"ADAPTIVE_GRID","regime":"RANGE_WIDE"}""")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("02-CortexVault", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(
                "Bóveda Room TUG777_BRAIN_MEMORY · Corpus puro + Tokenizador BPE + API OpenAI local",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        // Room counts + runIngestion trigger
        item {
            AvionicsPanel(title = "Conteos Reales (TUG777_BRAIN_MEMORY)") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCell("Estrategias", "${counts.strategies}", Modifier.weight(1f), RadarCyan)
                    MetricCell("Corpus", "${counts.tradingCorpus}", Modifier.weight(1f), TacticalEmerald)
                    MetricCell("Noticias", "${counts.newsImpact}", Modifier.weight(1f), AmberAlert)
                    MetricCell("Artefactos", "${counts.brainArtifacts}", Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRunIngestion,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = ObsidianVoid),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_run_ingestion_button")
                ) {
                    if (busy) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(end = 8.dp), color = ObsidianVoid)
                    }
                    Text("EJECUTAR runIngestion()", fontFamily = MonoFont, fontWeight = FontWeight.Bold)
                }
            }
        }

        // BPE Tokenizer Lab
        item {
            AvionicsPanel(title = "Tokenizador BPE (Entrenado en Corpus de Trading)", accentColor = TacticalEmerald) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCell("Vocab", "${bpeSummary.vocabSize}", Modifier.weight(1f), TacticalEmerald)
                    MetricCell("Merges", "${bpeSummary.mergeCount}", Modifier.weight(1f))
                    MetricCell("Compresión", "%.2fx".format(bpeSummary.compressionRatio), Modifier.weight(1f), RadarCyan)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = bpeInput,
                    onValueChange = { bpeInput = it },
                    label = { Text("Texto de trading para tokenizar", style = MaterialTheme.typography.labelSmall) },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bpe_input_field")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onTestBpeEncode(bpeInput) },
                    modifier = Modifier.testTag("bpe_encode_button")
                ) {
                    Text("TOKENIZAR CON BPE", fontFamily = MonoFont, fontSize = 11.sp)
                }
                if (bpeTestTokens.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "${bpeTestTokens.size} tokens: ${bpeTestTokens.take(28).joinToString(" | ")}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RadarCyan
                    )
                }
            }
        }

        // OpenAI-compatible inference & closed-loop bot feedback
        item {
            AvionicsPanel(title = "API Inferencia OpenAI (/v1/chat/completions) + Circuito Cerrado", accentColor = AmberAlert) {
                Text(
                    "Estándar compatible con OpenAI para conectar tus bots externos en modo señal pura (sin llaves ni /exchange).",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onRunOpenAiInference,
                    colors = ButtonDefaults.buttonColors(containerColor = AmberAlert, contentColor = ObsidianVoid),
                    modifier = Modifier.testTag("openai_inference_test_button")
                ) {
                    Text("PROBAR INFERENCIA LOCAL", fontFamily = MonoFont, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
                if (openAiOutput.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        openAiOutput,
                        style = MaterialTheme.typography.labelSmall,
                        color = TacticalEmerald
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = PanelBorder)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = feedbackJson,
                    onValueChange = { feedbackJson = it },
                    label = { Text("Feedback de bots (/v1/memory/feedback JSON)", style = MaterialTheme.typography.labelSmall) },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("closed_loop_input_field")
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { onSubmitFeedback(feedbackJson) },
                    modifier = Modifier.testTag("closed_loop_submit_button")
                ) {
                    Text("INGESTAR FEEDBACK DE BOT", fontFamily = MonoFont, fontSize = 11.sp)
                }
            }
        }

        // Full strategy catalog
        item {
            AvionicsPanel(title = "FULL_STRATEGY_CATALOG (${strategies.size} motores)") {
                strategies.forEachIndexed { idx, spec ->
                    if (idx > 0) {
                        HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(spec.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                        StatusDotPill(spec.id.take(10), RadarCyan)
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(spec.description, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        "Prior %.2f · MaxSpread %.0f bps · MaxScale %d · Grid %.1fx ATR".format(
                            spec.priorWeight, spec.maxSpreadBps, spec.maxScaleIns, spec.gridRangeAtrMult
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }

        // News impact events measured against real candles
        item {
            AvionicsPanel(title = "Impacto de Noticias / Choques (${newsEvents.size})") {
                if (newsEvents.isEmpty()) {
                    Text("Aún sin eventos medidos. Ejecuta runIngestion().", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                } else {
                    newsEvents.take(6).forEachIndexed { idx, ev ->
                        if (idx > 0) HorizontalDivider(color = PanelBorder, modifier = Modifier.padding(vertical = 8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(ev.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                            StatusDotPill(
                                if (ev.measured) "MEDIDO" else "PEND",
                                if (ev.measured) TacticalEmerald else AmberAlert
                            )
                        }
                        Text(ev.summary, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                        if (ev.measured) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "5m %+.2f%% · 1h %+.2f%% · 24h %+.2f%% · Spike %.2fx".format(
                                    ev.impact5mPct, ev.impact1hPct, ev.impact24hPct, ev.volatilitySpikeRatio
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ev.impact1hPct >= 0) TacticalEmerald else CrimsonVector
                            )
                        }
                    }
                }
            }
        }

        // Pure trading corpus summary
        items(corpusEntries.take(4)) { entry ->
            AvionicsPanel(title = "${entry.domain} · ${entry.title}", accentColor = RadarCyan) {
                Text(entry.content, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            }
        }
    }
}
