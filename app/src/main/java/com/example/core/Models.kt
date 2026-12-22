package com.example.core

import org.json.JSONArray
import org.json.JSONObject

const val BRAIN_WATERMARK = "tug777"

enum class MultiTimeframeRegime(val label: String) {
    TREND_UP("TENDENCIA ALCISTA"),
    TREND_DOWN("TENDENCIA BAJISTA"),
    RANGE_CALM("RANGO CALMO"),
    RANGE_WIDE("RANGO AMPLIO"),
    VOLATILE_EXPANSION("EXPANSIÓN VOLÁTIL"),
    LIQUIDITY_CHAOS("CAOS DE LIQUIDEZ"),
    WARMUP("CALIBRANDO")
}

enum class BrainDecisionAction(val label: String) {
    OPEN_LONG("OPEN_LONG"),
    OPEN_SHORT("OPEN_SHORT"),
    SCALE_IN("SCALE_IN"),
    REDUCE("REDUCE"),
    CLOSE("CLOSE"),
    HOLD("HOLD")
}

enum class StreamStatus(val label: String) {
    OFFLINE("OFFLINE"),
    CONNECTING("CONECTANDO"),
    LIVE("EN VIVO"),
    RECONNECTING("RECONECTANDO"),
    ERROR("ERROR")
}

data class HistoricalBar(
    val coin: String,
    val interval: String,
    val timestamp: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val trades: Int = 0
)

data class FundingBar(
    val coin: String,
    val timestamp: Long,
    val fundingRate: Double,
    val premium: Double
)

data class MarketStateVector(
    val coin: String,
    val timestamp: Long,
    val midPrice: Double,
    val bestBid: Double,
    val bestAsk: Double,
    val l2Imbalance: Double,
    val spreadBps: Double,
    val atr: Double,
    val atrPct: Double,
    val rsi14: Double,
    val directionalStrength: Double,
    val cvd: Double,
    val fundingRate: Double,
    val openInterest: Double,
    val recentVolume: Double,
    val regime: MultiTimeframeRegime
)

data class PositionState(
    val coin: String,
    val side: String = "FLAT", // FLAT, LONG, SHORT
    val size: Double = 0.0,
    val avgEntryPrice: Double = 0.0,
    val leverage: Double = 3.0,
    val liquidationPrice: Double = 0.0,
    val scaleInCount: Int = 0,
    val unrealizedPnl: Double = 0.0,
    val realizedPnl: Double = 0.0,
    val activeStrategyId: String = ""
)

data class RealTradeRecord(
    val id: String,
    val coin: String,
    val side: String, // B or A / LONG or SHORT
    val price: Double,
    val size: Double,
    val closedPnl: Double,
    val fee: Double,
    val timestamp: Long,
    val source: String, // HYPERLIQUID_PUBLIC, EXTERNAL_IMPORT, BOT_CLOSED_LOOP
    val strategyId: String = "",
    val matchedRegime: String = MultiTimeframeRegime.WARMUP.name,
    val matchedSpreadBps: Double = 0.0,
    val matchedRsi: Double = 50.0,
    val matchedL2Imbalance: Double = 0.0
)

data class StrategySpec(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val idealRegimes: List<String>,
    val minRsi: Double,
    val maxRsi: Double,
    val minImbalance: Double,
    val maxSpreadBps: Double,
    val baseRiskFraction: Double,
    val maxScaleIns: Int,
    val gridRangeAtrMult: Double,
    val stopAtrMult: Double,
    val takeProfitAtrMult: Double,
    val priorWeight: Double,
    val rulesText: String
)

data class NewsImpactEvent(
    val id: String,
    val title: String,
    val category: String,
    val coin: String,
    val timestamp: Long,
    val summary: String,
    val measured: Boolean,
    val basePrice: Double,
    val impact5mPct: Double,
    val impact1hPct: Double,
    val impact24hPct: Double,
    val volatilitySpikeRatio: Double
)

data class TradingCorpusEntry(
    val id: String,
    val domain: String,
    val title: String,
    val content: String,
    val polarity: String, // POSITIVE_RULE, RISK_GUARD, REGIME_PLAYBOOK, EXECUTION
    val createdAt: Long,
    val source: String = "BASE_CORPUS"
)

data class ContextualDirective(
    val timestamp: Long,
    val regime: MultiTimeframeRegime,
    val enabledStrategyIds: List<String>,
    val disabledStrategyIds: List<String>,
    val riskMultiplier: Double,
    val directionalBias: Double, // -1.0 .. +1.0
    val chaosAlert: Boolean,
    val activeNewsNote: String,
    val matchedRules: List<String>,
    val rationale: String
)

data class BrainDecision(
    val timestamp: Long,
    val coin: String,
    val action: BrainDecisionAction,
    val strategyId: String,
    val confidence: Double,
    val targetSizeFraction: Double,
    val suggestedPrice: Double,
    val suggestedStopPrice: Double,
    val suggestedTakeProfit: Double,
    val liquidationDistancePct: Double,
    val regime: MultiTimeframeRegime,
    val reasoning: String
)

data class StrategyWeightCell(
    val strategyId: String,
    val regime: String,
    val priorWeight: Double,
    val calibratedWeight: Double,
    val sampleCount: Int,
    val winCount: Int,
    val avgPnl: Double,
    val bayesianMeanWinRate: Double
)

