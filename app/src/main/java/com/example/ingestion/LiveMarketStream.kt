package com.example.ingestion

import com.example.core.BrainRepository
import com.example.core.MarketStateVector
import com.example.core.MultiTimeframeRegime
import com.example.core.StreamStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Layer 2 (02-live-stream): Real-time WebSocket stream connected to wss://api.hyperliquid.xyz/ws.
 * Subscribes to l2Book, trades, and activeAssetCtx and computes MarketStateVector in real time.
 * Batch-flushes vectors to Room every 5 seconds.
 */
class LiveMarketStream(
    private val repository: BrainRepository,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
) {
    companion object {
        const val HYPERLIQUID_WS_URL = "wss://api.hyperliquid.xyz/ws"
        private const val FLUSH_INTERVAL_MS = 5000L
        private const val MAX_PRICE_WINDOW = 90
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var webSocket: WebSocket? = null
    private var flushJob: Job? = null
    private var reconnectJob: Job? = null
    private var desiredConnected = false

    private val _activeCoin = MutableStateFlow("BTC")
    val activeCoin: StateFlow<String> = _activeCoin.asStateFlow()

    private val _status = MutableStateFlow(StreamStatus.OFFLINE)
    val status: StateFlow<StreamStatus> = _status.asStateFlow()

    private val _statusMessage = MutableStateFlow("Listo para conectar a Hyperliquid WS")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _latestVector = MutableStateFlow<MarketStateVector?>(null)
    val latestVector: StateFlow<MarketStateVector?> = _latestVector.asStateFlow()

    private val _recentPrices = MutableStateFlow<List<Double>>(emptyList())
    val recentPrices: StateFlow<List<Double>> = _recentPrices.asStateFlow()

    private val _tickCount = MutableStateFlow(0L)
    val tickCount: StateFlow<Long> = _tickCount.asStateFlow()

    private val _flushedCount = MutableStateFlow(0L)
    val flushedCount: StateFlow<Long> = _flushedCount.asStateFlow()

    private val pendingBatch = ConcurrentLinkedQueue<MarketStateVector>()

    // Mutable rolling book/trade metrics guarded by stateLock
    private val stateLock = Any()
    private var bestBid = 0.0
    private var bestAsk = 0.0
    private var l2Imbalance = 0.0
    private var spreadBps = 0.0
    private var fundingRate = 0.0
    private var openInterest = 0.0
    private var cvd = 0.0
    private var recentVolume = 0.0
    private var markPrice = 0.0
    private val priceWindow = ArrayDeque<Double>(MAX_PRICE_WINDOW)
    private val trWindow = ArrayDeque<Double>(MAX_PRICE_WINDOW)
    private var lastSampledPrice = 0.0
    private var lastFlushSampleTime = 0L

    fun connect(coin: String = _activeCoin.value) {
        desiredConnected = true
        val changed = _activeCoin.value != coin
        _activeCoin.value = coin
        if (changed) {
            resetRollingState()
        }
        startFlushLoop()
        openSocket(coin)
    }

    fun switchCoin(coin: String) {
        if (_activeCoin.value == coin && _status.value == StreamStatus.LIVE) return
        _activeCoin.value = coin
        resetRollingState()
        if (desiredConnected) {
            closeSocketOnly()
            openSocket(coin)
        }
    }

    fun disconnect() {
        desiredConnected = false
        reconnectJob?.cancel()
        reconnectJob = null
        closeSocketOnly()
        flushJob?.cancel()
        flushJob = null
        _status.value = StreamStatus.OFFLINE
        _statusMessage.value = "Desconectado"
        scope.launch { flushPendingBatch() }
    }

    private fun resetRollingState() {
        synchronized(stateLock) {
            bestBid = 0.0
            bestAsk = 0.0
            l2Imbalance = 0.0
            spreadBps = 0.0
            fundingRate = 0.0
            openInterest = 0.0
            cvd = 0.0
            recentVolume = 0.0
            markPrice = 0.0
            priceWindow.clear()
            trWindow.clear()
            lastSampledPrice = 0.0
        }
        _recentPrices.value = emptyList()
        _latestVector.value = null
    }

    private fun closeSocketOnly() {
        try {
            webSocket?.close(1000, "switch")
        } catch (_: Exception) {
        }
        webSocket = null
    }

    private fun openSocket(coin: String) {
        closeSocketOnly()
        _status.value = StreamStatus.CONNECTING
        _statusMessage.value = "Conectando WS público $coin..."

        val req = Request.Builder().url(HYPERLIQUID_WS_URL).build()
        webSocket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!desiredConnected) {
                    webSocket.close(1000, "cancelled")
                    return
                }
                _status.value = StreamStatus.LIVE
                _statusMessage.value = "WS LIVE · $coin (l2Book / trades / ctx)"
                subscribeChannel(webSocket, JSONObject().put("type", "l2Book").put("coin", coin))
                subscribeChannel(webSocket, JSONObject().put("type", "trades").put("coin", coin))
                subscribeChannel(webSocket, JSONObject().put("type", "activeAssetCtx").put("coin", coin))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleMessage(text, coin)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!desiredConnected) return
                _status.value = StreamStatus.RECONNECTING
                _statusMessage.value = "WS error: ${t.message ?: "sin conexión"} · reintentando"
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!desiredConnected) return
                _status.value = StreamStatus.RECONNECTING
                _statusMessage.value = "WS cerrado ($code) · reintentando"
                scheduleReconnect()
            }
        })
    }

    private fun subscribeChannel(ws: WebSocket, subscription: JSONObject) {
        val msg = JSONObject()
            .put("method", "subscribe")
            .put("subscription", subscription)
        ws.send(msg.toString())
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(4000L)
            if (desiredConnected && _activeCoin.value.isNotBlank()) {
                openSocket(_activeCoin.value)
            }
        }
    }

    private fun startFlushLoop() {
        if (flushJob?.isActive == true) return
        flushJob = scope.launch {
            while (isActive) {
                delay(FLUSH_INTERVAL_MS)
                flushPendingBatch()
            }
        }
    }

    private suspend fun flushPendingBatch() {
        val batch = mutableListOf<MarketStateVector>()
        while (true) {
            val item = pendingBatch.poll() ?: break
            batch.add(item)
        }
        if (batch.isNotEmpty()) {
            try {
                repository.saveLiveVectorBatch(batch)
                _flushedCount.value += batch.size
            } catch (_: Exception) {
            }
        }
    }

    private fun handleMessage(raw: String, coin: String) {
        try {
            val root = JSONObject(raw)
            val channel = root.optString("channel")
            when (channel) {
                "l2Book" -> {
                    val data = root.optJSONObject("data") ?: return
                    if (data.optString("coin", coin) != _activeCoin.value) return
                    val levels = data.optJSONArray("levels") ?: return
                    if (levels.length() < 2) return
                    val bids = levels.optJSONArray(0) ?: JSONArray()
                    val asks = levels.optJSONArray(1) ?: JSONArray()
                    parseOrderBook(bids, asks)
                    emitVector(_activeCoin.value, System.currentTimeMillis())
                }

                "trades" -> {
                    val trades = root.optJSONArray("data") ?: return
                    parseTrades(trades)
                    emitVector(_activeCoin.value, System.currentTimeMillis())
                }

                "activeAssetCtx" -> {
                    val data = root.optJSONObject("data") ?: return
                    if (data.optString("coin", coin) != _activeCoin.value) return
                    val ctx = data.optJSONObject("ctx") ?: return
                    synchronized(stateLock) {
                        fundingRate = ctx.optString("funding").toDoubleOrNull() ?: fundingRate
                        openInterest = ctx.optString("openInterest").toDoubleOrNull() ?: openInterest
                        markPrice = ctx.optString("markPx").toDoubleOrNull() ?: markPrice
                        recentVolume = ctx.optString("dayNtlVlm").toDoubleOrNull() ?: recentVolume
                    }
                    emitVector(_activeCoin.value, System.currentTimeMillis())
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun parseOrderBook(bids: JSONArray, asks: JSONArray) {
        var bidSum = 0.0
        var askSum = 0.0
        var topBid = 0.0
        var topAsk = 0.0

        val depth = minOf(10, max(bids.length(), asks.length()))
        for (i in 0 until depth) {
            if (i < bids.length()) {
                val lvl = bids.optJSONObject(i)
                val px = lvl?.optString("px")?.toDoubleOrNull() ?: 0.0
                val sz = lvl?.optString("sz")?.toDoubleOrNull() ?: 0.0
                if (i == 0) topBid = px
                bidSum += sz
            }
            if (i < asks.length()) {
                val lvl = asks.optJSONObject(i)
                val px = lvl?.optString("px")?.toDoubleOrNull() ?: 0.0
                val sz = lvl?.optString("sz")?.toDoubleOrNull() ?: 0.0
                if (i == 0) topAsk = px
                askSum += sz
            }
        }

        synchronized(stateLock) {
            if (topBid > 0.0) bestBid = topBid
            if (topAsk > 0.0) bestAsk = topAsk
            val total = bidSum + askSum
            l2Imbalance = if (total > 0.0) (bidSum - askSum) / total else 0.0
            val mid = if (bestBid > 0.0 && bestAsk > 0.0) (bestBid + bestAsk) * 0.5 else markPrice
            spreadBps = if (mid > 0.0 && bestAsk >= bestBid && bestBid > 0.0) {
                ((bestAsk - bestBid) / mid) * 10000.0
            } else {
                0.0
            }
        }
    }

    private fun parseTrades(trades: JSONArray) {
        synchronized(stateLock) {
            for (i in 0 until trades.length()) {
                val t = trades.optJSONObject(i) ?: continue
                if (t.optString("coin") != _activeCoin.value) continue
                val side = t.optString("side")
                val sz = t.optString("sz").toDoubleOrNull() ?: 0.0
                val px = t.optString("px").toDoubleOrNull() ?: 0.0
                cvd += if (side == "B") sz else -sz
                if (px > 0.0) {
                    recordPrice(px)
                }
            }
            // Gently decay CVD so it reflects active flow window
            cvd *= 0.992
        }
    }

    private fun recordPrice(px: Double) {
        if (lastSampledPrice > 0.0) {
            val tr = abs(px - lastSampledPrice)
            if (trWindow.size >= MAX_PRICE_WINDOW) trWindow.removeFirst()
            trWindow.addLast(tr)
        }
        lastSampledPrice = px
        if (priceWindow.size >= MAX_PRICE_WINDOW) priceWindow.removeFirst()
        priceWindow.addLast(px)
    }

    private fun emitVector(coin: String, ts: Long) {
        val vector: MarketStateVector
        val snapshotPrices: List<Double>
        var shouldEnqueue = false

        synchronized(stateLock) {
            val mid = when {
                bestBid > 0.0 && bestAsk > 0.0 -> (bestBid + bestAsk) * 0.5
                markPrice > 0.0 -> markPrice
                else -> return
            }
            if (priceWindow.isEmpty() || abs(mid - priceWindow.last()) / mid > 0.00002) {
                recordPrice(mid)
            }

            val atr = if (trWindow.isNotEmpty()) trWindow.takeLast(14).average() else mid * 0.0005
            val atrPct = if (mid > 0.0) (atr / mid) * 100.0 else 0.0
            val rsi = computeRsi(priceWindow.toList(), 14)
            val dirStrength = computeDirectionalStrength(priceWindow.toList())
            val regime = classifyRegime(atrPct, dirStrength, spreadBps, priceWindow.size)

            vector = MarketStateVector(
                coin = coin,
                timestamp = ts,
                midPrice = mid,
                bestBid = if (bestBid > 0.0) bestBid else mid,
                bestAsk = if (bestAsk > 0.0) bestAsk else mid,
                l2Imbalance = l2Imbalance.coerceIn(-1.0, 1.0),
                spreadBps = spreadBps.coerceAtLeast(0.0),
                atr = atr,
                atrPct = atrPct,
                rsi14 = rsi,
                directionalStrength = dirStrength,
                cvd = cvd,
                fundingRate = fundingRate,
                openInterest = openInterest,
                recentVolume = recentVolume,
                regime = regime
            )
            snapshotPrices = priceWindow.toList()

            if (ts - lastFlushSampleTime >= 1500L) {
                lastFlushSampleTime = ts
                shouldEnqueue = true
            }
        }

        _latestVector.value = vector
        _recentPrices.value = snapshotPrices
        _tickCount.value += 1
        if (shouldEnqueue) {
            pendingBatch.add(vector)
        }
    }

    private fun computeRsi(prices: List<Double>, period: Int): Double {
        if (prices.size < period + 1) return 50.0
        var gain = 0.0
        var loss = 0.0
        val start = prices.size - period - 1
        for (i in start + 1 until prices.size) {
            val delta = prices[i] - prices[i - 1]
            if (delta >= 0) gain += delta else loss -= delta
        }
        val avgGain = gain / period
        val avgLoss = loss / period
        if (avgLoss <= 1e-12) return if (avgGain <= 1e-12) 50.0 else 95.0
        val rs = avgGain / avgLoss
        return (100.0 - (100.0 / (1.0 + rs))).coerceIn(0.0, 100.0)
    }

    private fun computeDirectionalStrength(prices: List<Double>): Double {
        if (prices.size < 6) return 0.0
        val slice = prices.takeLast(20)
        val net = slice.last() - slice.first()
        var path = 0.0
        for (i in 1 until slice.size) {
            path += abs(slice[i] - slice[i - 1])
        }
        if (path <= 1e-12) return 0.0
        return (net / path).coerceIn(-1.0, 1.0)
    }

    private fun classifyRegime(
        atrPct: Double,
        dirStrength: Double,
        spreadBps: Double,
        sampleCount: Int
    ): MultiTimeframeRegime {
        if (sampleCount < 4) return MultiTimeframeRegime.WARMUP
        val absDir = abs(dirStrength)
        if (spreadBps > 18.0 || atrPct > 0.55) return MultiTimeframeRegime.LIQUIDITY_CHAOS
        if (atrPct > 0.25 && absDir > 0.45) return MultiTimeframeRegime.VOLATILE_EXPANSION
        if (absDir > 0.42 && dirStrength > 0.0) return MultiTimeframeRegime.TREND_UP
        if (absDir > 0.42 && dirStrength < 0.0) return MultiTimeframeRegime.TREND_DOWN
        if (atrPct > 0.14) return MultiTimeframeRegime.RANGE_WIDE
        return MultiTimeframeRegime.RANGE_CALM
    }
}
