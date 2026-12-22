package com.example.brain

import com.example.core.BrainDecision
import com.example.core.BrainDecisionAction
import com.example.core.ContextualDirective
import com.example.core.MarketStateVector
import com.example.core.MultiTimeframeRegime
import com.example.core.PositionState
import com.example.core.StrategySpec
import com.example.core.StrategyWeightCell
import kotlin.math.abs

/**
 * Operative Hemisphere: Combines MarketStateVector, ContextualDirective,
 * PositionState, and calibrated Bayesian strategyWeights to decide:
 * OPEN_LONG, OPEN_SHORT, SCALE_IN, REDUCE, CLOSE, or HOLD.
 * Includes wide-range grid accumulation and hard liquidation protection.
 */
class OperativeHemisphere {

    companion object {
        const val MIN_LIQUIDATION_DISTANCE_PCT = 14.0
    }

    fun decide(
        vector: MarketStateVector,
        directive: ContextualDirective,
        position: PositionState,
        strategies: List<StrategySpec>,
        weights: List<StrategyWeightCell>
    ): BrainDecision {
        val mid = vector.midPrice
        val atr = vector.atr.coerceAtLeast(mid * 0.0008)
        val liqDistPct = if (position.side != "FLAT" && position.liquidationPrice > 0.0 && mid > 0.0) {
            abs(mid - position.liquidationPrice) / mid * 100.0
        } else {
            100.0
        }

        // 1. Hard liquidation protection guard
        if (position.side != "FLAT" && liqDistPct < MIN_LIQUIDATION_DISTANCE_PCT) {
            val action = if (liqDistPct < 9.5) BrainDecisionAction.CLOSE else BrainDecisionAction.REDUCE
            return BrainDecision(
                timestamp = vector.timestamp,
                coin = vector.coin,
                action = action,
                strategyId = position.activeStrategyId.ifBlank { "LIQ_GUARD" },
                confidence = 0.96,
                targetSizeFraction = if (action == BrainDecisionAction.CLOSE) 1.0 else 0.5,
                suggestedPrice = mid,
                suggestedStopPrice = position.liquidationPrice,
                suggestedTakeProfit = mid,
                liquidationDistancePct = liqDistPct,
                regime = vector.regime,
                reasoning = "Guardia de liquidación activada: distancia %.1f%% < %.1f%%".format(
                    liqDistPct, MIN_LIQUIDATION_DISTANCE_PCT
                )
            )
        }

        // 2. Manage active position (take profit, chaos reduce, grid scale-in, trend exit)
        if (position.side != "FLAT") {
            val spec = strategies.find { it.id == position.activeStrategyId }
            val priceMove = if (position.side == "LONG") {
                mid - position.avgEntryPrice
            } else {
                position.avgEntryPrice - mid
            }
            val moveAtr = if (atr > 0.0) priceMove / atr else 0.0
            val tpMult = spec?.takeProfitAtrMult ?: 1.9
            val slMult = spec?.stopAtrMult ?: 2.8

            // Take profit reached
            if (moveAtr >= tpMult) {
                return decisionOf(
                    vector, BrainDecisionAction.CLOSE, position.activeStrategyId,
                    0.82, 1.0, mid, mid, mid, liqDistPct,
                    "TP alcanzado: %.2f ATR >= %.2f ATR".format(moveAtr, tpMult)
                )
            }

            // Hard stop loss reached
            if (moveAtr <= -slMult) {
                return decisionOf(
                    vector, BrainDecisionAction.CLOSE, position.activeStrategyId,
                    0.88, 1.0, mid, mid, mid, liqDistPct,
                    "Stop estructural alcanzado: %.2f ATR <= -%.2f ATR".format(moveAtr, slMult)
                )
            }

            // Chaos risk reduction
            if (directive.chaosAlert && abs(moveAtr) > 0.9) {
                return decisionOf(
                    vector, BrainDecisionAction.REDUCE, position.activeStrategyId,
                    0.78, 0.5, mid, position.liquidationPrice, mid, liqDistPct,
                    "Alerta de caos contextual: reducir 50%% para preservar capital"
                )
            }

            // Wide-range adaptive grid accumulation (SCALE_IN)
            val maxScale = spec?.maxScaleIns ?: 2
            val gridStep = (spec?.gridRangeAtrMult ?: 2.2) * 0.55
            val alignedBias = (position.side == "LONG" && directive.directionalBias > -0.35) ||
                (position.side == "SHORT" && directive.directionalBias < 0.35)
            if (
                !directive.chaosAlert &&
                alignedBias &&
                position.scaleInCount < maxScale &&
                moveAtr <= -gridStep &&
                liqDistPct > 22.0
            ) {
                val frac = ((spec?.baseRiskFraction ?: 0.06) * directive.riskMultiplier * 0.85)
                    .coerceIn(0.02, 0.14)
                return decisionOf(
                    vector, BrainDecisionAction.SCALE_IN, position.activeStrategyId,
                    0.71, frac, mid,
                    if (position.side == "LONG") mid - atr * slMult else mid + atr * slMult,
                    if (position.side == "LONG") position.avgEntryPrice + atr * 0.8 else position.avgEntryPrice - atr * 0.8,
                    liqDistPct,
                    "Acumulación en rango ampliado (scale-in #${position.scaleInCount + 1}, %.2f ATR)".format(moveAtr)
                )
            }

            return decisionOf(
                vector, BrainDecisionAction.HOLD, position.activeStrategyId,
                0.55, 0.0, mid,
                if (position.side == "LONG") position.avgEntryPrice - atr * slMult else position.avgEntryPrice + atr * slMult,
                if (position.side == "LONG") position.avgEntryPrice + atr * tpMult else position.avgEntryPrice - atr * tpMult,
                liqDistPct,
                "Manteniendo ${position.side} (${position.activeStrategyId}): %.2f ATR".format(moveAtr)
            )
        }

        // 3. FLAT: Score enabled strategies using Bayesian weights + live vector
        val enabledSpecs = strategies.filter { it.id in directive.enabledStrategyIds }
        if (enabledSpecs.isEmpty() || vector.regime == MultiTimeframeRegime.WARMUP) {
            return decisionOf(
                vector, BrainDecisionAction.HOLD, "WARMUP",
                0.30, 0.0, mid, mid, mid, 100.0,
                "Esperando más ticks reales para estabilizar régimen (${vector.regime.label})"
            )
        }

        var bestScore = 0.0
        var bestSpec: StrategySpec? = null
        var bestSide: BrainDecisionAction = BrainDecisionAction.HOLD
        var bestReason = ""

        for (spec in enabledSpecs) {
            val weight = weights.find {
                it.strategyId == spec.id && it.regime == vector.regime.name
            }?.calibratedWeight ?: spec.priorWeight

            val (action, rawEdge, reason) = scoreStrategy(spec, vector, directive)
            val totalScore = rawEdge * weight
            if (action != BrainDecisionAction.HOLD && totalScore > bestScore) {
                bestScore = totalScore
                bestSpec = spec
                bestSide = action
                bestReason = reason
            }
        }

        if (bestSpec == null || bestScore < 0.42) {
            return decisionOf(
                vector, BrainDecisionAction.HOLD, enabledSpecs.first().id,
                bestScore.coerceIn(0.0, 0.99), 0.0, mid, mid, mid, 100.0,
                "Sin ventaja suficiente (score=%.2f < 0.42) en ${vector.regime.label}".format(bestScore)
            )
        }

        val sizeFrac = (bestSpec.baseRiskFraction * directive.riskMultiplier).coerceIn(0.03, 0.16)
        val stopPx = if (bestSide == BrainDecisionAction.OPEN_LONG) {
            mid - atr * bestSpec.stopAtrMult
        } else {
            mid + atr * bestSpec.stopAtrMult
        }
        val tpPx = if (bestSide == BrainDecisionAction.OPEN_LONG) {
            mid + atr * bestSpec.takeProfitAtrMult
        } else {
            mid - atr * bestSpec.takeProfitAtrMult
        }

        return decisionOf(
            vector, bestSide, bestSpec.id,
            (bestScore * 0.85).coerceIn(0.45, 0.95),
            sizeFrac, mid, stopPx, tpPx, 100.0,
            "$bestReason · weightScore=%.2f".format(bestScore)
        )
    }

