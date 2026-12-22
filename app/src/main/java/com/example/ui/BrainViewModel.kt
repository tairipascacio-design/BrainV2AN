package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BrainFoundryPipeline
import com.example.core.BpeModelSummary
import com.example.core.BrainArtifact
import com.example.core.BrainDatabase
import com.example.core.BrainDecision
import com.example.core.BrainMemoryCounts
import com.example.core.BrainRepository
import com.example.core.ContextualDirective
import com.example.core.FundingBar
import com.example.core.HistoricalBar
import com.example.core.MarketStateVector
import com.example.core.MultiTimeframeRegime
import com.example.core.NewsImpactEvent
import com.example.core.PositionState
import com.example.core.RealTradeRecord
import com.example.core.ShadowAuditReport
import com.example.core.StrategySpec
import com.example.core.StreamStatus
import com.example.core.TradingCorpusEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class FoundryTab(val code: String, val shortLabel: String, val fullName: String) {
    GHOST_RADAR("01", "RADAR", "01-GhostRadar"),
    CORTEX_VAULT("02", "VAULT", "02-CortexVault"),
    MARKET_ARCHIVE("03", "HIST", "03-MarketArchive"),
    WARCORE_FOUNDRY("04", "CORE", "04-WarcoreFoundry"),
    RED_TEAM_AUDIT("05", "AUDIT", "05-RedTeamAudit"),
    FLEET_DISTRO("06", "FLEET", "06-FleetDistro")
}

class BrainViewModel(app: Application) : AndroidViewModel(app) {

    private val db = BrainDatabase.getInstance(app)
    private val repository = BrainRepository(db)
    val pipeline = BrainFoundryPipeline(repository)

    private val _activeTab = MutableStateFlow(FoundryTab.GHOST_RADAR)
    val activeTab: StateFlow<FoundryTab> = _activeTab.asStateFlow()