data class AuditMetrics(
    val passed: Boolean,
    val evaluatedAt: Long,
    val durationSec: Long,
    val ticksProcessed: Int,
    val decisionsCount: Int,
    val tradesClosed: Int,
    val winRate: Double,
    val profitFactor: Double,
    val maxDrawdownPct: Double,
    val realizedPnl: Double,
    val unrealizedPnl: Double,
    val equity: Double,
    val startingEquity: Double,
    val verdictReasons: List<String>
)

data class ShadowAuditReport(
    val running: Boolean,
    val artifactVersion: String,
    val coin: String,
    val startedAt: Long,
    val ticksProcessed: Int,
    val startingEquity: Double,
    val currentEquity: Double,
    val peakEquity: Double,
    val maxDrawdownPct: Double,
    val tradesClosed: Int,
    val wins: Int,
    val losses: Int,
    val grossProfit: Double,
    val grossLoss: Double,
    val profitFactor: Double,
    val winRate: Double,
    val position: PositionState,
    val equityCurve: List<Double>,
    val recentDecisions: List<BrainDecision>,
    val metrics: AuditMetrics?
)

data class BpeModelSummary(
    val vocabSize: Int,
    val mergeCount: Int,
    val corpusCharCount: Int,
    val totalTokensEncoded: Int,
    val compressionRatio: Double,
    val topMerges: List<String>
)

data class BrainArtifact(
    val version: String,
    val watermark: String = BRAIN_WATERMARK,
    val createdAt: Long,
    val coinUniverse: List<String>,
    val atrChaosPercentile: Double,
    val realTradesUsed: Int,
    val calibratedFromEmpiricalFills: Boolean,
    val strategyWeights: List<StrategyWeightCell>,
    val bpeSummary: BpeModelSummary,
    val bpeMerges: List<String>,
    val positiveMemoryCount: Int,
    val corpusEntriesCount: Int,
    val historyBarsUsed: Int,
    val openAiModelId: String,
    val auditMetrics: AuditMetrics?
) {
    fun toJson(): JSONObject {
        val weightsArr = JSONArray()
        strategyWeights.forEach { w ->
            weightsArr.put(
                JSONObject()
                    .put("strategyId", w.strategyId)
                    .put("regime", w.regime)
                    .put("priorWeight", round4(w.priorWeight))
                    .put("calibratedWeight", round4(w.calibratedWeight))
                    .put("sampleCount", w.sampleCount)
                    .put("winCount", w.winCount)
                    .put("avgPnl", round4(w.avgPnl))
                    .put("bayesianMeanWinRate", round4(w.bayesianMeanWinRate))
            )
        }
        val bpeObj = JSONObject()
            .put("vocabSize", bpeSummary.vocabSize)
            .put("mergeCount", bpeSummary.mergeCount)
            .put("corpusCharCount", bpeSummary.corpusCharCount)
            .put("totalTokensEncoded", bpeSummary.totalTokensEncoded)
            .put("compressionRatio", round4(bpeSummary.compressionRatio))
            .put("merges", JSONArray(bpeMerges))

        val auditObj = auditMetrics?.let { m ->
            JSONObject()
                .put("passed", m.passed)
                .put("evaluatedAt", m.evaluatedAt)
                .put("durationSec", m.durationSec)
                .put("ticksProcessed", m.ticksProcessed)
                .put("decisionsCount", m.decisionsCount)
                .put("tradesClosed", m.tradesClosed)
                .put("winRate", round4(m.winRate))
                .put("profitFactor", round4(m.profitFactor))
                .put("maxDrawdownPct", round4(m.maxDrawdownPct))
                .put("realizedPnl", round4(m.realizedPnl))
                .put("unrealizedPnl", round4(m.unrealizedPnl))
                .put("equity", round4(m.equity))
                .put("startingEquity", round4(m.startingEquity))
                .put("verdictReasons", JSONArray(m.verdictReasons))
        }

        val apiContract = JSONObject()
            .put("standard", "openai-compatible-v1")
            .put("modelsEndpoint", "/v1/models")
            .put("completionsEndpoint", "/v1/chat/completions")
            .put("closedLoopFeedbackEndpoint", "/v1/memory/feedback")
            .put("modelId", openAiModelId)
            .put("executionSafety", "READ_ONLY_SIGNAL_ONLY_ZERO_EXCHANGE_KEYS")

        return JSONObject()
            .put("format", "tugbrain.v1")
            .put("watermark", watermark)
            .put("version", version)
            .put("createdAt", createdAt)
            .put("coinUniverse", JSONArray(coinUniverse))
            .put("atrChaosPercentile", round4(atrChaosPercentile))
            .put("realTradesUsed", realTradesUsed)
            .put("calibratedFromEmpiricalFills", calibratedFromEmpiricalFills)
            .put("positiveMemoryCount", positiveMemoryCount)
            .put("corpusEntriesCount", corpusEntriesCount)
            .put("historyBarsUsed", historyBarsUsed)
            .put("strategyWeights", weightsArr)
            .put("bpeTokenizer", bpeObj)
            .put("openAiApiContract", apiContract)
            .put("auditMetrics", auditObj ?: JSONObject.NULL)
    }
}

data class BrainMemoryCounts(
    val historyBars: Int = 0,
    val fundingBars: Int = 0,
    val liveVectors: Int = 0,
    val realTrades: Int = 0,
    val strategies: Int = 0,
    val newsImpact: Int = 0,
    val tradingCorpus: Int = 0,
    val brainArtifacts: Int = 0
)

fun round4(v: Double): Double = if (v.isFinite()) kotlin.math.round(v * 10000.0) / 10000.0 else 0.0
