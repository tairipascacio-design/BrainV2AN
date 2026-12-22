import { brainDB } from '../core/db';
import type { MarketStateVector, MultiTimeframeRegime, StreamStatus } from '../core/types';

export const HYPERLIQUID_WS_URL = 'wss://api.hyperliquid.xyz/ws';

type VectorListener = (v: MarketStateVector) => void;
type StatusListener = (s: StreamStatus, message: string) => void;

interface WsLevel {
  px: string;
  sz: string;
}

interface WsTrade {
  coin: string;
  side: string;
  px: string;
  sz: string;
}

export class LiveMarketStream {
  private ws: WebSocket | null = null;
  private flushTimer: ReturnType<typeof setInterval> | null = null;
  private reconnectTimer: ReturnType<typeof setTimeout> | null = null;
  private desiredConnected = false;
  private coin = 'BTC';

  private bestBid = 0;
  private bestAsk = 0;
  private markPrice = 0;
  private l2Imbalance = 0;
  private spreadBps = 0;
  private fundingRate = 0;
  private openInterest = 0;
  private recentVolume = 0;
  private cvd = 0;
  private prices: number[] = [];
  private trs: number[] = [];
  private lastSampledPx = 0;
  private lastEnqueueTs = 0;
  private batch: MarketStateVector[] = [];

  public latestVector: MarketStateVector | null = null;
  public recentPrices: number[] = [];
  public tickCount = 0;
  public flushedCount = 0;

  private vectorListeners = new Set<VectorListener>();
  private statusListeners = new Set<StatusListener>();

  onVector(cb: VectorListener): () => void {
    this.vectorListeners.add(cb);
    return () => this.vectorListeners.delete(cb);
  }

  onStatus(cb: StatusListener): () => void {
    this.statusListeners.add(cb);
    return () => this.statusListeners.delete(cb);
  }

  getActiveCoin(): string {
    return this.coin;
  }

  connect(coin = this.coin): void {
    this.desiredConnected = true;
    if (coin !== this.coin) {
      this.coin = coin;
      this.resetRolling();
    }
    this.startFlushLoop();
    this.openSocket();
  }

  switchCoin(coin: string): void {
    if (coin === this.coin && this.ws) return;
    this.coin = coin;
    this.resetRolling();
    if (this.desiredConnected) {
      this.closeSocketOnly();
      this.openSocket();
    }
  }

  disconnect(): void {
    this.desiredConnected = false;
    if (this.reconnectTimer) clearTimeout(this.reconnectTimer);
    if (this.flushTimer) clearInterval(this.flushTimer);
    this.reconnectTimer = null;
    this.flushTimer = null;
    this.closeSocketOnly();
    this.emitStatus('OFFLINE', 'Desconectado');
    void this.flushBatch();
  }

  private resetRolling(): void {
    this.bestBid = 0;
    this.bestAsk = 0;
    this.markPrice = 0;
    this.l2Imbalance = 0;
    this.spreadBps = 0;
    this.fundingRate = 0;
    this.openInterest = 0;
    this.recentVolume = 0;
    this.cvd = 0;
    this.prices = [];
    this.trs = [];
    this.lastSampledPx = 0;
    this.latestVector = null;
    this.recentPrices = [];
  }

  private closeSocketOnly(): void {
    if (this.ws) {
      try {
        this.ws.close();
      } catch {
        // ignore close error
      }
      this.ws = null;
    }
  }

  private emitStatus(s: StreamStatus, msg: string): void {
    for (const cb of this.statusListeners) cb(s, msg);
  }

