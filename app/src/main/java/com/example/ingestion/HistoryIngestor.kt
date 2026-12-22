package com.example.ingestion

import com.example.core.BrainRepository
import com.example.core.FundingBar
import com.example.core.HistoricalBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Layer 1 (01-history): Read-only public market data ingestion from Hyperliquid Mainnet /info.
 * STRICT RULE: Zero private keys, zero signatures, zero /exchange endpoints.
 */
class HistoryIngestor(
    private val repository: BrainRepository,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val HYPERLIQUID_INFO_URL = "https://api.hyperliquid.xyz/info"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }

    data class IngestionResult(
        val coinsProcessed: Int,
        val candleBarsSaved: Int,
        val fundingBarsSaved: Int,
        val warnings: List<String>
    )

    suspend fun ingestMarketHistory(
        coins: List<String> = listOf("BTC", "ETH", "SOL"),
        intervals: List<String> = listOf("1h", "5m"),
        lookbackHours: Long = 168L,
        onLog: (String) -> Unit = {}
    ): IngestionResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var totalCandles = 0
        var totalFunding = 0
        val warnings = mutableListOf<String>()

        for (coin in coins) {
            for (interval in intervals) {
                val windowMs = if (interval == "5m") {
                    24L * 3600L * 1000L
                } else {
                    lookbackHours * 3600L * 1000L
                }
                val startTime = now - windowMs
                try {
                    val bars = fetchCandleSnapshot(coin, interval, startTime, now)
                    repository.saveBars(bars)
                    totalCandles += bars.size
                    onLog("HIST $coin [$interval]: ${bars.size} velas reales")
                } catch (e: Exception) {
                    val msg = "HIST $coin [$interval] error: ${e.message ?: "red no disponible"}"
                    warnings.add(msg)
                    onLog(msg)
                }
            }

            try {
                val funding = fetchFundingHistory(coin, now - (lookbackHours * 3600L * 1000L), now)
                repository.saveFunding(funding)
                totalFunding += funding.size
                onLog("FUND $coin: ${funding.size} cortes reales")
            } catch (e: Exception) {
                val msg = "FUND $coin error: ${e.message ?: "red no disponible"}"
                warnings.add(msg)
                onLog(msg)
            }
        }

        IngestionResult(
            coinsProcessed = coins.size,
            candleBarsSaved = totalCandles,
            fundingBarsSaved = totalFunding,
            warnings = warnings
        )
    }

    private fun fetchCandleSnapshot(
        coin: String,
        interval: String,
        startTime: Long,
        endTime: Long
    ): List<HistoricalBar> {
        val bodyJson = JSONObject()
            .put("type", "candleSnapshot")
            .put(
                "req",
                JSONObject()
                    .put("coin", coin)
                    .put("interval", interval)
                    .put("startTime", startTime)
                    .put("endTime", endTime)
            )
        val raw = postInfo(bodyJson)
        val arr = JSONArray(raw)
        val out = ArrayList<HistoricalBar>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val ts = obj.optLong("t", 0L)
            if (ts <= 0L) continue
            out.add(
                HistoricalBar(
                    coin = obj.optString("s", coin),
                    interval = obj.optString("i", interval),
                    timestamp = ts,
                    open = obj.optString("o").toDoubleOrNull() ?: continue,
                    high = obj.optString("h").toDoubleOrNull() ?: continue,
                    low = obj.optString("l").toDoubleOrNull() ?: continue,
                    close = obj.optString("c").toDoubleOrNull() ?: continue,
                    volume = obj.optString("v").toDoubleOrNull() ?: 0.0,
                    trades = obj.optInt("n", 0)
                )
            )
        }
        return out
    }

    private fun fetchFundingHistory(
        coin: String,
        startTime: Long,
        endTime: Long
    ): List<FundingBar> {
        val bodyJson = JSONObject()
            .put("type", "fundingHistory")
            .put("coin", coin)
            .put("startTime", startTime)
            .put("endTime", endTime)
        val raw = postInfo(bodyJson)
        val arr = JSONArray(raw)
        val out = ArrayList<FundingBar>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val ts = obj.optLong("time", 0L)
            if (ts <= 0L) continue
            out.add(
                FundingBar(
                    coin = obj.optString("coin", coin),
                    timestamp = ts,
                    fundingRate = obj.optString("fundingRate").toDoubleOrNull() ?: 0.0,
                    premium = obj.optString("premium").toDoubleOrNull() ?: 0.0
                )
            )
        }
        return out
    }

    internal fun postInfo(payload: JSONObject): String {
        val req = Request.Builder()
            .url(HYPERLIQUID_INFO_URL)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} en /info")
            }
            return resp.body?.string() ?: throw IllegalStateException("Respuesta vacía en /info")
        }
    }
}
