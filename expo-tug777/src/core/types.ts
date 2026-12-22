export const BRAIN_WATERMARK = 'tug777' as const;

export type MultiTimeframeRegime =
  | 'TREND_UP'
  | 'TREND_DOWN'
  | 'RANGE_CALM'
  | 'RANGE_WIDE'
  | 'VOLATILE_EXPANSION'
  | 'LIQUIDITY_CHAOS'
  | 'WARMUP';

export type BrainDecisionAction =
  | 'OPEN_LONG'
  | 'OPEN_SHORT'
  | 'SCALE_IN'
  | 'REDUCE'
  | 'CLOSE'
  | 'HOLD';

export type StreamStatus = 'OFFLINE' | 'CONNECTING' | 'LIVE' | 'RECONNECTING' | 'ERROR';

export interface HistoricalBar {
  id: string;
  coin: string;
  interval: string;
  timestamp: number;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
  trades: number;
}

export interface FundingBar {
  id: string;
  coin: string;
  timestamp: number;
  fundingRate: number;
  premium: number;
}

export interface MarketStateVector {
  coin: string;
  timestamp: number;
  midPrice: number;
  bestBid: number;
  bestAsk: number;
  l2Imbalance: number;
  spreadBps: number;
  atr: number;
  atrPct: number;
  rsi14: number;
  directionalStrength: number;
  cvd: number;
  fundingRate: number;
  openInterest: number;
  recentVolume: number;
  regime: MultiTimeframeRegime;
}

export interface PositionState {
  coin: string;
  side: 'FLAT' | 'LONG' | 'SHORT';
  size: number;
  avgEntryPrice: number;
  leverage: number;
  liquidationPrice: number;
  scaleInCount: number;
  unrealizedPnl: number;
  realizedPnl: number;
  activeStrategyId: string;
}

export interface RealTradeRecord {
  id: string;
  coin: string;
  side: string;
  price: number;
  size: number;
  closedPnl: number;
  fee: number;
  timestamp: number;
  source: 'HYPERLIQUID_PUBLIC' | 'EXTERNAL_IMPORT' | 'BOT_CLOSED_LOOP';
  strategyId: string;
  matchedRegime: MultiTimeframeRegime;
  matchedSpreadBps: number;
  matchedRsi: number;
  matchedL2Imbalance: number;
}

export interface StrategySpec {
  id: string;
  name: string;
  category: string;
  description: string;
  idealRegimes: MultiTimeframeRegime[];
  minRsi: number;
  maxRsi: number;
  minImbalance: number;
  maxSpreadBps: number;
  baseRiskFraction: number;
  maxScaleIns: number;
  gridRangeAtrMult: number;
  stopAtrMult: number;
  takeProfitAtrMult: number;
  priorWeight: number;
  rulesText: string;
}

export interface NewsImpactEvent {
  id: string;
  title: string;
  category: string;
  coin: string;
  timestamp: number;
  summary: string;
  measured: boolean;
  basePrice: number;
  impact5mPct: number;
  impact1hPct: number;
  impact24hPct: number;
  volatilitySpikeRatio: number;
}

export interface TradingCorpusEntry {
  id: string;
  domain: string;
  title: string;
  content: string;
  polarity: 'POSITIVE_RULE' | 'RISK_GUARD' | 'REGIME_PLAYBOOK' | 'EXECUTION';
  createdAt: number;
  source: string;
}

export interface ContextualDirective {
  timestamp: number;
  regime: MultiTimeframeRegime;
  enabledStrategyIds: string[];
  disabledStrategyIds: string[];
  riskMultiplier: number;
  directionalBias: number;
  chaosAlert: boolean;
  activeNewsNote: string;
  matchedRules: string[];
  rationale: string;
}

export interface BrainDecision {
  timestamp: number;
  coin: string;
  action: BrainDecisionAction;
  strategyId: string;
  confidence: number;
  targetSizeFraction: number;
  suggestedPrice: number;
  suggestedStopPrice: number;
  suggestedTakeProfit: number;
  liquidationDistancePct: number;
  regime: MultiTimeframeRegime;
  reasoning: string;
}

export interface StrategyWeightCell {
  strategyId: string;
  regime: MultiTimeframeRegime;
  priorWeight: number;
  calibratedWeight: number;
  sampleCount: number;
  winCount: number;
  avgPnl: number;
  bayesianMeanWinRate: number;
}

export interface AuditMetrics {
  passed: boolean;
  evaluatedAt: number;
  durationSec: number;
  ticksProcessed: number;
  decisionsCount: number;
  tradesClosed: number;
  winRate: number;
  profitFactor: number;
  maxDrawdownPct: number;
  realizedPnl: number;
  unrealizedPnl: number;
  equity: number;
  startingEquity: number;
  verdictReasons: string[];
}

export interface ShadowAuditReport {
  running: boolean;
  artifactVersion: string;
  coin: string;
  startedAt: number;
  ticksProcessed: number;
  startingEquity: number;
  currentEquity: number;
  peakEquity: number;
  maxDrawdownPct: number;
  tradesClosed: number;
  wins: number;
  losses: number;
  grossProfit: number;
  grossLoss: number;
  profitFactor: number;
  winRate: number;
  position: PositionState;
  equityCurve: number[];
  recentDecisions: BrainDecision[];
  metrics: AuditMetrics | null;
}

export interface BpeModelSummary {
  vocabSize: number;
  mergeCount: number;
  corpusCharCount: number;
  totalTokensEncoded: number;
  compressionRatio: number;
  topMerges: string[];
}

export interface BrainArtifact {
  format: 'tugbrain.v1';
  version: string;
  watermark: typeof BRAIN_WATERMARK;
  createdAt: number;
  coinUniverse: string[];
  atrChaosPercentile: number;
  realTradesUsed: number;
  calibratedFromEmpiricalFills: boolean;
  strategyWeights: StrategyWeightCell[];
  bpeTokenizer: BpeModelSummary & { merges: string[] };
  positiveMemoryCount: number;
  corpusEntriesCount: number;
  historyBarsUsed: number;
  openAiApiContract: {
    standard: 'openai-compatible-v1';
    modelsEndpoint: '/v1/models';
    completionsEndpoint: '/v1/chat/completions';
    closedLoopFeedbackEndpoint: '/v1/memory/feedback';
    modelId: string;
    executionSafety: 'READ_ONLY_SIGNAL_ONLY_ZERO_EXCHANGE_KEYS';
  };
  auditMetrics: AuditMetrics | null;
}

export interface BrainMemoryCounts {
  history: number;
  funding: number;
  live_vectors: number;
  real_trades: number;
  strategies: number;
  news_impact: number;
  trading_corpus: number;
  brain_artifacts: number;
}
