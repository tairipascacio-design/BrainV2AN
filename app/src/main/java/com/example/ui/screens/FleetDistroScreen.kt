package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun FleetDistroScreen(
    artifact: BrainArtifact?,
    onExportJsonRequested: () -> String?,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val passed = artifact?.auditMetrics?.passed == true

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val payload = onExportJsonRequested()
        if (payload == null) {
            onNotify("Exportación bloqueada: auditMetrics.passed != true")
            return@rememberLauncherForActivityResult
        }
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
            }
            onNotify("Artefacto .tugbrain.json exportado correctamente")
        } catch (e: Exception) {
            onNotify("Error guardando JSON: ${e.message}")
        }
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
                    Text("06-FleetDistro", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        "Distribución segura .tugbrain.json para flota de bots",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                StatusDotPill(
                    label = if (passed) "DESBLOQUEADO" else "BLOQUEADO",
                    color = if (passed) TacticalEmerald else CrimsonVector
                )
            }
        }

        // Strict audit gate export panel
        item {
            AvionicsPanel(
                title = "Compuerta de Exportación (.tugbrain.json)",
                accentColor = if (passed) TacticalEmerald else CrimsonVector
            ) {
                if (artifact == null) {
                    Text(
                        "No hay artefacto entrenado. Ve a 04-WarcoreFoundry y ejecuta train(version), luego audítalo en 05-RedTeamAudit.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCell("Versión", artifact.version, Modifier.weight(1f), RadarCyan)
                        MetricCell("Watermark", artifact.watermark, Modifier.weight(1f), TacticalEmerald)
                        MetricCell(
                            "Auditoría",
                            when (artifact.auditMetrics?.passed) {
                                true -> "APROBADO"
                                false -> "RECHAZADO"
                                null -> "PEND."
                            },
                            Modifier.weight(1f),
                            valueColor = when (artifact.auditMetrics?.passed) {
                                true -> TacticalEmerald
                                false -> CrimsonVector
                                null -> AmberAlert
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        if (passed) {
                            "Veredicto APROBADO verificado. El archivo incluye strategyWeights calibrados, vocabulario BPE, " +
                                "contrato OpenAI-compatible y marca de agua plana tug777 (sin llaves privadas)."
                        } else {
                            "Exportación estrictamente deshabilitada hasta que 05-RedTeamAudit selle auditMetrics.passed = true."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val fileName = "${artifact.version.replace(" ", "_")}.tugbrain.json"
                            saveLauncher.launch(fileName)
                        },
                        enabled = passed,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TacticalEmerald,
                            contentColor = ObsidianVoid,
                            disabledContainerColor = CrimsonVector.copy(alpha = 0.25f),
                            disabledContentColor = TextMuted
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fleet_download_json_button")
                    ) {
                        Text(
                            if (passed) "DESCARGAR .tugbrain.json" else "BLOQUEADO (auditMetrics.passed != true)",
                            fontFamily = MonoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val payload = onExportJsonRequested() ?: return@OutlinedButton
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_SUBJECT, "${artifact.version}.tugbrain.json")
                                putExtra(Intent.EXTRA_TEXT, payload)
                            }
                            context.startActivity(Intent.createChooser(share, "Compartir .tugbrain.json"))
                        },
                        enabled = passed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fleet_share_json_button")
                    ) {
                        Text("COMPARTIR VÍA INTENT", fontFamily = MonoFont, fontSize = 11.sp)
                    }
                }
            }
        }

        // OpenAI-compatible fleet integration specification
        item {
            AvionicsPanel(title = "Estándar OpenAI para Bots Externos", accentColor = RadarCyan) {
                Text(
                    """
                    MODEL ID: ${artifact?.openAiModelId ?: "tug777-brain-v1"}
                    GET  /v1/models
                    POST /v1/chat/completions   -> BrainDecision JSON
                    POST /v1/memory/feedback    -> Circuito cerrado real_trades
                    SEGURIDAD: Solo señal (CERO llaves privadas, CERO /exchange)
                    """.trimIndent(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RadarCyan
                )
            }
        }

        // JSON preview if approved
        if (passed && artifact != null) {
            item {
                AvionicsPanel(title = "Vista previa .tugbrain.json") {
                    Text(
                        artifact.toJson().toString(2).take(1400),
                        style = MaterialTheme.typography.labelSmall,
                        color = TacticalEmerald
                    )
                }
            }
        }
    }
}
