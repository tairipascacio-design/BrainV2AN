package com.example.core

/**
 * Pure Kotlin Byte-Pair Encoding (BPE) tokenizer trained exclusively on the
 * trading corpus, strategy rules, and market regime lexicon.
 */
class BpeTokenizer {
    private val merges: MutableList<Pair<String, String>> = mutableListOf()
    private val tokenToId: MutableMap<String, Int> = linkedMapOf()
    private val idToToken: MutableMap<Int, String> = linkedMapOf()

    var lastSummary: BpeModelSummary = BpeModelSummary(
        vocabSize = 0,
        mergeCount = 0,
        corpusCharCount = 0,
        totalTokensEncoded = 0,
        compressionRatio = 1.0,
        topMerges = emptyList()
    )
        private set

    fun train(corpusTexts: List<String>, maxMerges: Int = 180): BpeModelSummary {
        merges.clear()
        tokenToId.clear()
        idToToken.clear()

        val specialTokens = listOf(
            "<PAD>", "<BOS>", "<EOS>", "<UNK>",
            "<LONG>", "<SHORT>", "<FLAT>", "<CHAOS>", "<GRID>", "<SWEEP>",
            "<LIQ_GUARD>", "<FUNDING>", "<OI>", "<L2>"
        )
        specialTokens.forEach { addToken(it) }

        val fullText = corpusTexts.joinToString("\n")
        val normalizedWords = tokenizePreWords(fullText)
        val wordFreq = HashMap<List<String>, Int>()

        for (word in normalizedWords) {
            val chars = word.map { it.toString() } + END_OF_WORD
            chars.forEach { addToken(it) }
            wordFreq[chars] = (wordFreq[chars] ?: 0) + 1
        }

        val mutableFreq = wordFreq.toMutableMap()
        repeat(maxMerges) {
            val pairCounts = HashMap<Pair<String, String>, Int>()
            for ((symbols, freq) in mutableFreq) {
                for (i in 0 until symbols.size - 1) {
                    val pair = symbols[i] to symbols[i + 1]
                    pairCounts[pair] = (pairCounts[pair] ?: 0) + freq
                }
            }
            val bestEntry = pairCounts.maxByOrNull { it.value } ?: return@repeat
            if (bestEntry.value < 2) return@repeat

            val bestPair = bestEntry.key
            val mergedToken = bestPair.first + bestPair.second
            merges.add(bestPair)
            addToken(mergedToken)

            val updatedFreq = HashMap<List<String>, Int>(mutableFreq.size)
            for ((symbols, freq) in mutableFreq) {
                val next = mergeSymbols(symbols, bestPair, mergedToken)
                updatedFreq[next] = (updatedFreq[next] ?: 0) + freq
            }
            mutableFreq.clear()
            mutableFreq.putAll(updatedFreq)
        }

        val encodedSampleCount = encode(fullText).size.coerceAtLeast(1)
        val charCount = fullText.length.coerceAtLeast(1)
        val summary = BpeModelSummary(
            vocabSize = tokenToId.size,
            mergeCount = merges.size,
            corpusCharCount = fullText.length,
            totalTokensEncoded = encodedSampleCount,
            compressionRatio = charCount.toDouble() / encodedSampleCount.toDouble(),
            topMerges = merges.take(18).map { "${it.first}+${it.second}" }
        )
        lastSummary = summary
        return summary
    }

    fun loadMerges(serializedMerges: List<String>) {
        merges.clear()
        tokenToId.clear()
        idToToken.clear()
        val specialTokens = listOf(
            "<PAD>", "<BOS>", "<EOS>", "<UNK>",
            "<LONG>", "<SHORT>", "<FLAT>", "<CHAOS>", "<GRID>", "<SWEEP>",
            "<LIQ_GUARD>", "<FUNDING>", "<OI>", "<L2>"
        )
        specialTokens.forEach { addToken(it) }
        serializedMerges.forEach { line ->
            val parts = line.split("\t")
            if (parts.size == 2) {
                val a = parts[0]
                val b = parts[1]
                addToken(a)
                addToken(b)
                addToken(a + b)
                merges.add(a to b)
            }
        }
    }

    fun exportMerges(): List<String> = merges.map { "${it.first}\t${it.second}" }

    fun encode(text: String): List<Int> {
        val ids = mutableListOf<Int>()
        ids.add(tokenToId["<BOS>"] ?: 1)
        for (word in tokenizePreWords(text)) {
            var symbols = word.map { it.toString() } + END_OF_WORD
            for (pair in merges) {
                if (symbols.size < 2) break
                val mergedToken = pair.first + pair.second
                symbols = mergeSymbols(symbols, pair, mergedToken)
            }
            for (sym in symbols) {
                ids.add(tokenToId[sym] ?: tokenToId["<UNK>"] ?: 3)
            }
        }
        ids.add(tokenToId["<EOS>"] ?: 2)
        return ids
    }

    fun encodeTokens(text: String): List<String> =
        encode(text).map { idToToken[it] ?: "<UNK>" }

    fun decode(ids: List<Int>): String {
        val raw = buildString {
            for (id in ids) {
                val tok = idToToken[id] ?: ""
                if (tok == "<BOS>" || tok == "<EOS>" || tok == "<PAD>") continue
                append(tok)
            }
        }
        return raw.replace(END_OF_WORD, " ").trim()
    }

    private fun addToken(token: String) {
        if (!tokenToId.containsKey(token)) {
            val id = tokenToId.size
            tokenToId[token] = id
            idToToken[id] = token
        }
    }

    private fun tokenizePreWords(text: String): List<String> {
        val regex = Regex("[A-Za-zÁÉÍÓÚáéíóúÑñ0-9_]+|[^\\sA-Za-zÁÉÍÓÚáéíóúÑñ0-9_]")
        return regex.findAll(text.lowercase()).map { it.value }.toList()
    }

    private fun mergeSymbols(
        symbols: List<String>,
        pair: Pair<String, String>,
        mergedToken: String
    ): List<String> {
        val out = ArrayList<String>(symbols.size)
        var i = 0
        while (i < symbols.size) {
            if (i < symbols.size - 1 && symbols[i] == pair.first && symbols[i + 1] == pair.second) {
                out.add(mergedToken)
                i += 2
            } else {
                out.add(symbols[i])
                i++
            }
        }
        return out
    }

    companion object {
        private const val END_OF_WORD = "▁"
    }
}
