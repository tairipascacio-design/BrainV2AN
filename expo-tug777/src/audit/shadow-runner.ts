import { ContextualHemisphere } from '../brain/contextual';
import { OperativeHemisphere } from '../brain/operative';
import type {
  AuditMetrics,
  BrainArtifact,
  BrainDecision,
  MarketStateVector,
  NewsImpactEvent,
  PositionState,
  ShadowAuditReport,
  StrategySpec,
  TradingCorpusEntry,
} from '../core/types';
import { LiveMarketStream } from '../ingestion/02-live-stream';

const STARTING_EQUITY = 10_000;
const LEVERAGE = 3;
const FEE_RATE = 0.00035;
const MIN_TICKS = 20;
const MAX_DD_PCT = 5.0;
const MIN_PF = 1.05;

export class ShadowAuditRunner {
  private unsubscribe: (() => void) | null = null;
  private running = false;
  private startedAt = 0;
  private ticks = 0;
  private equity = STARTING_EQUITY;
  private peak = STARTING_EQUITY;
  private maxDd = 0;
  private closed = 0;
  private wins = 0;
  private losses = 0;
  private grossProfit = 0;
  private grossLoss = 0;
  private position: PositionState = this.flat('BTC');
  private curve: number[] = [STARTING_EQUITY];
  private decisions: BrainDecision[] = [];
  private sealed: AuditMetrics | null = null;
  private artifact: BrainArtifact | null = null;
  private strategies: StrategySpec[] = [];
  private news: NewsImpactEvent[] = [];
  private corpus: TradingCorpusEntry[] = [];
  private listeners = new Set<(r: ShadowAuditReport) => void>();

  constructor(
    private readonly stream: LiveMarketStream,
    private readonly contextual: ContextualHemisphere,
    private readonly operative: OperativeHemisphere,
  ) {}

  onReport(cb: (r: ShadowAuditReport) => void): () => void {
    this.listeners.add(cb);
    return () => this.listeners.delete(cb);
  }

  start(
    artifact: BrainArtifact,
    strategies: StrategySpec[],
    news: NewsImpactEvent[],
    corpus: TradingCorpusEntry[],
  ): void {
    this.stop();
    this.artifact = artifact;
    this.strategies = strategies;
    this.news = news;
    this.corpus = corpus;
    this.running = true;
    this.startedAt = Date.now();
    this.ticks = 0;
    this.equity = STARTING_EQUITY;
    this.peak = STARTING_EQUITY;
    this.maxDd = 0;
    this.closed = 0;
    this.wins = 0;
    this.losses = 0;
    this.grossProfit = 0;
    this.grossLoss = 0;
    this.position = this.flat(this.stream.getActiveCoin());
    this.curve = [STARTING_EQUITY];
    this.decisions = [];
    this.sealed = null;
    this.emit();
    this.unsubscribe = this.stream.onVector((v) => this.onTick(v));
  }

  stop(): void {
    this.running = false;
    this.unsubscribe?.();
    this.unsubscribe = null;
    this.emit();
  }

  seal(): AuditMetrics {
    this.running = false;
    this.unsubscribe?.();
    this.unsubscribe = null;

    const pf = this.grossLoss <= 1e-9 ? (this.grossProfit > 0 ? 9.99 : 0) : this.grossProfit / this.grossLoss;
    const wr = this.closed > 0 ? this.wins / this.closed : 0;
    const ticksOk = this.ticks >= MIN_TICKS;
    const ddOk = this.maxDd <= MAX_DD_PCT;
    const edgeOk = this.closed >= 1 ? pf >= MIN_PF : this.equity >= STARTING_EQUITY * 0.995;

    const reasons: string[] = [
      ticksOk ? `Ticks reales: ${this.ticks} >= ${MIN_TICKS}` : `RECHAZO: ticks ${this.ticks} < ${MIN_TICKS}`,
      ddOk ? `Drawdown: ${this.maxDd.toFixed(2)}% <= ${MAX_DD_PCT}%` : `RECHAZO: drawdown ${this.maxDd.toFixed(2)}%`,
      this.closed >= 1
        ? edgeOk
          ? `PF aprobado: ${pf.toFixed(2)} >= ${MIN_PF}`
          : `RECHAZO: PF ${pf.toFixed(2)} < ${MIN_PF}`
        : edgeOk
        ? 'Estabilidad sin pérdidas severas'
        : 'RECHAZO: caída de equity no realizada',
    ];

    this.sealed = {
      passed: ticksOk && ddOk && edgeOk,
      evaluatedAt: Date.now(),
      durationSec: Math.max(0, Math.floor((Date.now() - this.startedAt) / 1000)),
      ticksProcessed: this.ticks,
      decisionsCount: this.decisions.length,
      tradesClosed: this.closed,
      winRate: wr,
      profitFactor: pf,
      maxDrawdownPct: this.maxDd,
      realizedPnl: this.position.realizedPnl,
      unrealizedPnl: this.position.unrealizedPnl,
      equity: this.equity + this.position.unrealizedPnl,
      startingEquity: STARTING_EQUITY,
      verdictReasons: reasons,
    };
    this.emit();
    return this.sealed;
  }

