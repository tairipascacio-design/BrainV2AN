package com.example.brain

import com.example.core.BpeTokenizer
import com.example.core.BrainArtifact
import com.example.core.BrainDecision
import com.example.core.MarketStateVector
import com.example.core.MultiTimeframeRegime
import com.example.core.NewsImpactEvent
import com.example.core.PositionState
import com.example.core.RealTradeRecord
import com.example.core.StrategySpec
import com.example.core.TradingCorpusEntry
import com.example.core.round4
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * OpenAI-compatible local inference contract (/v1/models, /v1/chat/completions)
 * and closed-loop bot feedback schema (/v1/memory/feedback).
 * Allows external trading bots to consume BrainArtifact decisions using the standard
 * OpenAI Chat Completions JSON format with zero private keys or /exchange access.
 */
class LocalInferenceApi(
    private val contextual: ContextualHemisphere,
    private val operative: OperativeHemisphere,
    private val tokenizer: BpeTokenizer
) {
    fun modelsResponse(artifact: BrainArtifact?): JSONObject {
        val modelId = artifact?.openAiModelId ?: "tug777-brain-untrained"
        return JSONObject()
            .put("object", "list")
            .put(
                "data",
                JSONArray().put(
                    JSONObject()
                        .put("id", modelId)
                        .put("object", "model")
                        .put("owned_by", "tug777")
                        .put("created", (artifact?.createdAt ?: System.currentTimeMillis()) / 1000L)
                        .put("execution_safety", "read_only_signal_only")
                )
            )
    }

    fun sampleRequestJson(artifact: BrainArtifact?, vector: MarketStateVector?): JSONObject {
        val v = vector
        val userState = JSONObject()
            .put("coin", v?.coin ?: "BTC")
            .put("midPrice", round4(v?.midPrice ?: 0.0))
            .put("l2Imbalance", round4(v?.l2Imbalance ?: 0.0))
            .put("spreadBps", round4(v?.spreadBps ?: 0.0))
            .put("atrPct", round4(v?.atrPct ?: 0.0))
            .put("rsi14", round4(v?.rsi14 ?: 50.0))
            .put("directionalStrength", round4(v?.directionalStrength ?: 0.0))
            .put("fundingRate", round4(v?.fundingRate ?: 0.0))
            .put("regime", (v?.regime ?: MultiTimeframeRegime.WARMUP).name)

        return JSONObject()
            .put("model", artifact?.openAiModelId ?: "tug777-brain-v1")
            .put("temperature", 0.0)
            .put(
                "messages",
                JSONArray()
                    .put(
                        JSONObject()
                            .put("role", "system")
                            .put("content", "Responde con la decisión JSON del núcleo doble hemisferio TUG777.")
                    )
                    .put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", userState.toString())
                    )
            )
    }

    fun executeChatCompletion(
        artifact: BrainArtifact?,
        vector: MarketStateVector,
        position: PositionState,
        strategies: List<StrategySpec>,
        news: List<NewsImpactEvent>,
        corpus: List<TradingCorpusEntry>
    ): JSONObject {
        val directive = contextual.evaluate(
            vector = vector,
            strategies = strategies,
            newsEvents = news,
            corpus = corpus,
            atrChaosPercentile = artifact?.atrChaosPercentile ?: 0.5
        )
        val decision = operative.decide(
            vector = vector,
            directive = directive,
            position = position,
            strategies = strategies,
            weights = artifact?.strategyWeights ?: emptyList()
        )
        val decisionJson = decisionToJson(decision, directive.riskMultiplier, directive.directionalBias)
        val promptTokens = tokenizer.encode(vector.toString()).size
        val completionTokens = tokenizer.encode(decisionJson.toString()).size

        return JSONObject()
            .put("id", "chatcmpl-tug777-${UUID.randomUUID().toString().take(8)}")
            .put("object", "chat.completion")
            .put("created", System.currentTimeMillis() / 1000L)
            .put("model", artifact?.openAiModelId ?: "tug777-brain-local")
            .put(
                "choices",
                JSONArray().put(
                    JSONObject()
                        .put("index", 0)
                        .put("finish_reason", "stop")
                        .put(
                            "message",
                            JSONObject()
                                .put("role", "assistant")
                                .put("content", decisionJson.toString())
                        )
                )
            )
            .put(
                "usage",
                JSONObject()
                    .put("prompt_tokens", promptTokens)
                    .put("completion_tokens", completionTokens)
                    .put("total_tokens", promptTokens + completionTokens)
            )
    }

    fun parseClosedLoopFeedback(rawJson: String): RealTradeRecord {
        val obj = JSONObject(rawJson.trim())
        return RealTradeRecord(
            id = obj.optString("id").ifBlank { "bot_${UUID.randomUUID()}" },
            coin = obj.optString("coin", "BTC"),
            side = obj.optString("side", "B"),
            price = obj.optDouble("price", 0.0),
            size = obj.optDouble("size", 0.0),
            closedPnl = obj.optDouble("closedPnl", 0.0),
            fee = obj.optDouble("fee", 0.0),
            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
            source = "BOT_CLOSED_LOOP",
            strategyId = obj.optString("strategyId", "ADAPTIVE_GRID"),
            matchedRegime = obj.optString("regime", MultiTimeframeRegime.RANGE_WIDE.name),
            matchedSpreadBps = obj.optDouble("spreadBps", 0.0),
            matchedRsi = obj.optDouble("rsi14", 50.0),
            matchedL2Imbalance = obj.optDouble("l2Imbalance", 0.0)
        )
    }

    private fun decisionToJson(
        d: BrainDecision,
        riskMultiplier: Double,
        directionalBias: Double
    ): JSONObject = JSONObject()
        .put("watermark", "tug777")
        .put("coin", d.coin)
        .put("action", d.action.name)
        .put("strategyId", d.strategyId)
        .put("regime", d.regime.name)
        .put("confidence", round4(d.confidence))
        .put("targetSizeFraction", round4(d.targetSizeFraction))
        .put("suggestedPrice", round4(d.suggestedPrice))
        .put("suggestedStopPrice", round4(d.suggestedStopPrice))
        .put("suggestedTakeProfit", round4(d.suggestedTakeProfit))
        .put("liquidationDistancePct", round4(d.liquidationDistancePct))
        .put("riskMultiplier", round4(riskMultiplier))
        .put("directionalBias", round4(directionalBias))
        .put("reasoning", d.reasoning)
}