    val counts: StateFlow<BrainMemoryCounts> = repository.counts.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), BrainMemoryCounts()
    )

    val strategies: StateFlow<List<StrategySpec>> = repository.strategies.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val corpus: StateFlow<List<TradingCorpusEntry>> = repository.corpus.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val newsImpact: StateFlow<List<NewsImpactEvent>> = repository.newsImpact.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val recentBars: StateFlow<List<HistoricalBar>> = repository.recentBars.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val recentFunding: StateFlow<List<FundingBar>> = repository.recentFunding.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val realTrades: StateFlow<List<RealTradeRecord>> = repository.realTrades.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val streamStatus: StateFlow<StreamStatus> = pipeline.liveStream.status
    val streamMessage: StateFlow<String> = pipeline.liveStream.statusMessage
    val activeCoin: StateFlow<String> = pipeline.liveStream.activeCoin
    val latestVector: StateFlow<MarketStateVector?> = pipeline.liveStream.latestVector
    val recentPrices: StateFlow<List<Double>> = pipeline.liveStream.recentPrices
    val tickCount: StateFlow<Long> = pipeline.liveStream.tickCount
    val flushedCount: StateFlow<Long> = pipeline.liveStream.flushedCount
    val shadowReport: StateFlow<ShadowAuditReport> = pipeline.shadowRunner.report

    private val _currentArtifact = MutableStateFlow<BrainArtifact?>(null)
    val currentArtifact: StateFlow<BrainArtifact?> = _currentArtifact.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(listOf("TUG777 listo · CERO llaves privadas · CERO /exchange"))
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val _bpeSummary = MutableStateFlow(pipeline.tokenizer.lastSummary)
    val bpeSummary: StateFlow<BpeModelSummary> = _bpeSummary.asStateFlow()

    private val _bpeTestTokens = MutableStateFlow<List<String>>(emptyList())
    val bpeTestTokens: StateFlow<List<String>> = _bpeTestTokens.asStateFlow()

    private val _openAiOutput = MutableStateFlow<String>("")
    val openAiOutput: StateFlow<String> = _openAiOutput.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    val liveSignalPreview: StateFlow<Pair<ContextualDirective, BrainDecision>?> = combine(
        latestVector,
        strategies,
        newsImpact,
        corpus,
        _currentArtifact
    ) { vec, strats, news, corp, art ->
        if (vec == null || strats.isEmpty()) return@combine null
        val dir = pipeline.contextual.evaluate(
            vector = vec,
            strategies = strats,
            newsEvents = news,
            corpus = corp,
            atrChaosPercentile = art?.atrChaosPercentile ?: 0.5
        )
        val dec = pipeline.operative.decide(
            vector = vec,
            directive = dir,
            position = PositionState(coin = vec.coin),
            strategies = strats,
            weights = art?.strategyWeights ?: emptyList()
        )
        dir to dec
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val liveRegime: StateFlow<MultiTimeframeRegime> = latestVector
        .combine(shadowReport) { vec, _ -> vec?.regime ?: MultiTimeframeRegime.WARMUP }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MultiTimeframeRegime.WARMUP)

    init {
        viewModelScope.launch {
            pipeline.ensureBaseSeeded()
            _bpeSummary.value = pipeline.tokenizer.lastSummary
            pipeline.liveStream.connect("BTC")
        }
    }

    fun selectTab(tab: FoundryTab) {
        _activeTab.value = tab
    }

    fun switchCoin(coin: String) {
        pipeline.liveStream.switchCoin(coin)
        appendLog("Stream cambiado a $coin (Hyperliquid WS)")
    }

    fun reconnectStream() {
        pipeline.liveStream.connect(activeCoin.value)
        appendLog("Reconectando stream WS público ${activeCoin.value}...")
    }

    fun disconnectStream() {
        pipeline.liveStream.disconnect()
        appendLog("Stream WS desconectado")
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun notify(message: String) {
        _bannerMessage.value = message
    }

    fun runIngestion() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                val res = pipeline.runIngestion(onLog = ::appendLog)
                _bannerMessage.value = if (res.warnings.isEmpty()) {
                    "Ingesta completa: ${res.candleBarsSaved} velas, ${res.fundingBarsSaved} fundings reales"
                } else {
                    "Ingesta parcial: ${res.candleBarsSaved} velas (${res.warnings.size} avisos)"
                }
            } catch (e: Exception) {
                appendLog("ERROR ingesta: ${e.message}")
                _bannerMessage.value = "Error en ingesta: ${e.message}"
            } finally {
                _busy.value = false
            }
        }
    }

    fun ingestPublicFills(address: String) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                val n = pipeline.realFillsIngestor.ingestPublicUserFills(address)
                appendLog("userFills públicos ($address): $n registros emparejados")
                _bannerMessage.value = "$n fills públicos guardados"
            } catch (e: Exception) {
                appendLog("ERROR userFills: ${e.message}")
                _bannerMessage.value = e.message ?: "Error consultando userFills"
            } finally {
                _busy.value = false
            }
        }
    }

    fun importExternalFills(rawJson: String) {
        viewModelScope.launch {
            try {
                val n = pipeline.realFillsIngestor.importExternalFillsJson(rawJson)
                appendLog("Fills externos importados: $n registros")
                _bannerMessage.value = "$n fills externos importados"
            } catch (e: Exception) {
                appendLog("ERROR import fills: ${e.message}")
                _bannerMessage.value = e.message ?: "JSON de fills inválido"
            }
        }
    }

    fun runTraining(version: String) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                val art = pipeline.train(version, onLog = ::appendLog)
                _currentArtifact.value = art
                _bpeSummary.value = art.bpeSummary
                _bannerMessage.value = "Cerebro ${art.version} entrenado (${art.strategyWeights.size} pesos)"
            } catch (e: Exception) {
                appendLog("ERROR entrenamiento: ${e.message}")
                _bannerMessage.value = "Error en train(): ${e.message}"
            } finally {
                _busy.value = false
            }
        }
    }

    fun startShadowAudit() {
        viewModelScope.launch {
            val art = _currentArtifact.value ?: pipeline.train("v1.0.0", onLog = ::appendLog).also {
                _currentArtifact.value = it
                _bpeSummary.value = it.bpeSummary
            }
            pipeline.startShadowAudit(art)
            appendLog("ShadowAuditRunner INICIADO sobre stream real ${activeCoin.value}")
            _bannerMessage.value = "Auditoría shadow en vivo iniciada (${art.version})"
        }
    }

    fun stopShadowAudit() {
        pipeline.shadowRunner.stop()
        appendLog("ShadowAuditRunner pausado")
    }

    fun sealShadowAudit() {
        viewModelScope.launch {
            val art = _currentArtifact.value
            if (art == null) {
                _bannerMessage.value = "Entrena primero un artefacto en 04-WarcoreFoundry"
                return@launch
            }
            val sealed = pipeline.sealAndExport(art)
            _currentArtifact.value = sealed
            val status = if (sealed.auditMetrics?.passed == true) "APROBADO" else "RECHAZADO"
            appendLog("Sello de auditoría [$status]: ${sealed.auditMetrics?.verdictReasons?.joinToString(" | ")}")
            _bannerMessage.value = "Veredicto Shadow Run: $status"
        }
    }

    fun testBpeEncode(sample: String) {
        val tokens = pipeline.tokenizer.encodeTokens(sample)
        _bpeTestTokens.value = tokens
    }

    fun runOpenAiInferenceTest() {
        viewModelScope.launch {
            val vec = latestVector.value
            if (vec == null) {
                _openAiOutput.value = "{\n  \"error\": \"Sin MarketStateVector en vivo todavía. Conecta a Hyperliquid WS en 01-GhostRadar.\"\n}"
                return@launch
            }
            val resp = pipeline.runOpenAiInference(_currentArtifact.value, vec)
            _openAiOutput.value = resp.toString(2)
            appendLog("Inferencia OpenAI-compatible ejecutada (${resp.optString("model")})")
        }
    }

    fun submitClosedLoopFeedback(rawJson: String) {
        viewModelScope.launch {
            try {
                pipeline.ingestBotFeedback(rawJson)
                appendLog("Feedback de circuito cerrado guardado en real_trades")
                _bannerMessage.value = "Telemetría de bot incorporada a memoria evolutiva"
            } catch (e: Exception) {
                _bannerMessage.value = "JSON feedback inválido: ${e.message}"
            }
        }
    }

    fun getExportableJson(): String? {
        val art = _currentArtifact.value ?: return null
        return pipeline.buildDownloadBrainJson(art)
    }

    private fun appendLog(line: String) {
        val current = _logs.value
        _logs.value = (listOf(line) + current).take(60)
    }

    override fun onCleared() {
        pipeline.shadowRunner.stop()
        pipeline.liveStream.disconnect()
        super.onCleared()
    }
}
