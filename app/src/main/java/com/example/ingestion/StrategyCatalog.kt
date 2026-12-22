package com.example.ingestion

import com.example.core.MultiTimeframeRegime
import com.example.core.StrategySpec

/**
 * Layer 4 (04-strategies): FULL_STRATEGY_CATALOG defining every base trading engine
 * evaluated by the double-hemisphere brain and calibrated by Bayesian smoothing.
 */
object StrategyCatalog {
    val FULL_STRATEGY_CATALOG: List<StrategySpec> = listOf(
        StrategySpec(
            id = "ADAPTIVE_GRID",
            name = "Grilla Adaptativa Rangos Ampliados",
            category = "RANGO / ACUMULACIÓN",
            description = "Escalonamiento simétrico en rangos amplios con separación dinámica proporcional a ATR y freno duro de liquidación.",
            idealRegimes = listOf(MultiTimeframeRegime.RANGE_CALM.name, MultiTimeframeRegime.RANGE_WIDE.name),
            minRsi = 22.0,
            maxRsi = 78.0,
            minImbalance = -0.35,
            maxSpreadBps = 10.0,
            baseRiskFraction = 0.08,
            maxScaleIns = 3,
            gridRangeAtrMult = 2.6,
            stopAtrMult = 4.2,
            takeProfitAtrMult = 1.9,
            priorWeight = 1.15,
            rulesText = "Acumular en bandas ampliadas de 2.6x ATR con máximo 3 scale-ins; abortar si la distancia a liquidación cae bajo 18%."
        ),
        StrategySpec(
            id = "LIQUIDITY_SWEEP",
            name = "Barrida de Liquidez (Sweep)",
            category = "REVERSIÓN ESTRUCTURAL",
            description = "Detecta barridas violentas de stops con recuperación rápida de libro L2 y divergencia CVD.",
            idealRegimes = listOf(MultiTimeframeRegime.RANGE_WIDE.name, MultiTimeframeRegime.LIQUIDITY_CHAOS.name),
            minRsi = 10.0,
            maxRsi = 90.0,
            minImbalance = 0.18,
            maxSpreadBps = 16.0,
            baseRiskFraction = 0.07,
            maxScaleIns = 1,
            gridRangeAtrMult = 1.8,
            stopAtrMult = 2.0,
            takeProfitAtrMult = 2.8,
            priorWeight = 1.05,
            rulesText = "Entrar contra la mecha extrema cuando RSI excede 74/26 y el desbalance L2 revierte a favor."
        ),
        StrategySpec(
            id = "OI_BREAKOUT",
            name = "Ruptura con Open Interest",
            category = "MOMENTUM",
            description = "Captura expansiones direccionales respaldadas por incremento simultáneo de interés abierto y flujo CVD.",
            idealRegimes = listOf(
                MultiTimeframeRegime.VOLATILE_EXPANSION.name,
                MultiTimeframeRegime.TREND_UP.name,
                MultiTimeframeRegime.TREND_DOWN.name
            ),
            minRsi = 45.0,
            maxRsi = 82.0,
            minImbalance = 0.20,
            maxSpreadBps = 12.0,
            baseRiskFraction = 0.09,
            maxScaleIns = 2,
            gridRangeAtrMult = 1.4,
            stopAtrMult = 1.8,
            takeProfitAtrMult = 3.2,
            priorWeight = 1.10,
            rulesText = "Exigir fuerza direccional > 0.42 y libro alineado; escalar solo en confirmación positiva."
        ),
        StrategySpec(
            id = "MEAN_REVERSION",
            name = "Reversión a la Media",
            category = "ESTADÍSTICA",
            description = "Opera retornos hacia equilibrio cuando el precio se sobreextiende en regímenes calmos o laterales.",
            idealRegimes = listOf(MultiTimeframeRegime.RANGE_CALM.name, MultiTimeframeRegime.RANGE_WIDE.name),
            minRsi = 0.0,
            maxRsi = 100.0,
            minImbalance = 0.05,
            maxSpreadBps = 8.0,
            baseRiskFraction = 0.07,
            maxScaleIns = 2,
            gridRangeAtrMult = 2.0,
            stopAtrMult = 2.5,
            takeProfitAtrMult = 1.7,
            priorWeight = 1.00,
            rulesText = "Comprar sobreventa RSI < 32 o vender sobrecompra RSI > 68 con spread controlado (< 8 bps)."
        ),
        StrategySpec(
            id = "TREND_PULLBACK",
            name = "Pullback de Tendencia",
            category = "SEGUIMIENTO",
            description = "Incorporación táctica en retrocesos ordenados dentro de tendencia confirmada sin perseguir velas.",
            idealRegimes = listOf(MultiTimeframeRegime.TREND_UP.name, MultiTimeframeRegime.TREND_DOWN.name),
            minRsi = 35.0,
            maxRsi = 68.0,
            minImbalance = 0.10,
            maxSpreadBps = 10.0,
            baseRiskFraction = 0.09,
            maxScaleIns = 2,
            gridRangeAtrMult = 1.5,
            stopAtrMult = 2.1,
            takeProfitAtrMult = 3.0,
            priorWeight = 1.20,
            rulesText = "Esperar respiro de RSI hacia zona neutra alineado con fuerza direccional del régimen."
        ),
        StrategySpec(
            id = "FUNDING_EXTREME",
            name = "Fade de Funding Extremo",
            category = "CARRY / CONTRARIAN",
            description = "Aprovecha posicionamiento apalancado excesivo cuando la tasa de funding se dispara contra la liquidez.",
            idealRegimes = listOf(
                MultiTimeframeRegime.RANGE_WIDE.name,
                MultiTimeframeRegime.VOLATILE_EXPANSION.name,
                MultiTimeframeRegime.TREND_UP.name,
                MultiTimeframeRegime.TREND_DOWN.name
            ),
            minRsi = 20.0,
            maxRsi = 85.0,
            minImbalance = -0.25,
            maxSpreadBps = 12.0,
            baseRiskFraction = 0.06,
            maxScaleIns = 1,
            gridRangeAtrMult = 2.2,
            stopAtrMult = 2.8,
            takeProfitAtrMult = 2.4,
            priorWeight = 0.95,
            rulesText = "Favorecer cortos con funding > +0.0004 y largos con funding < -0.0004 cuando el libro pierde inercia."
        ),
        StrategySpec(
            id = "L2_IMBALANCE_SCALP",
            name = "Scalp de Desbalance L2",
            category = "MICROESTRUCTURA",
            description = "Micro-impulsos de alta selectividad cuando las 10 primeras capas del libro muestran asimetría extrema.",
            idealRegimes = listOf(
                MultiTimeframeRegime.RANGE_CALM.name,
                MultiTimeframeRegime.TREND_UP.name,
                MultiTimeframeRegime.TREND_DOWN.name,
                MultiTimeframeRegime.VOLATILE_EXPANSION.name
            ),
            minRsi = 25.0,
            maxRsi = 75.0,
            minImbalance = 0.34,
            maxSpreadBps = 6.0,
            baseRiskFraction = 0.05,
            maxScaleIns = 0,
            gridRangeAtrMult = 1.0,
            stopAtrMult = 1.2,
            takeProfitAtrMult = 1.6,
            priorWeight = 1.00,
            rulesText = "Exigir |L2 imbalance| >= 0.34 y spread <= 6 bps; cerrar rápido si desaparece la presión del libro."
        )
    )
}
