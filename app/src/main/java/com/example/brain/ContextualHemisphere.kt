package com.example.brain

import com.example.core.ContextualDirective
import com.example.core.MarketStateVector
import com.example.core.MultiTimeframeRegime
import com.example.core.NewsImpactEvent
import com.example.core.StrategySpec
import com.example.core.TradingCorpusEntry
import kotlin.math.abs

/**
 * Contextual Hemisphere: Evaluates news impact events, pure trading corpus rules,
 * funding/OI positioning, and market regime to enable/disable catalog strategies,
 * adjust riskMultiplier, and output directionalBias.
 */
class ContextualHemisphere {

    fun evaluate(
        vector: MarketStateVector,
        strategies: List<StrategySpec>,
        newsEvents: List<NewsImpactEvent>,
        corpus: List<TradingCorpusEntry>,
        atrChaosPercentile: Double
    ): ContextualDirective {
        val enabled = mutableListOf<String>()
        val disabled = mutableListOf<String>()
        val matchedRules = mutableListOf<String>()

        val coinNews = newsEvents.filter { it.coin == vector.coin && it.measured }
        val highShockNews = coinNews.maxByOrNull { it.volatilitySpikeRatio }
        val chaosAlert = vector.regime == MultiTimeframeRegime.LIQUIDITY_CHAOS ||
            vector.spreadBps > 15.0 ||
            atrChaosPercentile > 0.88 ||
            (highShockNews?.volatilitySpikeRatio ?: 0.0) > 3.2

        var riskMult = 1.0
        var bias = 0.0

        // Regime baseline risk scaling
        when (vector.regime) {
            MultiTimeframeRegime.LIQUIDITY_CHAOS -> {
                riskMult = 0.35
                matchedRules.add("corpus_chaos_01")
            }
            MultiTimeframeRegime.VOLATILE_EXPANSION -> {
                riskMult = 0.72
                bias += vector.directionalStrength * 0.45
                matchedRules.add("corpus_oi_01")
            }
            MultiTimeframeRegime.TREND_UP -> {
                riskMult = 0.95
                bias += 0.40 + vector.directionalStrength * 0.25
            }
            MultiTimeframeRegime.TREND_DOWN -> {
                riskMult = 0.95
                bias -= 0.40 + abs(vector.directionalStrength) * 0.25
            }
            MultiTimeframeRegime.RANGE_WIDE -> {
                riskMult = 0.85
                matchedRules.add("corpus_grid_01")
            }
            MultiTimeframeRegime.RANGE_CALM -> {
                riskMult = 1.0
                matchedRules.add("corpus_l2_01")
            }
            MultiTimeframeRegime.WARMUP -> {
                riskMult = 0.40
            }
        }

        // Funding extreme contrarian bias
        if (vector.fundingRate > 0.00035) {
            bias -= 0.28
            riskMult *= 0.85
            matchedRules.add("corpus_funding_01")
        } else if (vector.fundingRate < -0.00035) {
            bias += 0.28
            riskMult *= 0.85
            matchedRules.add("corpus_funding_01")
        }

        // Microstructure alignment
        bias += vector.l2Imbalance * 0.32
        if (abs(vector.l2Imbalance) >= 0.30) {
            matchedRules.add("corpus_l2_01")
        }

        // News shock tilt
        if (highShockNews != null) {
            val tilt = (highShockNews.impact1hPct / 8.0).coerceIn(-0.3, 0.3)
            bias += tilt
            if (highShockNews.volatilitySpikeRatio >= 2.2) {
                riskMult *= 0.78
                matchedRules.add("corpus_sweep_01")
            }
        }

        // Always keep liquidation guard active
        if (corpus.any { it.id == "corpus_risk_01" }) {
            matchedRules.add("corpus_risk_01")
        }

        for (spec in strategies) {
            val regimeOk = spec.idealRegimes.contains(vector.regime.name)
            val spreadOk = vector.spreadBps <= spec.maxSpreadBps || vector.spreadBps <= 0.0
            val allow = when {
                chaosAlert && spec.id in listOf("MEAN_REVERSION", "L2_IMBALANCE_SCALP", "ADAPTIVE_GRID") -> false
                chaosAlert && spec.id == "LIQUIDITY_SWEEP" -> true
                !spreadOk -> false
                vector.regime == MultiTimeframeRegime.WARMUP -> spec.id == "ADAPTIVE_GRID"
                else -> regimeOk
            }
            if (allow) enabled.add(spec.id) else disabled.add(spec.id)
        }

        // Guarantee at least one defensive engine if non-chaos
        if (enabled.isEmpty() && strategies.isNotEmpty()) {
            val fallback = if (chaosAlert) "LIQUIDITY_SWEEP" else "ADAPTIVE_GRID"
            enabled.add(fallback)
            disabled.remove(fallback)
        }

        val newsNote = if (highShockNews != null) {
            "${highShockNews.title} (spike %.2fx, 1h %+.2f%%)".format(
                highShockNews.volatilitySpikeRatio,
                highShockNews.impact1hPct
            )
        } else {
            "Sin choque macro reciente medido en velas"
        }

        val rationale = buildString {
            append("Régimen ").append(vector.regime.label)
            if (chaosAlert) append(" · ALERTA CAOS")
            append(" · riskMult=").append("%.2f".format(riskMult.coerceIn(0.25, 1.25)))
            append(" · bias=").append("%+.2f".format(bias.coerceIn(-1.0, 1.0)))
            append(" · ").append(enabled.size).append(" motores activos")
        }

        return ContextualDirective(
            timestamp = vector.timestamp,
            regime = vector.regime,
            enabledStrategyIds = enabled,
            disabledStrategyIds = disabled,
            riskMultiplier = riskMult.coerceIn(0.25, 1.25),
            directionalBias = bias.coerceIn(-1.0, 1.0),
            chaosAlert = chaosAlert,
            activeNewsNote = newsNote,
            matchedRules = matchedRules.distinct(),
            rationale = rationale
        )
    }
}