  private openSocket(): void {
    this.closeSocketOnly();
    this.emitStatus('CONNECTING', `Conectando WS público ${this.coin}...`);
    const ws = new WebSocket(HYPERLIQUID_WS_URL);
    this.ws = ws;

    ws.onopen = () => {
      if (!this.desiredConnected) {
        ws.close();
        return;
      }
      this.emitStatus('LIVE', `WS LIVE · ${this.coin} (l2Book / trades / ctx)`);
      this.subscribe(ws, { type: 'l2Book', coin: this.coin });
      this.subscribe(ws, { type: 'trades', coin: this.coin });
      this.subscribe(ws, { type: 'activeAssetCtx', coin: this.coin });
    };

    ws.onmessage = (event) => {
      if (typeof event.data === 'string') {
        this.handleMessage(event.data);
      }
    };

    ws.onerror = () => {
      if (!this.desiredConnected) return;
      this.emitStatus('RECONNECTING', 'Error WS · reintentando...');
      this.scheduleReconnect();
    };

    ws.onclose = () => {
      if (!this.desiredConnected) return;
      this.emitStatus('RECONNECTING', 'WS cerrado · reintentando...');
      this.scheduleReconnect();
    };
  }

  private subscribe(ws: WebSocket, subscription: Record<string, string>): void {
    ws.send(JSON.stringify({ method: 'subscribe', subscription }));
  }

  private scheduleReconnect(): void {
    if (this.reconnectTimer) clearTimeout(this.reconnectTimer);
    this.reconnectTimer = setTimeout(() => {
      if (this.desiredConnected) this.openSocket();
    }, 4000);
  }

  private startFlushLoop(): void {
    if (this.flushTimer) return;
    this.flushTimer = setInterval(() => {
      void this.flushBatch();
    }, 5000);
  }

  private async flushBatch(): Promise<void> {
    if (this.batch.length === 0) return;
    const toSave = this.batch.splice(0, this.batch.length);
    try {
      await brainDB.putLiveVectors(toSave);
      this.flushedCount += toSave.length;
    } catch {
      // keep non-fatal
    }
  }

  private handleMessage(raw: string): void {
    try {
      const msg = JSON.parse(raw) as { channel?: string; data?: unknown };
      if (msg.channel === 'l2Book') {
        const data = msg.data as { coin?: string; levels?: [WsLevel[], WsLevel[]] };
        if (data.coin && data.coin !== this.coin) return;
        const bids = data.levels?.[0] ?? [];
        const asks = data.levels?.[1] ?? [];
        this.parseBook(bids, asks);
        this.emitVector();
      } else if (msg.channel === 'trades') {
        const trades = (msg.data as WsTrade[]) ?? [];
        for (const t of trades) {
          if (t.coin !== this.coin) continue;
          const sz = Number(t.sz) || 0;
          const px = Number(t.px) || 0;
          this.cvd += t.side === 'B' ? sz : -sz;
          if (px > 0) this.recordPrice(px);
        }
        this.cvd *= 0.992;
        this.emitVector();
      } else if (msg.channel === 'activeAssetCtx') {
        const data = msg.data as { coin?: string; ctx?: Record<string, string> };
        if (data.coin && data.coin !== this.coin) return;
        const ctx = data.ctx;
        if (!ctx) return;
        this.fundingRate = Number(ctx.funding) || this.fundingRate;
        this.openInterest = Number(ctx.openInterest) || this.openInterest;
        this.markPrice = Number(ctx.markPx) || this.markPrice;
        this.recentVolume = Number(ctx.dayNtlVlm) || this.recentVolume;
        this.emitVector();
      }
    } catch {
      // ignore malformed packet
    }
  }

  private parseBook(bids: WsLevel[], asks: WsLevel[]): void {
    let bidSum = 0;
    let askSum = 0;
    const depth = Math.min(10, Math.max(bids.length, asks.length));
    for (let i = 0; i < depth; i++) {
      if (i < bids.length) {
        if (i === 0) this.bestBid = Number(bids[i].px) || this.bestBid;
        bidSum += Number(bids[i].sz) || 0;
      }
      if (i < asks.length) {
        if (i === 0) this.bestAsk = Number(asks[i].px) || this.bestAsk;
        askSum += Number(asks[i].sz) || 0;
      }
    }
    const total = bidSum + askSum;
    this.l2Imbalance = total > 0 ? (bidSum - askSum) / total : 0;
    const mid = this.bestBid > 0 && this.bestAsk > 0 ? (this.bestBid + this.bestAsk) * 0.5 : this.markPrice;
    this.spreadBps = mid > 0 && this.bestAsk >= this.bestBid && this.bestBid > 0
      ? ((this.bestAsk - this.bestBid) / mid) * 10000
      : 0;
  }