  getReport(): ShadowAuditReport {
    const pf = this.grossLoss <= 1e-9 ? (this.grossProfit > 0 ? 9.99 : 0) : this.grossProfit / this.grossLoss;
    return {
      running: this.running,
      artifactVersion: this.artifact?.version ?? 'untrained',
      coin: this.position.coin,
      startedAt: this.startedAt,
      ticksProcessed: this.ticks,
      startingEquity: STARTING_EQUITY,
      currentEquity: this.equity + this.position.unrealizedPnl,
      peakEquity: this.peak,
      maxDrawdownPct: this.maxDd,
      tradesClosed: this.closed,
      wins: this.wins,
      losses: this.losses,
      grossProfit: this.grossProfit,
      grossLoss: this.grossLoss,
      profitFactor: pf,
      winRate: this.closed > 0 ? this.wins / this.closed : 0,
      position: { ...this.position },
      equityCurve: this.curve.slice(),
      recentDecisions: this.decisions.slice(),
      metrics: this.sealed,
    };
  }

  private onTick(v: MarketStateVector): void {
    if (!this.running || !this.artifact) return;
    this.ticks += 1;
    this.position.coin = v.coin;
    this.position.unrealizedPnl = this.unrealPnl(v.midPrice);
    const dir = this.contextual.evaluate(v, this.strategies, this.news, this.corpus, this.artifact.atrChaosPercentile);
    const dec = this.operative.decide(v, dir, this.position, this.strategies, this.artifact.strategyWeights);

    if (dec.action !== 'HOLD') {
      this.apply(dec, v.midPrice);
      this.decisions.unshift(dec);
      if (this.decisions.length > 40) this.decisions.pop();
    }

    const total = this.equity + this.position.unrealizedPnl;
    if (total > this.peak) this.peak = total;
    const dd = this.peak > 0 ? ((this.peak - total) / this.peak) * 100 : 0;
    if (dd > this.maxDd) this.maxDd = dd;
    this.curve.push(total);
    if (this.curve.length > 100) this.curve.shift();
    this.emit();
  }

  private apply(dec: BrainDecision, mid: number): void {
    if (dec.action === 'OPEN_LONG' || dec.action === 'OPEN_SHORT') {
      if (this.position.side !== 'FLAT') return;
      const side = dec.action === 'OPEN_LONG' ? 'LONG' : 'SHORT';
      const notional = Math.max(10, this.equity * dec.targetSizeFraction * LEVERAGE);
      const size = notional / mid;
      const fee = notional * FEE_RATE;
      this.equity -= fee;
      this.position = {
        coin: dec.coin,
        side,
        size,
        avgEntryPrice: mid,
        leverage: LEVERAGE,
        liquidationPrice: this.liqPrice(side, mid),
        scaleInCount: 0,
        unrealizedPnl: 0,
        realizedPnl: this.position.realizedPnl - fee,
        activeStrategyId: dec.strategyId,
      };
    } else if (dec.action === 'SCALE_IN' && this.position.side !== 'FLAT') {
      const addNotional = Math.max(10, this.equity * dec.targetSizeFraction * LEVERAGE);
      const addSize = addNotional / mid;
      const newSize = this.position.size + addSize;
      const newAvg = (this.position.avgEntryPrice * this.position.size + mid * addSize) / newSize;
      const fee = addNotional * FEE_RATE;
      this.equity -= fee;
      this.position.size = newSize;
      this.position.avgEntryPrice = newAvg;
      this.position.liquidationPrice = this.liqPrice(this.position.side, newAvg);
      this.position.scaleInCount += 1;
      this.position.realizedPnl -= fee;
    } else if ((dec.action === 'REDUCE' || dec.action === 'CLOSE') && this.position.side !== 'FLAT') {
      const frac = dec.action === 'CLOSE' ? 1 : Math.max(0.1, Math.min(0.9, dec.targetSizeFraction));
      const qty = this.position.size * frac;
      const rawPnl =
        this.position.side === 'LONG'
          ? (mid - this.position.avgEntryPrice) * qty
          : (this.position.avgEntryPrice - mid) * qty;
      const fee = qty * mid * FEE_RATE;
      const net = rawPnl - fee;
      this.closed += 1;
      if (net >= 0) {
        this.wins += 1;
        this.grossProfit += net;
      } else {
        this.losses += 1;
        this.grossLoss += Math.abs(net);
      }
      this.equity += net;
      this.position.realizedPnl += net;
      if (dec.action === 'CLOSE') {
        const rp = this.position.realizedPnl;
        this.position = { ...this.flat(this.position.coin), realizedPnl: rp };
      } else {
        this.position.size = Math.max(0, this.position.size - qty);
      }
    }
  }

  private unrealPnl(mark: number): number {
    if (this.position.side === 'FLAT' || this.position.size <= 0) return 0;
    return this.position.side === 'LONG'
      ? (mark - this.position.avgEntryPrice) * this.position.size
      : (this.position.avgEntryPrice - mark) * this.position.size;
  }

  private liqPrice(side: 'LONG' | 'SHORT', entry: number): number {
    const buffer = (1 / LEVERAGE) * 0.9;
    return Math.max(0, side === 'LONG' ? entry * (1 - buffer) : entry * (1 + buffer));
  }

  private flat(coin: string): PositionState {
    return {
      coin,
      side: 'FLAT',
      size: 0,
      avgEntryPrice: 0,
      leverage: LEVERAGE,
      liquidationPrice: 0,
      scaleInCount: 0,
      unrealizedPnl: 0,
      realizedPnl: 0,
      activeStrategyId: '',
    };
  }

  private emit(): void {
    const snap = this.getReport();
    for (const cb of this.listeners) cb(snap);
  }
}
