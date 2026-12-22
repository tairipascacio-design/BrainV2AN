import type {
  BrainDecision,
  BrainDecisionAction,
  ContextualDirective,
  MarketStateVector,
  PositionState,
  StrategySpec,
  StrategyWeightCell,
} from '../core/types';

export class OperativeHemisphere {
  public static readonly MIN_LIQ_DIST_PCT = 14;

  decide(
    v: MarketStateVector,
    d: ContextualDirective,
    pos: PositionState,
    strategies: StrategySpec[],
    weights: StrategyWeightCell[],
  ): BrainDecision {
    const mid = v.midPrice;
    const atr = Math.max(v.atr, mid * 0.0008);
    const liqDist =
      pos.side !== 'FLAT' && pos.liquidationPrice > 0 && mid > 0
        ? (Math.abs(mid - pos.liquidationPrice) / mid) * 100
        : 100;

    if (pos.side !== 'FLAT' && liqDist < OperativeHemisphere.MIN_LIQ_DIST_PCT) {
      const action: BrainDecisionAction = liqDist < 9.5 ? 'CLOSE' : 'REDUCE';
      return {
        timestamp: v.timestamp,
        coin: v.coin,
        action,
        strategyId: pos.activeStrategyId || 'LIQ_GUARD',
        confidence: 0.96,
        targetSizeFraction: action === 'CLOSE' ? 1 : 0.5,
        suggestedPrice: mid,
        suggestedStopPrice: pos.liquidationPrice,
        suggestedTakeProfit: mid,
        liquidationDistancePct: liqDist,
        regime: v.regime,
        reasoning: `Guardia liquidación: ${liqDist.toFixed(1)}% < ${OperativeHemisphere.MIN_LIQ_DIST_PCT}%`,
      };
    }

    if (pos.side !== 'FLAT') {
      const spec = strategies.find((s) => s.id === pos.activeStrategyId);
      const move = pos.side === 'LONG' ? mid - pos.avgEntryPrice : pos.avgEntryPrice - mid;
      const moveAtr = move / atr;
      const tpMult = spec?.takeProfitAtrMult ?? 1.9;
      const slMult = spec?.stopAtrMult ?? 2.8;

      if (moveAtr >= tpMult) {
        return this.mk(v, 'CLOSE', pos.activeStrategyId, 0.82, 1, mid, mid, mid, liqDist, `TP ${moveAtr.toFixed(2)} ATR`);
      }
      if (moveAtr <= -slMult) {
        return this.mk(v, 'CLOSE', pos.activeStrategyId, 0.88, 1, mid, mid, mid, liqDist, `SL ${moveAtr.toFixed(2)} ATR`);
      }
      if (d.chaosAlert && Math.abs(moveAtr) > 0.9) {
        return this.mk(v, 'REDUCE', pos.activeStrategyId, 0.78, 0.5, mid, pos.liquidationPrice, mid, liqDist, 'Caos: reducir 50%');
      }
      const maxScale = spec?.maxScaleIns ?? 2;
      const step = (spec?.gridRangeAtrMult ?? 2.2) * 0.55;
      const aligned = (pos.side === 'LONG' && d.directionalBias > -0.35) || (pos.side === 'SHORT' && d.directionalBias < 0.35);
      if (!d.chaosAlert && aligned && pos.scaleInCount < maxScale && moveAtr <= -step && liqDist > 22) {
        const frac = Math.max(0.02, Math.min(0.14, (spec?.baseRiskFraction ?? 0.06) * d.riskMultiplier * 0.85));
        return this.mk(
          v,
          'SCALE_IN',
          pos.activeStrategyId,
          0.71,
          frac,
          mid,
          pos.side === 'LONG' ? mid - atr * slMult : mid + atr * slMult,
          pos.side === 'LONG' ? pos.avgEntryPrice + atr * 0.8 : pos.avgEntryPrice - atr * 0.8,
          liqDist,
          `Acumulación rango ampliado #${pos.scaleInCount + 1}`,
        );
      }
      return this.mk(v, 'HOLD', pos.activeStrategyId, 0.55, 0, mid, pos.liquidationPrice, mid, liqDist, `HOLD ${pos.side} (${moveAtr.toFixed(2)} ATR)`);
    }

    const enabled = strategies.filter((s) => d.enabledStrategyIds.includes(s.id));
    if (enabled.length === 0 || v.regime === 'WARMUP') {
      return this.mk(v, 'HOLD', 'WARMUP', 0.3, 0, mid, mid, mid, 100, `Esperando ticks (${v.regime})`);
    }

    let bestScore = 0;
    let bestSpec: StrategySpec | null = null;
    let bestAction: BrainDecisionAction = 'HOLD';
    let bestReason = '';

    for (const s of enabled) {
      const w = weights.find((c) => c.strategyId === s.id && c.regime === v.regime)?.calibratedWeight ?? s.priorWeight;
      const res = this.score(s, v, d);
      const total = res.edge * w;
      if (res.action !== 'HOLD' && total > bestScore) {
        bestScore = total;
        bestSpec = s;
        bestAction = res.action;
        bestReason = res.reason;
      }
    }

    if (!bestSpec || bestScore < 0.42) {
      return this.mk(v, 'HOLD', enabled[0].id, bestScore, 0, mid, mid, mid, 100, `Sin ventaja (${bestScore.toFixed(2)} < 0.42)`);
    }

    const frac = Math.max(0.03, Math.min(0.16, bestSpec.baseRiskFraction * d.riskMultiplier));
    const stop = bestAction === 'OPEN_LONG' ? mid - atr * bestSpec.stopAtrMult : mid + atr * bestSpec.stopAtrMult;
    const tp = bestAction === 'OPEN_LONG' ? mid + atr * bestSpec.takeProfitAtrMult : mid - atr * bestSpec.takeProfitAtrMult;
    return this.mk(v, bestAction, bestSpec.id, Math.min(0.95, bestScore * 0.85), frac, mid, stop, tp, 100, bestReason);
  }

