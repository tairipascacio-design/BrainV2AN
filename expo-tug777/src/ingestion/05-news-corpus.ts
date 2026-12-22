import { brainDB } from '../core/db';
import type { HistoricalBar, NewsImpactEvent, TradingCorpusEntry } from '../core/types';

export const BASE_TRADING_CORPUS: TradingCorpusEntry[] = [
  {
    id: 'corpus_risk_01',
    domain: 'RIESGO',
    title: 'Protección estricta de liquidación',
    content: 'Ninguna posición escalada puede acercar el precio de liquidación a menos de 14% del precio medio.',
    polarity: 'RISK_GUARD',
    createdAt: 1735689600000,
    source: 'BASE_CORPUS',
  },
  {
    id: 'corpus_grid_01',
    domain: 'ESTRUCTURA',
    title: 'Grilla adaptativa en rangos ampliados',
    content: 'Espaciar acumulación con múltiplos ATR entre 2.0 y 3.0; prohibido promediar en caos de liquidez.',
    polarity: 'REGIME_PLAYBOOK',
    createdAt: 1735689700000,
    source: 'BASE_CORPUS',
  },
  {
    id: 'corpus_l2_01',
    domain: 'MICROESTRUCTURA',
    title: 'Lectura real de desbalance L2 y CVD',
    content: 'Desbalance L2 positivo sostenido junto a CVD ascendente confirma absorción compradora.',
    polarity: 'EXECUTION',
    createdAt: 1735689800000,
    source: 'BASE_CORPUS',
  },
  {
    id: 'corpus_sweep_01',
    domain: 'LIQUIDEZ',
    title: 'Validación de barrida de stops',
    content: 'Operar barridas únicamente cuando el libro recupera profundidad a favor de la reversión.',
    polarity: 'POSITIVE_RULE',
    createdAt: 1735689900000,
    source: 'BASE_CORPUS',
  },
  {
    id: 'corpus_oi_01',
    domain: 'DERIVADOS',
    title: 'Ruptura respaldada por interés abierto',
    content: 'Toda ruptura de rango exige expansión de OI y fuerza direccional superior a 0.42.',
    polarity: 'REGIME_PLAYBOOK',
    createdAt: 1735690000000,
    source: 'BASE_CORPUS',
  },
  {
    id: 'corpus_funding_01',
    domain: 'CARRY',
    title: 'Disciplina en funding extremo',
    content: 'Funding extremo eleva riesgo de squeeze; reducir exposición crowded y evaluar fade selectivo.',
    polarity: 'RISK_GUARD',
    createdAt: 1735690100000,
    source: 'BASE_CORPUS',
  },
  {
    id: 'corpus_chaos_01',
    domain: 'REGIMEN',
    title: 'Protocolo de caos de volatilidad',
    content: 'Con percentil ATR > 88% o spread abierto, desactivar grillas/scalp y reducir riskMultiplier a 0.35.',
    polarity: 'RISK_GUARD',
    createdAt: 1735690200000,
    source: 'BASE_CORPUS',
  },
  {
    id: 'corpus_audit_01',
    domain: 'GOBERNANZA',
    title: 'Sello Shadow Run obligatorio',
    content: 'Ningún .tugbrain.json sale a flota sin aprobar ShadowAuditRunner sobre flujo real.',
    polarity: 'RISK_GUARD',
    createdAt: 1735690300000,
    source: 'BASE_CORPUS',
  },
];

function nearestBar(bars: HistoricalBar[], targetTs: number): HistoricalBar | null {
  if (bars.length === 0) return null;
  let best = bars[0];
  let diff = Math.abs(best.timestamp - targetTs);
  for (let i = 1; i < bars.length; i++) {
    const d = Math.abs(bars[i].timestamp - targetTs);
    if (d < diff) {
      best = bars[i];
      diff = d;
    }
  }
  return best;
}

export async function measureNewsImpactsFromHistory(): Promise<NewsImpactEvent[]> {
  const all = await brainDB.getAllHistory();
  if (all.length === 0) {
    const pending: NewsImpactEvent[] = [
      {
        id: 'evt_pending_btc',
        title: 'Pendiente de velas reales BTC',
        category: 'MACRO / VOLATILIDAD',
        coin: 'BTC',
        timestamp: Date.now(),
        summary: 'Ejecuta runIngestion() para cruzar choques contra velas reales de Hyperliquid.',
        measured: false,
        basePrice: 0,
        impact5mPct: 0,
        impact1hPct: 0,
        impact24hPct: 0,
        volatilitySpikeRatio: 0,
      },
    ];
    await brainDB.putNewsImpact(pending);
    return pending;
  }

  const byCoin = new Map<string, HistoricalBar[]>();
  for (const b of all) {
    const list = byCoin.get(b.coin) ?? [];
    list.push(b);
    byCoin.set(b.coin, list);
  }

  const out: NewsImpactEvent[] = [];
  for (const [coin, bars] of byCoin.entries()) {
    const hourly = bars.filter((b) => b.interval === '1h').sort((a, b) => a.timestamp - b.timestamp);
    const fiveMin = bars.filter((b) => b.interval === '5m').sort((a, b) => a.timestamp - b.timestamp);
    const series = hourly.length >= 12 ? hourly : bars.slice().sort((a, b) => a.timestamp - b.timestamp);
    if (series.length < 8) continue;

    const avgRange =
      series.reduce((acc, b) => acc + (b.open > 0 ? ((b.high - b.low) / b.open) * 100 : 0), 0) / series.length || 0.01;
    const shocks = series
      .slice(0, -1)
      .sort((a, b) => (b.high - b.low) / Math.max(b.open, 1e-6) - (a.high - a.low) / Math.max(a.open, 1e-6))
      .slice(0, 3);

    shocks.forEach((s, idx) => {
      const rangePct = s.open > 0 ? ((s.high - s.low) / s.open) * 100 : 0;
      const basePx = Math.max(s.open, 1e-4);
      const b5m = nearestBar(fiveMin, s.timestamp + 300_000);
      const b1h = nearestBar(hourly, s.timestamp + 3600_000);
      const b24h = nearestBar(hourly, s.timestamp + 86_400_000);
      const imp5m = (((b5m?.close ?? s.close) - basePx) / basePx) * 100;
      const imp1h = (((b1h?.close ?? s.close) - basePx) / basePx) * 100;
      const imp24h = (((b24h?.close ?? series[series.length - 1].close) - basePx) / basePx) * 100;
      const spike = rangePct / avgRange;
      out.push({
        id: `shock_${coin}_${s.timestamp}`,
        title: `${coin} · ${imp1h >= 0 ? 'IMPULSO ALCISTA' : 'DESCARGA BAJISTA'} #${idx + 1}`,
        category: spike >= 2.2 ? 'CHOQUE EXTREMO' : 'EVENTO VOLATILIDAD',
        coin,
        timestamp: s.timestamp,
        summary: `Vela real Hyperliquid (${s.interval}): rango ${rangePct.toFixed(2)}% vs media ${avgRange.toFixed(2)}%.`,
        measured: true,
        basePrice: basePx,
        impact5mPct: imp5m,
        impact1hPct: imp1h,
        impact24hPct: imp24h,
        volatilitySpikeRatio: spike,
      });
    });
  }

  if (out.length > 0) await brainDB.putNewsImpact(out);
  return out;
}
