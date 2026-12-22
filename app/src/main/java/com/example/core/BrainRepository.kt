package com.example.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class BrainRepository(private val db: BrainDatabase) {

    val counts: Flow<BrainMemoryCounts> = combine(
        db.historyDao().observeCount(),
        db.fundingDao().observeCount(),
        db.liveVectorDao().observeCount(),
        db.realTradeDao().observeCount(),
        combine(
            db.strategyDao().observeCount(),
            db.newsImpactDao().observeCount(),
            db.tradingCorpusDao().observeCount(),
            db.brainArtifactDao().observeCount()
        ) { s, n, c, a -> listOf(s, n, c, a) }
    ) { h, f, lv, rt, rest ->
        BrainMemoryCounts(
            historyBars = h,
            fundingBars = f,
            liveVectors = lv,
            realTrades = rt,
            strategies = rest[0],
            newsImpact = rest[1],
            tradingCorpus = rest[2],
            brainArtifacts = rest[3]
        )
    }

    val recentBars: Flow<List<HistoricalBar>> = db.historyDao().observeRecent(160).map { list ->
        list.map {
            HistoricalBar(
                coin = it.coin,
                interval = it.interval,
                timestamp = it.timestamp,
                open = it.open,
                high = it.high,
                low = it.low,
                close = it.close,
                volume = it.volume,
                trades = it.trades
            )
        }
    }

    val recentFunding: Flow<List<FundingBar>> = db.fundingDao().observeRecent(80).map { list ->
        list.map { FundingBar(it.coin, it.timestamp, it.fundingRate, it.premium) }
    }

    val strategies: Flow<List<StrategySpec>> = db.strategyDao().observeAll().map { list ->
        list.map { it.toSpec() }
    }

    val newsImpact: Flow<List<NewsImpactEvent>> = db.newsImpactDao().observeAll().map { list ->
        list.map {
            NewsImpactEvent(
                id = it.id,
                title = it.title,
                category = it.category,
                coin = it.coin,
                timestamp = it.timestamp,
                summary = it.summary,
                measured = it.measured,
                basePrice = it.basePrice,
                impact5mPct = it.impact5mPct,
                impact1hPct = it.impact1hPct,
                impact24hPct = it.impact24hPct,
                volatilitySpikeRatio = it.volatilitySpikeRatio
            )
        }
    }

    val corpus: Flow<List<TradingCorpusEntry>> = db.tradingCorpusDao().observeAll().map { list ->
        list.map {
            TradingCorpusEntry(
                id = it.id,
                domain = it.domain,
                title = it.title,
                content = it.content,
                polarity = it.polarity,
                createdAt = it.createdAt,
                source = it.source
            )
        }
    }

    val realTrades: Flow<List<RealTradeRecord>> = db.realTradeDao().observeAll().map { list ->
        list.map {
            RealTradeRecord(
                id = it.id,
                coin = it.coin,
                side = it.side,
                price = it.price,
                size = it.size,
                closedPnl = it.closedPnl,
                fee = it.fee,
                timestamp = it.timestamp,
                source = it.source,
                strategyId = it.strategyId,
                matchedRegime = it.matchedRegime,
                matchedSpreadBps = it.matchedSpreadBps,
                matchedRsi = it.matchedRsi,
                matchedL2Imbalance = it.matchedL2Imbalance
            )
        }
    }

    val artifacts: Flow<List<BrainArtifactEntity>> = db.brainArtifactDao().observeAll()

    suspend fun saveBars(bars: List<HistoricalBar>) {
        if (bars.isEmpty()) return
        db.historyDao().insertAll(
            bars.map {
                HistoricalBarEntity(
                    id = "${it.coin}_${it.interval}_${it.timestamp}",
                    coin = it.coin,
                    interval = it.interval,
                    timestamp = it.timestamp,
                    open = it.open,
                    high = it.high,
                    low = it.low,
                    close = it.close,
                    volume = it.volume,
                    trades = it.trades
                )
            }
        )
    }

    suspend fun saveFunding(bars: List<FundingBar>) {
        if (bars.isEmpty()) return
        db.fundingDao().insertAll(
            bars.map {
                FundingBarEntity(
                    id = "${it.coin}_${it.timestamp}",
                    coin = it.coin,
                    timestamp = it.timestamp,
                    fundingRate = it.fundingRate,
                    premium = it.premium
                )
            }
        )
    }

    suspend fun saveLiveVectorBatch(vectors: List<MarketStateVector>) {
        if (vectors.isEmpty()) return
        db.liveVectorDao().insertBatch(
            vectors.map {
                LiveVectorEntity(
                    coin = it.coin,
                    timestamp = it.timestamp,
                    midPrice = it.midPrice,
                    bestBid = it.bestBid,
                    bestAsk = it.bestAsk,
                    l2Imbalance = it.l2Imbalance,
                    spreadBps = it.spreadBps,
                    atr = it.atr,
                    atrPct = it.atrPct,
                    rsi14 = it.rsi14,
                    directionalStrength = it.directionalStrength,
                    cvd = it.cvd,
                    fundingRate = it.fundingRate,
                    openInterest = it.openInterest,
                    recentVolume = it.recentVolume,
                    regime = it.regime.name
                )
            }
        )
    }

    suspend fun findNearestVector(coin: String, timestamp: Long): LiveVectorEntity? =
        db.liveVectorDao().findNearest(coin, timestamp)

    suspend fun saveRealTrades(trades: List<RealTradeRecord>) {
        if (trades.isEmpty()) return
        db.realTradeDao().insertAll(
            trades.map {
                RealTradeEntity(
                    id = it.id,
                    coin = it.coin,
                    side = it.side,
                    price = it.price,
                    size = it.size,
                    closedPnl = it.closedPnl,
                    fee = it.fee,
                    timestamp = it.timestamp,
                    source = it.source,
                    strategyId = it.strategyId,
                    matchedRegime = it.matchedRegime,
                    matchedSpreadBps = it.matchedSpreadBps,
                    matchedRsi = it.matchedRsi,
                    matchedL2Imbalance = it.matchedL2Imbalance
                )
            }
        )
    }

    suspend fun getAllRealTrades(): List<RealTradeRecord> = db.realTradeDao().getAll().map {
        RealTradeRecord(
            id = it.id,
            coin = it.coin,
            side = it.side,
            price = it.price,
            size = it.size,
            closedPnl = it.closedPnl,
            fee = it.fee,
            timestamp = it.timestamp,
            source = it.source,
            strategyId = it.strategyId,
            matchedRegime = it.matchedRegime,
            matchedSpreadBps = it.matchedSpreadBps,
            matchedRsi = it.matchedRsi,
            matchedL2Imbalance = it.matchedL2Imbalance
        )
    }

    suspend fun saveStrategies(specs: List<StrategySpec>) {
        db.strategyDao().insertAll(
            specs.map {
                StrategyEntity(
                    id = it.id,
                    name = it.name,
                    category = it.category,
                    description = it.description,
                    idealRegimesCsv = it.idealRegimes.joinToString(","),
                    minRsi = it.minRsi,
                    maxRsi = it.maxRsi,
                    minImbalance = it.minImbalance,
                    maxSpreadBps = it.maxSpreadBps,
                    baseRiskFraction = it.baseRiskFraction,
                    maxScaleIns = it.maxScaleIns,
                    gridRangeAtrMult = it.gridRangeAtrMult,
                    stopAtrMult = it.stopAtrMult,
                    takeProfitAtrMult = it.takeProfitAtrMult,
                    priorWeight = it.priorWeight,
                    rulesText = it.rulesText
                )
            }
        )
    }

    suspend fun getAllStrategies(): List<StrategySpec> = db.strategyDao().getAll().map { it.toSpec() }

    suspend fun saveNewsImpact(events: List<NewsImpactEvent>) {
        db.newsImpactDao().insertAll(
            events.map {
                NewsImpactEntity(
                    id = it.id,
                    title = it.title,
                    category = it.category,
                    coin = it.coin,
                    timestamp = it.timestamp,
                    summary = it.summary,
                    measured = it.measured,
                    basePrice = it.basePrice,
                    impact5mPct = it.impact5mPct,
                    impact1hPct = it.impact1hPct,
                    impact24hPct = it.impact24hPct,
                    volatilitySpikeRatio = it.volatilitySpikeRatio
                )
            }
        )
    }

    suspend fun getAllNewsImpact(): List<NewsImpactEvent> = db.newsImpactDao().getAll().map {
        NewsImpactEvent(
            id = it.id,
            title = it.title,
            category = it.category,
            coin = it.coin,
            timestamp = it.timestamp,
            summary = it.summary,
            measured = it.measured,
            basePrice = it.basePrice,
            impact5mPct = it.impact5mPct,
            impact1hPct = it.impact1hPct,
            impact24hPct = it.impact24hPct,
            volatilitySpikeRatio = it.volatilitySpikeRatio
        )
    }

    suspend fun saveCorpus(entries: List<TradingCorpusEntry>) {
        db.tradingCorpusDao().insertAll(
            entries.map {
                TradingCorpusEntity(
                    id = it.id,
                    domain = it.domain,
                    title = it.title,
                    content = it.content,
                    polarity = it.polarity,
                    createdAt = it.createdAt,
                    source = it.source
                )
            }
        )
    }

    suspend fun getAllCorpus(): List<TradingCorpusEntry> = db.tradingCorpusDao().getAll().map {
        TradingCorpusEntry(
            id = it.id,
            domain = it.domain,
            title = it.title,
            content = it.content,
            polarity = it.polarity,
            createdAt = it.createdAt,
            source = it.source
        )
    }

    suspend fun getBarsForCoin(coin: String): List<HistoricalBar> =
        db.historyDao().getBarsForCoin(coin).map {
            HistoricalBar(
                coin = it.coin,
                interval = it.interval,
                timestamp = it.timestamp,
                open = it.open,
                high = it.high,
                low = it.low,
                close = it.close,
                volume = it.volume,
                trades = it.trades
            )
        }

    suspend fun getAllBars(): List<HistoricalBar> = db.historyDao().getAllBars().map {
        HistoricalBar(
            coin = it.coin,
            interval = it.interval,
            timestamp = it.timestamp,
            open = it.open,
            high = it.high,
            low = it.low,
            close = it.close,
            volume = it.volume,
            trades = it.trades
        )
    }

    suspend fun saveArtifact(artifact: BrainArtifact) {
        val m = artifact.auditMetrics
        db.brainArtifactDao().insert(
            BrainArtifactEntity(
                version = artifact.version,
                watermark = artifact.watermark,
                createdAt = artifact.createdAt,
                atrChaosPercentile = artifact.atrChaosPercentile,
                realTradesUsed = artifact.realTradesUsed,
                calibratedFromEmpiricalFills = artifact.calibratedFromEmpiricalFills,
                auditPassed = m?.passed ?: false,
                profitFactor = m?.profitFactor ?: 0.0,
                maxDrawdownPct = m?.maxDrawdownPct ?: 0.0,
                winRate = m?.winRate ?: 0.0,
                jsonPayload = artifact.toJson().toString(2)
            )
        )
    }

    private fun StrategyEntity.toSpec(): StrategySpec = StrategySpec(
        id = id,
        name = name,
        category = category,
        description = description,
        idealRegimes = idealRegimesCsv.split(",").filter { it.isNotBlank() },
        minRsi = minRsi,
        maxRsi = maxRsi,
        minImbalance = minImbalance,
        maxSpreadBps = maxSpreadBps,
        baseRiskFraction = baseRiskFraction,
        maxScaleIns = maxScaleIns,
        gridRangeAtrMult = gridRangeAtrMult,
        stopAtrMult = stopAtrMult,
        takeProfitAtrMult = takeProfitAtrMult,
        priorWeight = priorWeight,
        rulesText = rulesText
    )
}
