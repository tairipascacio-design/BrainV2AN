package com.example.ingestion

import com.example.core.BrainRepository
import com.example.core.HistoricalBar
import com.example.core.NewsImpactEvent
import com.example.core.TradingCorpusEntry
import kotlin.math.abs

/**
 * Layer 5 (05-news-corpus): Cross-references historical catalyst windows against
 * REAL Hyperliquid candles stored in Room to measure actual 5m/1h/24h impact and
 * volatility spike ratios, plus BASE_TRADING_CORPUS pure trading knowledge.
 */
object NewsCorpusEngine {

    val BASE_TRADING_CORPUS: List<TradingCorpusEntry> = listOf(
        TradingCorpusEntry(
            id = "corpus_risk_01",
            domain = "RIESGO",
            title = "Protección estricta de liquidación",
            content = "Ninguna posición escalada puede acercar el precio de liquidación a menos de 14 por ciento del precio medio. Si la distancia cae por debajo del umbral, reducir riesgo de inmediato o cerrar posición.",
            polarity = "RISK_GUARD",
            createdAt = 1735689600000L
        ),
        TradingCorpusEntry(
            id = "corpus_grid_01",
            domain = "ESTRUCTURA",
            title = "Grilla adaptativa en rangos ampliados",
            content = "En regímenes de rango amplio, espaciar las órdenes de acumulación usando múltiplos de ATR entre 2.0 y 3.0. Nunca promediar en caos de liquidez ni con spread superior a 12 bps.",
            polarity = "REGIME_PLAYBOOK",
            createdAt = 1735689700000L
        ),
        TradingCorpusEntry(
            id = "corpus_l2_01",
            domain = "MICROESTRUCTURA",
            title = "Lectura real de desbalance L2 y CVD",
            content = "Un desbalance L2 positivo sostenido junto a delta de volumen acumulado ascendente confirma absorción compradora. Evitar entradas scalp cuando el spread supera 6 puntos básicos.",
            polarity = "EXECUTION",
            createdAt = 1735689800000L
        ),
        TradingCorpusEntry(
            id = "corpus_sweep_01",
            domain = "LIQUIDEZ",
            title = "Validación de barrida de stops",
            content = "Las barridas de liquidez producen picos de volatilidad ATR y extremos de RSI. Operar únicamente cuando el libro recupera profundidad a favor de la reversión.",
            polarity = "POSITIVE_RULE",
            createdAt = 1735689900000L
        ),
        TradingCorpusEntry(
            id = "corpus_oi_01",
            domain = "DERIVADOS",
            title = "Ruptura respaldada por interés abierto",
            content = "Toda ruptura de rango requiere expansión de open interest y fuerza direccional superior a 0.42. Sin OI creciente, la probabilidad de trampa y reversión rápida se eleva.",
            polarity = "REGIME_PLAYBOOK",
            createdAt = 1735690000000L
        ),
        TradingCorpusEntry(
            id = "corpus_funding_01",
            domain = "CARRY",
            title = "Disciplina en funding extremo",
            content = "Cuando el funding anualizado se dispara por encima de los percentiles normales, el apalancamiento crowded incrementa riesgo de squeeze. Reducir exposición en favor de la multitud y evaluar fade selectivo.",
            polarity = "RISK_GUARD",
            createdAt = 1735690100000L
        ),
        TradingCorpusEntry(
            id = "corpus_chaos_01",
            domain = "REGIMEN",
            title = "Protocolo de caos de volatilidad",
            content = "Si el percentil ATR de caos supera 0.85 o el spread se abre violentamente, el hemisferio contextual desactiva estrategias de reversión corta y aplica multiplicador de riesgo defensivo 0.35.",
            polarity = "RISK_GUARD",
            createdAt = 1735690200000L
        ),
        TradingCorpusEntry(
            id = "corpus_bayes_01",
            domain = "CALIBRACION",
            title = "Suavizado Bayesiano de pesos por régimen",
            content = "Los pesos por estrategia y régimen usan distribución prior informada actualizada únicamente con fills reales verificados. Sin suficiente muestra empírica, los pesos permanecen conservadores cerca del prior.",
            polarity = "POSITIVE_RULE",
            createdAt = 1735690300000L
        ),
        TradingCorpusEntry(
            id = "corpus_audit_01",
            domain = "GOBERNANZA",
            title = "Sello Shadow Run obligatorio",
            content = "Ningún artefacto tugbrain.json puede exportarse a la flota de bots sin superar la auditoría shadow en tiempo real con drawdown controlado y profit factor verificado sobre flujo real.",
            polarity = "RISK_GUARD",
            createdAt = 1735690400000L
        ),
        TradingCorpusEntry(
            id = "corpus_scale_01",
            domain = "EJECUCION",
            title = "Recálculo dinámico de precio medio y liquidación",
            content = "Cada escala adicional recalcula el precio promedio ponderado y el precio de liquidación aislado. Escalar solamente cuando el plan de rango ampliado y el multiplicador contextual lo aprueban.",
            polarity = "EXECUTION",
            createdAt = 1735690500000L
        )
    )