    private fun scoreStrategy(
        spec: StrategySpec,
        v: MarketStateVector,
        d: ContextualDirective
    ): Triple<BrainDecisionAction, Double, String> {
        return when (spec.id) {
            "ADAPTIVE_GRID" -> when {
                v.rsi14 <= 44.0 && v.l2Imbalance >= -0.20 ->
                    Triple(BrainDecisionAction.OPEN_LONG, 0.56 + (44.0 - v.rsi14) / 80.0, "Grilla compra zona baja RSI %.1f".format(v.rsi14))
                v.rsi14 >= 56.0 && v.l2Imbalance <= 0.20 ->
                    Triple(BrainDecisionAction.OPEN_SHORT, 0.56 + (v.rsi14 - 56.0) / 80.0, "Grilla vende zona alta RSI %.1f".format(v.rsi14))
                else -> Triple(BrainDecisionAction.HOLD, 0.18, "Grilla en zona neutra")
            }

            "LIQUIDITY_SWEEP" -> when {
                v.rsi14 < 30.0 && v.l2Imbalance > 0.15 ->
                    Triple(BrainDecisionAction.OPEN_LONG, 0.68 + v.l2Imbalance * 0.25, "Barrida bajista absorbida L2 %+.2f".format(v.l2Imbalance))
                v.rsi14 > 70.0 && v.l2Imbalance < -0.15 ->
                    Triple(BrainDecisionAction.OPEN_SHORT, 0.68 + abs(v.l2Imbalance) * 0.25, "Barrida alcista rechazada L2 %+.2f".format(v.l2Imbalance))
                else -> Triple(BrainDecisionAction.HOLD, 0.2, "Sin barrida extrema")
            }

            "OI_BREAKOUT" -> when {
                v.directionalStrength > 0.42 && v.l2Imbalance > 0.16 && d.directionalBias > 0.1 ->
                    Triple(BrainDecisionAction.OPEN_LONG, 0.64 + v.directionalStrength * 0.28, "Ruptura alcista OI/CVD dir=%+.2f".format(v.directionalStrength))
                v.directionalStrength < -0.42 && v.l2Imbalance < -0.16 && d.directionalBias < -0.1 ->
                    Triple(BrainDecisionAction.OPEN_SHORT, 0.64 + abs(v.directionalStrength) * 0.28, "Ruptura bajista OI/CVD dir=%+.2f".format(v.directionalStrength))
                else -> Triple(BrainDecisionAction.HOLD, 0.15, "Sin ruptura con OI")
            }

            "MEAN_REVERSION" -> when {
                v.rsi14 < 35.0 ->
                    Triple(BrainDecisionAction.OPEN_LONG, 0.58 + (35.0 - v.rsi14) / 60.0, "Reversión sobreventa RSI %.1f".format(v.rsi14))
                v.rsi14 > 65.0 ->
                    Triple(BrainDecisionAction.OPEN_SHORT, 0.58 + (v.rsi14 - 65.0) / 60.0, "Reversión sobrecompra RSI %.1f".format(v.rsi14))
                else -> Triple(BrainDecisionAction.HOLD, 0.12, "RSI en rango medio")
            }

            "TREND_PULLBACK" -> when {
                v.regime == MultiTimeframeRegime.TREND_UP && v.rsi14 in 36.0..58.0 && v.l2Imbalance > -0.05 ->
                    Triple(BrainDecisionAction.OPEN_LONG, 0.65 + d.directionalBias.coerceAtLeast(0.0) * 0.2, "Pullback alcista RSI %.1f".format(v.rsi14))
                v.regime == MultiTimeframeRegime.TREND_DOWN && v.rsi14 in 42.0..64.0 && v.l2Imbalance < 0.05 ->
                    Triple(BrainDecisionAction.OPEN_SHORT, 0.65 + abs(d.directionalBias.coerceAtMost(0.0)) * 0.2, "Pullback bajista RSI %.1f".format(v.rsi14))
                else -> Triple(BrainDecisionAction.HOLD, 0.2, "Esperando retroceso")
            }

            "FUNDING_EXTREME" -> when {
                v.fundingRate > 0.00035 && v.rsi14 > 58.0 ->
                    Triple(BrainDecisionAction.OPEN_SHORT, 0.62 + (v.fundingRate * 500.0).coerceAtMost(0.25), "Fade funding positivo %.5f".format(v.fundingRate))
                v.fundingRate < -0.00035 && v.rsi14 < 42.0 ->
                    Triple(BrainDecisionAction.OPEN_LONG, 0.62 + (abs(v.fundingRate) * 500.0).coerceAtMost(0.25), "Fade funding negativo %.5f".format(v.fundingRate))
                else -> Triple(BrainDecisionAction.HOLD, 0.1, "Funding normal")
            }

            "L2_IMBALANCE_SCALP" -> when {
                v.l2Imbalance >= 0.34 && v.spreadBps <= 6.5 ->
                    Triple(BrainDecisionAction.OPEN_LONG, 0.60 + v.l2Imbalance * 0.32, "Scalp L2 compra %+.2f".format(v.l2Imbalance))
                v.l2Imbalance <= -0.34 && v.spreadBps <= 6.5 ->
                    Triple(BrainDecisionAction.OPEN_SHORT, 0.60 + abs(v.l2Imbalance) * 0.32, "Scalp L2 venta %+.2f".format(v.l2Imbalance))
                else -> Triple(BrainDecisionAction.HOLD, 0.1, "L2 sin asimetría")
            }

            else -> Triple(BrainDecisionAction.HOLD, 0.0, "Motor desconocido")
        }
    }

    private fun decisionOf(
        v: MarketStateVector,
        action: BrainDecisionAction,
        strategyId: String,
        confidence: Double,
        targetSizeFraction: Double,
        px: Double,
        stop: Double,
        tp: Double,
        liqDistPct: Double,
        reasoning: String
    ) = BrainDecision(
        timestamp = v.timestamp,
        coin = v.coin,
        action = action,
        strategyId = strategyId,
        confidence = confidence.coerceIn(0.0, 1.0),
        targetSizeFraction = targetSizeFraction,
        suggestedPrice = px,
        suggestedStopPrice = stop,
        suggestedTakeProfit = tp,
        liquidationDistancePct = liqDistPct,
        regime = v.regime,
        reasoning = reasoning
    )
}
