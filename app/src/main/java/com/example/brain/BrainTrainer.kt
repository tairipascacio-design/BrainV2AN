package com.example.brain

import com.example.core.BpeTokenizer
import com.example.core.BrainArtifact
import com.example.core.BrainRepository
import com.example.core.MultiTimeframeRegime
import com.example.core.StrategyWeightCell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Bayesian Trainer: Calibrates strategyWeights per MultiTimeframeRegime using
 * Beta-Binomial Bayesian smoothing over real_trades, computes atrChaosPercentile
 * from real historical candles, and trains the local BPE tokenizer on the trading corpus.
 */
class BrainTrainer(
    private val repository: BrainRepository,
    val tokenizer: BpeTokenizer = BpeTokenizer()
) {
    suspend fun trainBrainArtifact(
        version: String,
        onLog: (String) -> Unit = {}
    ): BrainArtifact = withContext(Dispatchers.IO) {
        val cleanVersion = version.trim().ifBlank { "v1.0.0" }
        val strategies = repository.getAllStrategies()
        val trades = repository.getAllRealTrades()
        val bars = repository.getAllBars()
        val corpus = repository.getAllCorpus()
        val news = repository.getAllNewsImpact()

        onLog("TRAIN $cleanVersion: estrategias=${strategies.size}, fillsReales=${trades.size}, velas=${bars.size}")

        // 1. Train pure-trading BPE tokenizer over corpus + strategies + news narratives
        val texts = buildList {
            corpus.forEach { add("${it.domain} ${it.title} ${it.content}") }
            strategies.forEach { add("${it.id} ${it.name} ${it.description} ${it.rulesText}") }
            news.forEach { add("${it.title} ${it.category} ${it.summary}") }
        }
        val bpeSummary = tokenizer.train(texts.ifEmpty { listOf("trading risk atr rsi l2 grid sweep") }, maxMerges = 160)
        onLog("BPE listo: vocab=${bpeSummary.vocabSize}, merges=${bpeSummary.mergeCount}, compresión=${"%.2f".format(bpeSummary.compressionRatio)}x")

        // 2. Compute atrChaosPercentile from real historical candles
        val atrPctSamples = bars
            .filter { it.open > 0.0 && it.high >= it.low }
            .map { ((it.high - it.low) / it.open) * 100.0 }
            .sorted()
        val atrChaosPercentile = if (atrPctSamples.size >= 10) {
            val recentWindow = atrPctSamples.takeLast(minOf(20, atrPctSamples.size))
            val p85Idx = ((atrPctSamples.size - 1) * 0.85).toInt()
            val p85 = atrPctSamples[p85Idx].coerceAtLeast(0.01)
            val avgRecent = recentWindow.average()
            (avgRecent / (p85 * 1.35)).coerceIn(0.10, 0.99)
        } else {
            0.50 // Neutral prior when no history ingested yet
        }
        onLog("ATR Chaos Percentile: ${"%.1f".format(atrChaosPercentile * 100.0)}% (muestras=${atrPctSamples.size})")

        // 3. Bayesian smoothing of strategyWeights per regime over real_trades
        // Beta prior (alpha0=5, beta0=5) prevents overfitting on small fill samples
        val alpha0 = 5.0
        val beta0 = 5.0
        val regimes = listOf(
            MultiTimeframeRegime.TREND_UP.name,
            MultiTimeframeRegime.TREND_DOWN.name,
            MultiTimeframeRegime.RANGE_CALM.name,
            MultiTimeframeRegime.RANGE_WIDE.name,
            MultiTimeframeRegime.VOLATILE_EXPANSION.name,
            MultiTimeframeRegime.LIQUIDITY_CHAOS.name
        )

        val cells = mutableListOf<StrategyWeightCell>()
        for (spec in strategies) {
            for (regime in regimes) {
                val matching = trades.filter {
                    it.strategyId == spec.id && it.matchedRegime == regime
                }
                val samples = matching.size
                val wins = matching.count { it.closedPnl > 0.0 }
                val avgPnl = if (samples > 0) matching.map { it.closedPnl }.average() else 0.0

                val bayesWinRate = (alpha0 + wins) / (alpha0 + beta0 + samples)
                val regimeBonus = if (spec.idealRegimes.contains(regime)) 1.08 else 0.82
                val pnlBoost = if (samples > 0) (avgPnl / 250.0).coerceIn(-0.22, 0.28) else 0.0
                val empiricalFactor = 0.55 + (bayesWinRate * 0.90) + pnlBoost
                val calibrated = (spec.priorWeight * regimeBonus * empiricalFactor).coerceIn(0.35, 1.85)

                cells.add(
                    StrategyWeightCell(
                        strategyId = spec.id,
                        regime = regime,
                        priorWeight = spec.priorWeight,
                        calibratedWeight = calibrated,
                        sampleCount = samples,
                        winCount = wins,
                        avgPnl = avgPnl,
                        bayesianMeanWinRate = bayesWinRate
                    )
                )
            }
        }

        val coinUniverse = bars.map { it.coin }.distinct().ifEmpty { listOf("BTC", "ETH", "SOL") }
        val positiveMemoryCount = corpus.count { it.polarity == "POSITIVE_RULE" } +
            trades.count { it.closedPnl > 0.0 }
        val empiricalMode = trades.isNotEmpty()
        onLog(
            if (empiricalMode) {
                "Calibración Bayesiana completada sobre ${trades.size} fills reales (${cells.size} celdas)"
            } else {
                "Sin fills reales importados: matriz inicializada con priors Bayesianos conservadores (${cells.size} celdas)"
            }
        )

        val artifact = BrainArtifact(
            version = cleanVersion,
            createdAt = System.currentTimeMillis(),
            coinUniverse = coinUniverse,
            atrChaosPercentile = atrChaosPercentile,
            realTradesUsed = trades.size,
            calibratedFromEmpiricalFills = empiricalMode,
            strategyWeights = cells,
            bpeSummary = bpeSummary,
            bpeMerges = tokenizer.exportMerges(),
            positiveMemoryCount = positiveMemoryCount,
            corpusEntriesCount = corpus.size,
            historyBarsUsed = bars.size,
            openAiModelId = "tug777-brain-$cleanVersion",
            auditMetrics = null
        )
        repository.saveArtifact(artifact)
        artifact
    }
}
