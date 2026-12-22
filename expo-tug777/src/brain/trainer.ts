import { BpeTokenizer } from '../core/bpe';
import { brainDB } from '../core/db';
import { BRAIN_WATERMARK, type BrainArtifact, type MultiTimeframeRegime, type StrategyWeightCell } from '../core/types';

const REGIMES: MultiTimeframeRegime[] = [
  'TREND_UP',
  'TREND_DOWN',
  'RANGE_CALM',
  'RANGE_WIDE',
  'VOLATILE_EXPANSION',
  'LIQUIDITY_CHAOS',
];

export async function trainBrainArtifact(
  version: string,
  tokenizer: BpeTokenizer = new BpeTokenizer(),
  onLog: (msg: string) => void = () => undefined,
): Promise<BrainArtifact> {
  const cleanVersion = version.trim() || 'v1.0.0';
  const [strategies, trades, bars, corpus, news] = await Promise.all([
    brainDB.getAllStrategies(),
    brainDB.getAllRealTrades(),
    brainDB.getAllHistory(),
    brainDB.getAllCorpus(),
    brainDB.getAllNewsImpact(),
  ]);

  const texts = [
    ...corpus.map((c) => `${c.domain} ${c.title} ${c.content}`),
    ...strategies.map((s) => `${s.id} ${s.name} ${s.description} ${s.rulesText}`),
    ...news.map((n) => `${n.title} ${n.category} ${n.summary}`),
  ];
  const bpeSummary = tokenizer.train(texts.length > 0 ? texts : ['trading atr rsi l2 grid sweep'], 160);
  onLog(`BPE: vocab=${bpeSummary.vocabSize}, merges=${bpeSummary.mergeCount}`);

  const atrSamples = bars
    .filter((b) => b.open > 0 && b.high >= b.low)
    .map((b) => ((b.high - b.low) / b.open) * 100)
    .sort((a, b) => a - b);

  let atrChaosPercentile = 0.5;
  if (atrSamples.length >= 10) {
    const p85 = Math.max(0.01, atrSamples[Math.floor((atrSamples.length - 1) * 0.85)]);
    const recent = atrSamples.slice(-Math.min(20, atrSamples.length));
    const avgRecent = recent.reduce((a, b) => a + b, 0) / recent.length;
    atrChaosPercentile = Math.max(0.1, Math.min(0.99, avgRecent / (p85 * 1.35)));
  }

  const alpha0 = 5;
  const beta0 = 5;
  const cells: StrategyWeightCell[] = [];
  for (const s of strategies) {
    for (const regime of REGIMES) {
      const matching = trades.filter((t) => t.strategyId === s.id && t.matchedRegime === regime);
      const n = matching.length;
      const wins = matching.filter((t) => t.closedPnl > 0).length;
      const avgPnl = n > 0 ? matching.reduce((a, t) => a + t.closedPnl, 0) / n : 0;
      const bayesWr = (alpha0 + wins) / (alpha0 + beta0 + n);
      const regBonus = s.idealRegimes.includes(regime) ? 1.08 : 0.82;
      const pnlBoost = n > 0 ? Math.max(-0.22, Math.min(0.28, avgPnl / 250)) : 0;
      const calibrated = Math.max(0.35, Math.min(1.85, s.priorWeight * regBonus * (0.55 + bayesWr * 0.9 + pnlBoost)));
      cells.push({
        strategyId: s.id,
        regime,
        priorWeight: s.priorWeight,
        calibratedWeight: calibrated,
        sampleCount: n,
        winCount: wins,
        avgPnl,
        bayesianMeanWinRate: bayesWr,
      });
    }
  }

  const coinUniverse = Array.from(new Set(bars.map((b) => b.coin)));
  const artifact: BrainArtifact = {
    format: 'tugbrain.v1',
    version: cleanVersion,
    watermark: BRAIN_WATERMARK,
    createdAt: Date.now(),
    coinUniverse: coinUniverse.length > 0 ? coinUniverse : ['BTC', 'ETH', 'SOL'],
    atrChaosPercentile,
    realTradesUsed: trades.length,
    calibratedFromEmpiricalFills: trades.length > 0,
    strategyWeights: cells,
    bpeTokenizer: { ...bpeSummary, merges: tokenizer.exportMerges() },
    positiveMemoryCount: corpus.filter((c) => c.polarity === 'POSITIVE_RULE').length + trades.filter((t) => t.closedPnl > 0).length,
    corpusEntriesCount: corpus.length,
    historyBarsUsed: bars.length,
    openAiApiContract: {
      standard: 'openai-compatible-v1',
      modelsEndpoint: '/v1/models',
      completionsEndpoint: '/v1/chat/completions',
      closedLoopFeedbackEndpoint: '/v1/memory/feedback',
      modelId: `tug777-brain-${cleanVersion}`,
      executionSafety: 'READ_ONLY_SIGNAL_ONLY_ZERO_EXCHANGE_KEYS',
    },
    auditMetrics: null,
  };

  await brainDB.putArtifact(artifact);
  onLog(`Artefacto ${cleanVersion} calibrado (${cells.length} celdas Bayesianas)`);
  return artifact;
}
