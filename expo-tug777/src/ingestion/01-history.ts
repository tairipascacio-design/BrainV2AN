import { brainDB } from '../core/db';
import type { FundingBar, HistoricalBar } from '../core/types';

export const HYPERLIQUID_INFO_URL = 'https://api.hyperliquid.xyz/info';

export async function postHyperliquidInfo<T>(payload: Record<string, unknown>): Promise<T> {
  const res = await fetch(HYPERLIQUID_INFO_URL, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  if (!res.ok) {
    throw new Error(`HTTP ${res.status} en /info`);
  }
  return (await res.json()) as T;
}

interface RawCandle {
  t: number;
  s?: string;
  i?: string;
  o: string;
  h: string;
  l: string;
  c: string;
  v: string;
  n?: number;
}

interface RawFunding {
  coin?: string;
  time: number;
  fundingRate: string;
  premium: string;
}

export interface HistoryIngestSummary {
  candlesSaved: number;
  fundingSaved: number;
  warnings: string[];
}

export async function ingestMarketHistory(
  coins: string[] = ['BTC', 'ETH', 'SOL'],
  intervals: string[] = ['1h', '5m'],
  lookbackHours = 168,
  onLog: (msg: string) => void = () => undefined,
): Promise<HistoryIngestSummary> {
  const now = Date.now();
  let candlesSaved = 0;
  let fundingSaved = 0;
  const warnings: string[] = [];

  for (const coin of coins) {
    for (const interval of intervals) {
      const windowMs = (interval === '5m' ? 24 : lookbackHours) * 3600_000;
      try {
        const raw = await postHyperliquidInfo<RawCandle[]>({
          type: 'candleSnapshot',
          req: { coin, interval, startTime: now - windowMs, endTime: now },
        });
        const bars: HistoricalBar[] = raw
          .filter((r) => r && typeof r.t === 'number')
          .map((r) => ({
            id: `${r.s ?? coin}_${r.i ?? interval}_${r.t}`,
            coin: r.s ?? coin,
            interval: r.i ?? interval,
            timestamp: r.t,
            open: Number(r.o),
            high: Number(r.h),
            low: Number(r.l),
            close: Number(r.c),
            volume: Number(r.v) || 0,
            trades: r.n ?? 0,
          }));
        await brainDB.putHistory(bars);
        candlesSaved += bars.length;
        onLog(`HIST ${coin} [${interval}]: ${bars.length} velas reales`);
      } catch (err) {
        const msg = `HIST ${coin} [${interval}] error: ${err instanceof Error ? err.message : 'red'}`;
        warnings.push(msg);
        onLog(msg);
      }
    }

    try {
      const rawFund = await postHyperliquidInfo<RawFunding[]>({
        type: 'fundingHistory',
        coin,
        startTime: now - lookbackHours * 3600_000,
        endTime: now,
      });
      const items: FundingBar[] = rawFund
        .filter((f) => f && typeof f.time === 'number')
        .map((f) => ({
          id: `${f.coin ?? coin}_${f.time}`,
          coin: f.coin ?? coin,
          timestamp: f.time,
          fundingRate: Number(f.fundingRate) || 0,
          premium: Number(f.premium) || 0,
        }));
      await brainDB.putFunding(items);
      fundingSaved += items.length;
      onLog(`FUND ${coin}: ${items.length} cortes reales`);
    } catch (err) {
      const msg = `FUND ${coin} error: ${err instanceof Error ? err.message : 'red'}`;
      warnings.push(msg);
      onLog(msg);
    }
  }

  return { candlesSaved, fundingSaved, warnings };
}
