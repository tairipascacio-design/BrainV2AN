package com.example

import com.example.audit.ShadowAuditRunner
import com.example.brain.BrainTrainer
import com.example.brain.ContextualHemisphere
import com.example.brain.LocalInferenceApi
import com.example.brain.OperativeHemisphere
import com.example.core.BpeTokenizer
import com.example.core.BrainArtifact
import com.example.core.BrainRepository
import com.example.core.MarketStateVector
import com.example.core.PositionState
import com.example.ingestion.HistoryIngestor
import com.example.ingestion.LiveMarketStream
import com.example.ingestion.NewsCorpusEngine
import com.example.ingestion.RealFillsIngestor
import com.example.ingestion.StrategyCatalog
import org.json.JSONObject

/**
 * BrainFoundryPipeline: Central orchestrator exposing runIngestion(), train(),
 * startShadowAudit(), sealAndExport(), and downloadBrainJson().
 */
class BrainFoundryPipeline(val repository: BrainRepository) {

    val tokenizer = BpeTokenizer()
    val historyIngestor = HistoryIngestor(repository)
    val liveStream = LiveMarketStream(repository)
    val realFillsIngestor = RealFillsIngestor(repository, historyIngestor)
    val contextual = ContextualHemisphere()
    val operative = OperativeHemisphere()
    val trainer = BrainTrainer(repository, tokenizer)
    val inferenceApi = LocalInferenceApi(contextual, operative, tokenizer)
    val shadowRunner = ShadowAuditRunner(liveStream, contextual, operative)

    suspend fun ensureBaseSeeded() {
        if (repository.getAllStrategies().isEmpty()) {
            repository.saveStrategies(StrategyCatalog.FULL_STRATEGY_CATALOG)
        }
        if (repository.getAllCorpus().isEmpty()) {
            repository.saveCorpus(NewsCorpusEngine.BASE_TRADING_CORPUS)
        }
        if (tokenizer.lastSummary.vocabSize == 0) {
            val corpusTexts = NewsCorpusEngine.BASE_TRADING_CORPUS.map { "${it.domain} ${it.title} ${it.content}" } +
                StrategyCatalog.FULL_STRATEGY_CATALOG.map { "${it.name} ${it.description} ${it.rulesText}" }
            tokenizer.train(corpusTexts, maxMerges = 160)
        }
    }

    suspend fun runIngestion(
        coins: List<String> = listOf("BTC", "ETH", "SOL"),
        onLog: (String) -> Unit = {}
    ): HistoryIngestor.IngestionResult {
        onLog("Seeding FULL_STRATEGY_CATALOG (${StrategyCatalog.FULL_STRATEGY_CATALOG.size} motores)...")
        repository.saveStrategies(StrategyCatalog.FULL_STRATEGY_CATALOG)
        onLog("Seeding BASE_TRADING_CORPUS (${NewsCorpusEngine.BASE_TRADING_CORPUS.size} reglas puras)...")
        repository.saveCorpus(NewsCorpusEngine.BASE_TRADING_CORPUS)

        onLog("Consultando Hyperliquid /info (SOLO LECTURA, CERO /exchange)...")
        val res = historyIngestor.ingestMarketHistory(coins = coins, onLog = onLog)

        onLog("Cruzando choques históricos contra velas reales en Room...")
        val news = NewsCorpusEngine.buildAndPersistNewsImpacts(repository)
        onLog("Eventos de impacto medidos: ${news.count { it.measured }} / ${news.size}")
        return res
    }

    suspend fun train(version: String, onLog: (String) -> Unit = {}): BrainArtifact {
        ensureBaseSeeded()
        return trainer.trainBrainArtifact(version, onLog)
    }

    suspend fun startShadowAudit(artifact: BrainArtifact) {
        ensureBaseSeeded()
        val strategies = repository.getAllStrategies()
        val news = repository.getAllNewsImpact()
        val corpus = repository.getAllCorpus()
        shadowRunner.start(artifact, strategies, news, corpus)
    }

    suspend fun sealAndExport(currentArtifact: BrainArtifact): BrainArtifact {
        val metrics = shadowRunner.seal()
        val sealed = currentArtifact.copy(auditMetrics = metrics)
        repository.saveArtifact(sealed)
        return sealed
    }

    fun buildDownloadBrainJson(artifact: BrainArtifact): String? {
        if (artifact.auditMetrics?.passed != true) return null
        return artifact.toJson().toString(2)
    }

    suspend fun runOpenAiInference(
        artifact: BrainArtifact?,
        vector: MarketStateVector
    ): JSONObject {
        ensureBaseSeeded()
        return inferenceApi.executeChatCompletion(
            artifact = artifact,
            vector = vector,
            position = shadowRunner.report.value.position.ifFlatFallback(vector.coin),
            strategies = repository.getAllStrategies(),
            news = repository.getAllNewsImpact(),
            corpus = repository.getAllCorpus()
        )
    }

    suspend fun ingestBotFeedback(rawJson: String): Int {
        val record = inferenceApi.parseClosedLoopFeedback(rawJson)
        repository.saveRealTrades(listOf(record))
        return 1
    }

    private fun PositionState.ifFlatFallback(coin: String): PositionState =
        if (this.coin == coin) this else PositionState(coin = coin)
}