  private recordPrice(px: number): void {
    if (this.lastSampledPx > 0) {
      this.trs.push(Math.abs(px - this.lastSampledPx));
      if (this.trs.length > 90) this.trs.shift();
    }
    this.lastSampledPx = px;
    this.prices.push(px);
    if (this.prices.length > 90) this.prices.shift();
  }

  private emitVector(): void {
    const mid = this.bestBid > 0 && this.bestAsk > 0 ? (this.bestBid + this.bestAsk) * 0.5 : this.markPrice;
    if (mid <= 0) return;
    if (this.prices.length === 0 || Math.abs(mid - this.prices[this.prices.length - 1]) / mid > 0.00002) {
      this.recordPrice(mid);
    }

    const ts = Date.now();
    const recentTr = this.trs.slice(-14);
    const atr = recentTr.length > 0 ? recentTr.reduce((a, b) => a + b, 0) / recentTr.length : mid * 0.0005;
    const atrPct = (atr / mid) * 100;
    const rsi14 = this.computeRsi(14);
    const directionalStrength = this.computeDirStrength();
    const regime = this.classifyRegime(atrPct, directionalStrength, this.spreadBps, this.prices.length);

    const vec: MarketStateVector = {
      coin: this.coin,
      timestamp: ts,
      midPrice: mid,
      bestBid: this.bestBid > 0 ? this.bestBid : mid,
      bestAsk: this.bestAsk > 0 ? this.bestAsk : mid,
      l2Imbalance: Math.max(-1, Math.min(1, this.l2Imbalance)),
      spreadBps: Math.max(0, this.spreadBps),
      atr,
      atrPct,
      rsi14,
      directionalStrength,
      cvd: this.cvd,
      fundingRate: this.fundingRate,
      openInterest: this.openInterest,
      recentVolume: this.recentVolume,
      regime,
    };

    this.latestVector = vec;
    this.recentPrices = this.prices.slice();
    this.tickCount += 1;

    if (ts - this.lastEnqueueTs >= 1500) {
      this.lastEnqueueTs = ts;
      this.batch.push(vec);
    }

    for (const cb of this.vectorListeners) cb(vec);
  }

  private computeRsi(period: number): number {
    if (this.prices.length < period + 1) return 50;
    let gain = 0;
    let loss = 0;
    const start = this.prices.length - period - 1;
    for (let i = start + 1; i < this.prices.length; i++) {
      const d = this.prices[i] - this.prices[i - 1];
      if (d >= 0) gain += d;
      else loss -= d;
    }
    const ag = gain / period;
    const al = loss / period;
    if (al <= 1e-12) return ag <= 1e-12 ? 50 : 95;
    return Math.max(0, Math.min(100, 100 - 100 / (1 + ag / al)));
  }

  private computeDirStrength(): number {
    if (this.prices.length < 6) return 0;
    const slice = this.prices.slice(-20);
    const net = slice[slice.length - 1] - slice[0];
    let path = 0;
    for (let i = 1; i < slice.length; i++) {
      path += Math.abs(slice[i] - slice[i - 1]);
    }
    if (path <= 1e-12) return 0;
    return Math.max(-1, Math.min(1, net / path));
  }

  private classifyRegime(atrPct: number, dir: number, spread: number, n: number): MultiTimeframeRegime {
    if (n < 4) return 'WARMUP';
    const ad = Math.abs(dir);
    if (spread > 18 || atrPct > 0.55) return 'LIQUIDITY_CHAOS';
    if (atrPct > 0.25 && ad > 0.45) return 'VOLATILE_EXPANSION';
    if (ad > 0.42 && dir > 0) return 'TREND_UP';
    if (ad > 0.42 && dir < 0) return 'TREND_DOWN';
    if (atrPct > 0.14) return 'RANGE_WIDE';
    return 'RANGE_CALM';
  }
}
