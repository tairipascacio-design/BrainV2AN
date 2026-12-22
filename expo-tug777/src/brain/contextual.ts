import type {
  ContextualDirective,
  MarketStateVector,
  NewsImpactEvent,
  StrategySpec,
  TradingCorpusEntry,
} from '../core/types';

export class ContextualHemisphere {
  evaluate(
    vector: MarketStateVector,
    strategies: StrategySpec[],
    news: NewsImpactEvent[],
    corpus: TradingCorpusEntry[],
    atrChaosPercentile: number,
  ): ContextualDirective {
    const enabled: string[] = [];
    const disabled: string[] = [];
    const matchedRules: string[] = [];

    const coinNews = news.filter((n) => n.coin === vector.coin && n.measured);
    const topShock = coinNews.sort((a, b) => b.volatilitySpikeRatio - a.volatilitySpikeRatio)[0] ?? null;
    const chaosAlert =
      vector.regime === 'LIQUIDITY_CHAOS' ||
      vector.spreadBps > 15 ||
      atrChaosPercentile > 0.88 ||
      (topShock?.volatilitySpikeRatio ?? 0) > 3.2;

    let riskMult = 1.0;
    let bias = 0.0;

    switch (vector.regime) {
      case 'LIQUIDITY_CHAOS':
        riskMult = 0.35;
        matchedRules.push('corpus_chaos_01');
        break;
      case 'VOLATILE_EXPANSION':
        riskMult = 0.72;
        bias += vector.directionalStrength * 0.45;
        matchedRules.push('corpus_oi_01');
        break;
      case 'TREND_UP':
        riskMult = 0.95;
        bias += 0.4 + vector.directionalStrength * 0.25;
        break;
      case 'TREND_DOWN':
        riskMult = 0.95;
        bias -= 0.4 + Math.abs(vector.directionalStrength) * 0.25;
        break;
      case 'RANGE_WIDE':
        riskMult = 0.85;
        matchedRules.push('corpus_grid_01');
        break;
      case 'RANGE_CALM':
        riskMult = 1.0;
        matchedRules.push('corpus_l2_01');
        break;
      default:
        riskMult = 0.4;
    }

    if (vector.fundingRate > 0.00035) {
      bias -= 0.28;
      riskMult *= 0.85;
      matchedRules.push('corpus_funding_01');
    } else if (vector.fundingRate < -0.00035) {
      bias += 0.28;
      riskMult *= 0.85;
      matchedRules.push('corpus_funding_01');
    }

    bias += vector.l2Imbalance * 0.32;
    if (topShock) {
      bias += Math.max(-0.3, Math.min(0.3, topShock.impact1hPct / 8));
      if (topShock.volatilitySpikeRatio >= 2.2) riskMult *= 0.78;
    }
    if (corpus.some((c) => c.id === 'corpus_risk_01')) matchedRules.push('corpus_risk_01');

    for (const s of strategies) {
      const regOk = s.idealRegimes.includes(vector.regime);
      const spOk = vector.spreadBps <= s.maxSpreadBps || vector.spreadBps <= 0;
      const allow = chaosAlert
        ? s.id === 'LIQUIDITY_SWEEP'
        : spOk && (vector.regime === 'WARMUP' ? s.id === 'ADAPTIVE_GRID' : regOk);
      if (allow) enabled.push(s.id);
      else disabled.push(s.id);
    }

    if (enabled.length === 0 && strategies.length > 0) {
      const fb = chaosAlert ? 'LIQUIDITY_SWEEP' : 'ADAPTIVE_GRID';
      enabled.push(fb);
    }

    return {
      timestamp: vector.timestamp,
      regime: vector.regime,
      enabledStrategyIds: enabled,
      disabledStrategyIds: disabled,
      riskMultiplier: Math.max(0.25, Math.min(1.25, riskMult)),
      directionalBias: Math.max(-1, Math.min(1, bias)),
      chaosAlert,
      activeNewsNote: topShock
        ? `${topShock.title} (spike ${topShock.volatilitySpikeRatio.toFixed(2)}x, 1h ${topShock.impact1hPct.toFixed(2)}%)`
        : 'Sin choque macro reciente medido',
      matchedRules: Array.from(new Set(matchedRules)),
      rationale: `${vector.regime}${chaosAlert ? ' · CAOS' : ''} · risk=${riskMult.toFixed(2)} · bias=${bias.toFixed(2)} · ${enabled.length} motores`,
    };
  }
}
