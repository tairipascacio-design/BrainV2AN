package com.example.audit

import com.example.brain.ContextualHemisphere
import com.example.brain.OperativeHemisphere
import com.example.core.AuditMetrics
import com.example.core.BrainArtifact
import com.example.core.BrainDecision
import com.example.core.BrainDecisionAction
import com.example.core.MarketStateVector
import com.example.core.NewsImpactEvent
import com.example.core.PositionState
import com.example.core.ShadowAuditReport
import com.example.core.StrategySpec
import com.example.core.TradingCorpusEntry
import com.example.ingestion.LiveMarketStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * ShadowAuditRunner: Runs EXCLUSIVELY from 05-RedTeamAudit over the real Hyperliquid
 * WebSocket stream. Executes internal paper decisions (ZERO /exchange orders, ZERO keys),
 * recalculating average entry price and isolated liquidation price on every scale-in,
 * measuring live drawdown and profit factor, and sealing AuditMetrics (passed: true/false).
 */
class ShadowAuditRunner(
    private val liveStream: LiveMarketStream,
    private val contextual: ContextualHemisphere,
    private val operative: OperativeHemisphere
) {
    companion object {
        private const val STARTING_EQUITY = 10_000.0
        private const val DEFAULT_LEVERAGE = 3.0
        private const val TAKER_FEE_RATE = 0.00035
        private const val MAX_DRAWDOWN_LIMIT_PCT = 5.0
        private const val MIN_TICKS_FOR_SEAL = 20
        private const val MIN_PROFIT_FACTOR = 1.05
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var collectorJob: Job? = null

    private var activeArtifact: BrainArtifact? = null
    private var activeStrategies: List<StrategySpec> = emptyList()
    private var activeNews: List<NewsImpactEvent> = emptyList()
    private var activeCorpus: List<TradingCorpusEntry> = emptyList()

    private var running = false
    private var startedAt = 0L
    private var lastTickTs = 0L
    private var ticksProcessed = 0
    private var equity = STARTING_EQUITY
    private var peakEquity = STARTING_EQUITY
    private var maxDrawdownPct = 0.0
    private var tradesClosed = 0
    private var wins = 0
    private var losses = 0
    private var grossProfit = 0.0
    private var grossLoss = 0.0
    private var position = PositionState(coin = "BTC", leverage = DEFAULT_LEVERAGE)
    private val equityCurve = ArrayDeque<Double>(120)
    private val recentDecisions = ArrayDeque<BrainDecision>(40)

    private val _report = MutableStateFlow(emptyReport("BTC", "untrained"))
    val report: StateFlow<ShadowAuditReport> = _report.asStateFlow()

    fun start(
        artifact: BrainArtifact,
        strategies: List<StrategySpec>,
        news: List<NewsImpactEvent>,
        corpus: List<TradingCorpusEntry>
    ) {
        stop()
        activeArtifact = artifact
        activeStrategies = strategies
        activeNews = news
        activeCorpus = corpus

        running = true
        startedAt = System.currentTimeMillis()
        lastTickTs = 0L
        ticksProcessed = 0
        equity = STARTING_EQUITY
        peakEquity = STARTING_EQUITY
        maxDrawdownPct = 0.0
        tradesClosed = 0
        wins = 0
        losses = 0
        grossProfit = 0.0
        grossLoss = 0.0
        val coin = liveStream.activeCoin.value
        position = PositionState(coin = coin, leverage = DEFAULT_LEVERAGE)
        equityCurve.clear()
        equityCurve.addLast(STARTING_EQUITY)
        recentDecisions.clear()
        publish(null)

        collectorJob = scope.launch {
            liveStream.latestVector.collectLatest { vector ->
                if (!running || vector == null) return@collectLatest
                if (vector.timestamp <= lastTickTs) return@collectLatest
                lastTickTs = vector.timestamp
                processTick(vector)
            }
        }
    }

    fun stop() {
        running = false
        collectorJob?.cancel()
        collectorJob = null
        publish(_report.value.metrics)
    }

    fun seal(): AuditMetrics {
        running = false
        collectorJob?.cancel()
        collectorJob = null

        val pf = computeProfitFactor()
        val wr = if (tradesClosed > 0) wins.toDouble() / tradesClosed.toDouble() else 0.0
        val reasons = mutableListOf<String>()

        val ticksOk = ticksProcessed >= MIN_TICKS_FOR_SEAL
        val ddOk = maxDrawdownPct <= MAX_DRAWDOWN_LIMIT_PCT
        val edgeOk = if (tradesClosed >= 1) {
            pf >= MIN_PROFIT_FACTOR
        } else {
            equity >= STARTING_EQUITY * 0.995
        }

        if (ticksOk) {
            reasons.add("Ticks reales verificados: $ticksProcessed >= $MIN_TICKS_FOR_SEAL")
        } else {
            reasons.add("RECHAZO: ticks insuficientes ($ticksProcessed < $MIN_TICKS_FOR_SEAL)")
        }

        if (ddOk) {
            reasons.add("Drawdown controlado: %.2f%% <= %.1f%%".format(maxDrawdownPct, MAX_DRAWDOWN_LIMIT_PCT))
        } else {
            reasons.add("RECHAZO: drawdown excesivo (%.2f%% > %.1f%%)".format(maxDrawdownPct, MAX_DRAWDOWN_LIMIT_PCT))
        }

        if (tradesClosed >= 1) {
            if (edgeOk) {
                reasons.add("Profit factor aprobado: %.2f >= %.2f".format(pf, MIN_PROFIT_FACTOR))
            } else {
                reasons.add("RECHAZO: profit factor bajo (%.2f < %.2f)".format(pf, MIN_PROFIT_FACTOR))
            }
        } else if (edgeOk) {
            reasons.add("Estabilidad sin pérdidas severas (0 cierres, equity protegido)")
        } else {
            reasons.add("RECHAZO: caída de equity no realizada sin cierres positivos")
        }

        val passed = ticksOk && ddOk && edgeOk
        val metrics = AuditMetrics(
            passed = passed,
            evaluatedAt = System.currentTimeMillis(),
            durationSec = ((System.currentTimeMillis() - startedAt) / 1000L).coerceAtLeast(0L),
            ticksProcessed = ticksProcessed,
            decisionsCount = recentDecisions.size,
            tradesClosed = tradesClosed,
            winRate = wr,
            profitFactor = pf,
            maxDrawdownPct = maxDrawdownPct,
            realizedPnl = position.realizedPnl,
            unrealizedPnl = position.unrealizedPnl,
            equity = equity + position.unrealizedPnl,
            startingEquity = STARTING_EQUITY,
            verdictReasons = reasons
        )
        publish(metrics)
        return metrics
    }

    private fun processTick(vector: MarketStateVector) {
        val artifact = activeArtifact ?: return
        ticksProcessed += 1

        // Re-mark unrealized PnL on real live mid price
        val unreal = computeUnrealizedPnl(position, vector.midPrice)
        position = position.copy(coin = vector.coin, unrealizedPnl = unreal)

        val directive = contextual.evaluate(
            vector = vector,
            strategies = activeStrategies,
            newsEvents = activeNews,
            corpus = activeCorpus,
            atrChaosPercentile = artifact.atrChaosPercentile
        )
        val decision = operative.decide(
            vector = vector,
            directive = directive,
            position = position,
            strategies = activeStrategies,
            weights = artifact.strategyWeights
        )

        if (decision.action != BrainDecisionAction.HOLD) {
            executeShadowDecision(decision, vector.midPrice)
            recentDecisions.addFirst(decision)
            if (recentDecisions.size > 40) recentDecisions.removeLast()
        } else if (ticksProcessed % 8 == 0) {
            recentDecisions.addFirst(decision)
            if (recentDecisions.size > 40) recentDecisions.removeLast()
        }

        val totalEquity = equity + position.unrealizedPnl
        if (totalEquity > peakEquity) peakEquity = totalEquity
        if (peakEquity > 0.0) {
            val dd = ((peakEquity - totalEquity) / peakEquity) * 100.0
            if (dd > maxDrawdownPct) maxDrawdownPct = dd
        }
        equityCurve.addLast(totalEquity)
        if (equityCurve.size > 120) equityCurve.removeFirst()

        publish(null)
    }

    private fun executeShadowDecision(decision: BrainDecision, midPrice: Double) {
        if (midPrice <= 0.0) return
        when (decision.action) {
            BrainDecisionAction.OPEN_LONG, BrainDecisionAction.OPEN_SHORT -> {
                if (position.side != "FLAT") return
                val side = if (decision.action == BrainDecisionAction.OPEN_LONG) "LONG" else "SHORT"
                val notional = (equity * decision.targetSizeFraction * DEFAULT_LEVERAGE).coerceAtLeast(10.0)
                val size = notional / midPrice
                val fee = notional * TAKER_FEE_RATE
                equity -= fee
                val liqPx = computeLiquidationPrice(side, midPrice, DEFAULT_LEVERAGE)
                position = position.copy(
                    side = side,
                    size = size,
                    avgEntryPrice = midPrice,
                    leverage = DEFAULT_LEVERAGE,
                    liquidationPrice = liqPx,
                    scaleInCount = 0,
                    unrealizedPnl = 0.0,
                    realizedPnl = position.realizedPnl - fee,
                    activeStrategyId = decision.strategyId
                )
            }

            BrainDecisionAction.SCALE_IN -> {
                if (position.side == "FLAT") return
                val addNotional = (equity * decision.targetSizeFraction * DEFAULT_LEVERAGE).coerceAtLeast(10.0)
                val addSize = addNotional / midPrice
                val newSize = position.size + addSize
                val newAvg = ((position.avgEntryPrice * position.size) + (midPrice * addSize)) / newSize
                val fee = addNotional * TAKER_FEE_RATE
                equity -= fee
                val newLiq = computeLiquidationPrice(position.side, newAvg, DEFAULT_LEVERAGE)
                position = position.copy(
                    size = newSize,
                    avgEntryPrice = newAvg,
                    liquidationPrice = newLiq,
                    scaleInCount = position.scaleInCount + 1,
                    unrealizedPnl = computeUnrealizedPnl(position.copy(size = newSize, avgEntryPrice = newAvg), midPrice),
                    realizedPnl = position.realizedPnl - fee
                )
            }

            BrainDecisionAction.REDUCE -> {
                if (position.side == "FLAT" || position.size <= 0.0) return
                val closeFrac = decision.targetSizeFraction.coerceIn(0.1, 0.9)
                val closedSize = position.size * closeFrac
                val pnl = computeSegmentPnl(position.side, position.avgEntryPrice, midPrice, closedSize)
                val fee = closedSize * midPrice * TAKER_FEE_RATE
                val net = pnl - fee
                recordClosedResult(net)
                equity += net
                val remaining = (position.size - closedSize).coerceAtLeast(0.0)
                position = position.copy(
                    size = remaining,
                    unrealizedPnl = computeUnrealizedPnl(position.copy(size = remaining), midPrice),
                    realizedPnl = position.realizedPnl + net
                )
            }

            BrainDecisionAction.CLOSE -> {
                if (position.side == "FLAT" || position.size <= 0.0) return
                val pnl = computeSegmentPnl(position.side, position.avgEntryPrice, midPrice, position.size)
                val fee = position.size * midPrice * TAKER_FEE_RATE
                val net = pnl - fee
                recordClosedResult(net)
                equity += net
                position = PositionState(
                    coin = position.coin,
                    side = "FLAT",
                    size = 0.0,
                    avgEntryPrice = 0.0,
                    leverage = DEFAULT_LEVERAGE,
                    liquidationPrice = 0.0,
                    scaleInCount = 0,
                    unrealizedPnl = 0.0,
                    realizedPnl = position.realizedPnl + net,
                    activeStrategyId = ""
                )
            }

            BrainDecisionAction.HOLD -> Unit
        }
    }

    private fun recordClosedResult(netPnl: Double) {
        tradesClosed += 1
        if (netPnl >= 0.0) {
            wins += 1
            grossProfit += netPnl
        } else {
            losses += 1
            grossLoss += abs(netPnl)
        }
    }

    private fun computeSegmentPnl(side: String, entry: Double, mark: Double, size: Double): Double =
        if (side == "LONG") (mark - entry) * size else (entry - mark) * size

    private fun computeUnrealizedPnl(pos: PositionState, mark: Double): Double {
        if (pos.side == "FLAT" || pos.size <= 0.0 || pos.avgEntryPrice <= 0.0) return 0.0
        return computeSegmentPnl(pos.side, pos.avgEntryPrice, mark, pos.size)
    }

    private fun computeLiquidationPrice(side: String, avgEntry: Double, leverage: Double): Double {
        // Isolated perp approximation with 0.5% maintenance margin buffer
        val marginFrac = (1.0 / leverage.coerceAtLeast(1.0)) * 0.90
        return if (side == "LONG") {
            avgEntry * (1.0 - marginFrac)
        } else {
            avgEntry * (1.0 + marginFrac)
        }.coerceAtLeast(0.0)
    }

    private fun computeProfitFactor(): Double {
        if (grossLoss <= 1e-9) return if (grossProfit > 0.0) 9.99 else 0.0
        return (grossProfit / grossLoss).coerceAtMost(99.9)
    }

    private fun publish(metrics: AuditMetrics?) {
        val totalEq = equity + position.unrealizedPnl
        _report.value = ShadowAuditReport(
            running = running,
            artifactVersion = activeArtifact?.version ?: "untrained",
            coin = position.coin,
            startedAt = startedAt,
            ticksProcessed = ticksProcessed,
            startingEquity = STARTING_EQUITY,
            currentEquity = totalEq,
            peakEquity = peakEquity,
            maxDrawdownPct = maxDrawdownPct,
            tradesClosed = tradesClosed,
            wins = wins,
            losses = losses,
            grossProfit = grossProfit,
            grossLoss = grossLoss,
            profitFactor = computeProfitFactor(),
            winRate = if (tradesClosed > 0) wins.toDouble() / tradesClosed.toDouble() else 0.0,
            position = position,
            equityCurve = equityCurve.toList(),
            recentDecisions = recentDecisions.toList(),
            metrics = metrics
        )
    }

    private fun emptyReport(coin: String, version: String) = ShadowAuditReport(
        running = false,
        artifactVersion = version,
        coin = coin,
        startedAt = 0L,
        ticksProcessed = 0,
        startingEquity = STARTING_EQUITY,
        currentEquity = STARTING_EQUITY,
        peakEquity = STARTING_EQUITY,
        maxDrawdownPct = 0.0,
        tradesClosed = 0,
        wins = 0,
        losses = 0,
        grossProfit = 0.0,
        grossLoss = 0.0,
        profitFactor = 0.0,
        winRate = 0.0,
        position = PositionState(coin = coin, leverage = DEFAULT_LEVERAGE),
        equityCurve = listOf(STARTING_EQUITY),
        recentDecisions = emptyList(),
        metrics = null
    )
}