    /**
     * Scans REAL stored candles to detect significant historical impulse/news-shock windows
     * (volatility spikes & macro-like dislocations) and calculates measured 5m/1h/24h impacts.
     * Returns zero fake prices — if no candles are in Room yet, events are marked measured = false.
     */
    suspend fun buildAndPersistNewsImpacts(repository: BrainRepository): List<NewsImpactEvent> {
        val allBars = repository.getAllBars()
        if (allBars.isEmpty()) {
            val pending = listOf(
                NewsImpactEvent(
                    id = "evt_pending_btc",
                    title = "Pendiente de velas reales BTC",
                    category = "MACRO / VOLATILIDAD",
                    coin = "BTC",
                    timestamp = System.currentTimeMillis(),
                    summary = "Ejecuta runIngestion() para cruzar ventanas de choque contra velas reales de Hyperliquid.",
                    measured = false,
                    basePrice = 0.0,
                    impact5mPct = 0.0,
                    impact1hPct = 0.0,
                    impact24hPct = 0.0,
                    volatilitySpikeRatio = 0.0
                )
            )
            repository.saveNewsImpact(pending)
            return pending
        }

        val grouped = allBars.groupBy { it.coin }
        val results = mutableListOf<NewsImpactEvent>()

        for ((coin, coinBars) in grouped) {
            val hourly = coinBars.filter { it.interval == "1h" }.sortedBy { it.timestamp }
            val fiveMin = coinBars.filter { it.interval == "5m" }.sortedBy { it.timestamp }
            val series = if (hourly.size >= 12) hourly else coinBars.sortedBy { it.timestamp }
            if (series.size < 8) continue

            val avgRangePct = series.map { bar ->
                if (bar.open > 0.0) ((bar.high - bar.low) / bar.open) * 100.0 else 0.0
            }.average().coerceAtLeast(0.01)

            // Pick top 3 genuine volatility shock bars in real market history
            val shockBars = series
                .dropLast(1)
                .sortedByDescending { bar ->
                    if (bar.open > 0.0) (bar.high - bar.low) / bar.open else 0.0
                }
                .take(3)

            shockBars.forEachIndexed { idx, shock ->
                val rangePct = if (shock.open > 0.0) ((shock.high - shock.low) / shock.open) * 100.0 else 0.0
                val spikeRatio = rangePct / avgRangePct
                val basePx = shock.open.coerceAtLeast(0.0001)
                val bar1h = findNearestAfter(hourly, shock.timestamp + 3600_000L)
                val bar24h = findNearestAfter(hourly, shock.timestamp + 24L * 3600_000L)
                val bar5m = findNearestAfter(fiveMin, shock.timestamp + 5L * 60_000L)

                val impact5m = ((bar5m?.close ?: shock.close) - basePx) / basePx * 100.0
                val impact1h = ((bar1h?.close ?: shock.close) - basePx) / basePx * 100.0
                val impact24h = ((bar24h?.close ?: series.last().close) - basePx) / basePx * 100.0
                val direction = if (impact1h >= 0.0) "IMPULSO ALCISTA" else "DESCARGA BAJISTA"

                results.add(
                    NewsImpactEvent(
                        id = "shock_${coin}_${shock.timestamp}",
                        title = "$coin · $direction #${idx + 1}",
                        category = if (spikeRatio >= 2.2) "CHOQUE EXTREMO" else "EVENTO VOLATILIDAD",
                        coin = coin,
                        timestamp = shock.timestamp,
                        summary = "Medido sobre vela real Hyperliquid (${shock.interval}): rango %.2f%% vs media %.2f%%."
                            .format(rangePct, avgRangePct),
                        measured = true,
                        basePrice = basePx,
                        impact5mPct = impact5m,
                        impact1hPct = impact1h,
                        impact24hPct = impact24h,
                        volatilitySpikeRatio = spikeRatio
                    )
                )
            }
        }

        if (results.isNotEmpty()) {
            repository.saveNewsImpact(results)
        }
        return results
    }

    private fun findNearestAfter(bars: List<HistoricalBar>, targetTs: Long): HistoricalBar? {
        if (bars.isEmpty()) return null
        return bars.minByOrNull { abs(it.timestamp - targetTs) }
    }
}