  private score(
    s: StrategySpec,
    v: MarketStateVector,
    d: ContextualDirective,
  ): { action: BrainDecisionAction; edge: number; reason: string } {
    switch (s.id) {
      case 'ADAPTIVE_GRID':
        if (v.rsi14 <= 44 && v.l2Imbalance >= -0.2) return { action: 'OPEN_LONG', edge: 0.56 + (44 - v.rsi14) / 80, reason: `Grilla compra RSI ${v.rsi14.toFixed(1)}` };
        if (v.rsi14 >= 56 && v.l2Imbalance <= 0.2) return { action: 'OPEN_SHORT', edge: 0.56 + (v.rsi14 - 56) / 80, reason: `Grilla vende RSI ${v.rsi14.toFixed(1)}` };
        return { action: 'HOLD', edge: 0.18, reason: 'Grilla neutra' };
      case 'LIQUIDITY_SWEEP':
        if (v.rsi14 < 30 && v.l2Imbalance > 0.15) return { action: 'OPEN_LONG', edge: 0.72, reason: 'Barrida bajista absorbida' };
        if (v.rsi14 > 70 && v.l2Imbalance < -0.15) return { action: 'OPEN_SHORT', edge: 0.72, reason: 'Barrida alcista rechazada' };
        return { action: 'HOLD', edge: 0.2, reason: 'Sin barrida' };
      case 'OI_BREAKOUT':
        if (v.directionalStrength > 0.42 && v.l2Imbalance > 0.16 && d.directionalBias > 0.1) return { action: 'OPEN_LONG', edge: 0.74, reason: 'Ruptura alcista OI' };
        if (v.directionalStrength < -0.42 && v.l2Imbalance < -0.16 && d.directionalBias < -0.1) return { action: 'OPEN_SHORT', edge: 0.74, reason: 'Ruptura bajista OI' };
        return { action: 'HOLD', edge: 0.15, reason: 'Sin ruptura' };
      case 'MEAN_REVERSION':
        if (v.rsi14 < 35) return { action: 'OPEN_LONG', edge: 0.65, reason: `Reversión sobreventa RSI ${v.rsi14.toFixed(1)}` };
        if (v.rsi14 > 65) return { action: 'OPEN_SHORT', edge: 0.65, reason: `Reversión sobrecompra RSI ${v.rsi14.toFixed(1)}` };
        return { action: 'HOLD', edge: 0.12, reason: 'RSI medio' };
      case 'TREND_PULLBACK':
        if (v.regime === 'TREND_UP' && v.rsi14 >= 36 && v.rsi14 <= 58) return { action: 'OPEN_LONG', edge: 0.7, reason: 'Pullback alcista' };
        if (v.regime === 'TREND_DOWN' && v.rsi14 >= 42 && v.rsi14 <= 64) return { action: 'OPEN_SHORT', edge: 0.7, reason: 'Pullback bajista' };
        return { action: 'HOLD', edge: 0.2, reason: 'Sin pullback' };
      case 'FUNDING_EXTREME':
        if (v.fundingRate > 0.00035 && v.rsi14 > 58) return { action: 'OPEN_SHORT', edge: 0.66, reason: 'Fade funding +' };
        if (v.fundingRate < -0.00035 && v.rsi14 < 42) return { action: 'OPEN_LONG', edge: 0.66, reason: 'Fade funding -' };
        return { action: 'HOLD', edge: 0.1, reason: 'Funding normal' };
      case 'L2_IMBALANCE_SCALP':
        if (v.l2Imbalance >= 0.34 && v.spreadBps <= 6.5) return { action: 'OPEN_LONG', edge: 0.72, reason: 'Scalp L2 compra' };
        if (v.l2Imbalance <= -0.34 && v.spreadBps <= 6.5) return { action: 'OPEN_SHORT', edge: 0.72, reason: 'Scalp L2 venta' };
        return { action: 'HOLD', edge: 0.1, reason: 'L2 neutro' };
      default:
        return { action: 'HOLD', edge: 0, reason: 'Motor no reconocido' };
    }
  }

  private mk(
    v: MarketStateVector,
    action: BrainDecisionAction,
    strategyId: string,
    confidence: number,
    targetSizeFraction: number,
    suggestedPrice: number,
    suggestedStopPrice: number,
    suggestedTakeProfit: number,
    liquidationDistancePct: number,
    reasoning: string,
  ): BrainDecision {
    return {
      timestamp: v.timestamp,
      coin: v.coin,
      action,
      strategyId,
      confidence,
      targetSizeFraction,
      suggestedPrice,
      suggestedStopPrice,
      suggestedTakeProfit,
      liquidationDistancePct,
      regime: v.regime,
      reasoning,
    };
  }
}
