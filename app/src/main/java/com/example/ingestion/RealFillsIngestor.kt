package com.example.ingestion

import com.example.core.BrainRepository
import com.example.core.MultiTimeframeRegime
import com.example.core.RealTradeRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Layer 3 (03-real-fills): Read-only public userFills lookup by public wallet address
 * (zero private keys, zero signatures) paired with nearest MarketStateVector by timestamp,
 * plus external JSON fills import & closed-loop bot feedback ingestion.
 */
class RealFillsIngestor(
    private val repository: BrainRepository,
    private val historyIngestor: HistoryIngestor
) {
    suspend fun ingestPublicUserFills(publicAddress: String): Int = withContext(Dispatchers.IO) {
        val clean = publicAddress.trim()
        require(clean.matches(Regex("^0x[a-fA-F0-9]{40}$"))) {
            "Dirección pública inválida (formato esperado: 0x + 40 hex)"
        }
        val payload = JSONObject()
            .put("type", "userFills")
            .put("user", clean)
        val raw = historyIngestor.postInfo(payload)
        val arr = JSONArray(raw)
        val records = ArrayList<RealTradeRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val coin = obj.optString("coin", "BTC")
            val ts = obj.optLong("time", System.currentTimeMillis())
            val nearest = repository.findNearestVector(coin, ts)
            val id = obj.optString("tid").ifBlank { obj.optString("hash") }
                .ifBlank { "${coin}_${ts}_$i" }
            records.add(
                RealTradeRecord(
                    id = id,
                    coin = coin,
                    side = obj.optString("side", "B"),
                    price = obj.optString("px").toDoubleOrNull() ?: 0.0,
                    size = obj.optString("sz").toDoubleOrNull() ?: 0.0,
                    closedPnl = obj.optString("closedPnl").toDoubleOrNull() ?: 0.0,
                    fee = obj.optString("fee").toDoubleOrNull() ?: 0.0,
                    timestamp = ts,
                    source = "HYPERLIQUID_PUBLIC",
                    strategyId = inferStrategyFromVector(nearest?.regime, nearest?.l2Imbalance ?: 0.0),
                    matchedRegime = nearest?.regime ?: MultiTimeframeRegime.WARMUP.name,
                    matchedSpreadBps = nearest?.spreadBps ?: 0.0,
                    matchedRsi = nearest?.rsi14 ?: 50.0,
                    matchedL2Imbalance = nearest?.l2Imbalance ?: 0.0
                )
            )
        }
        repository.saveRealTrades(records)
        records.size
    }

    suspend fun importExternalFillsJson(rawJson: String): Int = withContext(Dispatchers.IO) {
        val trimmed = rawJson.trim()
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("fills") ?: obj.optJSONArray("trades") ?: JSONArray().put(obj)
            }
            else -> throw IllegalArgumentException("JSON inválido: se esperaba array u objeto de fills")
        }

        val records = ArrayList<RealTradeRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val coin = obj.optString("coin", "BTC")
            val ts = obj.optLong("timestamp", obj.optLong("time", System.currentTimeMillis()))
            val nearest = repository.findNearestVector(coin, ts)
            val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
            records.add(
                RealTradeRecord(
                    id = id,
                    coin = coin,
                    side = obj.optString("side", "B"),
                    price = obj.optDouble("price", obj.optString("px").toDoubleOrNull() ?: 0.0),
                    size = obj.optDouble("size", obj.optString("sz").toDoubleOrNull() ?: 0.0),
                    closedPnl = obj.optDouble("closedPnl", obj.optString("pnl").toDoubleOrNull() ?: 0.0),
                    fee = obj.optDouble("fee", 0.0),
                    timestamp = ts,
                    source = obj.optString("source", "EXTERNAL_IMPORT"),
                    strategyId = obj.optString("strategyId")
                        .ifBlank { inferStrategyFromVector(nearest?.regime, nearest?.l2Imbalance ?: 0.0) },
                    matchedRegime = obj.optString("regime")
                        .ifBlank { nearest?.regime ?: MultiTimeframeRegime.RANGE_WIDE.name },
                    matchedSpreadBps = nearest?.spreadBps ?: obj.optDouble("spreadBps", 0.0),
                    matchedRsi = nearest?.rsi14 ?: obj.optDouble("rsi", 50.0),
                    matchedL2Imbalance = nearest?.l2Imbalance ?: obj.optDouble("l2Imbalance", 0.0)
                )
            )
        }
        repository.saveRealTrades(records)
        records.size
    }

    private fun inferStrategyFromVector(regime: String?, imbalance: Double): String {
        return when (regime) {
            MultiTimeframeRegime.RANGE_CALM.name, MultiTimeframeRegime.RANGE_WIDE.name -> "ADAPTIVE_GRID"
            MultiTimeframeRegime.TREND_UP.name, MultiTimeframeRegime.TREND_DOWN.name -> "TREND_PULLBACK"
            MultiTimeframeRegime.VOLATILE_EXPANSION.name -> "OI_BREAKOUT"
            MultiTimeframeRegime.LIQUIDITY_CHAOS.name -> "LIQUIDITY_SWEEP"
            else -> if (kotlin.math.abs(imbalance) > 0.35) "L2_IMBALANCE_SCALP" else "MEAN_REVERSION"
        }
    }
}
