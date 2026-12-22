import { brainDB } from '../core/db';
import type { MultiTimeframeRegime, RealTradeRecord } from '../core/types';
import { postHyperliquidInfo } from './01-history';

interface RawFill {
  coin?: string;
  side?: string;
  px?: string;
  sz?: string;
  closedPnl?: string;
  fee?: string;
  time?: number;
  tid?: number | string;
  hash?: string;
}

function inferStrategy(regime: MultiTimeframeRegime | undefined, imbalance: number): string {
  switch (regime) {
    case 'RANGE_CALM':
    case 'RANGE_WIDE':
      return 'ADAPTIVE_GRID';
    case 'TREND_UP':
    case 'TREND_DOWN':
      return 'TREND_PULLBACK';
    case 'VOLATILE_EXPANSION':
      return 'OI_BREAKOUT';
    case 'LIQUIDITY_CHAOS':
      return 'LIQUIDITY_SWEEP';
    default:
      return Math.abs(imbalance) > 0.35 ? 'L2_IMBALANCE_SCALP' : 'MEAN_REVERSION';
  }
}

export async function ingestPublicUserFills(publicAddress: string): Promise<number> {
  const clean = publicAddress.trim();
  if (!/^0x[a-fA-F0-9]{40}$/.test(clean)) {
    throw new Error('Dirección pública inválida (formato: 0x + 40 hex)');
  }
  const raw = await postHyperliquidInfo<RawFill[]>({ type: 'userFills', user: clean });
  const records: RealTradeRecord[] = [];
  for (let i = 0; i < raw.length; i++) {
    const f = raw[i];
    const coin = f.coin ?? 'BTC';
    const ts = f.time ?? Date.now();
    const nearest = await brainDB.findNearestVector(coin, ts);
    records.push({
      id: String(f.tid ?? f.hash ?? `${coin}_${ts}_${i}`),
      coin,
      side: f.side ?? 'B',
      price: Number(f.px) || 0,
      size: Number(f.sz) || 0,
      closedPnl: Number(f.closedPnl) || 0,
      fee: Number(f.fee) || 0,
      timestamp: ts,
      source: 'HYPERLIQUID_PUBLIC',
      strategyId: inferStrategy(nearest?.regime, nearest?.l2Imbalance ?? 0),
      matchedRegime: nearest?.regime ?? 'WARMUP',
      matchedSpreadBps: nearest?.spreadBps ?? 0,
      matchedRsi: nearest?.rsi14 ?? 50,
      matchedL2Imbalance: nearest?.l2Imbalance ?? 0,
    });
  }
  await brainDB.putRealTrades(records);
  return records.length;
}

export async function importExternalFillsJson(rawJson: string): Promise<number> {
  const parsed = JSON.parse(rawJson.trim()) as unknown;
  const arr = Array.isArray(parsed)
    ? parsed
    : (parsed as { fills?: unknown[]; trades?: unknown[] }).fills ??
      (parsed as { trades?: unknown[] }).trades ??
      [parsed];

  const records: RealTradeRecord[] = [];
  for (let i = 0; i < arr.length; i++) {
    const o = arr[i] as Record<string, unknown>;
    const coin = String(o.coin ?? 'BTC');
    const ts = Number(o.timestamp ?? o.time ?? Date.now());
    const nearest = await brainDB.findNearestVector(coin, ts);
    records.push({
      id: String(o.id ?? `ext_${ts}_${i}`),
      coin,
      side: String(o.side ?? 'B'),
      price: Number(o.price ?? o.px ?? 0),
      size: Number(o.size ?? o.sz ?? 0),
      closedPnl: Number(o.closedPnl ?? o.pnl ?? 0),
      fee: Number(o.fee ?? 0),
      timestamp: ts,
      source: (o.source === 'BOT_CLOSED_LOOP' ? 'BOT_CLOSED_LOOP' : 'EXTERNAL_IMPORT'),
      strategyId: String(o.strategyId ?? inferStrategy(nearest?.regime, nearest?.l2Imbalance ?? 0)),
      matchedRegime: (o.regime as MultiTimeframeRegime | undefined) ?? nearest?.regime ?? 'RANGE_WIDE',
      matchedSpreadBps: nearest?.spreadBps ?? Number(o.spreadBps ?? 0),
      matchedRsi: nearest?.rsi14 ?? Number(o.rsi ?? 50),
      matchedL2Imbalance: nearest?.l2Imbalance ?? Number(o.l2Imbalance ?? 0),
    });
  }
  await brainDB.putRealTrades(records);
  return records.length;
}
